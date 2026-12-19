package cloud.bigfito.rag.model.catalogo;

import java.util.List;

public record PaginaPoliticas(List<FilaPolitica> filas, long total, int pagina, int tamano) {
}
