package ru.tpu.oko.auth.sso;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import ru.tpu.oko.auth.service.ExternalIdentity;
import ru.tpu.oko.auth.service.IdentityException;
import ru.tpu.oko.auth.service.IdentityProvider;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** TPU authorization-code client. TPU access tokens are used only during callback and never stored. */
@Component
@Profile("prod")
@Conditional(TpuSsoConfiguredCondition.class)
public class TpuIdentityProvider implements IdentityProvider {
    private static final URI AUTHORIZE = URI.create("https://oauth.tpu.ru/authorize");
    private static final URI TOKEN = URI.create("https://oauth.tpu.ru/access_token");
    private static final URI CHECK = URI.create("https://oauth.tpu.ru/check-token");
    private static final URI USER = URI.create("https://oauth.tpu.ru/user");

    private final String clientId;
    private final String clientSecret;
    private final ObjectMapper json;
    private final HttpClient http;
    private final URI authorizeUri;
    private final URI tokenUri;
    private final URI checkUri;
    private final URI userUri;

    @Autowired
    public TpuIdentityProvider(@Value("${OKO_TPU_CLIENT_ID}") String clientId,
                               @Value("${OKO_TPU_CLIENT_SECRET}") String clientSecret,
                               ObjectMapper json) {
        this(clientId, clientSecret, json, AUTHORIZE, TOKEN, CHECK, USER);
    }

    TpuIdentityProvider(String clientId, String clientSecret, ObjectMapper json,
                        URI authorizeUri, URI tokenUri, URI checkUri, URI userUri) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        this.authorizeUri = authorizeUri;
        this.tokenUri = tokenUri;
        this.checkUri = checkUri;
        this.userUri = userUri;
    }

    @Override
    public URI authorizationUri(String state, URI callbackUri, String codeChallenge) {
        return UriComponentsBuilder.fromUri(authorizeUri)
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", callbackUri)
                .queryParam("response_type", "code")
                .queryParam("state", state)
                .queryParam("code_challenge", codeChallenge)
                .queryParam("code_challenge_method", "S256")
                .encode().build().toUri();
    }

    @Override
    public ExternalIdentity exchange(String code, String state, URI callbackUri, String codeVerifier) {
        if (codeVerifier == null || codeVerifier.isBlank()) {
            throw new IdentityException("PKCE verifier отсутствует");
        }
        // TPU documents GET for /access_token. Never log this URI: it contains client_secret and code.
        URI exchangeUri = UriComponentsBuilder.fromUri(tokenUri)
                .queryParam("client_id", clientId)
                .queryParam("client_secret", clientSecret)
                .queryParam("redirect_uri", callbackUri)
                .queryParam("code", code)
                .queryParam("state", state)
                .queryParam("grant_type", "authorization_code")
                .queryParam("code_verifier", codeVerifier)
                .encode().build().toUri();
        JsonNode tokenResponse = get(exchangeUri, null);
        String token = required(tokenResponse, "access_token");
        JsonNode check = get(checkUri, token).path("body");
        if (!"personal".equals(check.path("type").asText())
                || !clientId.equals(check.path("client_id").asText())) {
            throw new IdentityException("Токен не принадлежит пользователю этого приложения");
        }
        JsonNode user = get(userUri, token);
        String login = user.path("login").asText("");
        if (login.isBlank()) {
            login = check.path("username").asText("");
        }
        if (login.isBlank()) {
            throw new IdentityException("ТПУ не вернул логин пользователя");
        }
        return new ExternalIdentity(login, required(user, "full_name"), user.path("email").asText(""));
    }

    private JsonNode get(URI uri, String token) {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json").GET();
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 400 || response.statusCode() == 401 || response.statusCode() == 403) {
                throw new IdentityException("ТПУ отклонил запрос авторизации");
            }
            if (response.statusCode() != 200) {
                throw new IllegalStateException("SSO status " + response.statusCode());
            }
            return json.readTree(response.body());
        } catch (IOException e) {
            throw new IllegalStateException("SSO response unavailable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("SSO request interrupted", e);
        }
    }

    private static String required(JsonNode node, String field) {
        String value = node.path(field).asText("");
        if (value.isBlank()) {
            throw new IdentityException("ТПУ не вернул поле " + field);
        }
        return value;
    }
}
