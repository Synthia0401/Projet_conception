package fr.cytech.philosophes.philosopher.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Configuration d'une instance (voir application.properties).
 *
 * @param id            identifiant du philosophe (0..count-1)
 * @param count         nombre total de philosophes N
 * @param mode          partie du sujet exécutée
 * @param autoStart     démarrer la boucle penser/manger au lancement
 * @param thinkMinMs    durée de réflexion min
 * @param thinkMaxMs    durée de réflexion max
 * @param eatMinMs      durée de repas min
 * @param eatMaxMs      durée de repas max
 * @param monitorUrl    URL du monitor-service
 * @param supervisorUrl URL du supervisor-service (parties 2 et 3)
 * @param peers         URL de TOUS les philosophes, indexées par id (partie 3.3)
 * @param httpTimeoutMs timeout des appels HTTP
 * @param zookeeper     chaîne de connexion ZooKeeper (partie 3.4)
 * @param retryMs       délai entre deux tentatives quand une fourchette est prise (parties 2 / 3)
 * @param betweenForksMs pause entre la 1re et la 2e fourchette (partie 2 : rend l'interblocage visible)
 * @param forkRule      partie 3.3 : règle d'attribution des deux fourchettes (NEIGHBORS ou RANDOM)
 * @param requestRetryMs partie 3.3 : rediffusion de la demande si les jetons n'arrivent pas
 * @param transferRetryMs partie 3.3 : nouvel essai d'envoi d'un jeton dont le transfert a échoué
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
        List<String> peers,
        long httpTimeoutMs,
        String zookeeper,
        long retryMs,
        long betweenForksMs,
        String forkRule,
        long requestRetryMs,
        long transferRetryMs
) {
}
