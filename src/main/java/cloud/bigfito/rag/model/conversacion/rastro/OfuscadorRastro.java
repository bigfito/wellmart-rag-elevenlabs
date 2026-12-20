package cloud.bigfito.rag.model.conversacion.rastro;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.Mensajes;

/**
 * Quita del rastro los datos que el operador no debe ver completos (RF-10).
 * El folio queda como {@code WM-••16}. Los teléfonos no se muestran.
 * Se conserva un correo solo si termina exactamente en {@code @wellmart.example}.
 */
public final class OfuscadorRastro {

    private static final Pattern FOLIO = Pattern.compile("WM-(\\d+)(\\d{2})");
    private static final Pattern CORREO = Pattern.compile("[\\w.+-]+@[\\w.-]+\\.[A-Za-z]{2,}");
    private static final Pattern TELEFONO = Pattern.compile("\\+\\d[\\d\\s()-]{7,}\\d");
    /** Grupos de dígitos unidos por espacios, puntos o guiones, con lada opcional entre paréntesis. */
    private static final Pattern GRUPOS_DIGITOS =
            Pattern.compile("(?<![\\w-])(?:\\(\\d{1,3}\\)[ .-]*)?\\d+(?:[ .-]+\\d+)*(?![\\w-])");
    private static final Pattern FECHA = Pattern.compile("^(?:\\d{4}-\\d{2}-\\d{2}|\\d{2}-\\d{2}-\\d{4})");
    private static final Pattern NUMEROS = Pattern.compile("\\d+");
    private static final String DOMINIO_EQUIPO = "@wellmart.example";

    private OfuscadorRastro() {
    }

    public static String limpiar(String texto) {
        if (texto == null || texto.isBlank()) {
            return texto;
        }
        String sinTelefono = TELEFONO.matcher(sinCorreos(texto)).replaceAll(Mensajes.texto("oculto.telefono"));
        return FOLIO.matcher(sinTelefono).replaceAll("WM-••$2");
    }

    /** Oculta teléfonos y correos, salvo los del dominio {@code @wellmart.example}; no toca folios. */
    public static String sinContacto(String texto) {
        if (texto == null || texto.isBlank()) {
            return texto;
        }
        String sinTelefono = TELEFONO.matcher(sinCorreos(texto)).replaceAll(Mensajes.texto("oculto.telefono"));
        return GRUPOS_DIGITOS.matcher(sinTelefono).replaceAll(coincidencia -> ocultarGrupo(coincidencia.group()));
    }

    private static String sinCorreos(String texto) {
        return CORREO.matcher(texto).replaceAll(coincidencia -> {
            String correo = coincidencia.group();
            return correo.endsWith(DOMINIO_EQUIPO) ? correo : Mensajes.texto("oculto.correo");
        });
    }

    private static String ocultarGrupo(String grupo) {
        Matcher fecha = FECHA.matcher(grupo);
        if (fecha.lookingAt()) {
            String resto = grupo.substring(fecha.end());
            int inicioDigitos = 0;
            while (inicioDigitos < resto.length() && !Character.isDigit(resto.charAt(inicioDigitos))) {
                inicioDigitos++;
            }
            return inicioDigitos == resto.length()
                    ? grupo
                    : fecha.group() + resto.substring(0, inicioDigitos) + ocultarGrupo(resto.substring(inicioDigitos));
        }
        long digitos = grupo.chars().filter(Character::isDigit).count();
        if (digitos >= 8 && digitos <= 13) {
            return Mensajes.texto("oculto.telefono");
        }
        if (digitos >= 14 && digitos <= 19) {
            return Mensajes.texto("oculto.numero");
        }
        if (digitos >= 20) {
            // Varios teléfonos seguidos se ocultan por separado; un número corrido de 20 dígitos no es teléfono.
            return NUMEROS.matcher(grupo).replaceAll(numero ->
                    numero.group().length() >= 8 && numero.group().length() <= 13
                            ? Mensajes.texto("oculto.telefono") : numero.group());
        }
        return grupo;
    }
}
