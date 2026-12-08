package fr.cytech.philosophes.monitor.analysis;

import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.common.event.PhilosopherEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Analyse des traces d'exécution à partir des événements reçus.
 *
 * Un repas = l'intervalle [EATING, DONE] d'un philosophe. Le philosophe émet EATING juste APRÈS
 * avoir obtenu ses fourchettes et DONE juste AVANT de les rendre : l'intervalle est donc inclus
 * dans sa période d'utilisation exclusive.
 *
 * Exclusion mutuelle respectée  <=>  pour chaque fourchette, deux repas de philosophes différents
 * ne se chevauchent jamais.
 *
 * Les intervalles utilisent l'heure physique : c'est exact quand tous les services tournent sur la
 * même machine (même horloge). Sur plusieurs machines, la dérive des horloges rendrait l'analyse
 * approximative (c'est précisément pour ça qu'on ordonne les événements avec Lamport).
 */
public final class TraceAnalyzer {

    public record Meal(int philosopherId, List<Integer> forks, Instant start, Instant end, long waitMs) {
    }

    public record Violation(int fork, int philosopherA, int philosopherB, Instant overlapStart, long overlapMs) {
    }

    public record PhilosopherStats(int philosopherId, int meals, long avgWaitMs, long maxWaitMs) {
    }

    private TraceAnalyzer() {
    }

    /** Reconstitue les repas de chaque philosophe (ordre de son horloge logique). */
    public static List<Meal> meals(Collection<PhilosopherEvent> events) {
        Map<Integer, List<PhilosopherEvent>> byPhilosopher = new TreeMap<>();
        for (PhilosopherEvent e : events) {
            byPhilosopher.computeIfAbsent(e.philosopherId(), k -> new ArrayList<>()).add(e);
        }
        List<Meal> meals = new ArrayList<>();
        for (List<PhilosopherEvent> list : byPhilosopher.values()) {
            list.sort(Comparator.comparingLong(PhilosopherEvent::logicalTimestamp));
            PhilosopherEvent hungry = null, eating = null;
            for (PhilosopherEvent e : list) {
                switch (e.type()) {
                    case HUNGRY -> { hungry = e; eating = null; }
                    case EATING -> eating = e;
                    case DONE -> {
                        if (eating != null) {
                            long wait = hungry == null ? 0
                                    : Duration.between(hungry.physicalTime(), eating.physicalTime()).toMillis();
                            meals.add(new Meal(e.philosopherId(), eating.forks(),
                                    eating.physicalTime(), e.physicalTime(), wait));
                        }
                        hungry = null;
                        eating = null;
                    }
                }
            }
        }
        return meals;
    }

    /** Chevauchements de repas sur une même fourchette = violations de l'exclusion mutuelle. */
    public static List<Violation> violations(Collection<PhilosopherEvent> events) {
        Map<Integer, List<Meal>> byFork = new TreeMap<>();
        for (Meal m : meals(events)) {
            for (int f : m.forks()) byFork.computeIfAbsent(f, k -> new ArrayList<>()).add(m);
        }
        List<Violation> out = new ArrayList<>();
        for (Map.Entry<Integer, List<Meal>> entry : byFork.entrySet()) {
            List<Meal> list = entry.getValue();
            list.sort(Comparator.comparing(Meal::start));
            for (int i = 0; i < list.size(); i++) {
                Meal a = list.get(i);
                for (int j = i + 1; j < list.size() && list.get(j).start().isBefore(a.end()); j++) {
                    Meal b = list.get(j);
                    if (b.philosopherId() == a.philosopherId()) continue;
                    Instant end = a.end().isBefore(b.end()) ? a.end() : b.end();
                    out.add(new Violation(entry.getKey(), a.philosopherId(), b.philosopherId(), b.start(),
                            Duration.between(b.start(), end).toMillis()));
                }
            }
        }
        return out;
    }

    /** Nombre de repas et temps d'attente (HUNGRY -> EATING) par philosophe : équité, famine. */
    public static List<PhilosopherStats> stats(Collection<PhilosopherEvent> events) {
        Map<Integer, List<Meal>> byPhilosopher = new TreeMap<>();
        for (Meal m : meals(events)) byPhilosopher.computeIfAbsent(m.philosopherId(), k -> new ArrayList<>()).add(m);
        List<PhilosopherStats> out = new ArrayList<>();
        byPhilosopher.forEach((id, list) -> {
            long total = 0, max = 0;
            for (Meal m : list) { total += m.waitMs(); max = Math.max(max, m.waitMs()); }
            out.add(new PhilosopherStats(id, list.size(), list.isEmpty() ? 0 : total / list.size(), max));
        });
        return out;
    }
}
