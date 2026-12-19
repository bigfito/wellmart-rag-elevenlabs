package cloud.bigfito.rag.model.memoriacliente;

import java.util.Locale;
import java.util.Optional;

/**
 * Decisión del operador sobre una propuesta de memoria, con el valor exacto de
 * {@code payload.decision} del evento {@code MEMORY_REVIEWED} (RF-04).
 */
public enum DecisionMemoria {

    APROBADA("approved"),
    DESCARTADA("discarded");

    private final String codigo;

    DecisionMemoria(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    /** Convierte el valor que envía el navegador o el guardado en MongoDB. */
    public static Optional<DecisionMemoria> desdeCodigo(String codigo) {
        if (codigo == null) {
            return Optional.empty();
        }
        String limpio = codigo.trim().toLowerCase(Locale.ROOT);
        for (DecisionMemoria decision : values()) {
            if (decision.codigo.equals(limpio)) {
                return Optional.of(decision);
            }
        }
        return Optional.empty();
    }
}
