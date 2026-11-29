package com.course.holdem;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class HoldemApplication {
    public static void main(String[] args) { SpringApplication.run(HoldemApplication.class, args); }
    @Bean Clock clock() { return Clock.systemUTC(); }
}
