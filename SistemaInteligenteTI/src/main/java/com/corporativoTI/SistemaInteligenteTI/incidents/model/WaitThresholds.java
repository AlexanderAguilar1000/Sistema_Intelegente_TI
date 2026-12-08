package com.corporativoTI.SistemaInteligenteTI.incidents.model;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Umbrales de espera por prioridad de la lista "Requiere atención" (RF-16, D19). Se leen de
 * {@code application.properties} para ajustarlos sin tocar el código. Son alertas internas del
 * Panel, no compromisos de servicio.
 */
@ConfigurationProperties("incidents.wait-thresholds")
public record WaitThresholds(Duration high, Duration medium, Duration low) {

    public Duration of(Priority priority) {
        return switch (priority) {
            case HIGH -> high;
            case MEDIUM -> medium;
            case LOW -> low;
        };
    }
}
