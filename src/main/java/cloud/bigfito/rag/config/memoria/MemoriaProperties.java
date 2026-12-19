package cloud.bigfito.rag.config.memoria;

import java.time.Duration;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import cloud.bigfito.rag.config.busqueda.BusquedaProperties.ModoVector;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades tipadas de la memoria conversacional de corto plazo ({@code wellmart.memoria.*}, RF-03).
 *
 * @param compactarDesdeTurnos umbral de turnos en la vista activa por encima del cual se ejecuta la compactación
 * @param conservarTurnos      cantidad de turnos recientes conservados en la vista activa tras compactar
 * @param diasCaducidad        días naturales de vigencia desde el último mensaje de la conversación
 * @param longitudMaximaTitulo longitud máxima en caracteres del título derivado de la primera pregunta
 * @param modoVector           origen del vector de los títulos y de las memorias del cliente (RF-64)
 */
@Validated
@ConfigurationProperties(prefix = "wellmart.memoria")
public record MemoriaProperties(
        @DefaultValue("20")
        @Positive(message = "compactar-desde-turnos debe ser mayor que cero")
        @Max(value = 200, message = "compactar-desde-turnos no debe exceder 200")
        int compactarDesdeTurnos,

        @DefaultValue("10")
        @Positive(message = "conservar-turnos debe ser mayor que cero")
        int conservarTurnos,

        @DefaultValue("30")
        @Positive(message = "dias-caducidad debe ser mayor que cero")
        @Max(value = 365, message = "dias-caducidad no debe exceder 365")
        int diasCaducidad,

        @DefaultValue("120")
        @Min(value = 10, message = "longitud-maxima-titulo debe ser al menos 10")
        @Max(value = 300, message = "longitud-maxima-titulo no debe exceder 300")
        int longitudMaximaTitulo,

        @DefaultValue("local") ModoVector modoVector
) {

    @ConstructorBinding
    public MemoriaProperties {
    }

    /** Mantiene el modo local cuando solo se especifican la ventana, la caducidad y el título. */
    public MemoriaProperties(int compactarDesdeTurnos, int conservarTurnos, int diasCaducidad, int longitudMaximaTitulo) {
        this(compactarDesdeTurnos, conservarTurnos, diasCaducidad, longitudMaximaTitulo, ModoVector.LOCAL);
    }

    /** Devuelve las propiedades estándar aprobadas para RF-03. */
    public static MemoriaProperties porOmision() {
        return new MemoriaProperties(20, 10, 30, 120);
    }

    /** Indica si Atlas calcula los vectores de los títulos y de las memorias (índices autoEmbed). */
    public boolean vectoresDeAtlas() {
        return modoVector == ModoVector.ATLAS_AUTO_EMBED;
    }

    /** Tiempo de vida de la conversación calculado a partir de {@link #diasCaducidad()}. */
    public Duration duracionCaducidad() {
        return Duration.ofDays(diasCaducidad);
    }

    @AssertTrue(message = "conservar-turnos no puede superar a compactar-desde-turnos")
    public boolean isVentanaCoherente() {
        return conservarTurnos > 0 && conservarTurnos <= compactarDesdeTurnos;
    }
}
