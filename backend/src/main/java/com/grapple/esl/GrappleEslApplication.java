package com.grapple.esl;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GrappleEslApplication {
    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @Profile("!provision-admin")
    static class SchedulingConfiguration {}

    public static void main(String[] args) {
        var context = SpringApplication.run(GrappleEslApplication.class, args);
        if (context.getEnvironment().matchesProfiles("prod & provision-admin")) {
            context.close();
        }
    }
}
