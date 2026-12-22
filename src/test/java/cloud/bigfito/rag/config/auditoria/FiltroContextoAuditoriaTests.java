package cloud.bigfito.rag.config.auditoria;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FiltroContextoAuditoriaTests {

    private final FiltroContextoAuditoria filtro = new FiltroContextoAuditoria();
    private final Map<String, String> visto = new HashMap<>();
    private final FilterChain cadena = (peticion, respuesta) -> visto.putAll(MDC.getCopyOfContextMap());

    @BeforeEach
    @AfterEach
    void limpiar() {
        MDC.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void unaSesionAutenticadaAportaTodoElContexto() throws Exception {
        autenticar(UsernamePasswordAuthenticationToken.authenticated("maria.lopez", null, List.of()));
        MockHttpSession sesion = new MockHttpSession(null, "SESION-REAL-1234567890");
        sesion.setAttribute("wellmart.clienteId", 2L);
        sesion.setAttribute("wellmart.conversacionId", "conv-123");

        filtro.doFilter(peticion(sesion), new MockHttpServletResponse(), cadena);

        assertThat(visto).containsOnlyKeys("reqId", "operador", "sessionHash", "clienteId", "conversacionId")
                .containsEntry("operador", "maria.lopez").containsEntry("clienteId", "2")
                .containsEntry("conversacionId", "conv-123")
                .containsEntry("sessionHash", SanitizadorAuditoria.hashSesion("SESION-REAL-1234567890"));
        assertThat(visto.get("reqId")).matches("[0-9a-f]{8}");
        assertThat(visto.values()).noneMatch(valor -> valor.contains("SESION-REAL"));
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void unaPeticionAnonimaNoCreaSesion() throws Exception {
        autenticar(new AnonymousAuthenticationToken("clave", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        MockHttpServletRequest peticion = peticion(null);

        filtro.doFilter(peticion, new MockHttpServletResponse(), cadena);

        assertThat(peticion.getSession(false)).isNull();
        assertThat(visto).containsOnlyKeys("reqId");
    }

    @Test
    void cadaPeticionTieneSuIdentificadorYNoHeredaDatosDelHilo() throws Exception {
        MDC.put("operador", "anterior");
        MDC.put("ajeno", "previo");

        filtro.doFilter(peticion(null), new MockHttpServletResponse(), cadena);
        String primero = visto.get("reqId");
        assertThat(visto).doesNotContainKey("operador");
        filtro.doFilter(peticion(null), new MockHttpServletResponse(), cadena);

        assertThat(visto.get("reqId")).isNotEqualTo(primero);
        assertThat(MDC.getCopyOfContextMap()).containsOnly(Map.entry("operador", "anterior"), Map.entry("ajeno", "previo"));
    }

    @Test
    void limpiaElContextoAunqueLaPeticionFalle() {
        FilterChain fallida = (peticion, respuesta) -> {
            MDC.put("clienteId", "9");
            throw new ServletException("fallo");
        };

        assertThatThrownBy(() -> filtro.doFilter(peticion(null), new MockHttpServletResponse(), fallida))
                .isInstanceOf(ServletException.class);
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void unaSesionInvalidadaALaVezNoInterrumpeLaPeticion() throws ServletException, IOException {
        MockHttpSession cerrada = new MockHttpSession() {
            @Override
            public Object getAttribute(String nombre) {
                throw new IllegalStateException("Sesión invalidada");
            }
        };

        filtro.doFilter(peticion(cerrada), new MockHttpServletResponse(), cadena);

        assertThat(visto).containsKeys("reqId", "sessionHash").doesNotContainKey("clienteId");
    }

    @Test
    void ignoraAtributosDeSesionConOtroTipo() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute("wellmart.clienteId", "ana@correo.demo");
        sesion.setAttribute("wellmart.conversacionId", 5);

        filtro.doFilter(peticion(sesion), new MockHttpServletResponse(), cadena);

        assertThat(visto).containsOnlyKeys("reqId", "sessionHash");
    }

    @Test
    void seRegistraDetrasDeSpringSecurityYNoSeDetectaEnLasPruebasWeb() {
        FilterRegistrationBean<FiltroContextoAuditoria> registro = new AuditoriaWebConfig().filtroContextoAuditoria();

        assertThat(registro.getOrder()).isEqualTo(Ordered.LOWEST_PRECEDENCE - 10).isGreaterThan(-100);
        assertThat(FiltroContextoAuditoria.class.isAnnotationPresent(Component.class)).isFalse();
    }

    private static MockHttpServletRequest peticion(MockHttpSession sesion) {
        MockHttpServletRequest peticion = new MockHttpServletRequest("GET", "/home");
        if (sesion != null) {
            peticion.setSession(sesion);
        }
        return peticion;
    }

    private static void autenticar(Authentication autenticacion) {
        SecurityContextHolder.getContext().setAuthentication(autenticacion);
    }
}
