package com.devforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DevForgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(DevForgeApplication.class, args);
    }
}
