package com.okeyplus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class OkeyplusApplication {
    public static void main(String[] args) {
        SpringApplication.run(OkeyplusApplication.class, args);
    }
}
