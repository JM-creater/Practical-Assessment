package com.discovered.stuckreport;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class StuckReportApplication {
    public static void main(String[] args) {
        SpringApplication.run(StuckReportApplication.class, args);
    }
}
