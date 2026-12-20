package cloud.bigfito.rag.controller.idioma;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.Optional;

import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.i18n.IdiomaLocaleResolver;
import cloud.bigfito.rag.controller.acceso.LoginController;
import cloud.bigfito.rag.controller.acceso.OperadorVistaAdvice;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.repository.acceso.OperadorLecturaRepository;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.acceso.OperadorUserDetailsService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import jakarta.servlet.http.Cookie;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({
        LoginController.class,
        ConversacionController.class,
        IdiomaController.class,
        IdiomaVistaAdvice.class,
        OperadorVistaAdvice.class
})
@Import({
        SeguridadConfig.class,
        IdiomaConfig.class,
        PresentadorEstados.class,
        OperadorUserDetailsService.class,
        OperadorAutenticadoService.class
})
class IdiomaWebTests {

    private static final String USUARIO = "maria.lopez";
    private static final String CLAVE_PRUEBA = "Clave-E1-Prueba!";
    private static final String CONVERSACION = "conversacion-e1-activa";
    private static final long CLIENTE = 42L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private OperadorLecturaRepository operadorLecturaRepository;

    @MockitoBean
    private CopilotoService copilotoService;

    @MockitoBean
    private ClienteService clienteService;

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Mexico_City");
        }
    }

    @Test
    void sinCookieNiAcceptLanguageResuelveEspanolYSelectorPublicoEsAccesible() throws Exception {
        Document login = renderizar(get("/login"));

        assertThat(login.selectFirst("html").attr("lang")).isEqualTo("es");
        var selector = login.selectFirst(".home-topbar form.selector-idioma[action=/idioma][method=post]");
        assertThat(selector).isNotNull();
        assertThat(selector.attr("aria-label")).isEqualTo("Idioma");
        assertThat(selector.selectFirst("input[name=redirect]").attr("value")).isEqualTo("/login");
        assertThat(selector.select("input[name=_csrf]")).hasSize(1);
        assertThat(selector.selectFirst("button[type=submit][name=lang][value=es]").attr("aria-pressed"))
                .isEqualTo("true");
        assertThat(selector.selectFirst("button[type=submit][name=lang][value=en]").attr("aria-pressed"))
                .isEqualTo("false");
    }

    @Test
    void sinCookieConInglesEstadounidenseResuelveIngles() throws Exception {
        Document login = renderizar(get("/login").header(HttpHeaders.ACCEPT_LANGUAGE, "en-US"));

        assertThat(login.selectFirst("html").attr("lang")).isEqualTo("en");
        assertThat(login.selectFirst(".selector-idioma").attr("aria-label")).isEqualTo("Language");
        assertThat(login.selectFirst("button[value=en]").attr("aria-pressed")).isEqualTo("true");
    }

    @Test
    void sinCookieConFrancesResuelveEspanol() throws Exception {
        Document login = renderizar(get("/login").header(HttpHeaders.ACCEPT_LANGUAGE, "fr-FR"));

        assertThat(login.selectFirst("html").attr("lang")).isEqualTo("es");
    }

    @Test
    void postConCsrfEscribeCookiePersistenteRedirigeYCookiePrevaleceSobreCabecera() throws Exception {
        MvcResult resultado = mockMvc.perform(post("/idioma")
                        .with(csrf())
                        .param("lang", "en")
                        .param("redirect", "/pedidos?estado=enviada"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/pedidos?estado=enviada"))
                .andReturn();

        assertThat(resultado.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .contains("wellmart_lang=en", "Max-Age=2592000", "Path=/")
                .containsIgnoringCase("HttpOnly")
                .containsIgnoringCase("SameSite=Lax")
                .doesNotContain("Secure");

        Document login = renderizar(get("/login")
                .cookie(new Cookie(IdiomaLocaleResolver.NOMBRE_COOKIE, "en"))
                .header(HttpHeaders.ACCEPT_LANGUAGE, "es-MX"));
        assertThat(login.selectFirst("html").attr("lang")).isEqualTo("en");
    }

    @Test
    void postIdiomaAnonimoDesdeLoginFuncionaSinAutenticacion() throws Exception {
        mockMvc.perform(post("/idioma")
                        .with(csrf())
                        .param("lang", "es")
                        .param("redirect", "/login"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/login"))
                .andExpect(unauthenticated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://evil.example", "//evil.example"})
    void openRedirectSeIgnoraYUsaLoginParaAnonimo(String destinoExterno) throws Exception {
        mockMvc.perform(post("/idioma")
                        .with(csrf())
                        .param("lang", "en")
                        .param("redirect", destinoExterno))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/login"))
                .andExpect(unauthenticated());
    }

    @Test
    @WithMockUser(username = USUARIO)
    void openRedirectSeIgnoraYUsaHomeParaAutenticado() throws Exception {
        mockMvc.perform(post("/idioma")
                        .with(csrf())
                        .param("lang", "en")
                        .param("redirect", "https://evil.example"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/home"))
                .andExpect(authenticated().withUsername(USUARIO));
    }

    @Test
    void postIdiomaSinCsrfEsRechazadoSinEscribirCookie() throws Exception {
        MvcResult resultado = mockMvc.perform(post("/idioma")
                        .param("lang", "en")
                        .param("redirect", "/login"))
                .andExpect(status().isForbidden())
                .andReturn();

        assertThat(resultado.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .noneMatch(valor -> valor.startsWith(IdiomaLocaleResolver.NOMBRE_COOKIE + "="));
    }

    @Test
    void langInvalidoVuelveAEspanol() throws Exception {
        MvcResult resultado = mockMvc.perform(post("/idioma")
                        .with(csrf())
                        .param("lang", "EN")
                        .param("redirect", "/login"))
                .andExpect(status().isSeeOther())
                .andReturn();

        assertThat(resultado.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .contains("wellmart_lang=es");
    }

    @Test
    @WithMockUser(username = USUARIO)
    void selectorPrivadoComparteCarrilYTopbarSinReemplazarControlesExistentes() throws Exception {
        Document home = renderizar(get("/home").queryParam("conversacionId", CONVERSACION));

        assertThat(home.selectFirst("html").attr("lang")).isEqualTo("es");
        assertThat(home.select(".carril .app-topbar form.selector-idioma")).hasSize(1);
        assertThat(home.select(".carril .app-nav a.app-nav-item")).hasSize(5);
        assertThat(home.select(".carril .brand")).hasSize(1);
        assertThat(home.select(".carril .cuenta")).hasSize(1);
        assertThat(home.selectFirst(".selector-idioma input[name=redirect]").attr("value"))
                .isEqualTo("/home?conversacionId=" + CONVERSACION);
        assertThat(home.select(".selector-idioma button[type=submit]")).hasSize(2);
    }

    @Test
    void alternarInglesYEspanolConservaOperadorConversacionYClienteEnLaMismaSesion() throws Exception {
        when(operadorLecturaRepository.buscarPorUsername(USUARIO)).thenReturn(Optional.of(
                new OperadorRegistrado(USUARIO, passwordEncoder.encode(CLAVE_PRUEBA), "María López")
        ));
        when(clienteService.revalidar(CLIENTE)).thenReturn(Optional.of(
                new ClientePerfil(CLIENTE, "Ana", "Solís", "ana@correo.demo", "+525500010001", 3)
        ));

        MvcResult login = mockMvc.perform(formLogin("/login").user(USUARIO).password(CLAVE_PRUEBA))
                .andExpect(authenticated().withUsername(USUARIO))
                .andExpect(redirectedUrl("/home"))
                .andReturn();
        MockHttpSession sesion = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(sesion).isNotNull();
        sesion.setAttribute(ConversacionController.CONVERSACION_SESION, CONVERSACION);
        sesion.setAttribute(ClienteController.CLIENTE_SESION, CLIENTE);

        mockMvc.perform(post("/idioma").session(sesion)
                        .with(csrf())
                        .param("lang", "en")
                        .param("redirect", "/home"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/home"))
                .andExpect(authenticated().withUsername(USUARIO));
        comprobarContextoConservado(sesion);

        Document homeEn = renderizar(get("/home").session(sesion)
                .cookie(new Cookie(IdiomaLocaleResolver.NOMBRE_COOKIE, "en"))
                .header(HttpHeaders.ACCEPT_LANGUAGE, "es-MX"));
        assertThat(homeEn.selectFirst("html").attr("lang")).isEqualTo("en");
        assertThat(homeEn.text()).contains("María López", "Ana Solís");
        comprobarContextoConservado(sesion);

        mockMvc.perform(post("/idioma").session(sesion)
                        .with(csrf())
                        .param("lang", "es")
                        .param("redirect", "/home"))
                .andExpect(status().isSeeOther())
                .andExpect(authenticated().withUsername(USUARIO));
        comprobarContextoConservado(sesion);

        Document homeEs = renderizar(get("/home").session(sesion)
                .cookie(new Cookie(IdiomaLocaleResolver.NOMBRE_COOKIE, "es")));
        assertThat(homeEs.selectFirst("html").attr("lang")).isEqualTo("es");
        assertThat(homeEs.text()).contains("María López", "Ana Solís");
        comprobarContextoConservado(sesion);
    }

    private Document renderizar(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion)
            throws Exception {
        String html = mockMvc.perform(peticion)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return Jsoup.parse(html);
    }

    private static void comprobarContextoConservado(MockHttpSession sesion) {
        assertThat(sesion.isInvalid()).isFalse();
        assertThat(sesion.getAttribute(ConversacionController.CONVERSACION_SESION)).isEqualTo(CONVERSACION);
        assertThat(sesion.getAttribute(ClienteController.CLIENTE_SESION)).isEqualTo(CLIENTE);
    }
}
