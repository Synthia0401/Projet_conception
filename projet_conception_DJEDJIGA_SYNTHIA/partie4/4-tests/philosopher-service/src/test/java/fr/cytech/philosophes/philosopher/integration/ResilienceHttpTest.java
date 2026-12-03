package fr.cytech.philosophes.philosopher.integration;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 4.4 – tests de résilience en VRAI HTTP (applications Spring Boot réelles), avec injection de
 * pannes par FaultInjectionFilter : délais de réponse, messages perdus, philosophe qui s'arrête.
 *
 * Propriété de sûreté vérifiée dans tous les cas : 0 chevauchement de repas sur une même fourchette.
 */
@Tag("resilience")
class ResilienceHttpTest {

    private static final List<String> SLOW = List.of("--philosopher.fault.delay-ms=150");
    private static final List<String> LOSSY = List.of("--philosopher.fault.drop-rate=0.2");

    /** Un philosophe répond lentement (150 ms par message reçu) : les autres l'attendent, rien n'est violé. */
    @Test
    void slowPhilosopher() throws Exception {
        try (HttpCluster cluster = new HttpCluster(4, Map.of(2, SLOW))) {
            Thread.sleep(8000);
            report("P2 lent (150 ms)", cluster);
            assertEquals(0, cluster.violations().size());
            cluster.mealsPerPhilosopher().values().forEach(m -> assertTrue(m >= 3));
        }
    }

    /** 20 % des messages du protocole sont perdus chez TOUS les philosophes : rediffusions et renvois compensent. */
    @Test
    void lostMessagesEverywhere() throws Exception {
        try (HttpCluster cluster = new HttpCluster(4, Map.of(0, LOSSY, 1, LOSSY, 2, LOSSY, 3, LOSSY))) {
            Thread.sleep(10000);
            report("20 % de messages perdus", cluster);
            assertEquals(0, cluster.violations().size());
            cluster.mealsPerPhilosopher().values().forEach(m -> assertTrue(m >= 3));
        }
    }

    /**
     * Interruption définitive : P2 s'arrête en cours de route. La sûreté doit tenir (0 violation).
     * La vivacité n'est PAS garantie : les jetons détenus par P2 sont perdus (limite documentée du protocole).
     */
    @Test
    void crashedPhilosopherNeverBreaksMutualExclusion() throws Exception {
        try (HttpCluster cluster = new HttpCluster(4, null)) {
            Thread.sleep(4000);
            Map<Integer, Integer> before = cluster.mealsPerPhilosopher();
            cluster.crash(2);
            Thread.sleep(4000);
            Map<Integer, Integer> after = cluster.mealsPerPhilosopher();
            System.out.printf("[4.4 HTTP] P2 arrêté : repas avant=%s après=%s violations=%d%n",
                    before, after, cluster.violations().size());
            assertEquals(0, cluster.violations().size(), "sûreté maintenue malgré la panne");
            before.values().forEach(m -> assertTrue(m >= 2, "tout le monde mangeait avant la panne"));
        }
    }

    private static void report(String name, HttpCluster c) {
        System.out.printf("[4.4 HTTP] %-26s repas=%s violations=%d%n", name, c.mealsPerPhilosopher(), c.violations().size());
    }
}
