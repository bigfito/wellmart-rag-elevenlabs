package cloud.bigfito.rag.model.acceso;

/**
 * Entrada individual leída del archivo JSON externo de alta de operadores (RF-38).
 * <p>
 * {@link #toString()} omite deliberadamente {@code password} para impedir fugas en registros.
 *
 * @param username nombre de usuario del operador
 * @param displayName nombre completo que se muestra en la barra superior
 * @param password contraseña en texto plano proveniente del archivo externo
 */
public record EntradaAltaOperador(
        String username,
        String displayName,
        String password
) {
    @Override
    public String toString() {
        return "EntradaAltaOperador[username=" + username + ", displayName=" + displayName + "]";
    }
}
