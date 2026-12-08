package fr.cytech.philosophes.common.event;

import java.time.Instant;
import java.util.List;

/**
 * Événement émis par un philosophe.
 *
 * @param philosopherId    identifiant du philosophe émetteur
 * @param type             HUNGRY / EATING / DONE
 * @param logicalTimestamp valeur de l'horloge logique au moment de l'émission
 * @param physicalTime     heure physique (uniquement pour l'affichage, ne sert PAS à ordonner)
 * @param forks            fourchettes concernées (vide en partie 1). Permet au moniteur de
 *                         détecter deux philosophes qui mangent avec la même fourchette.
 */
public record PhilosopherEvent(int philosopherId, EventType type, long logicalTimestamp, Instant physicalTime,
                               List<Integer> forks) {

    public PhilosopherEvent {
        forks = forks == null ? List.of() : List.copyOf(forks);
    }

    public PhilosopherEvent(int philosopherId, EventType type, long logicalTimestamp, Instant physicalTime) {
        this(philosopherId, type, logicalTimestamp, physicalTime, List.of());
    }
}
