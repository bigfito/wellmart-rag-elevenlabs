package cloud.bigfito.rag.config.voz;

import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.controller.acceso.LoginController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LoginController.class)
@Import({SeguridadConfig.class, ElevenLabsSeguridadConfig.class, ElevenLabsSeguridadTests.Ping.class})
class ElevenLabsSeguridadTests {
    private static final String RUTA = "/api/elevenlabs/ping";
    private static final String CABECERA = "X-ElevenLabs-Secret";
    private static final String SECRETO = "simulado-local";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ElevenLabsProperties voz;

    @TestComponent
    @RestController
    static class Ping {
        @PostMapping(RUTA)
        String ping(Authentication auth) {
            return auth.getAuthorities().iterator().next().getAuthority();
        }
    }

    @BeforeEach
    void configurar() {
        when(voz.habilitado()).thenReturn(true);
        when(voz.webhookSecret()).thenReturn(SECRETO);
    }

    @Test
    void sinCabeceraRechazaInclusoAlOperadorAutenticado() throws Exception {
        exigirRechazo(post(RUTA));
        exigirRechazo(post(RUTA).with(user("operador")));
    }

    @Test
    void rechazaSecretosIncorrectosYEsquemasDistintos() throws Exception {
        exigirRechazo(post(RUTA).header("Authorization", "Bearer incorrecto"));
        exigirRechazo(post(RUTA).header("Authorization", "Basic " + SECRETO));
        exigirRechazo(post(RUTA).header(CABECERA, SECRETO + "x"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void fallaCerradoSinSecretoConfigurado(String secreto) throws Exception {
        when(voz.webhookSecret()).thenReturn(secreto);
        exigirRechazo(post(RUTA).header(CABECERA, SECRETO));
        exigirRechazo(post(RUTA).header("Authorization", "Bearer " + secreto));
    }

    @Test
    void rechazaConVozDeshabilitada() throws Exception {
        when(voz.habilitado()).thenReturn(false);
        exigirRechazo(post(RUTA).header(CABECERA, SECRETO));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Authorization", CABECERA})
    void aceptaCadaCabeceraSinCsrfNiSesionYLimitaElRolALaPeticion(String nombre) throws Exception {
        String valor = nombre.equals(CABECERA) ? SECRETO : "Bearer " + SECRETO;
        mvc.perform(post(RUTA).header(nombre, valor))
                .andExpect(status().isOk())
                .andExpect(content().string("ROLE_ELEVENLABS_INTEGRATION"))
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        exigirRechazo(post(RUTA));
    }

    @Test
    void conservaLoginEstaticosSesionYCsrfWeb() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk());
        mvc.perform(get("/css/wellmart.css")).andExpect(status().isOk());
        mvc.perform(get("/home").header(CABECERA, SECRETO))
                .andExpect(status().isFound()).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/login")).andExpect(status().isForbidden());
    }

    private void exigirRechazo(MockHttpServletRequestBuilder solicitud) throws Exception {
        mvc.perform(solicitud)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().string("{\"error\":\"unauthorized\"}"))
                .andExpect(header().doesNotExist("Location"))
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
    }
}
