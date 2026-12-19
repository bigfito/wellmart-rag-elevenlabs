package cloud.bigfito.rag.model.memoriacliente;

import java.io.Serial;
import java.io.Serializable;

import org.jspecify.annotations.Nullable;

/**
 * Cierre de conversación pendiente de confirmar, guardado en la sesión HTTP del servidor (RF-04).
 * Vale solo para la conversación y el {@code event_version} con que se preparó: si llega otro
 * turno, la versión cambia y el resumen deja de valer.
 *
 * @param conversacionId conversación que se va a terminar
 * @param versionEventos {@code event_version} de la bitácora al preparar el cierre
 * @param resumen        resumen propuesto; {@code null} en una consulta general
 */
public record CierrePendiente(String conversacionId, long versionEventos, @Nullable String resumen)
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Atributo de la sesión HTTP donde vive el cierre pendiente. */
    public static final String ATRIBUTO_SESION = "wellmart.cierrePendiente";

    public boolean esConsultaGeneral() {
        return resumen == null;
    }
}
