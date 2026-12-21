package com.grapple.esl;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GrappleEslApplication {
    public static void main(String[] args) {
        SpringApplication.run(GrappleEslApplication.class, args);
    }
}
