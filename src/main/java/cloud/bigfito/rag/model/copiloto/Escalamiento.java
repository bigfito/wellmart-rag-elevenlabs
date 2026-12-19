package cloud.bigfito.rag.model.copiloto;

import org.jspecify.annotations.Nullable;

/**
 * Decisión de remitir el turno a un equipo (RF-21). El destino solo se llena cuando la sección
 * que lo documenta está vigente y su texto contiene el equipo y el correo; si no, el turno se
 * escala sin destino.
 *
 * @param motivo  frase fija del motivo del escalamiento
 * @param equipo  equipo destino verificado, o {@code null} si no hay destino
 * @param correo  correo del equipo destino, o {@code null} si no hay destino
 * @param seccion sección vigente que documenta el destino, o {@code null} si no hay destino
 */
public record Escalamiento(
        String motivo,
        @Nullable String equipo,
        @Nullable String correo,
        @Nullable String seccion
) {

    /** Canal visible para el operador, o {@code null} si no hay destino verificado. */
    public @Nullable String canal() {
        if (equipo == null || correo == null) {
            return null;
        }
        return equipo + " (" + correo + ")";
    }
}