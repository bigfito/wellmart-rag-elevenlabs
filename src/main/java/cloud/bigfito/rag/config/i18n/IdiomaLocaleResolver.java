package cloud.bigfito.rag.config.i18n;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.util.WebUtils;

/**
 * Resuelve el idioma de Wellmart con prioridad estricta: cookie válida, inglés declarado
 * como primera preferencia en {@code Accept-Language} y español como fallback.
 */
public final class IdiomaLocaleResolver implements LocaleResolver {

    public static final String NOMBRE_COOKIE = "wellmart_lang";
    public static final long MAX_AGE_SEGUNDOS = Duration.ofDays(30).toSeconds();
    public static final Locale ESPANOL = Locale.forLanguageTag("es");

    private final boolean cookieSegura;

    public IdiomaLocaleResolver(boolean cookieSegura) {
        this.cookieSegura = cookieSegura;
    }

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, NOMBRE_COOKIE);
        Locale idiomaCookie = localeDeCookieValida(cookie == null ? null : cookie.getValue());
        if (idiomaCookie != null) {
            return idiomaCookie;
        }
        return resolverAcceptLanguage(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        String idioma = locale != null && "en".equals(locale.getLanguage()) ? "en" : "es";
        ResponseCookie cookie = ResponseCookie.from(NOMBRE_COOKIE, idioma)
                .maxAge(MAX_AGE_SEGUNDOS)
                .path("/")
                .httpOnly(true)
                .secure(cookieSegura)
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /** Normaliza el parámetro web a la lista blanca; cualquier valor inválido selecciona español. */
    public static String normalizarIdioma(String valor) {
        return "en".equals(valor) ? "en" : "es";
    }

    private static Locale localeDeCookieValida(String valor) {
        if ("en".equals(valor)) {
            return Locale.ENGLISH;
        }
        if ("es".equals(valor)) {
            return ESPANOL;
        }
        return null;
    }

    private static Locale resolverAcceptLanguage(String cabecera) {
        if (cabecera == null || cabecera.isBlank()) {
            return ESPANOL;
        }
        try {
            List<Locale.LanguageRange> preferencias = Locale.LanguageRange.parse(cabecera);
            return preferencias.stream()
                    .filter(preferencia -> preferencia.getWeight() > 0)
                    .findFirst()
                    .map(Locale.LanguageRange::getRange)
                    .map(IdiomaLocaleResolver::esIngles)
                    .orElse(false) ? Locale.ENGLISH : ESPANOL;
        } catch (IllegalArgumentException ex) {
            return ESPANOL;
        }
    }

    private static boolean esIngles(String rango) {
        String normalizado = rango.toLowerCase(Locale.ROOT);
        return normalizado.equals("en") || normalizado.startsWith("en-");
    }
}
