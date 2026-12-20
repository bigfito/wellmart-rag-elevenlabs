package cloud.bigfito.rag.config.memoriacliente;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades tipadas de la memoria de largo plazo del cliente ({@code wellmart.memoria-cliente.*}, RF-04).
 *
 * @param maximoResultados        memorias más cercanas que se recuperan en cada turno (como máximo 5)
 * @param puntajeMinimo           puntaje de {@code $vectorSearch} por debajo del cual una memoria no se usa
 * @param mesesCaducidad          meses de vigencia de una memoria desde su último uso
 * @param longitudMaximaResumen   caracteres máximos del resumen de una conversación terminada
 * @param longitudMaximaPropuesta caracteres máximos de la frase propuesta para recordar
 * @param prefijoIdentificador    prefijo de los identificadores de memorias nuevas; vacío en la
 *                                aplicación. Las pruebas usan {@code mem2-} para separar sus datos
 *                                en una base compartida
 */
@Validated
@ConfigurationProperties(prefix = "wellmart.memoria-cliente")
public record MemoriaClienteProperties(
        @DefaultValue("5")
        @Positive(message = "{maximo-resultados.positivo}")
        @Max(value = 5, message = "{maximo-resultados.max5}")
        int maximoResultados,

        @DefaultValue("0.66")
        @DecimalMin(value = "0.0", message = "{puntaje-minimo.min}")
        @DecimalMax(value = "1.0", message = "{puntaje-minimo.max}")
        double puntajeMinimo,

        @DefaultValue("12")
        @Positive(message = "{meses-caducidad.positivo}")
        @Max(value = 60, message = "{meses-caducidad.max60}")
        int mesesCaducidad,

        @DefaultValue("400")
        @Min(value = 50, message = "{longitud-maxima-resumen.min50}")
        @Max(value = 2000, message = "{longitud-maxima-resumen.max2000}")
        int longitudMaximaResumen,

        @DefaultValue("200")
        @Min(value = 20, message = "{longitud-maxima-propuesta.min20}")
        @Max(value = 400, message = "{longitud-maxima-propuesta.max400}")
        int longitudMaximaPropuesta,

        @DefaultValue("")
        String prefijoIdentificador
) {

    public MemoriaClienteProperties {
        prefijoIdentificador = prefijoIdentificador == null ? "" : prefijoIdentificador.trim();
    }

    /** Valores aprobados para RF-04, con el puntaje mínimo indicado. */
    public static MemoriaClienteProperties conPuntaje(double puntajeMinimo) {
        return new MemoriaClienteProperties(5, puntajeMinimo, 12, 400, 200, "");
    }
}
