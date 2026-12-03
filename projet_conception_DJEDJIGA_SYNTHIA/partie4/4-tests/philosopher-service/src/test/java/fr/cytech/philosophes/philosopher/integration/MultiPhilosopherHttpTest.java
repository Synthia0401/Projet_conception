package fr.cytech.philosophes.philosopher.integration;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 4.2 – test d'intégration : 4 philosophes = 4 vraies applications Spring Boot en mode TOKEN qui
 * se transmettent les jetons en HTTP (diffusion des demandes, transfert des jetons, coordination).
 */
@Tag("integration")
class MultiPhilosopherHttpTest {

    @Test
    void fourSpringBootPhilosophersShareForksOverHttp() throws Exception {
        try (HttpCluster cluster = new HttpCluster(4, null)) {
            Thread.sleep(8000);
            Map<Integer, Integer> meals = cluster.mealsPerPhilosopher();
            var violations = cluster.violations();
            System.out.println("[4.2 HTTP] repas = " + meals + ", violations = " + violations.size());
            assertEquals(0, violations.size(), "exclusion mutuelle violée : " + violations);
            meals.values().forEach(m -> assertTrue(m >= 5, "chacun mange plusieurs fois : " + meals));
        }
    }
}
