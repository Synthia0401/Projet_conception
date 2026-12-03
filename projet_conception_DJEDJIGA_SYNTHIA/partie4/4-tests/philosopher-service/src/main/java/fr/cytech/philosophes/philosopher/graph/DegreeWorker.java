package fr.cytech.philosophes.philosopher.graph;

import fr.cytech.philosophes.common.graph.DegreeResult;
import fr.cytech.philosophes.common.graph.GraphTask;
import org.springframework.stereotype.Service;

/** Partie 5 : calcul côté Worker. */
@Service
public class DegreeWorker {

    public DegreeResult compute(GraphTask task, int workerId) {
        // TODO degré des nœuds de task.ownedNodes() — attention aux doubles comptages
        throw new UnsupportedOperationException("TODO partie 5");
    }

    // TODO accessibilité (s -> t) en parallèle : quel travail confier à un Worker ?
}
