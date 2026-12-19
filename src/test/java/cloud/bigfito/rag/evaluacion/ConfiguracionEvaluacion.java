package cloud.bigfito.rag.evaluacion;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.json.JsonMapper;

/** Configuración versionada del juez, precios y límite de gasto de RF-41. */
public record ConfiguracionEvaluacion(
        String modelo,
        String esfuerzo,
        BigDecimal precioEntradaUsdPorMillon,
        BigDecimal precioSalidaUsdPorMillon,
        String fechaPrecios,
        String fuentePrecios,
        BigDecimal limiteCostoUsd,
        int tokensEntradaEstimadosPorLlamada,
        int tokensSalidaEstimadosPorLlamada,
        int maxTokensJuez,
        List<String> dependenciasOmitidas
) {
    private static final String RECURSO = "/evaluacion/configuracion.json";

    public static ConfiguracionEvaluacion cargar() {
        try (InputStream entrada = ConfiguracionEvaluacion.class.getResourceAsStream(RECURSO)) {
            if (entrada == null) {
                throw new IllegalStateException("No existe " + RECURSO);
            }
            return JsonMapper.builder().build().readValue(entrada, ConfiguracionEvaluacion.class);
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo leer " + RECURSO, ex);
        }
    }

    public Set<String> dependenciasOmitidasSet() {
        return Set.copyOf(dependenciasOmitidas);
    }

    public BigDecimal costoEstimadoPorLlamada() {
        return precioEntradaUsdPorMillon.multiply(BigDecimal.valueOf(tokensEntradaEstimadosPorLlamada))
                .add(precioSalidaUsdPorMillon.multiply(BigDecimal.valueOf(tokensSalidaEstimadosPorLlamada)))
                .divide(BigDecimal.valueOf(1_000_000));
    }

    public BigDecimal costo(long entrada, long salida) {
        return precioEntradaUsdPorMillon.multiply(BigDecimal.valueOf(entrada))
                .add(precioSalidaUsdPorMillon.multiply(BigDecimal.valueOf(salida)))
                .divide(BigDecimal.valueOf(1_000_000));
    }
}
