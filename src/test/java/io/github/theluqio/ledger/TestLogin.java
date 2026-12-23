package io.github.theluqio.ledger;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.Filter;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.context.WebApplicationContext;

/**
 * Takes the place of Keycloak: signs tokens and publishes the public key over HTTP. The
 * application checks these tokens with its normal configuration, nothing is mocked there.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestLogin {

    private static final RSAKey KEY = newKey();
    private static final String KEYS_URL = publishPublicKey();

    /** Values for the Authorization header. The name is also the subject of the token. */
    public static final String ADA = bearer("ada", "CUSTOMER");
    public static final String BEN = bearer("ben", "CUSTOMER");
    public static final String TOM = bearer("tom", "TELLER");
    public static final String RITA = bearer("rita", "REVIEWER");
    public static final String OMAR = bearer("omar", "REVIEWER", "CUSTOMER");

    @Bean
    DynamicPropertyRegistrar loginProperties() {
        return registry -> registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", () -> KEYS_URL);
    }

    /** MockMvc with the security filters, so requests need a token like in production. */
    public static MockMvcTester mvc(WebApplicationContext context) {
        Filter security = context.getBean("springSecurityFilterChain", Filter.class);
        return MockMvcTester.from(context, builder -> builder.addFilters(security).build());
    }

    public static String bearer(String user, String... roles) {
        return bearer(claims(user, roles).build());
    }

    public static String bearer(JWTClaimsSet claims) {
        return bearer(claims, KEY);
    }

    public static String bearer(JWTClaimsSet claims, RSAKey key) {
        try {
            var token = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
            token.sign(new RSASSASigner(key));
            return "Bearer " + token.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** The claims of a valid token. Tests change one of them to make it invalid. */
    public static JWTClaimsSet.Builder claims(String user, String... roles) {
        return new JWTClaimsSet.Builder()
                .subject(user)
                .issuer("http://localhost:8180/realms/ledger")
                .audience("ledger-api")
                .expirationTime(Date.from(Instant.now().plus(1, ChronoUnit.HOURS)))
                .claim("realm_access", Map.of("roles", List.of(roles)));
    }

    public static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-key").generate();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String publishPublicKey() {
        try {
            byte[] keys = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/certs", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, keys.length);
                exchange.getResponseBody().write(keys);
                exchange.close();
            });
            server.start();
            return "http://localhost:" + server.getAddress().getPort() + "/certs";
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
