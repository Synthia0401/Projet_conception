package fr.cytech.philosophes.supervisor.service;

import java.util.Map;

/**
 * État des N fourchettes. -1 = libre, sinon id du philosophe qui la détient.
 * Deux implémentations : {@link NaiveForkTable} (parties 2 et 3.1) et {@link LockedForkTable} (partie 3.2).
 */
public interface ForkTable {

    int FREE = -1;

    /** Partie 2 : la fourchette est-elle libre ? */
    boolean isAvailable(int forkId);

    /** Partie 2 : attribuer UNE fourchette si elle est libre. */
    boolean acquire(int forkId, int philosopherId);

    /** Libérer une fourchette. */
    boolean release(int forkId, int philosopherId);

    /** Partie 3 : attribuer les DEUX fourchettes en une seule demande. */
    boolean acquirePair(int philosopherId, int leftFork, int rightFork);

    void releasePair(int philosopherId, int leftFork, int rightFork);

    /** Vue de l'état (debug / tests). */
    Map<Integer, Integer> snapshot();
}
