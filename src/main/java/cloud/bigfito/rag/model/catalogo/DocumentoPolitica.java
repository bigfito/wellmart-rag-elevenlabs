package cloud.bigfito.rag.model.catalogo;

import java.util.List;

public record DocumentoPolitica(
        FilaPolitica ficha,
        List<SeccionPolitica> secciones,
        List<String> politicasRelacionadas,
        List<String> faqsRelacionadas,
        String mercado,
        String idioma,
        String origenCompra,
        String tipoCliente,
        String categoriaProducto,
        String sustituye,
        String responsable,
        Boolean escalamiento,
        Boolean sensible,
        String motivoNoVigente
) {
}
