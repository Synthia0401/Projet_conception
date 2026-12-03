package fr.cytech.philosophes.common.graph;

import java.util.Map;

/** Partie 5 : résultat partiel renvoyé par un Worker. */
public record DegreeResult(String taskId, int workerId, Map<Integer, Integer> degrees) {
}
