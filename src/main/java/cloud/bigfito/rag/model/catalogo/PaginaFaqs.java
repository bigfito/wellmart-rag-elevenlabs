package cloud.bigfito.rag.model.catalogo;

import java.util.List;

/** Página ya recortada del catálogo completo, vigentes y no vigentes. */
public record PaginaFaqs(List<FilaFaq> filas, long total, int pagina, int tamano) {
}
