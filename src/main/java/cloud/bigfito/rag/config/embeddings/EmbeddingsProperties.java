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
        @NotNull(message = "{embeddings.url}")
        URI url,

        @NotBlank(message = "{embeddings.modelo}")
        String modelo,

        @Positive(message = "{embeddings.dimension}")
        @Max(value = 2048, message = "{embeddings.dimension.max}")
        int dimension,

        @NotNull(message = "{embeddings.tiempo}")
        Duration tiempoMaximo
) {

    @AssertTrue(message = "{embeddings.url.host}")
    public boolean isUrlValida() {
        if (url == null || url.getScheme() == null || url.getHost() == null || url.getHost().isBlank()) {
            return false;
        }
        String scheme = url.getScheme().toLowerCase();
        return "http".equals(scheme) || "https".equals(scheme);
    }

    @AssertTrue(message = "{embeddings.tiempo.positivo}")
    public boolean isTiempoMaximoPositivo() {
        return tiempoMaximo != null && !tiempoMaximo.isZero() && !tiempoMaximo.isNegative();
    }
}
