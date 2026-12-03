package fr.cytech.philosophes.philosopher.fault;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Partie 4.4 – injection de pannes sur les messages du protocole (/api/token/**), en vrai HTTP.
 *
 * Désactivé par défaut. Réglages :
 *  - philosopher.fault.delay-ms  : chaque message reçu est retardé (réseau / philosophe lent) ;
 *  - philosopher.fault.drop-rate : proportion de messages "perdus" (réponse 503, le message n'est pas traité).
 *
 * Sert aux tests de résilience (ResilienceHttpTest) et aux démos (run-local.ps1 -FaultDelayMs / -FaultDropRate).
 */
@Component
public class FaultInjectionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(FaultInjectionFilter.class);

    private final long delayMs;
    private final double dropRate;
    private final AtomicLong dropped = new AtomicLong();

    public FaultInjectionFilter(@Value("${philosopher.fault.delay-ms:0}") long delayMs,
                                @Value("${philosopher.fault.drop-rate:0}") double dropRate) {
        this.delayMs = delayMs;
        this.dropRate = dropRate;
        if (delayMs > 0 || dropRate > 0) {
            log.warn("INJECTION DE PANNES ACTIVE : délai {} ms, perte {} %", delayMs, Math.round(dropRate * 100));
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return (delayMs <= 0 && dropRate <= 0) || !request.getRequestURI().startsWith("/api/token/")
                || "GET".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (dropRate > 0 && ThreadLocalRandom.current().nextDouble() < dropRate) {
            dropped.incrementAndGet();
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "message perdu (injection de panne)");
            return;
        }
        if (delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        chain.doFilter(request, response);
    }

    public long droppedMessages() {
        return dropped.get();
    }
}
