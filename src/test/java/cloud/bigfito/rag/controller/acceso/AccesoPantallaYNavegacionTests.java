package cloud.bigfito.rag.controller.acceso;

import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import cloud.bigfito.rag.service.cliente.ClienteService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.ZoneId;
import java.util.Optional;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.repository.acceso.OperadorLecturaRepository;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.acceso.OperadorUserDetailsService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de la pantalla de acceso ({@code /login} con estados A, B, D, E, F y G),
 * autenticación con {@code formLogin()}, cierre de sesión ({@code POST /logout}),
 * barra superior con {@code displayName} y navegación de las cuatro áreas (T4: RF-29, RF-37 y RF-24).
 */
@WebMvcTest({LoginController.class, ConversacionController.class, OperadorVistaAdvice.class})
@Import({PresentadorEstados.class, SeguridadConfig.class, OperadorUserDetailsService.class, OperadorAutenticadoService.class})
class AccesoPantallaYNavegacionTests {

    private static final Pattern COLOR_LITERAL_EN_VALOR_CSS =
            Pattern.compile(":\\s*[^;{}]*(#[0-9a-fA-F]{3,8}\\b|rgba?\\()");
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$";
    private static final SecureRandom RANDOM = new SecureRandom();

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
    void pantallaLoginRenderizaEstadosABDEFGYCumpleAccesibilidadYVariablesDeMarca() throws Exception {
        // Estado A: normal, campos accesibles, autocomplete, CSRF único y sin alertas ni CDN
        String htmlNormal = mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lang=\"es\"")))
                .andExpect(content().string(containsString("<label for=\"login-user\">Usuario</label>")))
                .andExpect(content().string(containsString("autocomplete=\"username\"")))
                .andExpect(content().string(containsString("<label for=\"login-password\">Contraseña</label>")))
                .andExpect(content().string(containsString("type=\"password\"")))
                .andExpect(content().string(containsString("autocomplete=\"current-password\"")))
                .andExpect(content().string(containsString("Entrar")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(not(containsString("Credenciales incorrectas."))))
                .andExpect(content().string(not(containsString("Demasiados intentos."))))
                .andExpect(content().string(not(containsString("Cerraste sesión."))))
                .andExpect(content().string(not(containsString("Tu sesión caducó por inactividad."))))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        var acceso = Jsoup.parse(htmlNormal);
        assertThat(acceso.select("head link[rel=stylesheet]").eachAttr("href"))
                .containsExactly("/css/wellmart.css", "/css/base.css", "/css/acceso.css");
        assertThat(acceso.select("a.skip-link[href=#login-form]")).hasSize(1);
        assertThat(acceso.select("#login-form input[name=_csrf]")).hasSize(1);
        assertThat(htmlNormal).doesNotContain("http://").doesNotContain("https://");

        // Estado B: campos incompletos
        mockMvc.perform(get("/login").param("incomplete", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("aria-invalid=\"true\"")))
                .andExpect(content().string(containsString("role=\"alert\"")))
                .andExpect(content().string(containsString("Escribe tu nombre de usuario.")))
                .andExpect(content().string(containsString("Escribe tu contraseña.")));

        // Estado D: credenciales incorrectas (/login?error) con role="alert"
        mockMvc.perform(get("/login").param("error", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"alert-error\"")))
                .andExpect(content().string(containsString("role=\"alert\"")))
                .andExpect(content().string(containsString("Credenciales incorrectas.")))
                .andExpect(content().string(containsString("Revisa tu nombre de usuario y contraseña e inténtalo de nuevo.")))
                .andExpect(content().string(not(containsString("Demasiados intentos."))));

        // Estado E: bloqueo temporal (/login?locked) con role="alert"
        mockMvc.perform(get("/login").param("locked", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"alert-locked\"")))
                .andExpect(content().string(containsString("role=\"alert\"")))
                .andExpect(content().string(containsString("Demasiados intentos.")))
                .andExpect(content().string(containsString("Espera 15 minutos y vuelve a intentarlo.")))
                .andExpect(content().string(not(containsString("Credenciales incorrectas."))));

        // Estado F: sesión cerrada (/login?logout)
        mockMvc.perform(get("/login").param("logout", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"alert-logout\"")))
                .andExpect(content().string(containsString("Cerraste sesión.")));

        // Estado G: sesión caducada (/login?expired)
        mockMvc.perform(get("/login").param("expired", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"alert-expired\"")))
                .andExpect(content().string(containsString("Tu sesión caducó por inactividad.")))
                .andExpect(content().string(not(containsString("Credenciales incorrectas."))));

        // Comprueba que acceso.css usa exclusivamente variables --wm-* sin colores literales
        Path rutaCssAcceso = Path.of("src/main/resources/static/css/acceso.css");
        assertThat(rutaCssAcceso).isRegularFile();
        String cssAcceso = Files.readString(rutaCssAcceso, StandardCharsets.UTF_8);
        assertThat(cssAcceso).contains(".login-card { width: min(100%, 24rem); margin-inline: auto;",
                        "var(--wm-tamano-portada)")
                .containsSubsequence("@media (min-width: 64rem)", ".acceso { grid-template-columns:");
        assertThat(COLOR_LITERAL_EN_VALOR_CSS.matcher(cssAcceso).find())
                .as("acceso.css no debe usar colores hexadecimales ni rgb() fuera de BRANDING.md")
                .isFalse();
    }

    @Test
    void formLoginConDatosCorrectosNormalizaUsuarioRedirigeAHomeYMuestraDisplayNameYNavegacion() throws Exception {
        String claveAleatoria = generarClaveAleatoria(16);
        String hash = passwordEncoder.encode(claveAleatoria);
        when(operadorLecturaRepository.buscarPorUsername(eq("maria.lopez")))
                .thenReturn(Optional.of(new OperadorRegistrado("maria.lopez", hash, "María López")));

        // Login con espacios y mayúsculas: hace una sola consulta por username normalizado y va siempre a /home
        MvcResult loginResult = mockMvc.perform(formLogin("/login")
                        .user("  MARIA.LOPEZ  ")
                        .password(claveAleatoria))
                .andExpect(authenticated().withUsername("maria.lopez"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"))
                .andReturn();

        verify(operadorLecturaRepository, times(1)).buscarPorUsername("maria.lopez");

        MockHttpSession sesionAutenticada = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(sesionAutenticada).isNotNull();

        // /home muestra displayName en barra superior, botón Cerrar sesión y navegación de las 4 áreas (RF-24)
        String htmlHome = mockMvc.perform(get("/home").session(sesionAutenticada))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("María López")))
                .andExpect(content().string(containsString("maria.lopez")))
                .andExpect(content().string(containsString(">ML<")))
                .andExpect(content().string(containsString("Cerrar sesión")))
                .andExpect(content().string(containsString("action=\"/logout\"")))
                .andExpect(content().string(containsString("aria-label=\"Navegación principal\"")))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        var home = Jsoup.parse(htmlHome);
        assertThat(home.select(".carril nav#app-nav a[aria-current=page]").eachAttr("id"))
                .containsExactly("nav-home");
        assertThat(home.select("#nav-toggle[aria-controls=app-nav][aria-expanded=false]")).hasSize(1);
        assertThat(htmlHome)
                .contains("id=\"nav-home\"")
                .contains("aria-current=\"page\"")
                .contains("href=\"/pedidos\"")
                .contains("id=\"nav-faqs\"")
                .contains("href=\"/faqs\"")
                .contains("id=\"nav-policies\"")
                .contains("href=\"/politicas\"")
                .contains("id=\"nav-history\"")
                .contains("href=\"/historial\"")
                .doesNotContain("Historial aún no está disponible en esta fase.")
                .doesNotContain("Fuentes e Historial aún no están disponibles en esta fase.")
                .doesNotContain("http://")
                .doesNotContain("https://");
    }

    @Test
    void contrasenaIncorrectaUsuarioInexistenteODatosVaciosRegresanALoginErrorSinRevelarCualFallo() throws Exception {
        String claveReal = generarClaveAleatoria(16);
        String claveIncorrecta = generarClaveAleatoria(16) + "X";
        when(operadorLecturaRepository.buscarPorUsername(eq("teresa.aguilar")))
                .thenReturn(Optional.of(new OperadorRegistrado(
                        "teresa.aguilar", passwordEncoder.encode(claveReal), "Teresa Aguilar"
                )));
        when(operadorLecturaRepository.buscarPorUsername(eq("operador.inexistente")))
                .thenReturn(Optional.empty());

        // 1. Contraseña incorrecta -> /login?error
        mockMvc.perform(formLogin("/login")
                        .user("teresa.aguilar")
                        .password(claveIncorrecta))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        // 2. Usuario inexistente -> exactamente el mismo destino /login?error
        mockMvc.perform(formLogin("/login")
                        .user("operador.inexistente")
                        .password(claveIncorrecta))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        // 3. Campos vacíos enviados directamente al servidor -> /login?error
        mockMvc.perform(post("/login").with(csrf()).param("username", "   ").param("password", ""))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void envioDeLoginOLogoutSinTokenCsrfSeRechazaCon403() throws Exception {
        String clave = generarClaveAleatoria(16);
        when(operadorLecturaRepository.buscarPorUsername(eq("raul.ceballos")))
                .thenReturn(Optional.of(new OperadorRegistrado(
                        "raul.ceballos", passwordEncoder.encode(clave), "Raúl Ceballos"
                )));

        // POST /login sin CSRF -> 403
        mockMvc.perform(post("/login")
                        .param("username", "raul.ceballos")
                        .param("password", clave))
                .andExpect(unauthenticated())
                .andExpect(status().isForbidden());

        // POST /login con CSRF inválido -> 403
        mockMvc.perform(post("/login")
                        .with(csrf().useInvalidToken())
                        .param("username", "raul.ceballos")
                        .param("password", clave))
                .andExpect(unauthenticated())
                .andExpect(status().isForbidden());

        // Inicia sesión válida y comprueba que POST /logout sin CSRF también se rechaza con 403
        MvcResult loginResult = mockMvc.perform(formLogin("/login")
                        .user("raul.ceballos")
                        .password(clave))
                .andExpect(authenticated().withUsername("raul.ceballos"))
                .andReturn();
        MockHttpSession sesion = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(sesion).isNotNull();

        mockMvc.perform(post("/logout").session(sesion).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
        assertThat(sesion.isInvalid()).isFalse();
    }

    @Test
    void cierreDeSesionInvalidaSesionLlevaALoginLogoutYDespuesHomePideEntrarDeNuevo() throws Exception {
        String clave = generarClaveAleatoria(16);
        when(operadorLecturaRepository.buscarPorUsername(eq("ines.molinari")))
                .thenReturn(Optional.of(new OperadorRegistrado(
                        "ines.molinari", passwordEncoder.encode(clave), "Inés Molinari"
                )));

        MvcResult loginResult = mockMvc.perform(formLogin("/login")
                        .user("ines.molinari")
                        .password(clave))
                .andExpect(authenticated().withUsername("ines.molinari"))
                .andExpect(redirectedUrl("/home"))
                .andReturn();

        MockHttpSession sesion = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(sesion).isNotNull();

        // Con sesión activa entra a /home
        mockMvc.perform(get("/home").session(sesion))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Inés Molinari")));

        // POST /logout con CSRF invalida la sesión y redirige a /login?logout
        mockMvc.perform(post("/logout").session(sesion).with(csrf()))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?logout"));

        assertThat(sesion.isInvalid()).isTrue();

        // La pantalla /login?logout muestra "Cerraste sesión."
        mockMvc.perform(get("/login").param("logout", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cerraste sesión.")));

        // Después de cerrar sesión, /home pide entrar de nuevo
        mockMvc.perform(get("/home"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    private static String generarClaveAleatoria(int longitud) {
        StringBuilder sb = new StringBuilder(longitud);
        for (int i = 0; i < longitud; i++) {
            sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }
}
