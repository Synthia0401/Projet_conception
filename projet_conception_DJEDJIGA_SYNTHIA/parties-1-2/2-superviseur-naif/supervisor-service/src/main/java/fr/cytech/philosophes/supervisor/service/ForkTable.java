package fr.cytech.philosophes.supervisor.service;

import java.util.Map;

/**
 * État des N fourchettes. -1 = libre, sinon id du philosophe qui la détient.
 * Partie 2 : une seule implémentation, {@link NaiveForkTable}.
 */
public interface ForkTable {

    int FREE = -1;

    /** La fourchette est-elle libre ? */
    boolean isAvailable(int forkId);

    /** Attribuer UNE fourchette si elle est libre. */
    boolean acquire(int forkId, int philosopherId);

    /** Libérer une fourchette. */
    boolean release(int forkId, int philosopherId);

    /** Vue de l'état (debug / tests). */
    Map<Integer, Integer> snapshot();
}
