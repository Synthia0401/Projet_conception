package fr.cytech.philosophes.philosopher.strategy;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Partie 1 : une seule stratégie, aucune ressource partagée. */
@Configuration
public class StrategyConfig {

    @Bean
    public ForkStrategy forkStrategy() {
        return new SpoiledStrategy();
    }
}
