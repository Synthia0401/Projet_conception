package fr.cytech.philosophes.common.graph;

import java.util.List;
import java.util.Set;

/**
 * Partie 5 : tâche envoyée par le Master à un Worker.
 * Le contenu exact dépend de VOTRE stratégie de partitionnement (à justifier dans le rapport).
 *
 * @param taskId     identifiant de tâche (utile pour relancer une tâche / ignorer un doublon)
 * @param ownedNodes nœuds dont le Worker est responsable
 * @param edges      arêtes transmises au Worker
 */
public record GraphTask(String taskId, Set<Integer> ownedNodes, List<Edge> edges) {
}
