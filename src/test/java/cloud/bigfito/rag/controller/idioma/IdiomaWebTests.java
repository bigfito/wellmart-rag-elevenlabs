package cloud.bigfito.rag.controller.idioma;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.i18n.IdiomaLocaleResolver;
import cloud.bigfito.rag.controller.acceso.LoginController;
import cloud.bigfito.rag.controller.acceso.OperadorVistaAdvice;
import cloud.bigfito.rag.controller.catalogo.FaqsController;
import cloud.bigfito.rag.controller.catalogo.PoliticasController;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.controller.historial.HistorialController;
import cloud.bigfito.rag.controller.pedido.PedidoController;
import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.PaginaPoliticas;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.repository.acceso.OperadorLecturaRepository;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.acceso.OperadorUserDetailsService;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.historial.HistorialService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.Cookie;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import static org.mockito.ArgumentMatchers.any;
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
        MensajesCliente.class,
        FaqsController.class,
        PoliticasController.class,
        HistorialController.class,
        PedidoController.class,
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

    @MockitoBean
    private CatalogoFaqService faqs;

    @MockitoBean
    private CatalogoPoliticaService politicas;

    @MockitoBean
    private HistorialService historial;

    @MockitoBean
    private PedidoService pedidos;

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        Clock reloj(ZoneId zona) {
            return Clock.system(zona);
        }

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
    @ValueSource(strings = {"https://evil.example", "//evil.example", "/\\evil.example", "/home\r\nLocation: https://evil.example"})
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

    @ParameterizedTest
    @WithMockUser
    @CsvSource({
            "/home,Ask the copilot,Consulta al copiloto",
            "/pedidos,Customer orders,Pedidos del cliente",
            "/faqs,Search FAQs,Buscar en FAQs",
            "/politicas,Search policies,Buscar en Políticas",
            "/historial,Identify the customer to view their history.,Identifica al cliente"
    })
    void interfazEnIngles(String ruta, String esperado, String residual) throws Exception {
        when(faqs.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(new PaginaFaqs(List.of(), 87, 1, 25)));
        when(politicas.consultar(any())).thenReturn(CatalogoPoliticaService.Resultado.catalogo(
                new PaginaPoliticas(List.of(), 55, 1, 25)));
        Document pagina = renderizar(get(ruta).header(HttpHeaders.ACCEPT_LANGUAGE, "en-US"));
        comprobarIngles(pagina);
        assertThat(pagina.text() + pagina.select("[role=search]").attr("aria-label")).contains(esperado, "Orders", "Policies", "Sign out").doesNotContain(residual);
    }

    @Test
    void loginLocalizaCredencialesYDiccionario() throws Exception {
        Document pagina = renderizar(get("/login").param("error", "").cookie(new Cookie("wellmart_lang", "en")));
        comprobarIngles(pagina);
        assertThat(pagina.text()).contains("Operator sign-in", "Incorrect credentials.", "Username", "Password")
                .doesNotContain("Acceso de operadores", "Credenciales incorrectas");
        assertThat(pagina.select("script[src=/js/i18n/en.js]")).hasSize(1);
        var js = mockMvc.perform(get("/js/i18n/en.js")).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(js.getContentAsString(StandardCharsets.UTF_8))
                .contains("Show password", "Checking credentials…").doesNotContain("Mostrar contraseña");
    }

    @ParameterizedTest
    @ValueSource(ints = {404, 500})
    void errorEnIngles(int estado) throws Exception {
        var respuesta = mockMvc.perform(get("/error").header(HttpHeaders.ACCEPT_LANGUAGE, "en-US")
                        .header(HttpHeaders.ACCEPT, "text/html")
                        .with(request -> {
                            request.setDispatcherType(jakarta.servlet.DispatcherType.ERROR);
                            return request;
                        })
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, estado))
                .andExpect(status().is(estado)).andReturn().getResponse();
        Document pagina = Jsoup.parse(respuesta.getContentAsString(StandardCharsets.UTF_8));
        comprobarIngles(pagina);
        assertThat(pagina.text()).contains("Something went wrong").doesNotContain("Ocurrió un problema");
    }

    private static void comprobarIngles(Document pagina) {
        assertThat(pagina.expectFirst("html").attr("lang")).isEqualTo("en");
        assertThat(pagina.outerHtml()).doesNotContain("??", "Cerrar sesión", "Saltar al contenido",
                "Navegación principal", "Cambiar a inglés", "Iniciar sesión", "Mostrar contraseña");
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
