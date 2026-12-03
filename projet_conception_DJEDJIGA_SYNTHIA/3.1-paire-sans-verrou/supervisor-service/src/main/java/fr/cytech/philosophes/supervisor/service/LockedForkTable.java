package fr.cytech.philosophes.supervisor.service;

import java.util.Map;

/**
 * Partie 3.2 : même chose que {@link NaiveForkTable} mais avec les sections critiques protégées.
 * Choix possibles : synchronized, ReentrantLock, un verrou par fourchette... (à justifier dans le rapport).
 */
public class LockedForkTable implements ForkTable {

    private final int[] owner;

    public LockedForkTable(int forkCount) {
        this.owner = new int[forkCount];
        java.util.Arrays.fill(owner, FREE);
    }

    @Override
    public boolean isAvailable(int forkId) {
        // TODO
        throw new UnsupportedOperationException("TODO");
    }

    @Override
    public boolean acquire(int forkId, int philosopherId) {
        // TODO
        throw new UnsupportedOperationException("TODO");
    }

    @Override
    public boolean release(int forkId, int philosopherId) {
        // TODO
        throw new UnsupportedOperationException("TODO");
    }

    @Override
    public boolean acquirePair(int philosopherId, int leftFork, int rightFork) {
        // TODO section critique : vérifier F_i et F_i+1 puis réserver les deux, ou refuser
        throw new UnsupportedOperationException("TODO");
    }

    @Override
    public void releasePair(int philosopherId, int leftFork, int rightFork) {
        // TODO
        throw new UnsupportedOperationException("TODO");
    }

    @Override
    public Map<Integer, Integer> snapshot() {
        // TODO attention : lire l'état aussi dans une section critique
        throw new UnsupportedOperationException("TODO");
    }
}
