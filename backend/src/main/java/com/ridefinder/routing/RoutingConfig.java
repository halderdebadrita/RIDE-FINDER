package com.ridefinder.routing;

import com.ridefinder.common.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Clock;

@Configuration
public class RoutingConfig {
    @Bean
    @ConditionalOnMissingBean(RoutingService.class)
    RoutingService routingService(AppProperties props, RestClient.Builder builder, Clock clock) {
        AppProperties.Routing cfg = props.routing();
        RoutingProvider fallback = new EstimateRoutingProvider(cfg.estimateCircuity(), cfg.estimateSpeedKmh());
        RoutingProvider primary = "osrm".equalsIgnoreCase(cfg.provider())
                ? new OsrmRoutingProvider(builder.clone(), cfg.osrmBaseUrl(), cfg.timeout())
                : null;
        return new RoutingService(primary, fallback, clock);
    }
}
