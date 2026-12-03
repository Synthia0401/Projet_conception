package fr.cytech.philosophes.philosopher.integration;

import com.sun.net.httpserver.HttpServer;
import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.common.event.PhilosopherEvent;
import fr.cytech.philosophes.philosopher.PhilosopherApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Parties 4.2 / 4.4 – N vraies applications Spring Boot "philosophe" dans la même JVM (ports libres),
 * en mode TOKEN, qui communiquent en HTTP, + un faux moniteur (serveur HTTP du JDK) qui collecte
 * leurs événements pour l'analyse exacte des chevauchements de repas.
 */
final class HttpCluster implements AutoCloseable {

    record Meal(int id, List<Integer> forks, Instant start, Instant end) {
    }

    final int n;
    final int[] ports;
    final List<PhilosopherEvent> events = new CopyOnWriteArrayList<>();
    final ConfigurableApplicationContext[] apps;
    private final HttpServer monitor;

    /** @param extraArgs arguments supplémentaires par philosophe (ex : injection de pannes), peut être null */
    HttpCluster(int n, Map<Integer, List<String>> extraArgs) throws IOException {
        this.n = n;
        this.ports = freePorts(n);
        this.apps = new ConfigurableApplicationContext[n];
        this.monitor = fakeMonitor(events);
        String peers = Arrays.stream(ports).mapToObj(p -> "http://localhost:" + p).collect(Collectors.joining(","));
        for (int i = 0; i < n; i++) {
            List<String> args = new ArrayList<>(List.of(
                    "--server.port=" + ports[i],
                    "--philosopher.id=" + i,
                    "--philosopher.count=" + n,
                    "--philosopher.mode=TOKEN",
                    "--philosopher.peers=" + peers,
                    "--philosopher.monitor-url=http://localhost:" + monitor.getAddress().getPort(),
                    "--philosopher.think-min-ms=0", "--philosopher.think-max-ms=30",
                    "--philosopher.eat-min-ms=10", "--philosopher.eat-max-ms=40",
                    "--philosopher.request-retry-ms=500",
                    "--philosopher.transfer-retry-ms=100",
                    "--spring.main.banner-mode=off",
                    "--logging.level.root=WARN"));
            if (extraArgs != null && extraArgs.containsKey(i)) args.addAll(extraArgs.get(i));
            // Arguments "--cle=valeur" : priorité sur application.properties
            apps[i] = new SpringApplicationBuilder(PhilosopherApplication.class).run(args.toArray(String[]::new));
        }
    }

    /** "Panne" d'un philosophe : son application s'arrête brutalement (plus de réponse HTTP). */
    void crash(int id) {
        apps[id].close();
        apps[id] = null;
    }

    @Override
    public void close() {
        for (ConfigurableApplicationContext app : apps) {
            if (app != null) app.close();
        }
        monitor.stop(0);
    }

    // ------------------------------------------------------------------ analyse

    List<Meal> meals() {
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
                    eating = null;
                }
            }
        });
        return all;
    }

    Map<Integer, Integer> mealsPerPhilosopher() {
        Map<Integer, Integer> m = new TreeMap<>();
        for (int i = 0; i < n; i++) m.put(i, 0);
        meals().forEach(x -> m.merge(x.id(), 1, Integer::sum));
        return m;
    }

    /** Chevauchements de deux repas de philosophes différents sur une même fourchette. */
    List<String> violations() {
        List<Meal> all = meals();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                Meal a = all.get(i), b = all.get(j);
                if (a.id() == b.id()) continue;
                if (!(a.start().isBefore(b.end()) && b.start().isBefore(a.end()))) continue;
                for (int f : a.forks()) {
                    if (b.forks().contains(f)) out.add("F" + f + " : P" + a.id() + " et P" + b.id());
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ outils

    private static HttpServer fakeMonitor(List<PhilosopherEvent> events) throws IOException {
        JsonMapper json = JsonMapper.builder().build();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/api/events", exchange -> {
            try (exchange) {
                events.add(json.readValue(exchange.getRequestBody().readAllBytes(), PhilosopherEvent.class));
                exchange.sendResponseHeaders(202, -1);
            }
        });
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        return server;
    }

    static int[] freePorts(int n) throws IOException {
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
