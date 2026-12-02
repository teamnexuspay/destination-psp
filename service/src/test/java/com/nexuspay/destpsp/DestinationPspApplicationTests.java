package com.nexuspay.destpsp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Starts the whole service with the in-memory mock profile (no Docker). */
@SpringBootTest
@ActiveProfiles("mock")
class DestinationPspApplicationTests {

    @Test
    void contextLoads() {
    }
}
