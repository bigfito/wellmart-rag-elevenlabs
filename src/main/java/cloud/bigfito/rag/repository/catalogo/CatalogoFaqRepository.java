package cloud.bigfito.rag.repository.catalogo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.DocumentoFaq;
import cloud.bigfito.rag.model.catalogo.FilaFaq;
import cloud.bigfito.rag.model.catalogo.OrdenCatalogo;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;

/** Lectura del catálogo de FAQs. No busca por texto ni por vector. */
public interface CatalogoFaqRepository {

    PaginaFaqs listar(OrdenCatalogo orden, DireccionCatalogo direccion, int pagina, int tamano);

    Optional<DocumentoFaq> buscarPorId(String id);

    List<FilaFaq> porIds(Collection<String> ids);
}
