package cloud.bigfito.rag.service.actividad;

/** Un notificador por hilo: el turno entero corre en ese hilo por el ThreadLocal de la memoria. */
public final class ActividadTurno {

    private static final ThreadLocal<NotificadorActividad> ACTUAL = new ThreadLocal<>();
    private static final ThreadLocal<String> TURNO = new ThreadLocal<>();

    private ActividadTurno() { }

    public static NotificadorActividad actual() {
        NotificadorActividad notificador = ACTUAL.get();
        return notificador == null ? NotificadorActividad.NULO : notificador;
    }

    public static @org.jspecify.annotations.Nullable String identificador() {
        return TURNO.get();
    }

    public static void ejecutar(NotificadorActividad notificador, Runnable trabajo) {
        ejecutar(notificador, null, trabajo);
    }

    public static void ejecutar(NotificadorActividad notificador, @org.jspecify.annotations.Nullable String turnId, Runnable trabajo) {
        NotificadorActividad anterior = ACTUAL.get();
        String turnoAnterior = TURNO.get();
        ACTUAL.set(notificador);
        if (turnId != null) {
            TURNO.set(turnId);
        }
        try {
            trabajo.run();
        } finally {
            if (anterior == null) {
                ACTUAL.remove();
            } else {
                ACTUAL.set(anterior);
            }
            if (turnoAnterior == null) {
                TURNO.remove();
            } else {
                TURNO.set(turnoAnterior);
            }
        }
    }
}
