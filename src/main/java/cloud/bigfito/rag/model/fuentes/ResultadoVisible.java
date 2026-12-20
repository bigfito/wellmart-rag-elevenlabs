package cloud.bigfito.rag.model.fuentes;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.conversacion.VistaFuente;

/**
 * Lo que la página puede mostrar de una fuente. No incluye el texto completo del documento.
 */
public record ResultadoVisible(
        int posicion,
        double puntaje,
        String id,
        String claveDom,
        String etiqueta,
        String titulo,
        String fragmento,
        String condiciones,
        String tipoDocumento,
        Integer version,
        String mercado,
        String idioma,
        String ultimaVerificacion,
        String vigencia,
        String origen
) {

    public static ResultadoVisible desde(ResultadoFuente fuente) {
        return new ResultadoVisible(
                fuente.posicion(),
                fuente.puntaje(),
                fuente.id(),
                fuente.claveDom(),
                VistaFuente.citaVisible(fuente.etiquetaCita()),
                tituloVisible(fuente),
                fuente.fragmento() == null ? "" : fuente.fragmento(),
                fuente.condiciones(),
                fuente.tipoDocumento(),
                fuente.version(),
                fuente.mercado(),
                fuente.idioma(),
                fuente.ultimaVerificacion(),
                Mensajes.texto("vigencia.activo"),
                describirOrigen(fuente.origen())
        );
    }

    /** Texto e icono de la procedencia híbrida. Vacío si la fuente no trae origen. */
    public static String describirOrigen(OrigenHibrido origen) {
        if (origen == null) {
            return "";
        }
        boolean texto = origen.posicionTexto() > 0;
        boolean semantica = origen.posicionSemantica() > 0;
        if (texto && semantica) {
            return Mensajes.texto("origen.ambos");
        }
        if (texto) {
            return Mensajes.texto("origen.texto");
        }
        if (semantica) {
            return Mensajes.texto("origen.semantica");
        }
        return Mensajes.texto("origen.fusion");
    }

    private static String tituloVisible(ResultadoFuente fuente) {
        if (fuente.titulo() != null && !fuente.titulo().isBlank()) {
            return fuente.titulo();
        }
        return VistaFuente.citaVisible(fuente.etiquetaCita());
    }
}
