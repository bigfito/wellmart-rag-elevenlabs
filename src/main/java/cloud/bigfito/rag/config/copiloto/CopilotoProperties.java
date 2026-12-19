package cloud.bigfito.rag.config.copiloto;

import java.time.Duration;
import java.util.Locale;
import java.util.Set;

import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades de orquestación del copiloto ({@code wellmart.copiloto.*}, RF-08 y RF-20).
 *
 * @param fuentesPorLista     cantidad máxima de fuentes vigentes enviadas al modelo por cada colección
 * @param tiempoMaximo        tiempo máximo de espera para la respuesta del modelo de lenguaje
 * @param esfuerzo            nivel de esfuerzo de Claude: low, medium, high, xhigh o max
 * @param umbralRelevancia    puntaje mínimo para llamar al modelo, por tipo de búsqueda (RF-08)
 * @param palabrasMinimasCita palabras mínimas de la frase copiada de la fuente (RF-08)
 */
@Validated
@ConfigurationProperties(prefix = "wellmart.copiloto")
public record CopilotoProperties(
        @Positive(message = "fuentes-por-lista debe ser mayor que cero")
        @Max(value = 20, message = "fuentes-por-lista no debe exceder 20")
        int fuentesPorLista,

        @NotNull(message = "El tiempo máximo del copiloto es obligatorio")
        Duration tiempoMaximo,

        @DefaultValue("medium")
        @NotBlank(message = "El esfuerzo del copiloto es obligatorio")
        String esfuerzo,

        @Valid
        @DefaultValue
        UmbralRelevancia umbralRelevancia,

        @DefaultValue("3")
        @Positive(message = "palabras-minimas-cita debe ser mayor que cero")
        int palabrasMinimasCita
) {

    private static final Set<String> ESFUERZOS_VALIDOS = Set.of("low", "medium", "high", "xhigh", "max");

    /** Propiedades mínimas para pruebas: esfuerzo medio, sin umbrales y citas de 3 palabras. */
    public static CopilotoProperties basicas(int fuentesPorLista, Duration tiempoMaximo) {
        return new CopilotoProperties(fuentesPorLista, tiempoMaximo, "medium", UmbralRelevancia.SIN_UMBRAL, 3);
    }

    @AssertTrue(message = "El tiempo máximo del copiloto debe ser estrictamente positivo")
    public boolean isTiempoMaximoPositivo() {
        return tiempoMaximo != null && !tiempoMaximo.isZero() && !tiempoMaximo.isNegative();
    }

    @AssertTrue(message = "esfuerzo debe ser low, medium, high, xhigh o max")
    public boolean isEsfuerzoValido() {
        return esfuerzo != null && ESFUERZOS_VALIDOS.contains(esfuerzo.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Puntaje mínimo que debe alcanzar el mejor resultado para llamar al modelo (RF-08).
     * Un valor de 0 desactiva el umbral de ese tipo de búsqueda.
     *
     * @param texto     sobre el puntaje de {@code $search}
     * @param semantica sobre el puntaje de {@code $vectorSearch}
     * @param hibrida   sobre el puntaje de la parte semántica de {@code $rankFusion}
     */
    public record UmbralRelevancia(
            @DefaultValue("0") @DecimalMin("0.0") double texto,
            @DefaultValue("0") @DecimalMin("0.0") @DecimalMax("1.0") double semantica,
            @DefaultValue("0") @DecimalMin("0.0") @DecimalMax("1.0") double hibrida
    ) {

        public static final UmbralRelevancia SIN_UMBRAL = new UmbralRelevancia(0, 0, 0);

        public double para(TipoBusqueda tipo) {
            return switch (tipo) {
                case TEXTO -> texto;
                case SEMANTICA -> semantica;
                case HIBRIDA -> hibrida;
            };
        }
    }
}
