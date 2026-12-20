package cloud.bigfito.rag.model;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

/** Catálogo compartido por Thymeleaf y los modelos de vista, incluso fuera de MVC. */
public final class Mensajes {

    private static final Locale ES = Locale.forLanguageTag("es");
    private static final ResourceBundleMessageSource FUENTE = new ResourceBundleMessageSource();

    static {
        FUENTE.setBasename("messages");
        FUENTE.setDefaultEncoding(StandardCharsets.UTF_8.name());
        FUENTE.setFallbackToSystemLocale(false);
        FUENTE.setDefaultLocale(ES);
    }

    private Mensajes() {
    }

    public static MessageSource fuente() {
        return FUENTE;
    }

    /** Sin petición, la interfaz conserva el español independientemente del sistema operativo. */
    public static Locale idioma() {
        var contexto = LocaleContextHolder.getLocaleContext();
        Locale locale = contexto == null ? null : contexto.getLocale();
        return locale != null && "en".equals(locale.getLanguage()) ? Locale.ENGLISH : ES;
    }

    public static String texto(String clave, Object... argumentos) {
        return FUENTE.getMessage(clave, argumentos, idioma());
    }

    /** Valores históricos de referencia, nunca dependientes del idioma al cargar la clase. */
    public static String es(String clave) {
        return FUENTE.getMessage(clave, null, ES);
    }

    /** Reconoce exclusivamente etiquetas de interfaz presentes en proyecciones de turnos anteriores. */
    public static String etiqueta(String valor, String... claves) {
        if (valor != null) {
            Locale anterior = idioma() == ES ? Locale.ENGLISH : ES;
            for (String clave : claves) {
                if (FUENTE.getMessage(clave, null, anterior).equals(valor)) {
                    return texto(clave);
                }
            }
        }
        return valor;
    }
}
