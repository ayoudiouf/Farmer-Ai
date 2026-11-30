package sn.farmerai.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@Slf4j
public class ClientIpResolver {

    private final Set<String> trustedProxies;

    public ClientIpResolver(@Value("${app.security.trusted-proxies:127.0.0.1,::1,0:0:0:0:0:0:0:1}") String trustedProxiesConfig) {
        this.trustedProxies = Arrays.stream(trustedProxiesConfig.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .collect(Collectors.toSet());
    }

    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "0.0.0.0";
        }

        String remoteAddr = request.getRemoteAddr();

        // Si la requête ne provient PAS d'un proxy de confiance, on refuse catégoriquement
        // les en-têtes X-Forwarded-For forgés pour éviter toute usurpation d'IP
        if (!isTrustedProxy(remoteAddr)) {
            return remoteAddr != null ? remoteAddr : "0.0.0.0";
        }

        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            // X-Forwarded-For peut contenir une liste : client, proxy1, proxy2...
            String[] ips = xForwardedFor.split(",");
            for (String ip : ips) {
                String candidate = ip.trim();
                if (isValidIp(candidate) && !isTrustedProxy(candidate)) {
                    return candidate;
                }
            }
        }

        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isBlank()) {
            String candidate = xRealIp.trim();
            if (isValidIp(candidate)) {
                return candidate;
            }
        }

        return remoteAddr != null ? remoteAddr : "0.0.0.0";
    }

    private boolean isTrustedProxy(String ip) {
        return ip != null && trustedProxies.contains(ip);
    }

    private boolean isValidIp(String ip) {
        return ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip);
    }
}
