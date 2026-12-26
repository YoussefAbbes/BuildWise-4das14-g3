package com.dynamika.buildwise.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// Sans Eureka ni vrai service : chaque service est un faux serveur HTTP qui répond son nom.
// Jeton non contrôlé ici : voir GatewaySecurityTests.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApplicationTests {

    static final List<String> SERVICES = List.of("identity", "budget", "materials", "planning", "workforce",
            "evaluation", "search", "assistant");   // notification : volontairement aucune instance
    static final Map<String, Integer> PORTS = new LinkedHashMap<>();
    static final AtomicInteger BOOMS = new AtomicInteger();
    static final int DEAD_PORT;
    static final int SECOND_MATERIALS;
    static final CountDownLatch SLOW_STARTED = new CountDownLatch(1), SLOW_END = new CountDownLatch(1);
    static final AtomicReference<String> SLOW_ON = new AtomicReference<>();

    /** Les adresses /materials/who (répond son port) et /materials/slow (attend SLOW_END). */
    static void addLoadPaths(HttpServer server) {
        server.setExecutor(Executors.newCachedThreadPool());
        String me = String.valueOf(server.getAddress().getPort());
        server.createContext("/materials/who", exchange -> answer(exchange, me));
        server.createContext("/materials/slow", exchange -> {
            SLOW_ON.set(me);
            SLOW_STARTED.countDown();
            try {
                SLOW_END.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            answer(exchange, me);
        });
    }

    static void answer(HttpExchange exchange, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    static {
        try {
            for (String name : SERVICES) {
                HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                server.createContext("/", exchange -> {
                    String path = exchange.getRequestURI().getPath();
                    int status = 200;
                    if (path.endsWith("/boom")) {   // un service qui plante : 500
                        BOOMS.incrementAndGet();
                        status = 500;
                    }
                    if (path.endsWith("/busy")) {   // un service qui répond lui-même 503 (Floci injoignable...)
                        BOOMS.incrementAndGet();
                        status = 503;
                    }
                    byte[] body = (name + " " + exchange.getRequestMethod() + " " + path).getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(status, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
                if (name.equals("materials")) addLoadPaths(server);
                server.start();
                PORTS.put(name, server.getAddress().getPort());
            }
            HttpServer second = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            addLoadPaths(second);
            second.createContext("/", exchange -> answer(exchange, "materials " + exchange.getRequestMethod() + " "
                    + exchange.getRequestURI().getPath()));
            second.start();
            SECOND_MATERIALS = second.getAddress().getPort();
            // un port où personne n'écoute : une instance arrêtée brutalement, encore listée dans Eureka
            try (ServerSocket socket = new ServerSocket(0)) {
                DEAD_PORT = socket.getLocalPort();
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void instances(DynamicPropertyRegistry registry) {
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("buildwise.assistant.url", () -> "http://127.0.0.1:" + PORTS.get("assistant"));   // adresse fixe, hors Eureka
        String prefix = "spring.cloud.discovery.client.simple.instances.";
        PORTS.forEach((name, port) -> registry.add(prefix + name + "[0].uri", () -> "http://127.0.0.1:" + port));
        // evaluation a deux instances : la vraie, et une morte
        registry.add(prefix + "evaluation[1].uri", () -> "http://127.0.0.1:" + DEAD_PORT);
        registry.add(prefix + "materials[1].uri", () -> "http://127.0.0.1:" + SECOND_MATERIALS);
    }

    @Value("${local.server.port}") int port;
    final HttpClient http = HttpClient.newHttpClient();

    HttpResponse<String> call(String method, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .method(method, method.equals("GET") || method.equals("DELETE")
                        ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString("{}"))
                .header("Content-Type", "application/json").build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    void assertRoutedTo(String service, String path) throws Exception {
        HttpResponse<String> response = call("GET", path);
        assertThat(response.statusCode()).as(path).isEqualTo(200);
        assertThat(response.body()).as(path).isEqualTo(service + " GET " + path);
    }

    static final String D1 = "d0000000-0000-0000-0000-000000000001";

    // Le point délicat : trois services se partagent /projects/. Les chemins précis d'abord, planning ensuite.
    @Test
    void projectPathsGoToTheRightService() throws Exception {
        assertRoutedTo("budget", "/projects/" + D1 + "/budget");
        assertRoutedTo("budget", "/projects/" + D1 + "/costs");
        assertRoutedTo("materials", "/projects/" + D1 + "/material-stock");
        assertRoutedTo("planning", "/projects");
        assertRoutedTo("planning", "/projects/" + D1);
        assertRoutedTo("planning", "/projects/" + D1 + "/phases");
        assertRoutedTo("planning", "/projects/" + D1 + "/phases/90000000-0000-0000-0000-000000000001");
        assertRoutedTo("planning", "/projects/" + D1 + "/tasks");
        assertRoutedTo("planning", "/projects/" + D1 + "/progress");
        // un chemin plus long que la route précise retombe chez planning (qui répondra 404)
        assertRoutedTo("planning", "/projects/" + D1 + "/budget/extra");
        assertRoutedTo("planning", "/tasks/e0000000-0000-0000-0000-000000000001");
    }

    @Test
    void everyOtherPathGoesToItsService() throws Exception {
        assertRoutedTo("identity", "/registrations");
        assertRoutedTo("identity", "/me");
        assertRoutedTo("identity", "/companies/c0000000-0000-0000-0000-000000000001");
        assertRoutedTo("identity", "/users");
        assertRoutedTo("budget", "/budget-lines");
        assertRoutedTo("budget", "/budget-lines/x/costs/y");
        assertRoutedTo("materials", "/materials");
        assertRoutedTo("materials", "/materials/x/site-stocks");
        assertRoutedTo("materials", "/material-shortages");
        assertRoutedTo("materials", "/material-orders/x/delivery-notes");
        assertRoutedTo("workforce", "/workers/a0000000-0000-0000-0000-000000000001");
        assertRoutedTo("workforce", "/assignments");
        assertRoutedTo("workforce", "/timesheets");
        assertRoutedTo("assistant", "/assistant/conversations");
        assertRoutedTo("search", "/search");
        assertRoutedTo("search", "/search/projects/" + D1);
        // la méthode, le chemin et la chaîne de requête passent tels quels
        assertThat(call("POST", "/workers").body()).isEqualTo("workforce POST /workers");
        assertThat(call("PATCH", "/tasks/x").body()).isEqualTo("planning PATCH /tasks/x");
        assertThat(call("DELETE", "/budget-lines/x").body()).isEqualTo("budget DELETE /budget-lines/x");
        assertThat(call("GET", "/search?q=Jasmins&type=projects").body()).isEqualTo("search GET /search");
    }

    @Test
    void unknownPathIs404AndServiceWithoutInstanceIs503() throws Exception {
        assertThat(call("GET", "/nothing-here").statusCode()).isEqualTo(404);
        assertThat(call("GET", "/actuator/env").statusCode()).isEqualTo(404);   // pas exposé
        // notification est routé, mais aucune instance n'est inscrite
        assertThat(call("GET", "/notifications").statusCode()).isEqualTo(503);
    }

    // Une instance sur deux est morte : la connexion échoue, la requête est rejouée sur l'autre, POST compris.
    @Test
    void aStoppedInstanceIsNeverSeenByTheCaller() throws Exception {
        for (int i = 0; i < 6; i++) {
            assertThat(call("POST", "/reviews").body()).isEqualTo("evaluation POST /reviews");
            assertRoutedTo("evaluation", "/reviews");
        }
    }

    // materials a deux instances. L'une est bloquée sur une requête lente : les suivantes vont toutes à l'autre.
    @Test
    void theLeastBusyInstanceIsChosen() throws Exception {
        var slow = CompletableFuture.supplyAsync(() -> {
            try {
                return call("GET", "/materials/slow").body();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        assertThat(SLOW_STARTED.await(5, TimeUnit.SECONDS)).isTrue();
        String busy = SLOW_ON.get();
        for (int i = 0; i < 6; i++) {
            assertThat(call("GET", "/materials/who").body()).isNotEqualTo(busy);
        }
        SLOW_END.countDown();
        slow.get(5, TimeUnit.SECONDS);
        // plus rien en cours : les deux servent à nouveau, chacune son tour
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 4; i++) {
            seen.add(call("GET", "/materials/who").body());
        }
        assertThat(seen).hasSize(2);
    }

    // Un service qui répond 500 ou 503 a reçu la requête : on ne la rejoue pas (elle a peut-être déjà fait son effet).
    @Test
    void serverErrorOfAServiceIsNotRetried() throws Exception {
        BOOMS.set(0);
        assertThat(call("GET", "/workers/boom").statusCode()).isEqualTo(500);
        assertThat(BOOMS.get()).isEqualTo(1);
        // pareil pour un 503 rendu par le service lui-même
        assertThat(call("GET", "/workers/busy").statusCode()).isEqualTo(503);
        assertThat(BOOMS.get()).isEqualTo(2);
    }

    @Test
    void actuatorListsTheRoutesInOrder() throws Exception {
        assertThat(call("GET", "/actuator/health").body()).contains("\"UP\"");
        String routes = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port
                + "/actuator/gateway/routes")).build(), HttpResponse.BodyHandlers.ofString()).body();
        assertThat(routes).contains("\"route_id\":\"planning\"", "lb://planning", "\"route_id\":\"notification\"");
        assertThat(routes.indexOf("\"route_id\":\"budget\"")).isLessThan(routes.indexOf("\"route_id\":\"planning\""));
        assertThat(routes.indexOf("\"route_id\":\"materials\"")).isLessThan(routes.indexOf("\"route_id\":\"planning\""));
    }
}
