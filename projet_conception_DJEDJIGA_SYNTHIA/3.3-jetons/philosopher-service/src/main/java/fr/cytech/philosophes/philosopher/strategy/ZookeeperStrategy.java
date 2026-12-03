package fr.cytech.philosophes.philosopher.strategy;

import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;

/**
 * Partie 3.4 : verrous distribués avec ZooKeeper.
 *
 * Pistes : décommenter curator-recipes dans le pom, puis regarder les recettes
 * InterProcessMutex / InterProcessMultiLock (https://curator.apache.org/docs/recipes/).
 * Un verrou par fourchette, chemin du style /philosophes/forks/{id}.
 */
public class ZookeeperStrategy implements ForkStrategy {

    private final PhilosopherProperties props;

    public ZookeeperStrategy(PhilosopherProperties props) {
        this.props = props;
        // TODO créer le CuratorFramework (props.zookeeper()) et les verrous
    }

    @Override
    public void acquireForks() throws InterruptedException {
        // TODO
        throw new UnsupportedOperationException("TODO partie 3.4");
    }

    @Override
    public void releaseForks() {
        // TODO
        throw new UnsupportedOperationException("TODO partie 3.4");
    }
}
