package ru.tpu.oko.auth.sso;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.UriComponentsBuilder;
import ru.tpu.oko.auth.service.IdentityException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TpuIdentityProviderTest {
    private HttpServer server;
    private URI base;
    private final AtomicReference<String> tokenQuery = new AtomicReference<>();
    private final AtomicReference<String> checkAuthorization = new AtomicReference<>();
    private final AtomicReference<String> userAuthorization = new AtomicReference<>();
    private int checkStatus = 200;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        server.createContext("/access_token", exchange -> {
            tokenQuery.set(exchange.getRequestURI().getRawQuery());
            respond(exchange, 200, "{\"access_token\":\"token-value\"}");
        });
        server.createContext("/check-token", exchange -> {
            checkAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, checkStatus, "{\"body\":{\"type\":\"personal\",\"client_id\":\"client-1\",\"username\":\"user1\"}}");
        });
        server.createContext("/user", exchange -> {
            userAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, 200, "{\"login\":\"user1\",\"full_name\":\"User One\",\"email\":\"user@tpu.ru\"}");
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void authorizationCodeUsesPkceAndFetchesVerifiedPersonalProfile() {
        var provider = provider();
        URI callback = URI.create("https://oko.red.tpu.ru/api/v1/auth/callback");
        URI authorization = provider.authorizationUri("state-1", callback, "challenge-1");
        var authorizeParams = UriComponentsBuilder.fromUri(authorization).build().getQueryParams();
        assertThat(authorizeParams.getFirst("client_id")).isEqualTo("client-1");
        assertThat(authorizeParams.getFirst("code_challenge")).isEqualTo("challenge-1");
        assertThat(authorizeParams.getFirst("code_challenge_method")).isEqualTo("S256");
        assertThat(authorizeParams.getFirst("redirect_uri")).isEqualTo(callback.toString());

        var user = provider.exchange("short-code", "state-1", callback, "verifier-1");
        assertThat(user.login()).isEqualTo("user1");
        assertThat(user.fullName()).isEqualTo("User One");
        assertThat(user.email()).isEqualTo("user@tpu.ru");
        var tokenParams = UriComponentsBuilder.fromUriString("?" + tokenQuery.get()).build().getQueryParams();
        assertThat(tokenParams.getFirst("client_secret")).isEqualTo("secret-1");
        assertThat(tokenParams.getFirst("code_verifier")).isEqualTo("verifier-1");
        assertThat(tokenParams.getFirst("state")).isEqualTo("state-1");
        assertThat(tokenParams.getFirst("redirect_uri")).isEqualTo(callback.toString());
        assertThat(checkAuthorization.get()).isEqualTo("Bearer token-value");
        assertThat(userAuthorization.get()).isEqualTo("Bearer token-value");
    }

    @Test
    void rejectedTokenNeverCreatesIdentity() {
        checkStatus = 401;
        assertThatThrownBy(() -> provider().exchange("code", "state", URI.create("https://oko.red.tpu.ru/callback"), "verifier"))
                .isInstanceOf(IdentityException.class);
        assertThat(userAuthorization.get()).isNull();
    }

    private TpuIdentityProvider provider() {
        return new TpuIdentityProvider("client-1", "secret-1", new ObjectMapper(),
                base.resolve("/authorize"), base.resolve("/access_token"),
                base.resolve("/check-token"), base.resolve("/user"));
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var stream = exchange.getResponseBody()) {
            stream.write(bytes);
        }
    }
}
