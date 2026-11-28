package com.nexuspay.destpsp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Destination PSP: NexusPay participant service. See the repository README for its role and flows. */
@SpringBootApplication
public class DestinationPspApplication {

    public static void main(String[] args) {
        SpringApplication.run(DestinationPspApplication.class, args);
    }
}
