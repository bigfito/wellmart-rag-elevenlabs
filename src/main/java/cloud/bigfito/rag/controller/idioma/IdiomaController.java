package cloud.bigfito.rag.controller.idioma;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.i18n.IdiomaLocaleResolver;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.LocaleResolver;

/** Cambio de idioma mediante POST + CSRF y patrón Post/Redirect/Get. */
@Controller
public class IdiomaController {

    private static final Logger log = LoggerFactory.getLogger(IdiomaController.class);
    private static final Pattern RUTA_RELATIVA = Pattern.compile("^/(?!/).*");

    private final LocaleResolver localeResolver;
    private final AuditoriaOperativaService auditoria;

    public IdiomaController(LocaleResolver localeResolver) {
        this(localeResolver, new AuditoriaOperativaService());
    }

    @Autowired
    IdiomaController(LocaleResolver localeResolver, ObjectProvider<AuditoriaOperativaService> auditoriaProvider) {
        this(localeResolver, auditoriaProvider.getIfAvailable(AuditoriaOperativaService::new));
    }

    private IdiomaController(LocaleResolver localeResolver, AuditoriaOperativaService auditoria) {
        this.localeResolver = localeResolver;
        this.auditoria = auditoria;
    }

    @PostMapping("/idioma")
    public ResponseEntity<Void> cambiarIdioma(
            @RequestParam(name = "lang", required = false) String lang,
            @RequestParam(name = "redirect", required = false) String redirect,
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) {
        String idioma = IdiomaLocaleResolver.normalizarIdioma(lang);
        localeResolver.setLocale(request, response, Locale.forLanguageTag(idioma));
        auditoria.registrar(EventoAuditoria.IDIOMA_CAMBIADO, ResultadoAuditoria.OK, Map.of("idioma", idioma));
        String destino = esRutaInternaSegura(redirect) ? redirect : destinoPorOmision(authentication);
        log.debug("Idioma de interfaz actualizado a {}", idioma);
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(destino)).build();
    }

    private static boolean esRutaInternaSegura(String destino) {
        if (destino == null || !RUTA_RELATIVA.matcher(destino).matches() || contieneCaracterRiesgoso(destino)) {
            return false;
        }
        try {
            URI uri = URI.create(destino);
            return !uri.isAbsolute() && uri.getScheme() == null && uri.getRawAuthority() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static boolean contieneCaracterRiesgoso(String destino) {
        return destino.chars().anyMatch(caracter -> caracter == '\\' || Character.isISOControl(caracter));
    }

    private static String destinoPorOmision(Authentication authentication) {
        boolean autenticado = authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
        return autenticado ? "/home" : "/login";
    }
}
