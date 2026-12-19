package cloud.bigfito.rag.config.busqueda;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Límites de las agregaciones de búsqueda sobre {@code faq} y {@code policy}
 * ({@code wellmart.busqueda.*}, RF-05 y RF-23).
 *
 * @param candidatosVector   {@code numCandidates} en {@code $vectorSearch}
 * @param porBusquedaHibrida documentos aportados por cada subconsulta a {@code $rankFusion}
 * @param limitePorOmision   cantidad de resultados por colección cuando no se indica límite
 * @param limiteMaximo       tope máximo permitido por consulta y colección
 * @param modoVector         origen del vector para FAQ y políticas (RF-64)
 */
@Validated
@ConfigurationProperties(prefix = "wellmart.busqueda")
public record BusquedaProperties(
        @Positive(message = "candidatos-vector debe ser mayor que cero")
        @Max(value = 10000, message = "candidatos-vector no debe exceder 10000")
        int candidatosVector,

        @Positive(message = "por-busqueda-hibrida debe ser mayor que cero")
        @Max(value = 200, message = "por-busqueda-hibrida no debe exceder 200")
        int porBusquedaHibrida,

        @Positive(message = "limite-por-omision debe ser mayor que cero")
        int limitePorOmision,

        @Positive(message = "limite-maximo debe ser mayor que cero")
        @Max(value = 200, message = "limite-maximo no debe exceder 200")
        int limiteMaximo,

        @DefaultValue("local") ModoVector modoVector
) {

    public enum ModoVector { LOCAL, ATLAS_AUTO_EMBED }

    @ConstructorBinding
    public BusquedaProperties {
    }

    /** Mantiene el modo local cuando solo se especifican los límites. */
    public BusquedaProperties(int candidatosVector, int porBusquedaHibrida, int limitePorOmision, int limiteMaximo) {
        this(candidatosVector, porBusquedaHibrida, limitePorOmision, limiteMaximo, ModoVector.LOCAL);
    }

    @AssertTrue(message = "limite-por-omision no puede superar a limite-maximo")
    public boolean isLimiteCoherente() {
        return limitePorOmision <= limiteMaximo;
    }

    @AssertTrue(message = "candidatos-vector debe ser al menos igual a por-busqueda-hibrida y a limite-por-omision")
    public boolean isCandidatosSuficientes() {
        return candidatosVector >= porBusquedaHibrida && candidatosVector >= limitePorOmision;
    }
}
