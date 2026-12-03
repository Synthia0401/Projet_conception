package fr.cytech.philosophes.philosopher.token;

import fr.cytech.philosophes.common.clock.LamportClock;
import fr.cytech.philosophes.common.dto.TokenDone;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Partie 3.3 – exclusion mutuelle distribuée par jetons, sans superviseur.
 *
 * <h2>Données</h2>
 * Chaque fourchette F_k a un jeton unique ; au départ P_k détient le jeton de F_k. Posséder le jeton =
 * droit exclusif d'utiliser la fourchette. Un philosophe mange quand il possède les DEUX jetons de
 * sa demande.
 *
 * <h2>Messages</h2>
 * <ul>
 *   <li>REQUEST(id, horodatage, fourchettes) : diffusé à tous quand on a faim, rediffusé (même
 *       horodatage) toutes les {@code requestRetryMs} tant qu'on n'a pas les jetons ;</li>
 *   <li>TOKEN(fourchette, de, vers, horodatage, seq) : transfert d'un jeton, renvoyé jusqu'à
 *       acquittement ; {@code seq} permet d'ignorer les doublons ;</li>
 *   <li>DONE(id, horodatage) : diffusé quand la demande est satisfaite, pour vider les files.</li>
 * </ul>
 *
 * <h2>Règle de décision (cœur du protocole)</h2>
 * Chaque philosophe mémorise, par fourchette, les demandes des autres dans une file triée par
 * (horodatage de Lamport, id) : l'ordre total de Lamport. Pour chaque jeton qu'il détient :
 * <ol>
 *   <li>s'il mange avec : il le garde ;</li>
 *   <li>sinon, si personne ne le demande : il le garde ;</li>
 *   <li>sinon, s'il en a besoin ET que sa propre demande est plus ancienne que la plus ancienne demande
 *       en attente : il le garde ;</li>
 *   <li>sinon il le donne au demandeur le plus ancien — même s'il a faim (il cède à plus prioritaire).</li>
 * </ol>
 *
 * <h2>Propriétés</h2>
 * <ul>
 *   <li><b>Sûreté</b> : un seul exemplaire de chaque jeton (retiré localement AVANT l'envoi, doublons
 *       ignorés grâce à seq) ⇒ une fourchette n'est jamais utilisée par deux philosophes.</li>
 *   <li><b>Pas d'interblocage</b> : la demande la plus ancienne du système n'est jamais refusée par un
 *       détenteur (il ne mange pas avec, ou il finira son repas) ⇒ elle obtient ses deux jetons.</li>
 *   <li><b>Pas de famine (équité)</b> : grâce à Lamport, toute demande émise après avoir reçu la mienne
 *       a un horodatage plus grand : ma demande finit par devenir la plus ancienne.</li>
 * </ul>
 *
 * <h2>Concurrence</h2>
 * Les méthodes {@code on*} sont appelées par les threads HTTP en même temps que la boucle du philosophe :
 * tout l'état est protégé par {@code synchronized (this)}. Aucun envoi réseau n'est fait en tenant le
 * verrou : les décisions sont prises sous verrou, les envois sont faits ensuite par un pool dédié.
 */
