package cloud.bigfito.rag.model.acceso;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reglas únicas de normalización y validación de operadores conforme al contrato
 * documental de la colección {@code usuario} (RF-29 y RF-38).
 */
public final class NormalizadorOperador {

    /**
     * Patrón oficial del validador de MongoDB ({@code 08-operadores-coleccion-e-indices.js}):
     * de 3 a 64 caracteres en minúsculas, números, punto, guion o guion bajo, iniciando
     * con letra o número y terminando exactamente al final de la cadena ({@code \z}).
     */
    public static final Pattern PATRON_USERNAME =
            Pattern.compile("^[a-z0-9][a-z0-9._-]{2,63}\\z");

    /** Patrón oficial de {@code passwordHash} con BCrypt factor de costo 12. */
    public static final Pattern PATRON_HASH_BCRYPT_12 =
            Pattern.compile("^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}\\z");

    public static final int LONGITUD_MINIMA_CONTRASENA_CARACTERES = 12;
    public static final int LONGITUD_MAXIMA_CONTRASENA_BYTES_UTF8 = 72;

    private NormalizadorOperador() {
    }

    /**
     * Quita espacios en los extremos y convierte a minúsculas sin depender de la configuración regional.
     */
    public static String normalizarUsername(String username) {
        if (username == null) {
            return "";
        }
        return username.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Comprueba si un nombre de usuario ya normalizado cumple el patrón del modelo {@code usuario}.
     */
    public static boolean esUsernameValido(String usernameNormalizado) {
        return usernameNormalizado != null && PATRON_USERNAME.matcher(usernameNormalizado).matches();
    }

    /**
     * Normaliza el nombre visible del operador eliminando espacios sobrantes en los extremos.
     */
    public static String normalizarDisplayName(String displayName) {
        if (displayName == null) {
            return "";
        }
        return displayName.trim();
    }

    /**
     * Calcula la longitud exacta en bytes UTF-8 de una contraseña para prevenir el truncamiento
     * silencioso de BCrypt a partir de 72 bytes (RF-38).
     */
    public static int longitudBytesUtf8(String texto) {
        if (texto == null) {
            return 0;
        }
        return texto.getBytes(StandardCharsets.UTF_8).length;
    }

    /**
     * Obtiene hasta dos iniciales en mayúsculas a partir del nombre visible del operador
     * (por ejemplo, {@code "María López"} produce {@code "ML"}).
     */
    public static String calcularIniciales(String displayName, String usernameRespaldo) {
        String fuente = (displayName != null && !displayName.isBlank())
                ? displayName.trim()
                : normalizarUsername(usernameRespaldo);
        if (fuente.isEmpty()) {
            return "OP";
        }

        String[] partes = fuente.split("[\\s._-]+");
        StringBuilder iniciales = new StringBuilder(2);
        for (String parte : partes) {
            if (!parte.isEmpty()) {
                int codePoint = parte.codePointAt(0);
                iniciales.appendCodePoint(Character.toUpperCase(codePoint));
                if (iniciales.length() >= 2) {
                    break;
                }
            }
        }
        return iniciales.isEmpty() ? "OP" : iniciales.toString();
    }
}
