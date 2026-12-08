package fr.cytech.philosophes.philosopher.api;

import fr.cytech.philosophes.common.clock.LamportClock;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import fr.cytech.philosophes.philosopher.core.Philosopher;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Pilotage / observation d'un philosophe (pratique pour les tests). */
@RestController
@RequestMapping("/api")
public class PhilosopherController {

    private final Philosopher philosopher;
    private final PhilosopherProperties props;
    private final LamportClock clock;

    public PhilosopherController(Philosopher philosopher, PhilosopherProperties props, LamportClock clock) {
        this.philosopher = philosopher;
        this.props = props;
        this.clock = clock;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
                "id", props.id(),
                "mode", props.mode(),
                "state", philosopher.getState(),
                "forks", philosopher.currentForks(),
                "running", philosopher.isRunning(),
                "clock", clock.current(),
                "stats", philosopher.stats());
    }

    @PostMapping("/start")
    public void start() {
        philosopher.start();
    }

    @PostMapping("/stop")
    public void stop() {
        philosopher.stop();
    }
}
