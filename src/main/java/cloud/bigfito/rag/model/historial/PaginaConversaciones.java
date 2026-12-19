package cloud.bigfito.rag.model.historial;

import java.util.List;

/**
 * Página de la lista o de una búsqueda (RF-30).
 *
 * @param elementos     conversaciones de esta página
 * @param pagina        número desde 1, ya corregido si se pasó
 * @param tamano        50, 75 o 100
 * @param total         conversaciones que entran en la lista o en la búsqueda
 * @param totalPaginas  cero si no hay ninguna
 * @param busqueda      verdadero cuando el total viene de una búsqueda por título
 */
public record PaginaConversaciones(
        List<ResumenConversacion> elementos,
        int pagina,
        int tamano,
        long total,
        int totalPaginas,
        boolean busqueda
) {

    public PaginaConversaciones {
        elementos = elementos == null ? List.of() : List.copyOf(elementos);
    }

    public boolean tieneAnterior() {
        return pagina > 1;
    }

    public boolean tieneSiguiente() {
        return pagina < totalPaginas;
    }

    public int anterior() {
        return Math.max(1, pagina - 1);
    }

    public int siguiente() {
        return totalPaginas == 0 ? 1 : Math.min(totalPaginas, pagina + 1);
    }

    public List<Integer> numeros() {
        if (totalPaginas <= 0) {
            return List.of();
        }
        return java.util.stream.IntStream.rangeClosed(1, totalPaginas).boxed().toList();
    }

    public long desde() {
        if (total == 0) {
            return 0;
        }
        return (long) (pagina - 1) * tamano + 1;
    }

    public long hasta() {
        if (total == 0 || elementos.isEmpty()) {
            return 0;
        }
        return desde() + elementos.size() - 1;
    }
}
