package com.ridefinder;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
@EnableAsync
@EnableCaching
public class RideFinderApplication {
    public static void main(String[] args) {
        // All instants are stored in UTC; pinning the JVM zone avoids LocalTime shifts through the JDBC driver.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(RideFinderApplication.class, args);
    }
}
