package cloud.bigfito.rag.config.acceso;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtro previo a la gestión de sesión que permite abrir {@code GET /login} directamente
 * cuando el navegador conserva una cookie {@code JSESSIONID} caducada o de un arranque anterior
 * (RF-36).
 * <p>
 * Crea de inmediato una sesión HTTP limpia para emitir una cookie nueva y alojar el token CSRF,
 * y presenta la petición como sesión válida ante {@code SessionManagementFilter} para que el
 * aviso {@code /login?expired} aparezca únicamente cuando una ruta protegida detectó la expiración.
 */
public class FiltroSesionLimpiaEnLogin extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String metodo = request.getMethod();
        if (!"GET".equalsIgnoreCase(metodo) && !"HEAD".equalsIgnoreCase(metodo)) {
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
        if (request.getRequestedSessionId() != null && !request.isRequestedSessionIdValid()) {
            HttpSession nuevaSesion = request.getSession(true);
            String nuevoId = nuevaSesion.getId();
            HttpServletRequest peticionConSesionRenovada = new HttpServletRequestWrapper(request) {
                @Override
                public String getRequestedSessionId() {
                    return nuevoId;
                }

                @Override
                public boolean isRequestedSessionIdValid() {
                    return true;
                }
            };
            filterChain.doFilter(peticionConSesionRenovada, response);
            return;
        }

        // Asegura que GET /login disponga siempre de una sesión activa para su token CSRF.
        request.getSession(true);
        filterChain.doFilter(request, response);
    }
}
