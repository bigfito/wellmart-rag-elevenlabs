package cloud.bigfito.rag.model.memoriacliente;

/**
 * Una memoria vigente del cliente lista para la pantalla, solo para lectura (RF-04).
 *
 * @param tipo               dato o resumen
 * @param tipoEtiqueta       texto del tipo para el operador
 * @param contenido          lo que se recuerda
 * @param aprobadaIso        fecha y hora de aprobación en ISO-8601, para {@code <time datetime>}
 * @param aprobadaFormateada fecha y hora de aprobación en la zona de la aplicación
 * @param aprobadaPor        operador que la aprobó
 * @param caducaIso          fecha de caducidad en ISO-8601
 * @param caducaFormateada   fecha de caducidad para el operador
 */
public record VistaMemoriaCliente(
        TipoMemoria tipo,
        String tipoEtiqueta,
        String contenido,
        String aprobadaIso,
        String aprobadaFormateada,
        String aprobadaPor,
        String caducaIso,
        String caducaFormateada
) {

    public boolean esResumen() {
        return tipo == TipoMemoria.RESUMEN;
    }
}
