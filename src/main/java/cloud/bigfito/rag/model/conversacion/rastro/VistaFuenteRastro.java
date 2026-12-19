package cloud.bigfito.rag.model.conversacion.rastro;

import cloud.bigfito.rag.model.fuentes.ResultadoVisible;

/**
 * Fuente consultada o citada en el rastro. Las posiciones 0 significan que esa búsqueda no la trajo.
 */
public record VistaFuenteRastro(
        String id,
        String etiqueta,
        String coleccion,
        int posicionTexto,
        int posicionSemantica
) {

    public VistaFuenteRastro {
        etiqueta = OfuscadorRastro.limpiar(etiqueta);
    }

    public String origen() {
        return ResultadoVisible.describirOrigen(
                new cloud.bigfito.rag.model.busqueda.OrigenHibrido(posicionTexto, posicionSemantica)
        );
    }
}
