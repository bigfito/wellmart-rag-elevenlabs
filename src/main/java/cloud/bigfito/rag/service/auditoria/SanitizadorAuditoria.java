package cloud.bigfito.rag.service.auditoria;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Convierte valores en texto apto para una línea {@code clave=valor} y descarta datos personales,
 * secretos e intentos de inyección de líneas (AUD-08).
 *
 * <p>Reconoce patrones, no significados: un nombre propio suelto no se puede distinguir de otro
 * texto. Quien registra un evento debe pasar identificadores y códigos, nunca texto libre.</p>
 */
public final class SanitizadorAuditoria {

    public static final String SIN_VALOR = "-";
    public static final String REDACTADO = "[REDACTADO]";
    public static final int LONGITUD_MAXIMA = 64;

    private static final int LONGITUD_HASH = 12;

    /** Palabras que delatan contenido prohibido, en minúsculas y sin separadores. */
    private static final List<String> PROHIBIDAS = List.of(
            "email", "correo", "telefono", "nombre", "apellido", "password", "consulta", "respuesta",
            "token", "secret", "apikey", "signedurl", "audio", "cookie", "prompt", "content");

    private static final Pattern CLAVE = Pattern.compile("[a-z][a-zA-Z0-9_]{0,31}");

    /** Caracteres invisibles que podrían partir un patrón para ocultarlo. */
    private static final Pattern INVISIBLES = Pattern.compile("\\p{Cf}+");
    private static final Pattern CONTROL = Pattern.compile("[\\p{C}\\p{Z}\\s]+");
    /** Separadores y comillas: sin ellos, un valor nunca puede parecer otra pareja clave=valor. */
    private static final Pattern AMBIGUOS = Pattern.compile("[\\s\"'`=\\\\]+");

    private static final Pattern SECRETO = Pattern.compile(
            "@|%40|bearer\\s|(?<![a-z0-9])sk[-_]|xi-api-key|mongodb(?:\\+srv)?://|jsessionid|\\beyj[a-z0-9_-]{10,}");
    /** Una clave prohibida seguida de su valor, por ejemplo {@code access_token=...} o {@code "correo": ...}. */
    private static final Pattern CLAVE_CON_VALOR = Pattern.compile(
            "(?:email|correo|tel[eé]fono|nombre|apellido|password|consulta|respuesta|token|secret|api[-_ ]?key"
                    + "|signed[-_ ]?url|audio|cookie|prompt|content)[\\p{L}\\p{N}_-]*[\"']?\\s*[:=]");
    /** Nueve dígitos o más, con separadores habituales: teléfonos y tarjetas. */
    private static final Pattern NUMERO_LARGO = Pattern.compile("\\p{Nd}(?:[ .()+/_-]{0,3}\\p{Nd}){8,}");
    /** UUID y ObjectId: pueden contener muchos dígitos seguidos sin ser un teléfono. */
    private static final Pattern IDENTIFICADOR_TECNICO = Pattern.compile(
            "(?<![0-9a-z])(?:[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}|(?=[0-9]*[a-f])[0-9a-f]{24})(?![0-9a-z])");

    private static final Pattern IPV4 = Pattern.compile(
            "(?:(?:25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)(?:\\.(?!$)|$)){4}");
    private static final Pattern IPV6 = Pattern.compile("(?=.*:)[0-9a-fA-F:.]{2,45}");

    private SanitizadorAuditoria() {
    }

    /**
     * Devuelve el valor en una sola palabra de hasta {@value #LONGITUD_MAXIMA} caracteres,
     * {@code "-"} si está vacío o {@code "[REDACTADO]"} si parece un dato personal o un secreto.
     * Aplicarlo dos veces da el mismo resultado.
     */
    public static String limpiarValor(@Nullable Object valor) {
        String original = valor == null ? null : valor.toString();
        if (original == null) {
            return SIN_VALOR;
        }
        String sinInvisibles = INVISIBLES.matcher(original).replaceAll("");
        String texto = CONTROL.matcher(sinInvisibles).replaceAll(" ").strip();
        if (texto.isEmpty()) {
            return SIN_VALOR;
        }
        if (REDACTADO.equals(texto)) {
            return REDACTADO;
        }
        // Se busca antes de truncar. También sin los caracteres de control, por si parten el patrón.
        String unido = CONTROL.matcher(sinInvisibles).replaceAll("");
        if (esSensible(texto) || esSensible(unido)) {
            return REDACTADO;
        }
        return truncar(AMBIGUOS.matcher(texto).replaceAll("_"));
    }

    /**
     * Indica si la clave puede usarse en la bitácora. Rechaza también las claves compuestas con una
     * palabra prohibida, como {@code nombreCliente} o {@code accessToken}.
     */
    public static boolean validarClave(@Nullable String clave) {
        if (clave == null || !CLAVE.matcher(clave).matches()) {
            return false;
        }
        String unida = clave.replace("_", "").toLowerCase(Locale.ROOT);
        return PROHIBIDAS.stream().noneMatch(unida::contains);
    }

    /** Huella corta de la sesión. El identificador real nunca llega a la bitácora. */
    public static String hashSesion(@Nullable String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return SIN_VALOR;
        }
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen).substring(0, LONGITUD_HASH);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("La JVM no ofrece SHA-256.", ex);
        }
    }

    /**
     * Devuelve la dirección si es una IPv4 o IPv6 válida, sin caracteres de control, o {@code "-"}.
     * No la recorta: el contrato de E1 pide la dirección válida. No consulta el DNS.
     */
    public static String ofuscarIp(@Nullable String ip) {
        if (ip == null) {
            return SIN_VALOR;
        }
        String limpia = CONTROL.matcher(ip).replaceAll(" ").strip();
        return esIp(limpia) ? limpia : SIN_VALOR;
    }

    private static boolean esSensible(String texto) {
        String comparable = Normalizer.normalize(texto, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        if (SECRETO.matcher(comparable).find() || CLAVE_CON_VALOR.matcher(comparable).find()) {
            return true;
        }
        return !esIp(texto)
                && NUMERO_LARGO.matcher(IDENTIFICADOR_TECNICO.matcher(comparable).replaceAll("#")).find();
    }

    private static boolean esIp(String texto) {
        if (IPV4.matcher(texto).matches()) {
            return true;
        }
        if (!IPV6.matcher(texto).matches()) {
            return false;
        }
        try {
            InetAddress.ofLiteral(texto);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static String truncar(String texto) {
        if (texto.length() <= LONGITUD_MAXIMA) {
            return texto;
        }
        // No separa un par sustituto.
        int fin = Character.isHighSurrogate(texto.charAt(LONGITUD_MAXIMA - 1)) ? LONGITUD_MAXIMA - 1 : LONGITUD_MAXIMA;
        return texto.substring(0, fin);
    }
}
