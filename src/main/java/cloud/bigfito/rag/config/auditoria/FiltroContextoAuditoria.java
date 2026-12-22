package cloud.bigfito.rag.config.auditoria;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.service.auditoria.MdcAuditoria;
import cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Deja en el {@link MDC} quién hace la petición y sobre qué cliente y conversación (AUD-01).
 *
 * <p>Corre después de Spring Security, cuando la identidad ya se conoce. Solo lee la sesión si
 * existe: nunca crea una. No es un {@code @Component} para que las pruebas {@code @WebMvcTest},
 * que registran todos los filtros detectados, no lo carguen. Lo registra {@link AuditoriaWebConfig}.</p>
 */
public class FiltroContextoAuditoria extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(FiltroContextoAuditoria.class);
    private static final int LONGITUD_REQ_ID = 8;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Map<String, String> previo = MDC.getCopyOfContextMap();
        try {
            poblar(request);
            chain.doFilter(request, response);
        } finally {
            MdcAuditoria.restaurar(previo);
        }
    }

    private static void poblar(HttpServletRequest request) {
        limpiarClaves();
        MDC.put(MdcAuditoria.REQ_ID, UUID.randomUUID().toString().substring(0, LONGITUD_REQ_ID));
        try {
            MdcAuditoria.actualizarOperador(operadorAutenticado());
            HttpSession sesion = request.getSession(false);
            if (sesion == null) {
                return;
            }
            MDC.put(MdcAuditoria.SESSION_HASH, SanitizadorAuditoria.hashSesion(sesion.getId()));
            if (sesion.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long clienteId) {
                MdcAuditoria.actualizarCliente(clienteId);
            }
            if (sesion.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION) instanceof String conversacionId) {
                MdcAuditoria.actualizarConversacion(conversacionId);
            }
        } catch (RuntimeException ex) {
            // Por ejemplo, otra petición cerró la sesión a la vez. La auditoría no interrumpe la atención.
            log.debug("Contexto de auditoría incompleto ({}).", ex.getClass().getSimpleName());
        }
    }

    private static void limpiarClaves() {
        MDC.remove(MdcAuditoria.REQ_ID);
        MDC.remove(MdcAuditoria.OPERADOR);
        MDC.remove(MdcAuditoria.SESSION_HASH);
        MDC.remove(MdcAuditoria.CLIENTE_ID);
        MDC.remove(MdcAuditoria.CONVERSACION_ID);
    }

    private static String operadorAutenticado() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion == null || !autenticacion.isAuthenticated()
                || autenticacion instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return autenticacion.getName();
    }
}
