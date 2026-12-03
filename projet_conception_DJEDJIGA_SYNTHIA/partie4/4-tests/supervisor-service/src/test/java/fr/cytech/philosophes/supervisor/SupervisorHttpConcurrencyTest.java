package fr.cytech.philosophes.supervisor;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 4.3 – test de concurrence de bout en bout : le vrai supervisor-service (Tomcat, un thread par
 * requête, comme le schéma du sujet en 3.1) reçoit des demandes de paires simultanées de 5 clients.
 * Chaque client "pose" ses fourchettes pendant le repas : si une fourchette est déjà posée => violation.
 */
@Tag("concurrency")
class SupervisorHttpConcurrencyTest {

    private static final int N = 5;

    @Test
    void lockedSupervisorNeverGivesAForkTwiceOverHttp() throws Exception {
        int v = run("LOCKED", 5);
        System.out.println("[4.3 HTTP] superviseur LOCKED : " + v + " violation(s)");
        assertEquals(0, v);
    }

    /** Témoin : la version naïve, dans les mêmes conditions, viole l'exclusion mutuelle. */
    @Test
    void naiveSupervisorBreaksOverHttp() throws Exception {
        int v = run("NAIVE", 5);
        System.out.println("[4.3 HTTP] superviseur NAIVE (témoin) : " + v + " violation(s)");
        assertTrue(v > 0, "le test doit être capable de détecter la course");
    }

    /** @return nombre de violations observées côté clients */
    private static int run(String mode, int raceDelayMs) throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        ConfigurableApplicationContext app = new SpringApplicationBuilder(
                fr.cytech.philosophes.supervisor.SupervisorApplication.class).run(
                "--server.port=" + port, "--supervisor.mode=" + mode, "--supervisor.fork-count=" + N,
                "--supervisor.race-delay-ms=" + raceDelayMs, "--spring.main.banner-mode=off", "--logging.level.root=WARN");
        try {
            HttpClient http = HttpClient.newHttpClient();
            String base = "http://localhost:" + port + "/api/forks/pair/";
            AtomicIntegerArray inUse = new AtomicIntegerArray(N);
            AtomicInteger violations = new AtomicInteger();
            ExecutorService pool = Executors.newFixedThreadPool(N);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> fs = new ArrayList<>();
            for (int p = 0; p < N; p++) {
                int id = p, l = p, r = (p + 1) % N;
                String body = "{\"philosopherId\":" + id + ",\"leftFork\":" + l + ",\"rightFork\":" + r + "}";
                fs.add(pool.submit(() -> {
                    start.await();
                    int meals = 0, attempts = 0;
                    while (meals < 15 && attempts < 2000) {
                        attempts++;
                        String res = post(http, base + "acquire", body);
                        if (!res.contains("\"granted\":true")) continue;
                        if (!inUse.compareAndSet(l, 0, 1)) violations.incrementAndGet();
                        if (!inUse.compareAndSet(r, 0, 1)) violations.incrementAndGet();
                        Thread.sleep(2);
                        inUse.set(l, 0);
                        inUse.set(r, 0);
                        post(http, base + "release", body);
                        meals++;
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : fs) f.get(120, TimeUnit.SECONDS);
            pool.shutdown();
            return violations.get();
        } finally {
            app.close();
        }
    }

    private static String post(HttpClient http, String url, String json) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build();
        return http.send(req, HttpResponse.BodyHandlers.ofString()).body();
    }
}
