package cloud.bigfito.rag.controller.voz;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.config.voz.ElevenLabsSeguridadConfig;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException;
import cloud.bigfito.rag.service.voz.ElevenLabsNoConfiguradoException;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@WebMvcTest(VozAgenteSesionController.class)
@Import({SeguridadConfig.class, ElevenLabsSeguridadConfig.class, IdiomaConfig.class,
        OperadorAutenticadoService.class, RegistroSesionVoz.class})
class VozAgenteSesionControllerTests {
    private static final String RUTA = "/voz/agente-sesion";
    private static final String URL = "wss://simulado.invalid/llamada";

    @TestConfiguration
    static class Tiempo {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mvc;
    @MockitoSpyBean
    private RegistroSesionVoz sesiones;
    @MockitoBean
    private ClienteService clientes;
    @MockitoBean
    private ElevenLabsApiClient cliente;
    @MockitoBean
    private ElevenLabsProperties voz;

    @BeforeEach
    void configurar() {
        when(clientes.revalidar(10L)).thenReturn(Optional.of(
                new ClientePerfil(10L, "Ana", "Pérez", "ana@example.test", "0000000", 1L)));
        when(voz.habilitado()).thenReturn(true);
        when(voz.agentId()).thenReturn("agente");
        when(voz.webhookSecret()).thenReturn("entrada-simulada");
        when(voz.apiKey()).thenReturn("salida-simulada");
    }

    @Test
    void sinClienteNoSolicitaUrlNiEmiteSesion() throws Exception {
        mvc.perform(post("/voz/agente-sesion").with(user("operador")).with(csrf())
                        .param("clienteId", "10"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("cliente_requerido"));
        verifyNoInteractions(cliente, sesiones);
    }

    @Test
    void sinOperadorRedirigeALoginAunqueLlegueUnaCabeceraDeIntegracion() throws Exception {
        mvc.perform(post(RUTA).with(csrf()).header("X-ElevenLabs-Secret", "entrada-simulada"))
                .andExpect(status().isFound()).andExpect(redirectedUrl("/login"));
        verifyNoInteractions(cliente);
    }

    @Test
    void exigeCsrfInclusoConOperador() throws Exception {
        mvc.perform(post(RUTA).with(user("operador"))).andExpect(status().isForbidden());
        verifyNoInteractions(cliente);
    }

    @ParameterizedTest
    @ValueSource(strings = {"es", "en"})
    void emiteSoloLosCamposPermitidosYRegistraElContextoEnServidor(String idioma) throws Exception {
        when(cliente.obtenerSignedUrl("agente")).thenReturn(new ElevenLabsApiClient.SignedUrlRespuesta(URL));
        var peticion = post(RUTA).with(user("operador")).with(csrf())
                .cookie(new Cookie("wellmart_lang", idioma))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"clienteId\":20,\"conversacionId\":\"externa\",\"locale\":\"fr\"}");
        peticion.sessionAttr(ClienteController.CLIENTE_SESION, 10L)
                .sessionAttr(ConversacionController.CONVERSACION_SESION, "interna");
        var cuerpo = mvc.perform(peticion).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsByteArray();
        var json = JsonMapper.builder().build().readTree(cuerpo);
        assertThat(json.propertyNames()).containsExactlyInAnyOrder("signedUrl", "locale", "dynamicVariables");
        assertThat(json.path("signedUrl").stringValue()).isEqualTo(URL);
        assertThat(json.path("locale").stringValue()).isEqualTo(idioma);
        var variables = json.path("dynamicVariables");
        assertThat(variables.propertyNames()).containsExactlyInAnyOrder("session_token", "locale", "has_customer");
        assertThat(variables.path("has_customer").stringValue()).isEqualTo("true");
        assertThat(variables.path("locale").stringValue()).isEqualTo(idioma);
        String token = variables.path("session_token").stringValue();
        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        var sesion = sesiones.resolver(token).orElseThrow();
        assertThat(sesion.operador()).isEqualTo("operador");
        assertThat(sesion.clienteId()).isEqualTo(10L);
        assertThat(sesion.conversacionId()).isEqualTo("interna");
        assertThat(sesion.locale()).isEqualTo(Locale.forLanguageTag(idioma));
        var dto = new VozAgenteSesionController.Variables(token, idioma, "true");
        assertThat(dto.toString()).contains("***").doesNotContain(token);
        assertThat(new VozAgenteSesionController.Inicio(URL, idioma, dto).toString()).doesNotContain(URL, token);
    }

    @Test
    void clienteInexistenteLimpiaLaSesionSinConsultarAlProveedor() throws Exception {
        var http = new org.springframework.mock.web.MockHttpSession();
        http.setAttribute(ClienteController.CLIENTE_SESION, 99L);
        http.setAttribute(ConversacionController.CONVERSACION_SESION, "anterior");
        mvc.perform(post(RUTA).session(http).with(user("operador")).with(csrf()))
                .andExpect(status().isConflict()).andExpect(content().string("{\"error\":\"cliente_requerido\"}"));
        assertThat(http.getAttribute(ClienteController.CLIENTE_SESION)).isNull();
        assertThat(http.getAttribute(ConversacionController.CONVERSACION_SESION)).isNull();
        verifyNoInteractions(cliente, sesiones);
    }

    @Test
    void falloDePostgresImpideEmitirSesionSinBorrarLaSeleccion() throws Exception {
        when(clientes.revalidar(10L)).thenThrow(new ExcepcionDatosCliente());
        var http = new org.springframework.mock.web.MockHttpSession();
        http.setAttribute(ClienteController.CLIENTE_SESION, 10L);
        mvc.perform(post(RUTA).session(http).with(user("operador")).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("cliente_requerido"));
        assertThat(http.getAttribute(ClienteController.CLIENTE_SESION)).isEqualTo(10L);
        verifyNoInteractions(cliente, sesiones);
    }

    @Test
    void sinAgenteODeshabilitadoNoSolicitaUrl() throws Exception {
        when(voz.habilitado()).thenReturn(false);
        exigirSinConfiguracion();
        when(voz.habilitado()).thenReturn(true);
        when(voz.agentId()).thenReturn("  ");
        exigirSinConfiguracion();
        verifyNoInteractions(cliente);
    }

    @Test
    void sinClaveDevuelveErrorDeConfiguracion() throws Exception {
        when(cliente.obtenerSignedUrl("agente")).thenThrow(new ElevenLabsNoConfiguradoException());
        exigirSinConfiguracion();
    }

    @Test
    void falloRemotoNoExponeDetalles() throws Exception {
        var error = mock(ElevenLabsApiException.class);
        when(error.getMessage()).thenReturn("detalle privado");
        when(cliente.obtenerSignedUrl("agente")).thenThrow(error);
        mvc.perform(post(RUTA).with(user("operador")).with(csrf()).sessionAttr(ClienteController.CLIENTE_SESION, 10L))
                .andExpect(status().isBadGateway())
                .andExpect(content().string("{\"error\":\"voz_no_disponible\"}"));
    }

    private void exigirSinConfiguracion() throws Exception {
        mvc.perform(post(RUTA).with(user("operador")).with(csrf()).sessionAttr(ClienteController.CLIENTE_SESION, 10L))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string("{\"error\":\"voz_no_configurada\"}"));
    }
}
