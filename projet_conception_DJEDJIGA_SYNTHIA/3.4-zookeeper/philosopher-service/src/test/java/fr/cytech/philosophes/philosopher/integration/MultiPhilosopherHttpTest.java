package fr.cytech.philosophes.philosopher.integration;

import com.sun.net.httpserver.HttpServer;
import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.common.event.PhilosopherEvent;
import fr.cytech.philosophes.philosopher.PhilosopherApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 4.2 – test d'intégration : 4 philosophes = 4 vraies applications Spring Boot (ports différents),
 * mode TOKEN, qui communiquent en HTTP. Un faux moniteur (serveur HTTP du JDK) collecte leurs événements.
 *
 * Vérification exacte de l'exclusion mutuelle : pour chaque fourchette, deux repas [EATING, DONE] de
 * philosophes différents ne doivent pas se chevaucher (même JVM => même horloge physique).
 */
class MultiPhilosopherHttpTest {

    private static final int N = 4;
    private static final long RUN_MS = 8000;

    @Test
    void fourSpringBootPhilosophersShareForksOverHttp() throws Exception {
        List<PhilosopherEvent> events = new CopyOnWriteArrayList<>();
        HttpServer monitor = fakeMonitor(events);
        int[] ports = freePorts(N);
        String peers = Arrays.stream(ports).mapToObj(p -> "http://localhost:" + p).collect(Collectors.joining(","));

        List<ConfigurableApplicationContext> apps = new ArrayList<>();
        try {
            for (int i = 0; i < N; i++) {
                // Arguments "--cle=valeur" : priorité sur application.properties (contrairement à .properties())
                apps.add(new SpringApplicationBuilder(PhilosopherApplication.class).run(
                        "--server.port=" + ports[i],
                        "--philosopher.id=" + i,
                        "--philosopher.count=" + N,
                        "--philosopher.mode=TOKEN",
                        "--philosopher.peers=" + peers,
                        "--philosopher.monitor-url=http://localhost:" + monitor.getAddress().getPort(),
                        "--philosopher.think-min-ms=0", "--philosopher.think-max-ms=30",
                        "--philosopher.eat-min-ms=10", "--philosopher.eat-max-ms=40",
                        "--philosopher.request-retry-ms=500",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=WARN"));
            }
            Thread.sleep(RUN_MS);
        } finally {
            apps.forEach(ConfigurableApplicationContext::close);
            monitor.stop(0);
        }

        Map<Integer, Integer> meals = new TreeMap<>();
        List<String> violations = analyse(events, meals);
        System.out.println("[3.3 HTTP] repas par philosophe = " + meals + ", violations = " + violations.size());
        violations.stream().limit(5).forEach(v -> System.out.println("   " + v));

        assertEquals(0, violations.size(), "exclusion mutuelle violée : " + violations);
        assertEquals(N, meals.size(), "tous les philosophes ont mangé");
        meals.values().forEach(m -> assertTrue(m >= 5, "chacun mange plusieurs fois : " + meals));
    }

    /** Repas [EATING, DONE] par philosophe, puis recherche de chevauchements sur une même fourchette. */
    static List<String> analyse(List<PhilosopherEvent> events, Map<Integer, Integer> meals) {
        record Meal(int id, List<Integer> forks, Instant start, Instant end) {}
        Map<Integer, List<PhilosopherEvent>> byId = events.stream()
                .collect(Collectors.groupingBy(PhilosopherEvent::philosopherId));
        List<Meal> all = new ArrayList<>();
        byId.forEach((id, list) -> {
            list.sort(Comparator.comparingLong(PhilosopherEvent::logicalTimestamp));
            PhilosopherEvent eating = null;
            for (PhilosopherEvent e : list) {
                if (e.type() == EventType.EATING) eating = e;
                else if (e.type() == EventType.DONE && eating != null) {
                    all.add(new Meal(id, eating.forks(), eating.physicalTime(), e.physicalTime()));
                    meals.merge(id, 1, Integer::sum);
                    eating = null;
                }
            }
        });
        List<String> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                Meal a = all.get(i), b = all.get(j);
                if (a.id() == b.id()) continue;
                boolean overlap = a.start().isBefore(b.end()) && b.start().isBefore(a.end());
                if (!overlap) continue;
                for (int f : a.forks()) {
                    if (b.forks().contains(f)) out.add("F" + f + " : P" + a.id() + " et P" + b.id());
                }
            }
        }
        return out;
    }

    private static HttpServer fakeMonitor(List<PhilosopherEvent> events) throws IOException {
        JsonMapper json = JsonMapper.builder().build();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/api/events", exchange -> {
            try (exchange) {
                events.add(json.readValue(exchange.getRequestBody().readAllBytes(), PhilosopherEvent.class));
                exchange.sendResponseHeaders(202, -1);
            }
        });
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4));
        server.start();
        return server;
    }

    private static int[] freePorts(int n) throws IOException {
        int[] ports = new int[n];
        List<ServerSocket> sockets = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ServerSocket s = new ServerSocket(0);
            sockets.add(s);
            ports[i] = s.getLocalPort();
        }
        for (ServerSocket s : sockets) s.close();
        return ports;
    }
}
