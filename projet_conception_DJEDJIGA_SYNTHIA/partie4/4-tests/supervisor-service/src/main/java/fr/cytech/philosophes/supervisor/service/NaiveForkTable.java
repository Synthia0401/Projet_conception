package fr.cytech.philosophes.supervisor.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * Partie 2 : superviseur NAÏF, volontairement.
 *
 * Conformément au sujet, il ne fait que :
 *  - attribuer une fourchette si elle est libre ;
 *  - accepter sa libération.
 * Il ne vérifie PAS : qui demande quelle fourchette, si le philosophe a déjà l'autre,
 * si celui qui libère est bien le détenteur. Et il n'est PAS synchronisé.
 *
 * Toutes ces absences sont des failles, mises en évidence par NaiveForkTableTest.
 */
public class NaiveForkTable implements ForkTable {

    private static final Logger log = LoggerFactory.getLogger(NaiveForkTable.class);

    private final int[] owner;

    /**
     * Pause artificielle entre le test "libre ?" et l'écriture "réservée".
     * 0 en fonctionnement normal ; > 0 pour élargir la fenêtre de course et rendre la faille
     * de concurrence reproductible (tests, démo).
     */
    private final long raceDelayMs;

    public NaiveForkTable(int forkCount) {
        this(forkCount, 0);
    }

    public NaiveForkTable(int forkCount, long raceDelayMs) {
        this.owner = new int[forkCount];
        this.raceDelayMs = raceDelayMs;
        java.util.Arrays.fill(owner, FREE);
    }

    @Override
    public boolean isAvailable(int forkId) {
        checkId(forkId);
        return owner[forkId] == FREE;
    }

    @Override
    public boolean acquire(int forkId, int philosopherId) {
        checkId(forkId);
        if (owner[forkId] == FREE) {           // 1. lecture (check)
            pause();                            //    <- fenêtre où un autre thread peut lire FREE aussi
            owner[forkId] = philosopherId;      // 2. écriture (act)  => check-then-act non atomique
            log.info("F{} -> P{}", forkId, philosopherId);
            return true;
        }
        return false;
    }

    @Override
    public boolean release(int forkId, int philosopherId) {
        checkId(forkId);
        // Naïf : on accepte la libération sans vérifier que philosopherId est le détenteur.
        log.info("F{} libérée par P{} (détenteur : P{})", forkId, philosopherId, owner[forkId]);
        owner[forkId] = FREE;
        return true;
    }

    /**
     * Partie 3.1 : les deux fourchettes en une seule demande, en "tout ou rien".
     *  - les deux sont libres  -> on réserve les deux ;
     *  - sinon                 -> on ne réserve RIEN.
     * Plus personne ne garde une fourchette en attendant l'autre ("hold and wait" supprimé) :
     * l'interblocage de la partie 2 disparaît.
     *
     * MAIS pas de verrou : "vérifier F_i et F_i+1" puis "réserver" n'est pas atomique.
     * Deux threads Tomcat peuvent voir la fourchette commune libre en même temps et la réserver
     * tous les deux (voir NaivePairTest). C'est ce que corrige la partie 3.2.
     */
    @Override
    public boolean acquirePair(int philosopherId, int leftFork, int rightFork) {
        checkId(leftFork);
        checkId(rightFork);
        if (leftFork == rightFork) {
            throw new IllegalArgumentException("Il faut deux fourchettes différentes");
        }
        if (owner[leftFork] == FREE && owner[rightFork] == FREE) {   // 1. vérifier
            pause();                                                  //    fenêtre de course
            owner[leftFork] = philosopherId;                          // 2. réserver
            owner[rightFork] = philosopherId;
            log.info("F{} + F{} -> P{}", leftFork, rightFork, philosopherId);
            return true;
        }
        return false;
    }

    @Override
    public void releasePair(int philosopherId, int leftFork, int rightFork) {
        checkId(leftFork);
        checkId(rightFork);
        // Toujours naïf : aucune vérification du détenteur.
        owner[leftFork] = FREE;
        owner[rightFork] = FREE;
        log.info("F{} + F{} libérées par P{}", leftFork, rightFork, philosopherId);
    }

    @Override
    public Map<Integer, Integer> snapshot() {
        Map<Integer, Integer> map = new HashMap<>();
        for (int i = 0; i < owner.length; i++) {
            map.put(i, owner[i]);
        }
        return map;
    }

    private void checkId(int forkId) {
        if (forkId < 0 || forkId >= owner.length) {
            throw new IllegalArgumentException("Fourchette inconnue : " + forkId);
        }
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
