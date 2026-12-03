package fr.cytech.philosophes.philosopher.core;

import fr.cytech.philosophes.common.clock.LamportClock;
import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.philosopher.client.MonitorClient;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import fr.cytech.philosophes.philosopher.strategy.ForkStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Boucle de vie d'un philosophe : Penser -> Avoir faim -> Manger -> Penser.
 * La façon d'obtenir/libérer les fourchettes est déléguée à une {@link ForkStrategy}
 * (une stratégie par partie du sujet), ce qui permet de garder cette boucle identique partout.
 */
@Component
public class Philosopher implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(Philosopher.class);

    private final PhilosopherProperties props;
    private final ForkStrategy forks;
    private final MonitorClient monitor;
    private final LamportClock clock;

    private volatile PhilosopherState state = PhilosopherState.THINKING;
    private volatile boolean running = false;
    private Thread loopThread;

    // Statistiques (comparaison des versions, équité) : nombre de repas, temps d'attente HUNGRY -> EATING
    private final AtomicLong meals = new AtomicLong();
    private final AtomicLong totalWaitMs = new AtomicLong();
    private final AtomicLong maxWaitMs = new AtomicLong();

    public Philosopher(PhilosopherProperties props, ForkStrategy forks, MonitorClient monitor, LamportClock clock) {
        this.props = props;
        this.forks = forks;
        this.monitor = monitor;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (props.autoStart()) {
            start();
        }
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        loopThread = new Thread(this::loop, "philosopher-" + props.id());
        loopThread.start();
        log.info("P{} démarre en mode {} ({})", props.id(), props.mode(), forks.getClass().getSimpleName());
    }

    public synchronized void stop() {
        running = false;
        if (loopThread != null) loopThread.interrupt();
    }

    private void loop() {
        while (running) {
            try {
                state = PhilosopherState.THINKING;
                sleepBetween(props.thinkMinMs(), props.thinkMaxMs());

                state = PhilosopherState.HUNGRY;
                emit(EventType.HUNGRY);
                long hungrySince = System.currentTimeMillis();
                forks.acquireForks();          // bloquant tant que le philosophe ne peut pas manger
                recordWait(System.currentTimeMillis() - hungrySince);

                state = PhilosopherState.EATING;
                emit(EventType.EATING);
                sleepBetween(props.eatMinMs(), props.eatMaxMs());

                // DONE est émis AVANT de rendre les fourchettes : l'intervalle [EATING, DONE] vu par
                // le moniteur reste inclus dans la période où le philosophe les détient vraiment.
                emit(EventType.DONE);
                forks.releaseForks();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                running = false;
            } catch (RuntimeException e) {
                // On ne tue pas la boucle sur une erreur (TODO non implémenté, réseau...)
                log.error("P{} erreur dans la boucle : {}", props.id(), e.getMessage());
                try { Thread.sleep(1000); } catch (InterruptedException ie) { running = false; }
            }
        }
        log.info("P{} arrêté", props.id());
    }

    private void emit(EventType type) {
        long ts = clock.tick();
        // HUNGRY : les fourchettes ne sont pas encore choisies (3.3 : choisies au moment de la demande)
        monitor.send(props.id(), type, ts, type == EventType.HUNGRY ? java.util.List.of() : forks.forks());
    }

    private void recordWait(long waitMs) {
        meals.incrementAndGet();
        totalWaitMs.addAndGet(waitMs);
        maxWaitMs.accumulateAndGet(waitMs, Math::max);
    }

    /** Repas effectués et temps d'attente (ms) entre HUNGRY et EATING. */
    public Map<String, Long> stats() {
        long m = meals.get();
        return Map.of("meals", m,
                "avgWaitMs", m == 0 ? 0 : totalWaitMs.get() / m,
                "maxWaitMs", maxWaitMs.get());
    }

    private static void sleepBetween(long minMs, long maxMs) throws InterruptedException {
        Thread.sleep(ThreadLocalRandom.current().nextLong(minMs, maxMs + 1));
    }

    /** Fourchettes du repas en cours (selon la stratégie). */
    public java.util.List<Integer> currentForks() {
        return forks.forks();
    }

    public PhilosopherState getState() {
        return state;
    }

    public boolean isRunning() {
        return running;
    }
}
