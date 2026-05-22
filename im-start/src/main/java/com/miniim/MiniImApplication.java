package com.miniim;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.miniim")
public class MiniImApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiniImApplication.class, args);
    }
}
