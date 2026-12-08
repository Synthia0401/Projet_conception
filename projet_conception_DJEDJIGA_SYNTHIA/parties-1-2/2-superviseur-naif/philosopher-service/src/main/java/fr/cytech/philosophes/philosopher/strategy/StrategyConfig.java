package fr.cytech.philosophes.philosopher.strategy;

import fr.cytech.philosophes.philosopher.client.SupervisorClient;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Choisit la stratégie en fonction de philosopher.mode. */
@Configuration
public class StrategyConfig {

    @Bean
    public ForkStrategy forkStrategy(PhilosopherProperties props, SupervisorClient supervisor) {
        return switch (props.mode()) {
            case SPOILED -> new SpoiledStrategy();
            case SUPERVISOR_ONE_BY_ONE -> new SupervisorOneByOneStrategy(props, supervisor);
        };
    }
}
