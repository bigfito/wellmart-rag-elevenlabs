package cloud.bigfito.rag.model.historial;

import java.util.List;

/**
 * Página pedida al repositorio, con el total sin recortar.
 *
 * @param filas filas de esta página
 * @param total conversaciones que cumplen el filtro
 */
public record PaginaCruda(List<FilaHistorial> filas, long total) {

    public PaginaCruda {
        filas = filas == null ? List.of() : List.copyOf(filas);
    }
}
