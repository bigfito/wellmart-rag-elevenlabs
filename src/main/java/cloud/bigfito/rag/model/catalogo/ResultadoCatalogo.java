package cloud.bigfito.rag.model.catalogo;

import java.util.List;

/** Lo que el servicio entrega al presentador. {@code busqueda} nula significa catálogo, no búsqueda. */
public record ResultadoCatalogo(PaginaFaqs catalogo, List<FilaBusqueda> busqueda, Fallo fallo) {

    public enum Fallo {
        DATOS,
        VECTORES
    }

    public static ResultadoCatalogo catalogo(PaginaFaqs pagina) {
        return new ResultadoCatalogo(pagina, null, null);
    }

    public static ResultadoCatalogo busqueda(List<FilaBusqueda> filas) {
        return new ResultadoCatalogo(null, filas, null);
    }

    public static ResultadoCatalogo fallo(Fallo fallo) {
        return new ResultadoCatalogo(null, null, fallo);
    }
}
