package com.ridefinder.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class RateLimiterConfig {

    @Bean
    @ConditionalOnProperty(name = "app.rate-limit.backend", havingValue = "redis")
    RateLimiter redisRateLimiter(StringRedisTemplate redis, Clock clock) {
        return (key, limit) -> {
            long window = clock.millis() / 60_000;
            String k = "rl:" + key + ":" + window;
            Long count = redis.opsForValue().increment(k);
            if (count != null && count == 1L) redis.expire(k, Duration.ofSeconds(70));
            return count == null || count <= limit;
        };
    }

    @Bean
    @ConditionalOnMissingBean(RateLimiter.class)
    RateLimiter inMemoryRateLimiter(Clock clock) {
        return new InMemoryRateLimiter(clock);
    }

    static final class InMemoryRateLimiter implements RateLimiter {
        private final ConcurrentHashMap<String, AtomicInteger> counters = new ConcurrentHashMap<>();
        private final Clock clock;
        private volatile long currentWindow = -1;

        InMemoryRateLimiter(Clock clock) {
            this.clock = clock;
        }

        @Override
        public boolean tryAcquire(String key, int limitPerMinute) {
            long window = clock.millis() / 60_000;
            if (window != currentWindow) {
                synchronized (this) {
                    if (window != currentWindow) {
                        counters.clear();
                        currentWindow = window;
                    }
                }
            }
            return counters.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet() <= limitPerMinute;
        }
    }
}
