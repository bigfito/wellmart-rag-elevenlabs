package cloud.bigfito.rag.model.acceso;

/**
 * Representación de un documento de la colección {@code usuario} en MongoDB (RF-29 y RF-38).
 * <p>
 * {@link #toString()} omite {@code passwordHash} para evitar que un hash llegue a los registros.
 *
 * @param username nombre de usuario normalizado (minúsculas, sin espacios)
 * @param passwordHash hash BCrypt de costo 12 sin prefijo {@code {bcrypt}}
 * @param displayName nombre visible en la interfaz
 */
public record OperadorRegistrado(
        String username,
        String passwordHash,
        String displayName
) {
    @Override
    public String toString() {
        return "OperadorRegistrado[username=" + username + ", displayName=" + displayName + "]";
    }
}
