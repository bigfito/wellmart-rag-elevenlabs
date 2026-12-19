package cloud.bigfito.rag.config.embeddings;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades del cliente local de embeddings ({@code wellmart.embeddings.*}, RF-34).
 *
 * @param url          dirección HTTP del endpoint {@code /v1/embeddings}
 * @param modelo       identificador del modelo activo (por ejemplo, {@code voyage-4-nano})
 * @param dimension    dimensiones que se conservan tras recortar el vector del servidor
 * @param tiempoMaximo tiempo máximo de conexión y respuesta por petición
 */
@Validated
@ConfigurationProperties(prefix = "wellmart.embeddings")
public record EmbeddingsProperties(
        @NotNull(message = "La URL del servicio de embeddings es obligatoria")
        URI url,

        @NotBlank(message = "El nombre del modelo de embeddings es obligatorio")
        String modelo,

        @Positive(message = "La dimensión del vector debe ser mayor que cero")
        @Max(value = 2048, message = "La dimensión del vector no puede superar 2048")
        int dimension,

        @NotNull(message = "El tiempo máximo de embeddings es obligatorio")
        Duration tiempoMaximo
) {

    @AssertTrue(message = "La URL del servicio de embeddings debe usar esquema http o https y tener host")
    public boolean isUrlValida() {
        if (url == null || url.getScheme() == null || url.getHost() == null || url.getHost().isBlank()) {
            return false;
        }
        String scheme = url.getScheme().toLowerCase();
        return "http".equals(scheme) || "https".equals(scheme);
    }

    @AssertTrue(message = "El tiempo máximo de embeddings debe ser estrictamente positivo")
    public boolean isTiempoMaximoPositivo() {
        return tiempoMaximo != null && !tiempoMaximo.isZero() && !tiempoMaximo.isNegative();
    }
}
