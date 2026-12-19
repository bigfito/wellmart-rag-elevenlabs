package cloud.bigfito.rag.config;

import java.time.Clock;
import java.time.ZoneId;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.config.embeddings.EmbeddingsProperties;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

/**
 * Activa las propiedades tipadas de Wellmart ROC y expone el reloj oficial en la zona
 * horaria única de la aplicación ({@code wellmart.zona-horaria}).
 */
@Configuration
@EnableConfigurationProperties({
        WellmartConfig.ZonaProperties.class,
        EmbeddingsProperties.class,
        BusquedaProperties.class,
        CopilotoProperties.class
})
public class WellmartConfig {

    @Bean
    public ZoneId wellmartZoneId(ZonaProperties zonaProperties) {
        return ZoneId.of(zonaProperties.zonaHoraria().trim());
    }

    @Bean
    public Clock wellmartClock(ZoneId wellmartZoneId) {
        return Clock.system(wellmartZoneId);
    }

    /** Propiedad raíz {@code wellmart.zona-horaria} (RF-22). */
    @Validated
    @ConfigurationProperties(prefix = "wellmart")
    public record ZonaProperties(@NotBlank(message = "La zona horaria no puede estar vacía") String zonaHoraria) {

        @AssertTrue(message = "La zona horaria configurada no es un identificador IANA válido")
        public boolean isZonaHorariaValida() {
            if (zonaHoraria == null || zonaHoraria.isBlank()) {
                return false;
            }
            try {
                ZoneId.of(zonaHoraria.trim());
                return true;
            } catch (RuntimeException ex) {
                return false;
            }
        }
    }
}
