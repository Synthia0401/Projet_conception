package fr.cytech.philosophes.philosopher.strategy;

import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import fr.cytech.philosophes.philosopher.token.ForkAssignment;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.framework.recipes.locks.InterProcessMultiLock;
import org.apache.curator.framework.state.ConnectionState;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Partie 3.4 – exclusion mutuelle avec des verrous distribués ZooKeeper (recettes Apache Curator).
 *
 * <h2>Principe</h2>
 * Un verrou par fourchette, au chemin {@code /philosophes/forks/F<k>}. Pour verrouiller, Curator crée un
 * nœud <b>éphémère séquentiel</b> sous ce chemin ({@code .../F3/_c_...-lock-0000000007}) :
 * <ul>
 *   <li>le plus petit numéro détient le verrou ; les autres attendent dans l'ordre (FIFO = équité) ;</li>
 *   <li>chaque attente surveille (<i>watch</i>) uniquement le nœud juste devant elle : pas d'attente active,
 *       pas d'« effet troupeau » ;</li>
 *   <li>le nœud est éphémère : si le philosophe meurt, sa session expire et ZooKeeper supprime le nœud,
 *       le verrou est libéré automatiquement.</li>
 * </ul>
 * {@link InterProcessMultiLock} prend plusieurs verrous comme un seul, <b>dans l'ordre de la liste</b>.
 * La règle d'attribution renvoie toujours les fourchettes triées par numéro croissant : tous les
 * philosophes verrouillent dans le même ordre global, donc aucune attente circulaire (pas d'interblocage).
 *
 * <h2>Même règle d'attribution que la 3.3</h2>
 * {@code philosopher.fork-rule} = NEIGHBORS ou RANDOM, pour comparer les deux solutions à l'identique.
 */
public class ZookeeperStrategy implements ForkStrategy, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ZookeeperStrategy.class);
    static final String ROOT = "/philosophes/forks/F";

    private final int id;
    private final ForkAssignment assignment;
    private final CuratorFramework client;
    private InterProcessMultiLock lock;
    private volatile List<Integer> forks = List.of();
    private long meal;

    public ZookeeperStrategy(PhilosopherProperties props) {
        this(props.id(), ForkAssignment.of(props.forkRule(), props.count()), props.zookeeper());
    }

    public ZookeeperStrategy(int id, ForkAssignment assignment, String connectString) {
        this.id = id;
        this.assignment = assignment;
        // session 15 s : si le philosophe disparaît, ses verrous sont libérés au plus tard 15 s après
        this.client = CuratorFrameworkFactory.newClient(connectString, 15_000, 5_000,
                new ExponentialBackoffRetry(500, 5));
        this.client.getConnectionStateListenable().addListener((c, state) -> {
            if (state == ConnectionState.SUSPENDED || state == ConnectionState.LOST) {
                // Sans connexion, on ne peut plus garantir qu'on détient encore le verrou :
                // la session peut expirer et le nœud éphémère disparaître (limite discutée dans le rapport).
                log.error("P{} : connexion ZooKeeper {} — les verrous détenus ne sont plus garantis", id, state);
            } else {
                log.info("P{} : connexion ZooKeeper {}", id, state);
            }
        });
        this.client.start();
    }

    static String path(int fork) {
        return ROOT + fork;
    }

    @Override
    public void acquireForks() throws InterruptedException {
        meal++;
        List<Integer> wanted = assignment.forksFor(id, meal);          // triées : ordre global des verrous
        InterProcessMultiLock multi = new InterProcessMultiLock(client, wanted.stream().map(ZookeeperStrategy::path).toList());
        try {
            multi.acquire();                                              // bloquant, sans attente active
        } catch (InterruptedException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("ZooKeeper : impossible de verrouiller " + wanted, e);
        }
        lock = multi;
        forks = wanted;
        log.info("P{} a les verrous ZooKeeper F{}", id, wanted);
    }

    @Override
    public void releaseForks() {
        if (lock == null) return;
        try {
            lock.release();
            log.info("P{} libère les verrous F{}", id, forks);
        } catch (Exception e) {
            log.error("P{} : erreur en libérant F{} : {}", id, forks, e.getMessage());
        } finally {
            lock = null;
        }
    }

    @Override
    public List<Integer> forks() {
        return forks;
    }

    /** Fermeture de la session : ZooKeeper supprime les nœuds éphémères (verrous libérés). */
    @Override
    public void close() {
        client.close();
    }

    /** Pour les tests : attendre la connexion. */
    boolean awaitConnected(long seconds) throws InterruptedException {
        return client.blockUntilConnected((int) seconds, TimeUnit.SECONDS);
    }
}
