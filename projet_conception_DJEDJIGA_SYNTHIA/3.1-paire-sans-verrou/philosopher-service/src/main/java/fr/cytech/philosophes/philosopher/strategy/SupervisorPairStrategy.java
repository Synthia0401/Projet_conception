package fr.cytech.philosophes.philosopher.strategy;

import fr.cytech.philosophes.common.dto.ForkPairRequest;
import fr.cytech.philosophes.common.dto.ForkReply;
import fr.cytech.philosophes.philosopher.client.SupervisorClient;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Partie 3 : le philosophe demande F_i et F_(i+1) mod N en UNE requête ("tout ou rien").
 * Si le superviseur refuse, il n'a rien pris : il attend retryMs et redemande.
 *
 * Le code côté philosophe est le même en 3.1 et 3.2 ; seul le superviseur change
 * (supervisor.mode = NAIVE puis LOCKED).
 */
public class SupervisorPairStrategy implements ForkStrategy {

    private static final Logger log = LoggerFactory.getLogger(SupervisorPairStrategy.class);

    private final PhilosopherProperties props;
    private final SupervisorClient supervisor;

    public SupervisorPairStrategy(PhilosopherProperties props, SupervisorClient supervisor) {
        this.props = props;
        this.supervisor = supervisor;
    }

    int leftFork() {
        return props.id();
    }

    int rightFork() {
        return (props.id() + 1) % props.count();
    }

    ForkPairRequest request() {
        return new ForkPairRequest(props.id(), leftFork(), rightFork());
    }

    @Override
    public List<Integer> forks() {
        return List.of(leftFork(), rightFork());
    }

    @Override
    public void acquireForks() throws InterruptedException {
        long attempts = 0;
        while (true) {
            attempts++;
            ForkReply reply = supervisor.acquirePair(request());
            if (reply != null && reply.granted()) {
                log.info("P{} obtient F{} + F{} ({} tentative(s))", props.id(), leftFork(), rightFork(), attempts);
                return;
            }
            if (attempts % 50 == 0) {
                log.warn("P{} attend F{} + F{} depuis {} tentatives", props.id(), leftFork(), rightFork(), attempts);
            }
            Thread.sleep(props.retryMs());
        }
    }

    @Override
    public void releaseForks() {
        supervisor.releasePair(request());
        log.info("P{} rend F{} + F{}", props.id(), leftFork(), rightFork());
    }
}
