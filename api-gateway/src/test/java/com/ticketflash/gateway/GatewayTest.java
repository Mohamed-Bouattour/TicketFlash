package com.ticketflash.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;

/** Avec un vrai Redis et un faux service qui renvoie l'en-tete X-User-Id recu. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayTest {

    private static final String SECRET = "ticketflash-secret-de-dev-a-changer-32c";

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    static final HttpServer SERVICE = startFakeService();

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        String url = "http://localhost:" + SERVICE.getAddress().getPort();
        registry.add("ticketflash.catalog-url", () -> url);
        registry.add("ticketflash.booking-url", () -> url);
        registry.add("ticketflash.payment-url", () -> "http://127.0.0.1:1"); // service arrete
    }

    @Autowired
    WebTestClient http;

    @Test
    void le_catalogue_est_public() {
        http.get().uri("/api/shows").exchange().expectStatus().isOk();
    }

    @Test
    void reserver_sans_jwt_ou_avec_un_faux_jwt_est_refuse() {
        http.post().uri("/api/bookings").exchange().expectStatus().isUnauthorized();
        http.post().uri("/api/bookings").header(HttpHeaders.AUTHORIZATION, "Bearer " + token("alice", "x".repeat(32)))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void seul_un_organisateur_cree_un_spectacle() {
        http.post().uri("/api/shows").headers(as("alice")).exchange().expectStatus().isForbidden();
        http.post().uri("/api/shows").headers(as("olivia", "ORGANIZER")).exchange().expectStatus().isOk();
    }

    @Test
    void l_identite_vient_du_jwt_jamais_du_client() {
        http.get().uri("/api/bookings/1").headers(as("alice")).header("X-User-Id", "bob")
                .exchange().expectStatus().isOk().expectBody(String.class).isEqualTo("alice");
        http.get().uri("/api/shows").header("X-User-Id", "bob")
                .exchange().expectBody(String.class).isEqualTo("anonyme");
    }

    @Test
    void un_robot_est_bloque_sans_gener_les_autres() {
        List<HttpStatus> codes = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            codes.add((HttpStatus) http.get().uri("/api/bookings/1").headers(as("robot"))
                    .exchange().returnResult(Void.class).getStatus());
        }
        assertThat(codes).contains(HttpStatus.OK, HttpStatus.TOO_MANY_REQUESTS);
        http.get().uri("/api/bookings/1").headers(as("carole")).exchange().expectStatus().isOk();
    }

    @Test
    void un_service_arrete_donne_503() {
        // Windows met plusieurs secondes a signaler un port ferme
        WebTestClient patient = http.mutate().responseTimeout(Duration.ofSeconds(20)).build();
        patient.get().uri("/api/payments/1").headers(as("alice")).exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectHeader().contentType("application/problem+json");
    }

    private static Consumer<HttpHeaders> as(String user, String... roles) {
        return headers -> headers.setBearerAuth(token(user, SECRET, roles));
    }

    private static String token(String user, String secret, String... roles) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                    .subject(user).claim("roles", List.of(roles))
                    .expirationTime(Date.from(Instant.now().plusSeconds(600))).build());
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer startFakeService() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", http -> {
                String user = http.getRequestHeaders().getFirst("X-User-Id");
                byte[] body = (user == null ? "anonyme" : user).getBytes();
                http.sendResponseHeaders(200, body.length);
                http.getResponseBody().write(body);
                http.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
