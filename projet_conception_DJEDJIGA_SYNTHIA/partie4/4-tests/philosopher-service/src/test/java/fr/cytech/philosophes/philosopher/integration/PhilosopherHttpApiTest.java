package fr.cytech.philosophes.philosopher.integration;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partie 4.2 – outil de test Spring Boot : @SpringBootTest(RANDOM_PORT) démarre UN philosophe complet
 * (Tomcat réel, mode TOKEN). Son pair P1 est un faux serveur HTTP qui enregistre ce qu'il reçoit.
 * On vérifie de bout en bout : requête HTTP entrante -> protocole -> transfert du jeton en HTTP sortant.
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "philosopher.mode=TOKEN",
        "philosopher.auto-start=false",
        "philosopher.id=0",
        "philosopher.count=2",
        "philosopher.transfer-retry-ms=100",
        "spring.main.banner-mode=off"
})
class PhilosopherHttpApiTest {

    static final List<String> receivedByP1 = new CopyOnWriteArrayList<>();
    static HttpServer fakeP1;

    /** Le faux P1 doit exister avant le démarrage du contexte : son adresse est injectée dans la config. */
    @DynamicPropertySource
    static void peers(DynamicPropertyRegistry registry) throws IOException {
        if (fakeP1 == null) {
            fakeP1 = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            fakeP1.createContext("/", exchange -> {
                try (exchange) {
                    receivedByP1.add(exchange.getRequestURI().getPath() + " "
                            + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    exchange.sendResponseHeaders(202, -1);
                }
            });
            fakeP1.start();
        }
        String p1 = "http://localhost:" + fakeP1.getAddress().getPort();
        registry.add("philosopher.peers", () -> "http://localhost:1," + p1);   // [0] = moi (jamais appelé)
        registry.add("philosopher.monitor-url", () -> p1);
    }

    @AfterAll
    static void stopFakePeer() {
        if (fakeP1 != null) fakeP1.stop(0);
    }

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> post(String path, String json) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void statusIsExposed() throws Exception {
        HttpResponse<String> r = get("/api/status");
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("TOKEN"));
    }

    @Test
    void requestReceivedOverHttpTriggersTokenTransferOverHttp() throws Exception {
        assertEquals(202, post("/api/token/request", "{\"requesterId\":1,\"timestamp\":5,\"forkIds\":[0,1]}").statusCode());
        long end = System.currentTimeMillis() + 3000;
        while (receivedByP1.stream().noneMatch(m -> m.startsWith("/api/token/transfer")) && System.currentTimeMillis() < end) {
            Thread.sleep(20);
        }
        String transfer = receivedByP1.stream().filter(m -> m.startsWith("/api/token/transfer")).findFirst()
                .orElseThrow(() -> new AssertionError("P1 n'a reçu aucun jeton : " + receivedByP1));
        assertTrue(transfer.contains("\"forkId\":0"), transfer);
        assertTrue(transfer.contains("\"toId\":1"), transfer);
        assertTrue(transfer.contains("\"seq\":1"), transfer);
        assertEquals("[]", get("/api/token/held").body().replace(" ", ""), "P0 n'a plus le jeton");
    }

    @Test
    void tokenForAnotherPhilosopherIsRejectedWith400() throws Exception {
        assertEquals(400, post("/api/token/transfer",
                "{\"forkId\":1,\"fromId\":1,\"toId\":7,\"timestamp\":3,\"seq\":1}").statusCode());
    }

    @Test
    void malformedJsonIsRejectedWith400() throws Exception {
        assertEquals(400, post("/api/token/request", "{pas du json").statusCode());
    }
}
