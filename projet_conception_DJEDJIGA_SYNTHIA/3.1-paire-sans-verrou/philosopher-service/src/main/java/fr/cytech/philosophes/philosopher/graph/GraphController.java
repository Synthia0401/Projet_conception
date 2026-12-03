package fr.cytech.philosophes.philosopher.graph;

import fr.cytech.philosophes.common.graph.DegreeResult;
import fr.cytech.philosophes.common.graph.GraphTask;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Partie 5 : endpoints Master et Worker. */
@RestController
@RequestMapping("/api")
public class GraphController {

    private final DegreeWorker worker;
    private final MasterService master;
    private final PhilosopherProperties props;

    public GraphController(DegreeWorker worker, MasterService master, PhilosopherProperties props) {
        this.worker = worker;
        this.master = master;
        this.props = props;
    }

    /** Côté Worker : reçoit une tâche, renvoie le résultat partiel. */
    @PostMapping("/worker/degree")
    public DegreeResult degree(@RequestBody GraphTask task) {
        return worker.compute(task, props.id());
    }

    /** Côté Master : lance un calcul sur un graphe aléatoire. */
    @PostMapping("/master/degree")
    public Map<Integer, Integer> run(@RequestParam int nodes, @RequestParam int edges,
                                     @RequestParam(defaultValue = "42") long seed) {
        return master.computeDegrees(nodes, GraphGenerator.random(nodes, edges, seed));
    }
}
