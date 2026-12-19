package cloud.bigfito.rag.model.catalogo;

/** Resultado de búsqueda: la ficha del catálogo más el lugar, el fragmento y el origen híbrido. */
public record FilaBusqueda(FilaFaq ficha, int lugar, String fragmento, String origen) {
}
