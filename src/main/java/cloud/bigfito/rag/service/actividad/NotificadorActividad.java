package cloud.bigfito.rag.service.actividad;

/** Aviso de operaciones reales del turno. No conoce SSE ni guarda el flujo. */
public interface NotificadorActividad {

    NotificadorActividad NULO = new NotificadorActividad() { };

    default void pendiente(String tipo, String mensaje) { }

    default void iniciar(String tipo, String mensaje) { }

    default void completar(String tipo, String mensaje) { }

    default void fallar(String tipo, String mensaje) { }

    default void omitir(String tipo, String mensaje) { }

    default boolean cancelado() {
        return false;
    }

    /** Una sola decisión frente a la cancelación: guardar el resultado o no. */
    default boolean aceptarResultado() {
        return !cancelado();
    }

    /** Escribe la marca de la pregunta una sola vez. */
    default void persistirMarca(Runnable accion) {
        accion.run();
    }

    /** El advisor ya guardó la pregunta; la marca no debe repetirla. */
    default void preguntaGuardada(boolean guardada) {
    }

    /** La cancelación ya escribió la pregunta o su marca. */
    default boolean marcaTomada() {
        return false;
    }

    /** La pregunta del advisor y la marca de cancelación no se intercalan. */
    default void enExclusiva(Runnable accion) {
        synchronized (this) {
            accion.run();
        }
    }
}
