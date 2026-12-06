package com.example.junit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;

@SpringBootApplication
public class JunitDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(JunitDemoApplication.class, args);
    }

    /** A deterministic-friendly bean: tests override it with @MockitoBean / @TestConfiguration. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
