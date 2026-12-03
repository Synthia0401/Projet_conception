package fr.cytech.philosophes.supervisor;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/** Partie 3.2 : les mêmes scénarios que NaiveForkTableTest doivent ne plus violer l'exclusion mutuelle. */
@Disabled("À activer avec la partie 3.2")
class LockedForkTableTest {

    @Test
    void aForkIsNeverGivenTwice() {
        // TODO reprendre sameForkGrantedToSeveralPhilosophers avec LockedForkTable : granted == 1
    }

    @Test
    void pairIsGrantedAtomically() {
        // TODO
    }
}
