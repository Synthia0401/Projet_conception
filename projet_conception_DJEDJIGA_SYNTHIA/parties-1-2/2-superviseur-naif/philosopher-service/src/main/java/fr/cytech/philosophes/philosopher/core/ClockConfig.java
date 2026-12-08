package fr.cytech.philosophes.philosopher.core;

import fr.cytech.philosophes.common.clock.LamportClock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Une seule horloge logique par philosophe, partagée par la boucle et le protocole. */
@Configuration
public class ClockConfig {

    @Bean
    public LamportClock lamportClock() {
        return new LamportClock();
    }
}
