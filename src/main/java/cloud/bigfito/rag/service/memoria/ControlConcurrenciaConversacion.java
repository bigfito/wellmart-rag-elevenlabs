package cloud.bigfito.rag.service.memoria;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import cloud.bigfito.rag.model.memoria.ExcepcionTurnoEnCurso;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * Control en memoria de la instancia única que garantiza un solo turno en ejecución a la vez
 * por conversación activa (RF-03 y RF-36).
 */
@Component
public class ControlConcurrenciaConversacion {

    private final Set<String> conversacionesEnCurso = ConcurrentHashMap.newKeySet();

    /**
     * Intenta adquirir el turno exclusivo de {@code conversacionId}.
     *
     * @return {@code true} si quedó reservado; {@code false} si ya hay un turno en curso
     */
    public boolean intentarAdquirir(String conversacionId) {
        Assert.hasText(conversacionId, "conversacionId no puede estar vacío");
        return conversacionesEnCurso.add(conversacionId);
    }

    /**
     * Adquiere el turno exclusivo o lanza {@link ExcepcionTurnoEnCurso} para responder HTTP 409.
     */
    public void adquirirOFallar(String conversacionId) {
        if (!intentarAdquirir(conversacionId)) {
            throw new ExcepcionTurnoEnCurso(conversacionId);
        }
    }

    /** Libera la reserva del turno activo de {@code conversacionId}. */
    public void liberar(String conversacionId) {
        if (conversacionId != null && !conversacionId.isBlank()) {
            conversacionesEnCurso.remove(conversacionId);
        }
    }

    /** Indica si actualmente hay un turno ejecutándose sobre {@code conversacionId}. */
    public boolean estaEnCurso(String conversacionId) {
        return conversacionId != null && conversacionesEnCurso.contains(conversacionId);
    }
}
