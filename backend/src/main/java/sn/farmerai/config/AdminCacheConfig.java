package sn.farmerai.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import java.time.Clock;
import java.time.Duration;

/**
 * Cache serveur court pour les statistiques du dashboard admin (rappelées toutes les 20 s par le front).
 * L'intercepteur de cache passe avant celui des transactions : un appel servi depuis le cache
 * n'ouvre ni transaction ni connexion à la base.
 */
@Configuration
@EnableCaching(order = Ordered.HIGHEST_PRECEDENCE)
public class AdminCacheConfig {

    public static final String CACHE_STATS_ADMIN = "adminStats";

    @Bean
    public CacheManager cacheManager(@Value("${app.admin.stats-cache-ttl-secondes:20}") long ttlSecondes) {
        CaffeineCacheManager manager = new CaffeineCacheManager(CACHE_STATS_ADMIN);
        manager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(ttlSecondes))
                .maximumSize(10));
        return manager;
    }

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
