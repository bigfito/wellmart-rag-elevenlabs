package cloud.bigfito.rag.model.memoriacliente;

import org.jspecify.annotations.Nullable;

/**
 * Lo que muestra el diálogo «Terminar conversación» (CMP-06, RF-04).
 *
 * @param estado         qué ofrece el diálogo
 * @param resumen        resumen propuesto, solo en {@link Estado#RESUMEN}
 * @param mensaje        motivo para el operador, solo en {@link Estado#ERROR}
 * @param puedeReintentar si se ofrece volver a pedir el resumen
 */
public record VistaCierreConversacion(Estado estado, @Nullable String resumen, @Nullable String mensaje, boolean puedeReintentar) {

    public enum Estado {
        /** Con cliente: guardar el resumen, terminar sin guardar o seguir. */
        RESUMEN,
        /** Consulta general: solo se confirma el cierre, sin resumen ni modelo. */
        GENERAL,
        /** No hay resumen que guardar: reintentar, terminar sin guardar o seguir. */
        ERROR
    }

    public static VistaCierreConversacion desde(CierrePendiente pendiente) {
        return pendiente.esConsultaGeneral()
                ? new VistaCierreConversacion(Estado.GENERAL, null, null, false)
                : new VistaCierreConversacion(Estado.RESUMEN, pendiente.resumen(), null, false);
    }

    public static VistaCierreConversacion conError(String mensaje, boolean puedeReintentar) {
        return new VistaCierreConversacion(Estado.ERROR, null, mensaje, puedeReintentar);
    }

    public boolean conResumen() {
        return estado == Estado.RESUMEN;
    }

    public boolean esConsultaGeneral() {
        return estado == Estado.GENERAL;
    }

    public boolean conError() {
        return estado == Estado.ERROR;
    }
}
