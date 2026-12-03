package fr.cytech.philosophes.philosopher.graph;

import fr.cytech.philosophes.common.graph.Edge;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Outil : génère un graphe aléatoire pour les mesures de performance (partie 5.7). */
public final class GraphGenerator {

    private GraphGenerator() {
    }

    public static List<Edge> random(int nodeCount, int edgeCount, long seed) {
        Random rnd = new Random(seed);
        List<Edge> edges = new ArrayList<>(edgeCount);
        for (int i = 0; i < edgeCount; i++) {
            edges.add(new Edge(rnd.nextInt(nodeCount), rnd.nextInt(nodeCount)));
        }
        return edges;
    }
}
