package cloud.bigfito.rag.model.fuentes;

import java.util.List;

/**
 * Una página de una sola lista (FAQs o políticas). La otra lista no vive aquí (RF-31).
 *
 * @param elementos     resultados de esta página, ya ordenados
 * @param pagina        número de página, desde 1
 * @param tamano        resultados por página
 * @param total         resultados de la lista, como máximo {@link PresentadorFuentes#MAXIMO_RESULTADOS}
 * @param totalPaginas  cero cuando la lista está vacía
 */
public record PaginaFuentes(
        List<ResultadoVisible> elementos,
        int pagina,
        int tamano,
        int total,
        int totalPaginas
) {

    public PaginaFuentes {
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

    /** Números de página para el paginador. Vacío si no hay resultados. */
    public List<Integer> numeros() {
        if (totalPaginas <= 0) {
            return List.of();
        }
        return java.util.stream.IntStream.rangeClosed(1, totalPaginas).boxed().toList();
    }

    public int desde() {
        if (total == 0) {
            return 0;
        }
        return (pagina - 1) * tamano + 1;
    }

    public int hasta() {
        if (total == 0) {
            return 0;
        }
        return desde() + elementos.size() - 1;
    }
}
