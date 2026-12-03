package fr.cytech.philosophes.philosopher.graph;

import fr.cytech.philosophes.common.graph.Edge;
import fr.cytech.philosophes.common.graph.GraphTask;
import fr.cytech.philosophes.philosopher.client.PeerClient;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Partie 5 : rôle Master. Un philosophe (ex. id 0) partitionne le graphe et distribue les tâches
 * aux autres via {@link PeerClient} (endpoint /api/worker/degree).
 */
@Service
public class MasterService {

    private final PeerClient peers;

    public MasterService(PeerClient peers) {
        this.peers = peers;
    }

    /** Stratégie de partitionnement (à justifier). */
    public List<GraphTask> partition(int nodeCount, List<Edge> edges, int workerCount) {
        // TODO
        throw new UnsupportedOperationException("TODO partie 5");
    }

    /** Distribue, collecte, fusionne. Gérer Worker indisponible / en retard (timeout + relance). */
    public Map<Integer, Integer> computeDegrees(int nodeCount, List<Edge> edges) {
        // TODO
        throw new UnsupportedOperationException("TODO partie 5");
    }
}
