package fr.cytech.philosophes.supervisor.api;

import fr.cytech.philosophes.common.dto.ForkPairRequest;
import fr.cytech.philosophes.common.dto.ForkReply;
import fr.cytech.philosophes.supervisor.service.ForkTable;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/forks")
public class ForkController {

    private final ForkTable forks;

    public ForkController(ForkTable forks) {
        this.forks = forks;
    }

    @GetMapping
    public Map<Integer, Integer> state() {
        return forks.snapshot();
    }

    // ---- Partie 2 : une fourchette à la fois ----

    @GetMapping("/{forkId}/available")
    public boolean available(@PathVariable int forkId) {
        return forks.isAvailable(forkId);
    }

    @PostMapping("/{forkId}/acquire")
    public ForkReply acquire(@PathVariable int forkId, @RequestParam int philosopherId) {
        boolean ok = forks.acquire(forkId, philosopherId);
        return new ForkReply(ok, ok ? "fork " + forkId + " granted" : "fork " + forkId + " busy");
    }

    @PostMapping("/{forkId}/release")
    public ForkReply release(@PathVariable int forkId, @RequestParam int philosopherId) {
        boolean ok = forks.release(forkId, philosopherId);
        return new ForkReply(ok, ok ? "released" : "not released");
    }

    // ---- Partie 3 : les deux fourchettes en une requête ----

    @PostMapping("/pair/acquire")
    public ForkReply acquirePair(@RequestBody ForkPairRequest req) {
        boolean ok = forks.acquirePair(req.philosopherId(), req.leftFork(), req.rightFork());
        return new ForkReply(ok, ok ? "pair granted" : "refused");
    }

    @PostMapping("/pair/release")
    public void releasePair(@RequestBody ForkPairRequest req) {
        forks.releasePair(req.philosopherId(), req.leftFork(), req.rightFork());
    }

}