@Service
public class TokenProtocolService implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(TokenProtocolService.class);

    /** Demande en attente. Ordre : (horodatage, id) = ordre total de Lamport. Égalité = même demande. */
    record Pending(int requesterId, long timestamp, List<Integer> forks) implements Comparable<Pending> {
        @Override
        public int compareTo(Pending o) {
            int c = Long.compare(timestamp, o.timestamp);
            return c != 0 ? c : Integer.compare(requesterId, o.requesterId);
        }

        @Override
        public String toString() {
            return "P" + requesterId + "@" + timestamp;
        }
    }

    private final int id;
    private final int n;
    private final ForkAssignment assignment;
    private final TokenNetwork network;
    private final LamportClock clock;
    private final long requestRetryMs;
    private final long transferRetryMs;
    private final ScheduledExecutorService outbox;

    // ---------- état local, protégé par synchronized(this) ----------
    private final Set<Integer> tokens = new TreeSet<>();
    private final long[] seq;                                         // version connue de chaque jeton
    private final Map<Integer, TreeSet<Pending>> queues = new HashMap<>(); // fourchette -> demandes des autres
    private final Map<Integer, Long> satisfied = new HashMap<>();     // demandeur -> dernière demande satisfaite
    private final Map<Integer, TokenTransfer> inTransit = new HashMap<>();
    private Pending myRequest;                                        // null si je n'ai pas faim
    private List<Integer> myForks = List.of();
    private boolean eating;
    private long meal;
    private volatile boolean closed;

    // ---------- statistiques (comparaison avec ZooKeeper) ----------
    private final AtomicLong requestsSent = new AtomicLong();
    private final AtomicLong transfersSent = new AtomicLong();
    private final AtomicLong doneSent = new AtomicLong();
    private final AtomicLong failedSends = new AtomicLong();
    private final AtomicLong duplicatesIgnored = new AtomicLong();
    private final AtomicLong rebroadcasts = new AtomicLong();

    @Autowired
    public TokenProtocolService(PhilosopherProperties p, TokenNetwork network, LamportClock clock) {
        this(p.id(), p.count(), ForkAssignment.of(p.forkRule(), p.count()), network, clock,
                p.requestRetryMs() > 0 ? p.requestRetryMs() : 2000,
                p.transferRetryMs() > 0 ? p.transferRetryMs() : 500);
    }

    public TokenProtocolService(int id, int n, ForkAssignment assignment, TokenNetwork network,
                                LamportClock clock, long requestRetryMs, long transferRetryMs) {
        this.id = id;
        this.n = n;
        this.assignment = assignment;
        this.network = network;
        this.clock = clock;
        this.requestRetryMs = requestRetryMs;
        this.transferRetryMs = transferRetryMs;
        this.seq = new long[n];
        this.tokens.add(id);                          // au départ, P_i détient le jeton de F_i
        this.outbox = Executors.newScheduledThreadPool(4, r -> {
            Thread t = new Thread(r, "token-outbox-" + id);
            t.setDaemon(true);
            return t;
        });
    }

    // =====================================================================================
    //  Côté philosophe (appelé par la boucle Penser -> Faim -> Manger)
    // =====================================================================================

    /** Diffuse une demande horodatée puis bloque jusqu'à détenir les deux jetons. */
    public void requestAndWait() throws InterruptedException {
        TokenRequest request;
        List<TokenTransfer> out;
        synchronized (this) {
            meal++;
            myForks = assignment.forksFor(id, meal);
            long ts = clock.tick();
            myRequest = new Pending(id, ts, myForks);
            request = new TokenRequest(id, ts, myForks);
            out = decideAll();                        // jetons détenus dont je n'ai pas besoin
        }
        log.info("P{} a faim : demande F{} (horloge {})", id, request.forkIds(), request.timestamp());
        dispatch(out);
        broadcastRequest(request);

        try {
            while (true) {
                TokenDone done = null;
                synchronized (this) {
                    long deadline = System.currentTimeMillis() + requestRetryMs;
                    long left;
                    while (!tokens.containsAll(myForks) && (left = deadline - System.currentTimeMillis()) > 0) {
                        wait(left);
                    }
                    if (tokens.containsAll(myForks)) {
                        eating = true;
                        myRequest = null;
                        out = decideAll();            // jetons reçus en trop : on les fait suivre
                        done = new TokenDone(id, request.timestamp());
                    }
                }
                if (done != null) {
                    log.info("P{} a les jetons F{} : il mange", id, request.forkIds());
                    dispatch(out);
                    broadcastDone(done);
                    return;
                }
                rebroadcasts.incrementAndGet();
                log.info("P{} attend toujours F{} (détient {}) : rediffusion de sa demande @{}",
                        id, request.forkIds(), heldTokens(), request.timestamp());
                broadcastRequest(request);            // même horodatage : la priorité est conservée
            }
        } catch (InterruptedException e) {
            List<TokenTransfer> giveBack;
            synchronized (this) {                     // philosophe arrêté : on abandonne la demande
                myRequest = null;
                giveBack = decideAll();
            }
            dispatch(giveBack);
            throw e;
        }
    }

    /** Fin du repas : les jetons peuvent repartir vers les demandeurs en attente. */
    public void release() {
        List<TokenTransfer> out;
        synchronized (this) {
            eating = false;
            out = decideAll();
        }
        log.info("P{} a fini de manger, transmet {} jeton(s)", id, out.size());
        dispatch(out);
    }

    /** Fourchettes de la demande / du repas en cours. */
    public synchronized List<Integer> currentForks() {
        return myForks;
    }

    // =====================================================================================
    //  Réception des messages (appelé par les threads HTTP)
    // =====================================================================================

    /** REQUEST reçue : on la mémorise, puis on cède éventuellement des jetons. */
    public void onRequest(TokenRequest r) {
        clock.onReceive(r.timestamp());
        List<TokenTransfer> out;
        synchronized (this) {
            if (r.requesterId() == id) return;
            Long done = satisfied.get(r.requesterId());
            if (done != null && done >= r.timestamp()) return;      // DONE déjà reçu (messages réordonnés)
            // Un philosophe n'a qu'une demande en cours : une demande plus récente remplace l'ancienne.
            removeRequestsOf(r.requesterId(), r.timestamp() - 1);
            Pending p = new Pending(r.requesterId(), r.timestamp(), r.forkIds());
            for (int f : r.forkIds()) {
                queues.computeIfAbsent(f, k -> new TreeSet<>()).add(p);   // TreeSet : pas de doublon
            }
            out = decideAll();
        }
        dispatch(out);
    }

    /**
     * TOKEN reçu.
     * @return true si le jeton est accepté, false si c'est un doublon (déjà reçu : ignoré mais acquitté)
     */
    public boolean onToken(TokenTransfer t) {
        if (t.toId() != id) {
            throw new IllegalArgumentException("Jeton F" + t.forkId() + " destiné à P" + t.toId() + ", pas à P" + id);
        }
        clock.onReceive(t.timestamp());
        List<TokenTransfer> out;
        synchronized (this) {
            int f = t.forkId();
            if (t.seq() <= seq[f]) {                  // version déjà vue : retransmission d'un transfert reçu
                duplicatesIgnored.incrementAndGet();
                log.info("P{} ignore un doublon du jeton F{} (seq {} <= {})", id, f, t.seq(), seq[f]);
                return false;
            }
            seq[f] = t.seq();
            tokens.add(f);
            log.info("P{} reçoit le jeton F{} de P{} (seq {})", id, f, t.fromId(), t.seq());
            notifyAll();                              // réveille requestAndWait()
            out = decideAll();
        }
        dispatch(out);
        return true;
    }

    /** DONE reçu : la demande est satisfaite, on la retire des files. */
    public void onDone(TokenDone d) {
        clock.onReceive(d.timestamp());
        List<TokenTransfer> out;
        synchronized (this) {
            satisfied.merge(d.requesterId(), d.timestamp(), Math::max);
            removeRequestsOf(d.requesterId(), d.timestamp());
            out = decideAll();
        }
        dispatch(out);
    }

    // =====================================================================================
    //  Décision (toujours appelée sous verrou)
    // =====================================================================================

    private List<TokenTransfer> decideAll() {
        List<TokenTransfer> out = new ArrayList<>();
        for (int f : new ArrayList<>(tokens)) {
            TokenTransfer t = decide(f);
            if (t != null) out.add(t);
        }
        return out;
    }

    /** Applique la règle de décision au jeton F_f. @return le transfert à effectuer, ou null. */
    private TokenTransfer decide(int f) {
        if (!tokens.contains(f)) return null;
        boolean mine = myForks.contains(f);
        if (eating && mine) return null;                                   // 1. en cours d'utilisation
        TreeSet<Pending> queue = queues.get(f);
        if (queue == null || queue.isEmpty()) return null;                 // 2. personne ne le demande
        Pending oldest = queue.first();
        if (myRequest != null && mine && myRequest.compareTo(oldest) < 0) return null;  // 3. je suis prioritaire
        tokens.remove(f);                                                  // 4. je le donne au plus ancien
        long s = ++seq[f];
        TokenTransfer t = new TokenTransfer(f, id, oldest.requesterId(), clock.tick(), s);
        inTransit.put(f, t);
        if (myRequest != null && mine) {
            log.info("P{} cède le jeton F{} à P{} : sa demande {} est plus ancienne que la mienne {}",
                    id, f, oldest.requesterId(), oldest, myRequest);
        } else {
            log.info("P{} donne le jeton F{} à P{} (demande la plus ancienne : {})", id, f, oldest.requesterId(), oldest);
        }
        return t;
    }

    private void removeRequestsOf(int requesterId, long upToTimestamp) {
        for (TreeSet<Pending> q : queues.values()) {
            q.removeIf(p -> p.requesterId() == requesterId && p.timestamp() <= upToTimestamp);
        }
    }

    // =====================================================================================
    //  Envois (hors verrou)
    // =====================================================================================

    private void dispatch(List<TokenTransfer> transfers) {
        for (TokenTransfer t : transfers) {
            outbox.execute(() -> sendTransfer(t, 1));
        }
    }

    /**
     * Envoi fiable d'un jeton : réessayé tant qu'il n'est pas acquitté. Le jeton n'est PAS remis dans
     * {@code tokens} en cas d'échec : si la réponse s'est perdue alors que le destinataire l'a reçu, on
     * créerait deux exemplaires. On réessaie le même message (même seq) : un doublon est ignoré.
     */
    private void sendTransfer(TokenTransfer t, int attempt) {
        if (closed) return;
        transfersSent.incrementAndGet();
        boolean ok;
        try {
            ok = network.sendTransfer(t.toId(), t);
        } catch (RuntimeException e) {
            ok = false;
        }
        if (ok) {
            synchronized (this) {
                inTransit.remove(t.forkId(), t);
            }
            return;
        }
        failedSends.incrementAndGet();
        if (attempt == 1 || attempt % 10 == 0) {
            log.warn("P{} : transfert de F{} vers P{} non acquitté (essai {}), nouvel essai dans {} ms",
                    id, t.forkId(), t.toId(), attempt, transferRetryMs);
        }
        if (!closed) outbox.schedule(() -> sendTransfer(t, attempt + 1), transferRetryMs, TimeUnit.MILLISECONDS);
    }

    private void broadcastRequest(TokenRequest r) {
        for (int to = 0; to < n; to++) {
            if (to == id) continue;
            int dest = to;
            outbox.execute(() -> {
                requestsSent.incrementAndGet();
                if (!safeSend(() -> network.sendRequest(dest, r))) failedSends.incrementAndGet();
                // pas de nouvel essai ici : la demande est rediffusée tant que les jetons n'arrivent pas
            });
        }
    }

    private void broadcastDone(TokenDone d) {
        for (int to = 0; to < n; to++) {
            if (to == id) continue;
            int dest = to;
            outbox.execute(() -> sendDone(dest, d, 1));
        }
    }

    /** DONE : quelques essais. S'il est perdu, la demande obsolète sera remplacée par la suivante du même philosophe. */
    private void sendDone(int dest, TokenDone d, int attempt) {
        if (closed) return;
        doneSent.incrementAndGet();
        if (safeSend(() -> network.sendDone(dest, d))) return;
        failedSends.incrementAndGet();
        if (attempt < 3 && !closed) {
            outbox.schedule(() -> sendDone(dest, d, attempt + 1), transferRetryMs, TimeUnit.MILLISECONDS);
        }
    }

    private static boolean safeSend(java.util.function.BooleanSupplier send) {
        try {
            return send.getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }

    // =====================================================================================
    //  Observation
    // =====================================================================================

    public synchronized Set<Integer> heldTokens() {
        return Set.copyOf(tokens);
    }

    public synchronized boolean isEating() {
        return eating;
    }

    /** État complet (debug, rapport) : GET /api/token/state. */
    public synchronized Map<String, Object> state() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("tokens", List.copyOf(tokens));
        m.put("inTransit", inTransit.values().stream().map(t -> "F" + t.forkId() + "->P" + t.toId()).toList());
        m.put("eating", eating);
        m.put("myRequest", myRequest == null ? null : myRequest.toString() + " F" + myRequest.forks());
        Map<String, List<String>> q = new TreeMap<>();
        queues.forEach((f, set) -> {
            if (!set.isEmpty()) q.put("F" + f, set.stream().map(Pending::toString).toList());
        });
        m.put("queues", q);
        m.put("stats", stats());
        return m;
    }

    public Map<String, Long> stats() {
        Map<String, Long> s = new LinkedHashMap<>();
        s.put("requestsSent", requestsSent.get());
        s.put("transfersSent", transfersSent.get());
        s.put("doneSent", doneSent.get());
        s.put("failedSends", failedSends.get());
        s.put("duplicatesIgnored", duplicatesIgnored.get());
        s.put("rebroadcasts", rebroadcasts.get());
        return s;
    }

    @Override
    public void destroy() {
        closed = true;
        outbox.shutdownNow();
    }
}
