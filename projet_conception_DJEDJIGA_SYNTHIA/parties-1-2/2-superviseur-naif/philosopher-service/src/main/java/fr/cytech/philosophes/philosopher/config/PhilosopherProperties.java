package fr.cytech.philosophes.philosopher.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration d'une instance (voir application.properties).
 *
 * @param id            identifiant du philosophe (0..count-1)
 * @param count         nombre total de philosophes N
 * @param mode          partie du sujet exécutée (SPOILED ou SUPERVISOR_ONE_BY_ONE)
 * @param autoStart     démarrer la boucle penser/manger au lancement
 * @param thinkMinMs    durée de réflexion min
 * @param thinkMaxMs    durée de réflexion max
 * @param eatMinMs      durée de repas min
 * @param eatMaxMs      durée de repas max
 * @param monitorUrl    URL du monitor-service
 * @param supervisorUrl URL du supervisor-service (partie 2)
 * @param httpTimeoutMs timeout des appels HTTP
 * @param retryMs       délai entre deux tentatives quand une fourchette est prise
 * @param betweenForksMs pause entre la 1re et la 2e fourchette (rend l'interblocage visible)
 */
@ConfigurationProperties(prefix = "philosopher")
public record PhilosopherProperties(
        int id,
        int count,
        Mode mode,
        boolean autoStart,
        long thinkMinMs,
        long thinkMaxMs,
        long eatMinMs,
        long eatMaxMs,
        String monitorUrl,
        String supervisorUrl,
        long httpTimeoutMs,
        long retryMs,
        long betweenForksMs
) {
}
