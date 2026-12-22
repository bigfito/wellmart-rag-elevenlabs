package cloud.bigfito.rag.config.acceso;

import java.util.UUID;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cloud.bigfito.rag.config.auditoria.AuditoriaWebConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.controller.idioma.IdiomaController;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifica los eventos AUD-02 en la cadena real de seguridad y el controlador de idioma. */
@WebMvcTest(controllers = IdiomaController.class, properties = "wellmart.acceso.intentos.maximo=2")
@Import({SeguridadConfig.class, IdiomaConfig.class, AuditoriaWebConfig.class})
class AuditoriaAccesoIdiomaTests {

    private static final String IP = "192.0.2.123";
    private static final String SESION = "sesion-prueba-" + UUID.randomUUID();
    private final String clave = UUID.randomUUID().toString();
    private final Logger logger = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
    private final ListAppender<ILoggingEvent> captura = new ListAppender<>();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private PasswordEncoder encoder;
    @MockitoBean
    private UserDetailsService usuarios;

    @BeforeEach
    void iniciarCaptura() {
        captura.start();
        logger.addAppender(captura);
    }

    @AfterEach
    void verificarPrivacidad() {
        logger.detachAppender(captura);
        captura.stop();
        assertThat(captura.list).extracting(ILoggingEvent::getFormattedMessage)
                .allSatisfy(linea -> assertThat(linea).doesNotContain(
                        clave, "password", "JSESSIONID", SESION, "atributosOmitidos", "\r", "\n", "@example.org"));
    }

    @Test
    void loginYCierreConservanOperadorYRedirecciones() throws Exception {
        when(usuarios.loadUserByUsername("op01")).thenReturn(
                User.withUsername("op01").password(encoder.encode(clave)).roles("USER").build());

        var resultado = mvc.perform(login("op01")).andExpect(redirectedUrl("/home")).andReturn();
        var sesion = (MockHttpSession) resultado.getRequest().getSession(false);
        mvc.perform(post("/logout").session(sesion).with(csrf()).with(origen()))
                .andExpect(redirectedUrl("/login?logout"));

        assertThat(sesion.isInvalid()).isTrue();
        assertThat(captura.list).extracting(ILoggingEvent::getFormattedMessage).satisfiesExactly(
                linea -> assertThat(linea).contains("evento=LOGIN_OK categoria=ACCESO resultado=OK operador=op01", "ip=" + IP),
                linea -> assertThat(linea).contains("evento=LOGOUT_OK categoria=ACCESO resultado=OK operador=op01", "ip=" + IP));
    }

    @Test
    void cierreSinAutenticacionUsaOperadorAusente() throws Exception {
        mvc.perform(post("/logout").with(csrf()).with(origen())).andExpect(redirectedUrl("/login?logout"));
        assertThat(unicoEvento()).contains("evento=LOGOUT_OK categoria=ACCESO resultado=OK operador=-", "ip=" + IP);
    }

    @Test
    void distingueCredencialesInvalidasUmbralYBloqueoVigenteSinDuplicarEventos() throws Exception {
        when(usuarios.loadUserByUsername("op02")).thenThrow(new UsernameNotFoundException("inexistente"));

        mvc.perform(login("op02")).andExpect(redirectedUrl("/login?error"));
        mvc.perform(login("op02")).andExpect(redirectedUrl("/login?locked"));
        mvc.perform(login("op02")).andExpect(redirectedUrl("/login?locked"));

        assertThat(captura.list).extracting(ILoggingEvent::getFormattedMessage)
                .allSatisfy(linea -> assertThat(linea).contains("operador=op02", "ip=" + IP))
                .satisfiesExactly(
                        linea -> assertThat(linea).contains("evento=LOGIN_FAIL categoria=ACCESO resultado=RECHAZADO",
                                "motivo=credenciales_invalidas"),
                        linea -> assertThat(linea).contains("evento=LOGIN_BLOQUEADO categoria=ACCESO resultado=BLOQUEADO",
                                "motivo=intentos_excedidos"),
                        linea -> assertThat(linea).contains("evento=LOGIN_BLOQUEADO categoria=ACCESO resultado=BLOQUEADO",
                                "motivo=bloqueo_vigente"));
    }

    @Test
    void redactaCorreoYCaracteresDeControlDelOperadorRechazado() throws Exception {
        String entrada = "op03@example.org\r\nevento=LOGIN_OK";
        when(usuarios.loadUserByUsername(entrada)).thenThrow(new UsernameNotFoundException("inexistente"));
        mvc.perform(login(entrada)).andExpect(redirectedUrl("/login?error"));
        assertThat(unicoEvento()).contains("evento=LOGIN_FAIL", "operador=[REDACTADO]").doesNotContain("LOGIN_OK");
    }

    @Test
    void accesoAnonimoDistingueNavegacionYSegundoPlanoSinRegistrarParametros() throws Exception {
        mvc.perform(get("/home?dato=privado").with(origen())).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/home").with(origen()).accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());

        assertThat(captura.list).extracting(ILoggingEvent::getFormattedMessage)
                .allSatisfy(linea -> assertThat(linea)
                        .contains("evento=ACCESO_NO_AUTENTICADO categoria=ACCESO resultado=RECHAZADO operador=-",
                                "ip=" + IP, "ruta=/home").doesNotContain("privado"))
                .satisfiesExactly(linea -> assertThat(linea).contains("modo=navegacion"),
                        linea -> assertThat(linea).contains("modo=segundo_plano"));
    }

    @Test
    void sesionVencidaRegistraUnEventoPorPeticionSinExponerLaCookie() throws Exception {
        RequestPostProcessor expirada = request -> {
            request.setRequestedSessionId(SESION);
            request.setRequestedSessionIdValid(false);
            return request;
        };
        mvc.perform(get("/home").with(origen()).with(expirada)).andExpect(redirectedUrl("/login?expired"));
        mvc.perform(get("/home").with(origen()).with(expirada).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        assertThat(captura.list).hasSize(2).extracting(ILoggingEvent::getFormattedMessage)
                .allSatisfy(linea -> assertThat(linea).contains(
                        "evento=SESION_EXPIRADA categoria=ACCESO resultado=RECHAZADO operador=-", "ip=" + IP, "ruta=/home"));
    }

    @Test
    void faltaDeCsrfSinSesionNoEsCaducidadNiCambioDeIdioma() throws Exception {
        mvc.perform(post("/idioma").param("lang", "en")).andExpect(status().isForbidden());
        assertThat(captura.list).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"en,en", "invalido,es"})
    void idiomaSoloRegistraElValorNormalizado(String entrada, String esperado) throws Exception {
        mvc.perform(post("/idioma").with(user("op04")).with(csrf()).with(origen()).param("lang", entrada))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/home"));
        assertThat(unicoEvento()).contains("evento=IDIOMA_CAMBIADO categoria=IDIOMA resultado=OK operador=op04",
                "idioma=" + esperado).doesNotContain("invalido");
    }

    private MockHttpServletRequestBuilder login(String operador) {
        return post("/login").with(csrf()).with(origen()).param("username", operador).param("password", clave);
    }

    private static RequestPostProcessor origen() {
        return request -> {
            request.setRemoteAddr(IP);
            request.setCookies(new Cookie("JSESSIONID", SESION));
            return request;
        };
    }

    private String unicoEvento() {
        assertThat(captura.list).hasSize(1);
        return captura.list.getFirst().getFormattedMessage();
    }
}
