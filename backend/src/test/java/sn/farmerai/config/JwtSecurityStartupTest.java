package sn.farmerai.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtSecurityStartupTest {

    @Test
    @DisplayName("Production : Refuse de démarrer si JWT_SECRET utilise la valeur par défaut")
    void demarrage_refuseSiCleParDefautEnProduction() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", JwtUtil.DEFAULT_DEV_SECRET);
        ReflectionTestUtils.setField(jwtUtil, "activeProfile", "prod");

        assertThatThrownBy(jwtUtil::validateJwtSecret)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DÉMARRAGE REFUSÉ EN PRODUCTION");
    }

    @Test
    @DisplayName("Production : Refuse de démarrer si JWT_SECRET est absent ou vide")
    void demarrage_refuseSiCleAbsenteEnProduction() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "");
        ReflectionTestUtils.setField(jwtUtil, "activeProfile", "prod");

        assertThatThrownBy(jwtUtil::validateJwtSecret)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DÉMARRAGE REFUSÉ EN PRODUCTION");
    }

    @Test
    @DisplayName("Production : Refuse de démarrer si JWT_SECRET est inférieur à 256 bits (32 octets)")
    void demarrage_refuseSiCleTropCourteEnProduction() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "cle_trop_courte_16_octets");
        ReflectionTestUtils.setField(jwtUtil, "activeProfile", "production");

        assertThatThrownBy(jwtUtil::validateJwtSecret)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("trop courte");
    }

    @Test
    @DisplayName("Production : Démarrage réussi avec une clé secrète forte (>= 256 bits)")
    void demarrage_succesAvecCleForteEnProduction() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "cette_cle_secrete_fait_largement_plus_de_256_bits_pour_la_production!");
        ReflectionTestUtils.setField(jwtUtil, "activeProfile", "prod");

        assertThatCode(jwtUtil::validateJwtSecret).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Développement : Tolère la clé par défaut si le profil n'est pas production")
    void demarrage_tolereCleParDefautEnDev() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", JwtUtil.DEFAULT_DEV_SECRET);
        ReflectionTestUtils.setField(jwtUtil, "activeProfile", "dev");

        assertThatCode(jwtUtil::validateJwtSecret).doesNotThrowAnyException();
    }
}
