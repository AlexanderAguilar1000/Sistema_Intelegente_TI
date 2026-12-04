package com.corporativoTI.SistemaInteligenteTI.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Reloj del servidor, inyectable para poder fijar la hora en las pruebas (RF-15, D19). */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
