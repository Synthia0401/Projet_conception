package fr.cytech.philosophes.philosopher.strategy;

import java.util.List;

/** Comment un philosophe obtient et rend ses fourchettes. Une implémentation par partie du sujet. */
public interface ForkStrategy {

    /** Bloque jusqu'à ce que le philosophe ait le droit de manger. */
    void acquireForks() throws InterruptedException;

    /** Rend les fourchettes après le repas. */
    void releaseForks();

    /** Fourchettes du repas en cours (envoyées au moniteur). Vide si aucune ressource partagée. */
    default List<Integer> forks() {
        return List.of();
    }
}
