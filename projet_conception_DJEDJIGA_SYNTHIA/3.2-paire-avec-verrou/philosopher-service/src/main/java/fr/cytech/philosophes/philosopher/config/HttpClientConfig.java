package fr.cytech.philosophes.philosopher.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.time.Duration;

/** Fabrique de requêtes HTTP partagée par tous les clients, avec timeouts. */
@Configuration
public class HttpClientConfig {

    @Bean
    public SimpleClientHttpRequestFactory httpRequestFactory(PhilosopherProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(props.httpTimeoutMs()));
        factory.setReadTimeout(Duration.ofMillis(props.httpTimeoutMs()));
        return factory;
    }
}
