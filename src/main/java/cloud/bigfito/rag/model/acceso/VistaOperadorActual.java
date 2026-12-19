package cloud.bigfito.rag.model.acceso;

/**
 * Datos de presentación del operador autenticado para la barra superior (RF-24 y RF-29).
 *
 * @param username nombre de usuario normalizado
 * @param displayName nombre completo para mostrar en pantalla
 * @param iniciales iniciales en mayúsculas para el avatar tipográfico
 */
public record VistaOperadorActual(
        String username,
        String displayName,
        String iniciales
) {
}
