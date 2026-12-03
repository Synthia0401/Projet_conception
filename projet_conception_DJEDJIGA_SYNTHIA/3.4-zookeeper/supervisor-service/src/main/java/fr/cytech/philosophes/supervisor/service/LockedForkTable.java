package fr.cytech.philosophes.supervisor.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Partie 3.2 : mêmes opérations que {@link NaiveForkTable}, mais chaque accès à l'état partagé
 * (le tableau owner) est une SECTION CRITIQUE protégée par un verrou.
 *
 * Choix : un seul ReentrantLock pour toute la table.
 *  - simple et sûr : "vérifier F_i et F_i+1 puis réserver" devient atomique ;
 *  - lock()/unlock() dans try/finally : le verrou est toujours rendu, même sur exception ;
 *  - mode équitable (fair = true) : les threads Tomcat obtiennent le verrou dans l'ordre d'arrivée ;
 *  - coût : les demandes passent une par une, même si elles ne partagent aucune fourchette.
 *    Alternative discutée dans le rapport : un verrou par fourchette, pris toujours dans l'ordre
 *    croissant des numéros (sinon interblocage... entre threads du superviseur).
 *
 * En plus du verrou, deux failles de la partie 2 sont corrigées :
 *  - on ne peut rendre que ce qu'on détient (faille 3) ;
 *  - une paire doit contenir deux fourchettes distinctes et valides.
 */
public class LockedForkTable implements ForkTable {

    private static final Logger log = LoggerFactory.getLogger(LockedForkTable.class);

    private final int[] owner;
    private final long raceDelayMs;
    private final ReentrantLock lock = new ReentrantLock(true);

    public LockedForkTable(int forkCount) {
        this(forkCount, 0);
    }

    /**
     * @param raceDelayMs même pause que dans la version naïve, mais ici À L'INTÉRIEUR de la section
     *                    critique : elle ralentit, sans jamais créer de course.
     */
    public LockedForkTable(int forkCount, long raceDelayMs) {
        this.owner = new int[forkCount];
        this.raceDelayMs = raceDelayMs;
        java.util.Arrays.fill(owner, FREE);
    }

    @Override
    public boolean isAvailable(int forkId) {
        checkId(forkId);
        lock.lock();
        try {
            return owner[forkId] == FREE;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean acquire(int forkId, int philosopherId) {
        checkId(forkId);
        lock.lock();
        try {
            if (owner[forkId] != FREE) return false;
            pause();
            owner[forkId] = philosopherId;
            log.info("F{} -> P{}", forkId, philosopherId);
            return true;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean release(int forkId, int philosopherId) {
        checkId(forkId);
        lock.lock();
        try {
            if (owner[forkId] != philosopherId) {
                log.warn("P{} tente de rendre F{} détenue par P{} : refusé", philosopherId, forkId, owner[forkId]);
                return false;
            }
            owner[forkId] = FREE;
            return true;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean acquirePair(int philosopherId, int leftFork, int rightFork) {
        checkPair(leftFork, rightFork);
        lock.lock();                                    // ---- début de la section critique ----
        try {
            if (owner[leftFork] != FREE || owner[rightFork] != FREE) {
                return false;                           // refus : rien n'est réservé
            }
            pause();
            owner[leftFork] = philosopherId;
            owner[rightFork] = philosopherId;
            log.info("F{} + F{} -> P{}", leftFork, rightFork, philosopherId);
            return true;
        } finally {
            lock.unlock();                              // ---- fin de la section critique ----
        }
    }

    @Override
    public void releasePair(int philosopherId, int leftFork, int rightFork) {
        checkPair(leftFork, rightFork);
        lock.lock();
        try {
            for (int f : new int[]{leftFork, rightFork}) {
                if (owner[f] == philosopherId) {
                    owner[f] = FREE;
                } else {
                    log.warn("P{} tente de rendre F{} détenue par P{} : ignoré", philosopherId, f, owner[f]);
                }
            }
        } finally {
            lock.unlock();
        }
    }

    /** Lecture aussi sous verrou : sinon on pourrait voir une paire à moitié réservée. */
    @Override
    public Map<Integer, Integer> snapshot() {
        lock.lock();
        try {
            Map<Integer, Integer> map = new HashMap<>();
            for (int i = 0; i < owner.length; i++) map.put(i, owner[i]);
            return map;
        } finally {
            lock.unlock();
        }
    }

    private void checkId(int forkId) {
        if (forkId < 0 || forkId >= owner.length) {
            throw new IllegalArgumentException("Fourchette inconnue : " + forkId);
        }
    }

    private void checkPair(int leftFork, int rightFork) {
        checkId(leftFork);
        checkId(rightFork);
        if (leftFork == rightFork) throw new IllegalArgumentException("Il faut deux fourchettes différentes");
    }

    private void pause() {
        if (raceDelayMs <= 0) return;
        try {
            Thread.sleep(raceDelayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
