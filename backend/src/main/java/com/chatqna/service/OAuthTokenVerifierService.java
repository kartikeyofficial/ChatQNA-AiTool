package com.chatqna.service;

import com.chatqna.config.AppProperties;
import com.chatqna.dto.AuthDtos.OAuthLoginRequest;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.Map;

@Service
public class OAuthTokenVerifierService {

    public record VerifiedOAuthUser(String email, String name, String subject) {}

    private final AppProperties appProperties;
    private final RestClient restClient;

    public OAuthTokenVerifierService(AppProperties appProperties, RestClient.Builder restClientBuilder) {
        this.appProperties = appProperties;
        this.restClient = restClientBuilder.build();
    }

    public VerifiedOAuthUser verifyGoogle(OAuthLoginRequest request) {
        String idToken = request.idToken();
        if (idToken != null && !idToken.isBlank() && !idToken.startsWith("demo:")) {
            JsonNode tokenInfo = restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token={token}", idToken)
                    .retrieve()
                    .body(JsonNode.class);

            if (tokenInfo == null || !tokenInfo.hasNonNull("email")) {
                throw new IllegalArgumentException("Invalid Google ID token");
            }
            String expectedClientId = appProperties.getOauth().getGoogle().getClientId();
            if (expectedClientId != null && !expectedClientId.isBlank()) {
                String aud = tokenInfo.path("aud").asString("");
                if (!expectedClientId.equals(aud)) {
                    throw new IllegalArgumentException("Google token audience mismatch");
                }
            }
            if (!"true".equalsIgnoreCase(tokenInfo.path("email_verified").asString(""))) {
                throw new IllegalArgumentException("Google email is not verified");
            }
            return new VerifiedOAuthUser(
                    tokenInfo.get("email").asString().toLowerCase(),
                    tokenInfo.path("name").asString(null),
                    tokenInfo.path("sub").asString("google-user")
            );
        }

        if (!appProperties.getOauth().isAllowDemoFallback()) {
            throw new IllegalArgumentException("Google Sign-In requires a valid Google ID token");
        }

        String email = (request.email() != null && !request.email().isBlank())
                ? request.email().trim().toLowerCase()
                : "google.guest@chatqna.local";
        String name = (request.name() != null && !request.name().isBlank())
                ? request.name().trim()
                : null;
        return new VerifiedOAuthUser(email, name, "demo-google-" + email);
    }

    public VerifiedOAuthUser verifyApple(OAuthLoginRequest request) {
        String idToken = request.idToken();
        if (idToken != null && !idToken.isBlank() && !idToken.startsWith("demo:") && idToken.split("\\.").length == 3) {
            try {
                Claims claims = verifyAppleJwt(idToken);
                String expectedClientId = appProperties.getOauth().getApple().getClientId();
                if (expectedClientId != null && !expectedClientId.isBlank()
                        && !claims.getAudience().contains(expectedClientId)) {
                    throw new IllegalArgumentException("Apple token audience mismatch");
                }
                String email = claims.get("email", String.class);
                if (email == null || email.isBlank()) {
                    email = claims.getSubject() + "@privaterelay.appleid.com";
                }
                return new VerifiedOAuthUser(email.toLowerCase(), request.name(), claims.getSubject());
            } catch (IllegalArgumentException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalArgumentException("Apple ID token verification failed: " + e.getMessage());
            }
        }

        if (!appProperties.getOauth().isAllowDemoFallback()) {
            throw new IllegalArgumentException("Apple Sign-In requires a valid Apple identity token");
        }

        String email = (request.email() != null && !request.email().isBlank())
                ? request.email().trim().toLowerCase()
                : "apple.guest@chatqna.local";
        String name = (request.name() != null && !request.name().isBlank())
                ? request.name().trim()
                : null;
        return new VerifiedOAuthUser(email, name, "demo-apple-" + email);
    }

    private Claims verifyAppleJwt(String jwt) throws Exception {
        String headerJson = new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[0]));
        JsonNode jwks = restClient.get()
                .uri("https://appleid.apple.com/auth/keys")
                .retrieve()
                .body(JsonNode.class);
        if (jwks == null || !jwks.has("keys")) {
            throw new IllegalArgumentException("Unable to fetch Apple public keys");
        }

        String kid = extractJsonField(headerJson, "kid");
        PublicKey publicKey = null;
        for (JsonNode keyNode : jwks.get("keys")) {
            if (kid == null || kid.equals(keyNode.path("kid").asString(""))) {
                BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(keyNode.get("n").asString()));
                BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(keyNode.get("e").asString()));
                publicKey = KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
                break;
            }
        }
        if (publicKey == null) {
            throw new IllegalArgumentException("Matching Apple signing key not found");
        }
        return Jwts.parser()
                .verifyWith(publicKey)
                .requireIssuer("https://appleid.apple.com")
                .build()
                .parseSignedClaims(jwt)
                .getPayload();
    }

    private String extractJsonField(String json, String field) {
        String marker = "\"" + field + "\":\"";
        int idx = json.indexOf(marker);
        if (idx < 0) return null;
        int start = idx + marker.length();
        int end = json.indexOf("\"", start);
        return end > start ? json.substring(start, end) : null;
    }
}
