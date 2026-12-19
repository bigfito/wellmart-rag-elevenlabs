package cloud.bigfito.rag.config.historial;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Límites del historial de conversaciones ({@code wellmart.historial.*}, RF-30).
 *
 * @param tamanoPorOmision     página cuando el valor pedido no es 50, 75 ni 100
 * @param limiteBusqueda       máximo de títulos que devuelve una búsqueda
 * @param porBusquedaHibrida   candidatos de cada parte antes de fusionar
 * @param puntajeMinimo        similitud mínima de la parte semántica, de 0 a 1
 */
@Validated
@ConfigurationProperties(prefix = "wellmart.historial")
public record HistorialProperties(
        @Positive(message = "tamano-por-omision debe ser mayor que cero")
        @Max(value = 100, message = "tamano-por-omision no debe exceder 100")
        int tamanoPorOmision,

        @Positive(message = "limite-busqueda debe ser mayor que cero")
        @Max(value = 100, message = "limite-busqueda no debe exceder 100")
        int limiteBusqueda,

        @Positive(message = "por-busqueda-hibrida debe ser mayor que cero")
        @Max(value = 100, message = "por-busqueda-hibrida no debe exceder 100")
        int porBusquedaHibrida,

        @DecimalMin(value = "0.0", message = "puntaje-minimo no puede ser negativo")
        @DecimalMax(value = "1.0", message = "puntaje-minimo no puede ser mayor que 1")
        double puntajeMinimo
) {
}
