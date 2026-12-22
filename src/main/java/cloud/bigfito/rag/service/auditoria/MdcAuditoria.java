package cloud.bigfito.rag.service.auditoria;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;

/** Claves de correlación en el {@link MDC} y su traspaso a otros hilos (AUD-01). */
public final class MdcAuditoria {

    public static final String REQ_ID = "reqId";
    public static final String OPERADOR = "operador";
    public static final String SESSION_HASH = "sessionHash";
    public static final String CLIENTE_ID = "clienteId";
    public static final String CONVERSACION_ID = "conversacionId";

    private MdcAuditoria() {
    }

    /**
     * Captura ahora el contexto del hilo que llama y lo aplica mientras corre la tarea.
     * Al terminar, también si falla, el hilo recupera el contexto que tenía.
     */
    public static Runnable envolver(Runnable tarea) {
        Objects.requireNonNull(tarea, "tarea");
        Map<String, String> capturado = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previo = MDC.getCopyOfContextMap();
            restaurar(capturado);
            try {
                tarea.run();
            } finally {
                restaurar(previo);
            }
        };
    }

    /** Igual que {@link #envolver(Runnable)}, para tareas que devuelven un valor. */
    public static <T> Supplier<T> envolver(Supplier<T> tarea) {
        Objects.requireNonNull(tarea, "tarea");
        Map<String, String> capturado = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previo = MDC.getCopyOfContextMap();
            restaurar(capturado);
            try {
                return tarea.get();
            } finally {
                restaurar(previo);
            }
        };
    }

    /** Sustituye todo el contexto del hilo. Un mapa nulo lo deja vacío. */
    public static void restaurar(@Nullable Map<String, String> contexto) {
        if (contexto == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(contexto);
        }
    }

    public static void actualizarOperador(@Nullable String operador) {
        actualizar(OPERADOR, operador);
    }

    public static void actualizarCliente(@Nullable Long clienteId) {
        actualizar(CLIENTE_ID, clienteId);
    }

    public static void actualizarConversacion(@Nullable String conversacionId) {
        actualizar(CONVERSACION_ID, conversacionId);
    }

    private static void actualizar(String clave, @Nullable Object valor) {
        String limpio = SanitizadorAuditoria.limpiarValor(valor);
        if (SanitizadorAuditoria.SIN_VALOR.equals(limpio)) {
            MDC.remove(clave);
        } else {
            MDC.put(clave, limpio);
        }
    }
}
