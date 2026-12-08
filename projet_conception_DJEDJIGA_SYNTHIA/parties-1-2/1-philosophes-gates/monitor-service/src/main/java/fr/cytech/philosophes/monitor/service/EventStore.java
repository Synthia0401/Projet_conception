package fr.cytech.philosophes.monitor.service;

import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.common.event.PhilosopherEvent;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stocke les événements reçus (en mémoire) et reconstruit l'historique. */
@Service
public class EventStore {

    /**
     * Ordre total de Lamport : on trie par horloge logique, et en cas d'égalité par id de
     * philosophe (deux événements de même horodatage viennent forcément de philosophes
     * différents, et ils sont concurrents : n'importe quel ordre fixe est valable).
     */
    public static final Comparator<PhilosopherEvent> LAMPORT_ORDER =
            Comparator.comparingLong(PhilosopherEvent::logicalTimestamp)
                    .thenComparingInt(PhilosopherEvent::philosopherId);

    /** Événements dans l'ordre d'ARRIVÉE (pas forcément l'ordre réel : le réseau peut réordonner). */
    private final List<PhilosopherEvent> received = new CopyOnWriteArrayList<>();

    public void add(PhilosopherEvent event) {
        received.add(event);
    }

    public List<PhilosopherEvent> rawEvents() {
        return List.copyOf(received);
    }

    /**
     * Historique reconstruit à partir des horloges logiques.
     *
     * Ce que cet ordre garantit : pour un même philosophe, ses événements sont dans l'ordre réel
     * (son horloge est strictement croissante), et si a -> b alors a est avant b.
     * Ce qu'il NE garantit PAS : l'ordre "réel" entre deux événements concurrents de
     * philosophes différents (en partie 1 ils n'échangent aucun message, donc tous leurs
     * événements sont concurrents entre philosophes).
     */
    public List<PhilosopherEvent> history() {
        return received.stream().sorted(LAMPORT_ORDER).toList();
    }

    /**
     * Dernier état connu de chaque philosophe : l'événement de plus grande horloge pour chaque id
     * (et non le dernier arrivé, qui peut être un vieux message retardé).
     */
    public Map<Integer, EventType> currentStates() {
        Map<Integer, EventType> states = new TreeMap<>();
        latestEvents().forEach((id, e) -> states.put(id, e.type()));
        return states;
    }

    /** Dernier événement (plus grande horloge) de chaque philosophe, avec ses fourchettes. */
    public Map<Integer, PhilosopherEvent> latestEvents() {
        Map<Integer, PhilosopherEvent> last = new TreeMap<>();
        for (PhilosopherEvent e : received) {
            last.merge(e.philosopherId(), e,
                    (old, neu) -> neu.logicalTimestamp() > old.logicalTimestamp() ? neu : old);
        }
        return last;
    }

    public void clear() {
        received.clear();
    }
}
