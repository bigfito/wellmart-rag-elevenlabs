package cloud.bigfito.rag.model.memoriacliente;

import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * Lo que el copiloto propone recordar de un cliente, ya validado por la aplicación (RF-04).
 * Se guarda en el evento de la respuesta como {@code metadata.memory_proposal} con sus campos
 * {@code key} y {@code content}, usando exclusivamente la frase fija de la opción elegida.
 *
 * @param clave     clave de la lista cerrada
 * @param contenido frase fija definida por la aplicación para una opción válida de {@code clave}
 */
public record PropuestaMemoria(ClaveMemoria clave, String contenido) {

    public PropuestaMemoria {
        Objects.requireNonNull(clave, "La clave de la propuesta no puede ser nula.");
        if (!clave.admiteFrase(contenido)) {
            throw new IllegalArgumentException(
                    "El contenido no corresponde a ninguna frase fija permitida de " + clave.codigo());
        }
    }

    /** Construye la propuesta con la frase fija de la opción indicada, o vacío si la opción no existe. */
    public static Optional<PropuestaMemoria> desdeOpcion(ClaveMemoria clave, @Nullable String opcion) {
        if (clave == null) {
            return Optional.empty();
        }
        return clave.fraseDeOpcion(opcion).map(frase -> new PropuestaMemoria(clave, frase));
    }
}
