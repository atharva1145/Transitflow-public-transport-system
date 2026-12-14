package com.transitflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class TransitFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(TransitFlowApplication.class, args);
    }
}
