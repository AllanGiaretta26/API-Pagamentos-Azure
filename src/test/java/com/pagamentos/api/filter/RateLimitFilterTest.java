package com.pagamentos.api.filter;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitFilterTest {

    @Test
    void esqueceQuemParouDePedir() throws InterruptedException {
        RateLimitFilter.Baldes baldes = new RateLimitFilter.Baldes(2, Duration.ofSeconds(1));
        for (int i = 0; i < 1000; i++) {
            assertTrue(baldes.consumir("ip-" + i));
        }
        assertEquals(1000, baldes.tamanho());

        Thread.sleep(1100);
        assertTrue(baldes.consumir("novo"));

        assertEquals(1, baldes.tamanho());
    }
}
