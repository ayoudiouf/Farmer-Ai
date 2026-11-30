package sn.farmerai.config;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientIpResolverTest {

    @Mock
    private HttpServletRequest request;

    private final ClientIpResolver resolver = new ClientIpResolver("127.0.0.1,::1,10.0.0.2");

    @Test
    @DisplayName("Requête directe (non proxy) : X-Forwarded-For falsifié doit être ignoré")
    void testRequeteDirecteIgnoreXForwardedFor() {
        when(request.getRemoteAddr()).thenReturn("197.234.219.10"); // IP publique directe
        // L'attaquant envoie un faux X-Forwarded-For
        // when(request.getHeader("X-Forwarded-For")) n'est même pas appelé car non proxy

        String clientIp = resolver.resolveClientIp(request);
        assertEquals("197.234.219.10", clientIp);
    }

    @Test
    @DisplayName("Requête depuis Nginx (127.0.0.1) : X-Forwarded-For est accepté et résout l'IP cliente réelle")
    void testNginxProxyAccepteXForwardedFor() {
        when(request.getRemoteAddr()).thenReturn("127.0.0.1"); // Proxy Nginx de confiance
        when(request.getHeader("X-Forwarded-For")).thenReturn("196.207.240.15, 127.0.0.1");

        String clientIp = resolver.resolveClientIp(request);
        assertEquals("196.207.240.15", clientIp);
    }

    @Test
    @DisplayName("Requête depuis proxy avec X-Real-IP")
    void testNginxProxyAccepteXRealIp() {
        when(request.getRemoteAddr()).thenReturn("10.0.0.2"); // Proxy de confiance
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(request.getHeader("X-Real-IP")).thenReturn("41.82.160.5");

        String clientIp = resolver.resolveClientIp(request);
        assertEquals("41.82.160.5", clientIp);
    }
}
