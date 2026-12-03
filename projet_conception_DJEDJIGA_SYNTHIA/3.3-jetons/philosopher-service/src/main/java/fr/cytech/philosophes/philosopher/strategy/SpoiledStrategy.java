package fr.cytech.philosophes.philosopher.strategy;

/** Partie 1 : philosophes gâtés, aucune ressource partagée. */
public class SpoiledStrategy implements ForkStrategy {

    @Override
    public void acquireForks() {
        // rien à faire : chaque philosophe a ses propres couverts
    }

    @Override
    public void releaseForks() {
        // rien à faire
    }
}
