package fr.cytech.philosophes.philosopher.token;

import fr.cytech.philosophes.common.dto.TokenDone;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Réseaux de test pour le protocole par jetons (pas de HTTP, pas de Mockito). */
final class SimulatedNetworks {

    private SimulatedNetworks() {
    }

    /** Enregistre les messages envoyés ; peut faire échouer les N premiers transferts. */
    static class Recording implements TokenNetwork {
        final List<String> log = new CopyOnWriteArrayList<>();
        final List<TokenRequest> requests = new CopyOnWriteArrayList<>();
        final List<TokenTransfer> transfers = new CopyOnWriteArrayList<>();
        final List<TokenDone> dones = new CopyOnWriteArrayList<>();
        final AtomicInteger transferFailuresLeft = new AtomicInteger();

        @Override
        public boolean sendRequest(int to, TokenRequest r) {
            requests.add(r);
            log.add("REQUEST->P" + to + " " + r);
            return true;
        }

        @Override
        public boolean sendTransfer(int to, TokenTransfer t) {
            transfers.add(t);
            log.add("TOKEN->P" + to + " " + t);
            return transferFailuresLeft.getAndUpdate(x -> Math.max(0, x - 1)) == 0;
        }

        @Override
        public boolean sendDone(int to, TokenDone d) {
            dones.add(d);
            return true;
        }
    }

    /**
     * Réseau simulé reliant plusieurs {@link TokenProtocolService} en mémoire.
     *  - latence aléatoire ;
     *  - lossRate : message perdu (non délivré, l'émetteur voit un échec) ;
     *  - ackLossRate : message DÉLIVRÉ mais acquittement perdu (l'émetteur voit un échec et renvoie :
     *    le destinataire reçoit un doublon). C'est le cas qui duplique un jeton dans un protocole naïf.
     */
    static class Simulated implements TokenNetwork {
        TokenProtocolService[] nodes;
        final int maxLatencyMs;
        final double lossRate;
        final double ackLossRate;
        final Random rnd;
        final AtomicInteger delivered = new AtomicInteger();
        final AtomicInteger lost = new AtomicInteger();
        final AtomicInteger ackLost = new AtomicInteger();
        volatile int downNode = -1;            // philosophe injoignable (panne)

        Simulated(int maxLatencyMs, double lossRate, double ackLossRate, long seed) {
            this.maxLatencyMs = maxLatencyMs;
            this.lossRate = lossRate;
            this.ackLossRate = ackLossRate;
            this.rnd = new Random(seed);
        }

        private boolean deliver(int to, Runnable action) {
            if (to == downNode) return false;
            double r1, r2;
            int latency;
            synchronized (rnd) {
                r1 = rnd.nextDouble();
                r2 = rnd.nextDouble();
                latency = maxLatencyMs == 0 ? 0 : rnd.nextInt(maxLatencyMs + 1);
            }
            if (r1 < lossRate) {
                lost.incrementAndGet();
                return false;
            }
            if (latency > 0) {
                try {
                    Thread.sleep(latency);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            try {
                action.run();
            } catch (IllegalArgumentException e) {
                return false;
            }
            delivered.incrementAndGet();
            if (r2 < ackLossRate) {
                ackLost.incrementAndGet();
                return false;
            }
            return true;
        }

        @Override
        public boolean sendRequest(int to, TokenRequest r) {
            return deliver(to, () -> nodes[to].onRequest(r));
        }

        @Override
        public boolean sendTransfer(int to, TokenTransfer t) {
            return deliver(to, () -> nodes[to].onToken(t));
        }

        @Override
        public boolean sendDone(int to, TokenDone d) {
            return deliver(to, () -> nodes[to].onDone(d));
        }
    }

    /** Attend qu'une condition devienne vraie (envois asynchrones). */
    static void await(BooleanSupplier condition, long timeoutMs, String what) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > end) throw new AssertionError("timeout : " + what);
            Thread.sleep(5);
        }
    }
}
