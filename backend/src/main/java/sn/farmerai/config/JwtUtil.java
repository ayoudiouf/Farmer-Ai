package sn.farmerai.config;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.function.Function;

@Component
public class JwtUtil {

    public static final String DEFAULT_DEV_SECRET = "CHANGE_ME_DEV_ONLY_SUPER_SECRET_KEY_MIN_256_BITS";

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expiration-ms}")
    private long expirationMs;

    @Value("${spring.profiles.active:default}")
    private String activeProfile;

    @PostConstruct
    public void validateJwtSecret() {
        if (isProductionProfile()) {
            if (secret == null || secret.isBlank() || DEFAULT_DEV_SECRET.equals(secret.trim())) {
                throw new IllegalStateException(
                        "DÉMARRAGE REFUSÉ EN PRODUCTION : La variable d'environnement JWT_SECRET est absente ou utilise la clé de test par défaut. Définissez une clé secrète forte (>= 256 bits).");
            }
            if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
                throw new IllegalStateException(
                        "DÉMARRAGE REFUSÉ EN PRODUCTION : La clé JWT_SECRET est trop courte (minimum 32 octets / 256 bits requis).");
            }
        }
    }

    public boolean isProductionProfile() {
        if (activeProfile == null) return false;
        String[] profiles = activeProfile.split(",");
        for (String p : profiles) {
            String trimmed = p.trim().toLowerCase();
            if ("prod".equals(trimmed) || "production".equals(trimmed)) {
                return true;
            }
        }
        return false;
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(String telephone) {
        return Jwts.builder()
                .subject(telephone)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    public String extractTelephone(String token) {
        return extractClaim(token, io.jsonwebtoken.Claims::getSubject);
    }

    public boolean isTokenValid(String token, String telephone) {
        return extractTelephone(token).equals(telephone) && !isTokenExpired(token);
    }

    private boolean isTokenExpired(String token) {
        return extractClaim(token, io.jsonwebtoken.Claims::getExpiration).before(new Date());
    }

    private <T> T extractClaim(String token, Function<io.jsonwebtoken.Claims, T> resolver) {
        var claims = Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return resolver.apply(claims);
    }
}
