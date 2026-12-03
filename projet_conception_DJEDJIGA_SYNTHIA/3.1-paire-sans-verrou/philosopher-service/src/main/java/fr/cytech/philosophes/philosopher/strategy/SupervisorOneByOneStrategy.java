package fr.cytech.philosophes.philosopher.strategy;

import fr.cytech.philosophes.common.dto.ForkReply;
import fr.cytech.philosophes.philosopher.client.SupervisorClient;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Partie 2 : implémentation naïve.
 *
 * Philosophe i : fourchette gauche = i, droite = (i+1) mod N.
 * Pour chaque fourchette, dans l'ordre gauche puis droite :
 *   1. demander au superviseur si elle est disponible ;
 *   2. si oui, la demander ; sinon (ou si refusée entre-temps) attendre retryMs et recommencer.
 *
 * Naïf car : on garde la gauche pendant qu'on attend la droite (pas de timeout, pas de recul),
 * tout le monde prend dans le même ordre, et aucune file d'attente n'assure l'équité.
 */
public class SupervisorOneByOneStrategy implements ForkStrategy {

    private static final Logger log = LoggerFactory.getLogger(SupervisorOneByOneStrategy.class);

    private final PhilosopherProperties props;
    private final SupervisorClient supervisor;

    public SupervisorOneByOneStrategy(PhilosopherProperties props, SupervisorClient supervisor) {
        this.props = props;
        this.supervisor = supervisor;
    }

    protected int leftFork() {
        return props.id();
    }

    protected int rightFork() {
        return (props.id() + 1) % props.count();
    }

    @Override
    public List<Integer> forks() {
        return List.of(leftFork(), rightFork());
    }

    @Override
    public void acquireForks() throws InterruptedException {
        acquireOne(leftFork());
        if (props.betweenForksMs() > 0) {
            Thread.sleep(props.betweenForksMs());
        }
        acquireOne(rightFork());
    }

    @Override
    public void releaseForks() {
        supervisor.release(leftFork(), props.id());
        supervisor.release(rightFork(), props.id());
        log.info("P{} rend F{} et F{}", props.id(), leftFork(), rightFork());
    }

    /** Bloque jusqu'à obtenir la fourchette. */
    void acquireOne(int forkId) throws InterruptedException {
        long attempts = 0;
        while (true) {
            attempts++;
            if (supervisor.isAvailable(forkId)) {
                ForkReply reply = supervisor.acquire(forkId, props.id());
                if (reply != null && reply.granted()) {
                    log.info("P{} obtient F{} ({} tentative(s))", props.id(), forkId, attempts);
                    return;
                }
                // Disponible au moment de la question, prise au moment de la demande.
                log.info("P{} : F{} prise entre la question et la demande", props.id(), forkId);
            }
            if (attempts % 50 == 0) {
                log.warn("P{} attend F{} depuis {} tentatives", props.id(), forkId, attempts);
            }
            Thread.sleep(props.retryMs());
        }
    }
}
