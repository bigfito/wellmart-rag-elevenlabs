package cloud.bigfito.rag.config.acceso;

import java.io.IOException;
import java.util.Map;

import cloud.bigfito.rag.service.acceso.ControlIntentosAccesoService;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtro previo a {@code UsernamePasswordAuthenticationFilter} que rechaza de inmediato cualquier
 * intento de inicio de sesión ({@code POST /login}) cuando el {@code username} normalizado o la
 * dirección IP se encuentran bajo bloqueo temporal activo (RF-39), incluso si la contraseña enviada
 * es correcta.
 */
public class FiltroBloqueoIntentosLogin extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(FiltroBloqueoIntentosLogin.class);

    private final ControlIntentosAccesoService controlIntentos;
    private final AuditoriaOperativaService auditoria;
    private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();

    public FiltroBloqueoIntentosLogin(ControlIntentosAccesoService controlIntentos) {
        this(controlIntentos, new AuditoriaOperativaService());
    }

    FiltroBloqueoIntentosLogin(ControlIntentosAccesoService controlIntentos, AuditoriaOperativaService auditoria) {
        this.controlIntentos = controlIntentos;
        this.auditoria = auditoria;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        return !SeguridadConfig.RUTA_LOGIN.equals(servletPath + pathInfo);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String username = request.getParameter("username");
        String ip = request.getRemoteAddr();

        if (controlIntentos.estaBloqueado(username, ip)) {
            String ipValidada = SanitizadorAuditoria.ofuscarIp(ip);
            auditoria.registrarConOperador(username, EventoAuditoria.LOGIN_BLOQUEADO, ResultadoAuditoria.BLOQUEADO,
                    Map.of("ip", ipValidada, "motivo", "bloqueo_vigente"));
            log.warn("Intento de autenticación rechazado por bloqueo temporal vigente (ip={}).", ipValidada);
            redirectStrategy.sendRedirect(request, response, SeguridadConfig.RUTA_LOGIN_BLOQUEADA);
            return;
        }

        filterChain.doFilter(request, response);
    }
}
