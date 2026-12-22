package cloud.bigfito.rag.auditoria;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.config.auditoria.AuditoriaWebConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.config.voz.ElevenLabsSeguridadConfig;
import cloud.bigfito.rag.controller.catalogo.FaqsController;
import cloud.bigfito.rag.controller.catalogo.PoliticasController;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.controller.historial.HistorialController;
import cloud.bigfito.rag.controller.idioma.IdiomaController;
import cloud.bigfito.rag.controller.memoriacliente.PropuestaMemoriaController;
import cloud.bigfito.rag.controller.pedido.PedidoController;
import cloud.bigfito.rag.controller.voz.ElevenAgentsToolsController;
import cloud.bigfito.rag.controller.voz.ElevenLabsWebhookController;
import cloud.bigfito.rag.controller.voz.VozAgenteSesionController;
import cloud.bigfito.rag.controller.voz.VozPipelineController;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.PaginaPoliticas;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.historial.PaginaConversaciones;
import cloud.bigfito.rag.model.historial.ResumenConversacion;
import cloud.bigfito.rag.model.memoriacliente.CierrePendiente;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.ResultadoDecisionMemoria;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.actividad.ServicioEjecucionAgente;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.historial.HistorialService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import cloud.bigfito.rag.service.memoriacliente.CierreConversacionService;
import cloud.bigfito.rag.service.memoriacliente.DecisionMemoriaService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException;
import cloud.bigfito.rag.service.voz.ElevenLabsNoConfiguradoException;
import cloud.bigfito.rag.service.voz.PropuestasVozService;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import cloud.bigfito.rag.service.voz.SesionVozActiva;
import cloud.bigfito.rag.service.voz.VozPipelineService;
import com.mongodb.MongoException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AUD-08 transversal (E5): ningún canario de PII o secreto llega al logger {@code wellmart.auditoria}
 * ni se duplica en ROOT, en las siete categorías activas, con la cadena real de seguridad y el
 * filtro de contexto. Todos los servicios externos están mockeados: cero créditos consumidos.
 */
@WebMvcTest(controllers = {IdiomaController.class, ClienteController.class, ConversacionController.class,
        PropuestaMemoriaController.class, VozPipelineController.class, VozAgenteSesionController.class,
        ElevenLabsWebhookController.class, ElevenAgentsToolsController.class, PedidoController.class,
        HistorialController.class, FaqsController.class, PoliticasController.class},
        properties = {"wellmart.voz.habilitado=true", "wellmart.voz.webhook-secret=simulado-local"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({SeguridadConfig.class, ElevenLabsSeguridadConfig.class, IdiomaConfig.class, AuditoriaWebConfig.class,
        AuditoriaOperativaService.class, OperadorAutenticadoService.class, PresentadorEstados.class,
        ControlConcurrenciaConversacion.class, AuditoriaSinPiiTests.Configuracion.class})
class AuditoriaSinPiiTests {

    private static final String NOMBRE = "Ana Solís";
    private static final String CORREO = "ana.solis@correo.demo";
    private static final String TELEFONO = "+52 55 9876 5432";
    private static final String DIRECCION = "Av. Reforma 222";
    private static final String TARJETA = "4111-1111-1111-1111";
    private static final String PASSWORD = "ClaveUltraSecreta!2026";
    private static final String API_KEY = "sk_live_canary_9876543210";
    private static final String SCRIBE_TOKEN = "scribe-token-canary-xyz";
    private static final String SIGNED_URL = "wss://api.elevenlabs.io/secret?token=canary";
    private static final String SESSION_TOKEN = "voz-session-canary-999";
    private static final String AUDIO_BASE64 = "U0VDUkVUX0FVRElPX0NBV0FSWQ==";
    private static final String CONSULTA = "consulta confidencial canary reembolso urgente";
    private static final String RESUMEN = "prefiere devolucion en tienda canary";
    private static final String SECRETO_WEBHOOK = "simulado-local";
    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    private static final List<String> PROHIBIDOS = List.of(
            NOMBRE, CORREO, TELEFONO, DIRECCION, TARJETA, PASSWORD, API_KEY, SCRIBE_TOKEN, SIGNED_URL,
            SESSION_TOKEN, AUDIO_BASE64, CONSULTA, RESUMEN,
            "Ana", "Solís", "Solis", "correo.demo", "525598765432", "4111111111111111", "Reforma",
            "ClaveUltraSecreta", "sk_live", "canary", "U0VDUkVU", "JSESSIONID", "atributosOmitidos");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private PasswordEncoder encoder;
    @MockitoBean
    private UserDetailsService usuarios;
    @MockitoBean
    private ClienteService clientes;
    @MockitoBean
    private PedidoService pedidos;
    @MockitoBean
    private HistorialService historial;
    @MockitoBean
    private CatalogoFaqService faqs;
    @MockitoBean
    private CatalogoPoliticaService politicas;
    @MockitoBean
    private CopilotoService copiloto;
    @MockitoBean
    private CierreConversacionService cierres;
    @MockitoBean
    private DecisionMemoriaService decisiones;
    @MockitoBean
    private VozPipelineService voz;
    @MockitoBean
    private ElevenLabsApiClient clienteApi;
    @MockitoBean
    private ElevenLabsProperties propiedadesVoz;
    @MockitoBean
    private BusquedaConocimientoService conocimiento;
    @MockitoBean
    private CopilotoPedidoRepository pedidosVoz;
    @MockitoBean
    private RegistroSesionVoz sesiones;
    @MockitoBean
    private PropuestasVozService propuestas;

    private final Logger logger = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
    private final Logger raiz = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    private final ListAppender<ILoggingEvent> captura = new ListAppender<>();
    private final ListAppender<ILoggingEvent> capturaRaiz = new ListAppender<>();

    @TestConfiguration
    static class Configuracion {

        @Bean
        ZoneId wellmartZoneId() {
            return ZONA;
        }

        @Bean
        Clock wellmartClock() {
            return Clock.system(ZONA);
        }

        @Bean
        ConversacionMemoriaService conversacionMemoriaService(Clock reloj) {
            InMemorySessionRepository repositorio = InMemorySessionRepository.builder().build();
            EmbeddingsService embeddings = mock(EmbeddingsService.class);
            when(embeddings.vectorizarDocumento(anyString())).thenReturn(Collections.nCopies(1024, 0.03125d));
            return new ConversacionMemoriaService(
                    new TurnoMemoriaSessionService(repositorio, MemoriaProperties.porOmision()),
                    repositorio, embeddings, MemoriaProperties.porOmision(), reloj);
        }

        @Bean
        ServicioEjecucionAgente servicioEjecucionAgente(
                CopilotoService copiloto, ControlConcurrenciaConversacion control, Clock reloj, ZoneId zona,
                ConversacionMemoriaService memoria) {
            return new ServicioEjecucionAgente(copiloto, control, reloj, zona, memoria);
        }
    }

    @BeforeEach
    void iniciarCaptura() {
        MDC.clear();
        when(propiedadesVoz.habilitado()).thenReturn(true);
        when(propiedadesVoz.webhookSecret()).thenReturn(SECRETO_WEBHOOK);
        when(propiedadesVoz.agentId()).thenReturn("agente");
        when(propiedadesVoz.apiKey()).thenReturn(API_KEY);
        captura.start();
        capturaRaiz.start();
        logger.addAppender(captura);
        raiz.addAppender(capturaRaiz);
    }

    @AfterEach
    void verificarPrivacidadYDesmontar() {
        try {
            assertThat(lineas()).isNotEmpty().allSatisfy(linea -> {
                assertThat(linea).startsWith("evento=")
                        .matches("[A-Za-z0-9]+=[^\\s=]+( [A-Za-z0-9]+=[^\\s=]+)*");
                assertThat(linea).doesNotContain(PROHIBIDOS.toArray(String[]::new));
            });
            assertThat(capturaRaiz.list).extracting(ILoggingEvent::getFormattedMessage)
                    .noneMatch(mensaje -> mensaje.startsWith("evento="));
        } finally {
            logger.detachAppender(captura);
            raiz.detachAppender(capturaRaiz);
            captura.stop();
            capturaRaiz.stop();
            MDC.clear();
        }
    }

    // ------------------------------------------------------------ AUD-02: acceso e idioma

    @Test
    void accesoEIdiomaRegistranSoloMetadatosInclusoEnAnonimo() throws Exception {
        when(usuarios.loadUserByUsername("op01")).thenReturn(
                User.withUsername("op01").password(encoder.encode(PASSWORD)).roles("USER").build());

        var resultado = mvc.perform(post("/login").with(csrf())
                        .param("username", "op01").param("password", PASSWORD))
                .andExpect(redirectedUrl("/home")).andReturn();
        var sesion = (MockHttpSession) resultado.getRequest().getSession(false);
        mvc.perform(post("/idioma").with(csrf()).param("lang", "en"))
                .andExpect(redirectedUrl("/login"));
        mvc.perform(post("/idioma").with(user("op01")).with(csrf()).param("lang", "es"))
                .andExpect(redirectedUrl("/home"));
        mvc.perform(post("/logout").session(sesion).with(csrf()))
                .andExpect(redirectedUrl("/login?logout"));

        assertThat(de(EventoAuditoria.LOGIN_OK)).singleElement().satisfies(linea ->
                assertThat(linea).contains("categoria=ACCESO", "resultado=OK", "operador=op01"));
        assertThat(de(EventoAuditoria.IDIOMA_CAMBIADO)).hasSize(2).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=OK", "operador=-", "idioma=en"),
                linea -> assertThat(linea).contains("resultado=OK", "operador=op01", "idioma=es"));
        assertThat(de(EventoAuditoria.LOGOUT_OK)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "operador=op01"));
    }

    // ------------------------------------------------------------ AUD-03: cliente

    @Test
    void clienteIdentificaYSeleccionaSinCriterioNiPerfilEnLaBitacora() throws Exception {
        when(clientes.identificar(any(), any())).thenReturn(
                ResultadoIdentificacionCliente.de(EstadoIdentificacionCliente.UNICO, List.of(perfil()), "Encontrado"));
        when(clientes.revalidar(10L)).thenReturn(Optional.of(perfil()));
        MockHttpSession sesion = new MockHttpSession();

        identificar(sesion, "correo", CORREO);
        identificar(sesion, "nombre", NOMBRE);
        identificar(sesion, "telefono", TELEFONO);
        mvc.perform(post("/clientes/seleccionar").with(user("op01")).with(csrf()).session(sesion)
                .param("clienteId", "10"));
        mvc.perform(post("/clientes/quitar").with(user("op01")).with(csrf()).session(sesion));

        assertThat(de(EventoAuditoria.CLIENTE_BUSCADO)).hasSize(3).allSatisfy(linea ->
                assertThat(linea).contains("resultado=OK", "estado=UNICO", "resultados=1"));
        assertThat(de(EventoAuditoria.CLIENTE_IDENTIFICADO)).hasSize(3).allSatisfy(linea ->
                assertThat(linea).contains("resultado=OK", "clienteId=10"));
        assertThat(de(EventoAuditoria.CLIENTE_SELECCIONADO)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "clienteId=10"));
        assertThat(de(EventoAuditoria.CLIENTE_QUITADO)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "clienteId=10"));
    }

    // ------------------------------------------------------------ AUD-04 y AUD-06: conversación y memoria

    @Test
    void conversacionYMemoriaNoRegistranConsultaResumenNiFrases() throws Exception {
        when(clientes.revalidar(10L)).thenReturn(Optional.of(perfil()));
        when(copiloto.generarSaludo(any(), any())).thenReturn("Hola, soy Copiloto ROC.");
        when(copiloto.responder(anyString(), any(), any(), anyString()))
                .thenThrow(new IllegalStateException(RESUMEN));
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ClienteController.CLIENTE_SESION, 10L);

        mvc.perform(post("/home/conectar").with(user("op01")).with(csrf()).session(sesion));
        String id = (String) sesion.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION);
        assertThat(id).isNotBlank();
        when(cierres.preparar(eq(id), anyString(), any())).thenReturn(new CierrePendiente(id, 5L, RESUMEN));
        when(cierres.guardarResumen(any(), eq(id), anyString(), any())).thenReturn("mem-1");
        when(decisiones.decidir(any(), anyString(), any(), any(), any()))
                .thenReturn(new ResultadoDecisionMemoria(DecisionMemoria.APROBADA, false, RESUMEN))
                .thenReturn(new ResultadoDecisionMemoria(DecisionMemoria.DESCARTADA, false, RESUMEN));

        mvc.perform(post("/home").with(user("op01")).with(csrf()).session(sesion)
                .param("consulta", CONSULTA).param("modo", "texto").param("conversacionId", id));
        mvc.perform(post("/memoria-cliente/decision").with(user("op01")).with(csrf()).session(sesion)
                .param("turnId", "turn-1").param("decision", "approved"));
        mvc.perform(post("/memoria-cliente/decision").with(user("op01")).with(csrf()).session(sesion)
                .param("turnId", "turn-1").param("decision", "discarded"));
        mvc.perform(post("/home/desconectar").with(user("op01")).with(csrf()).session(sesion)
                .param("conversacionId", id));
        mvc.perform(post("/home/desconectar/guardar").with(user("op01")).with(csrf()).session(sesion)
                .param("conversacionId", id).param("version", "5"));
        mvc.perform(post("/home/conectar").with(user("op01")).with(csrf()).session(new MockHttpSession()));

        assertThat(de(EventoAuditoria.AGENTE_CONECTADO)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "clienteId=10", "conversacionId=" + id));
        assertThat(de(EventoAuditoria.TURNO_INICIADO)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "modalidad=texto", "modo=clasico", "conversacionId=" + id));
        assertThat(de(EventoAuditoria.MEMORIA_APROBADA)).hasSize(2).allSatisfy(linea ->
                assertThat(linea).contains("resultado=OK"));
        assertThat(de(EventoAuditoria.MEMORIA_DESCARTADA)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK"));
        assertThat(de(EventoAuditoria.AGENTE_DESCONECTADO)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "conResumen=true"));
        assertThat(de(EventoAuditoria.AGENTE_CONEXION_RECHAZADA_SIN_CLIENTE)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=RECHAZADO", "motivo=cliente_requerido"));
    }

    // ------------------------------------------------------------ AUD-05: pipeline de voz

    @Test
    void vozPipelineOkRechazadoErrorSinTokensNiAudio() throws Exception {
        when(voz.scribe(10L))
                .thenReturn(new VozPipelineService.AccesoScribe(
                        SCRIBE_TOKEN, "es", "scribe_v3_live", "manual", List.of(NOMBRE, CONSULTA)))
                .thenThrow(falloRemoto())
                .thenThrow(new ElevenLabsNoConfiguradoException());
        when(voz.sintetizar("op01", 10L, "conv-1", 2)).thenReturn(new VozPipelineService.Sintesis(
                AUDIO_BASE64, "audio/mpeg", "es", "eleven_flash_v2_5", 1250, List.of()));
        when(voz.sintetizar("op01", 10L, "conv-ausente", null)).thenThrow(lecturaNoDisponible());
        MockHttpSession sesion = sesionCliente();

        mvc.perform(post("/voz/scribe-token").with(user("op01")).with(csrf()).session(sesion))
                .andExpect(status().isOk());
        mvc.perform(post("/voz/sintetizar").with(user("op01")).with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conversacionId\":\"conv-1\",\"turnoIndice\":2}"))
                .andExpect(status().isOk());
        mvc.perform(post("/voz/sintetizar").with(user("op01")).with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"conversacionId\":\"conv-ausente\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/voz/scribe-token").with(user("op01")).with(csrf()).session(sesion))
                .andExpect(status().isBadGateway());
        mvc.perform(post("/voz/scribe-token").with(user("op01")).with(csrf()).session(sesion))
                .andExpect(status().isServiceUnavailable());

        assertThat(de(EventoAuditoria.VOZ_SCRIBE_TOKEN)).hasSize(3).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=OK", "idioma=es", "modelo=scribe_v3_live", "cantidad=2"),
                linea -> assertThat(linea).contains("resultado=ERROR", "motivo=voz_no_disponible"),
                linea -> assertThat(linea).contains("resultado=ERROR", "motivo=voz_no_configurada"));
        assertThat(de(EventoAuditoria.VOZ_TTS_SINTETIZADO)).hasSize(2).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=OK", "modelo=eleven_flash_v2_5",
                        "turnoIndice=2", "duracionMs=1250", "frases=0"),
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "motivo=turno_no_encontrado"));
    }

    @Test
    void vozAgenteSesionOkRechazadoErrorSinSignedUrlNiSessionToken() throws Exception {
        when(clientes.revalidar(10L)).thenReturn(Optional.of(perfil()));
        when(clienteApi.obtenerSignedUrl("agente"))
                .thenReturn(new ElevenLabsApiClient.SignedUrlRespuesta(SIGNED_URL))
                .thenThrow(falloRemoto());
        when(sesiones.emitir(eq("op01"), eq(10L), eq("conv-1"), any(Locale.class)))
                .thenReturn(new SesionVozActiva(SESSION_TOKEN, "op01", 10L, "conv-1",
                        Locale.forLanguageTag("es"), Instant.now().plusSeconds(60)));
        MockHttpSession sesion = sesionCliente();
        sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, "conv-1");

        mvc.perform(post("/voz/agente-sesion").with(user("op01")).with(csrf()).session(sesion))
                .andExpect(status().isOk());
        mvc.perform(post("/voz/agente-sesion").with(user("op01")).with(csrf()).session(new MockHttpSession()))
                .andExpect(status().isConflict());
        when(propiedadesVoz.habilitado()).thenReturn(false);
        mvc.perform(post("/voz/agente-sesion").with(user("op01")).with(csrf()).session(sesion))
                .andExpect(status().isServiceUnavailable());
        when(propiedadesVoz.habilitado()).thenReturn(true);
        mvc.perform(post("/voz/agente-sesion").with(user("op01")).with(csrf()).session(sesion))
                .andExpect(status().isBadGateway());

        assertThat(de(EventoAuditoria.VOZ_AGENTE_SESION_INICIADA)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "clienteId=10", "conversacionId=conv-1"));
        assertThat(de(EventoAuditoria.VOZ_AGENTE_SESION_RECHAZADA)).hasSize(3).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "motivo=cliente_requerido"),
                linea -> assertThat(linea).contains("resultado=ERROR", "motivo=voz_no_configurada"),
                linea -> assertThat(linea).contains("resultado=ERROR", "motivo=voz_no_disponible"));
    }

    @Test
    void webhookOkRechazadoErrorSinResumenNiToken() throws Exception {
        var activa = new SesionVozActiva(SESSION_TOKEN, "op01", 10L, "conv-1",
                Locale.forLanguageTag("es"), Instant.now().plusSeconds(60));
        when(sesiones.consumir(SESSION_TOKEN)).thenReturn(Optional.of(activa));
        when(propuestas.proponer("op01", 10L, RESUMEN))
                .thenReturn(Optional.of(new PropuestasVozService.Propuesta("prop-1", RESUMEN)))
                .thenThrow(new IllegalStateException(RESUMEN));
        String cuerpo = "{\"conversation_id\":\"conv-ext\",\"summary\":\"" + RESUMEN
                + "\",\"session_token\":\"" + SESSION_TOKEN + "\"}";

        webhook(cuerpo).andExpect(status().isOk());
        webhook("{}").andExpect(status().isBadRequest());
        webhook("{\"conversation_id\":\"conv-ext\",\"session_token\":\"desconocido\"}")
                .andExpect(status().isOk());
        webhook(cuerpo).andExpect(status().isServiceUnavailable());

        assertThat(de(EventoAuditoria.VOZ_WEBHOOK_PROCESADO)).hasSize(4).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=OK", "estado=PROPUESTA_REGISTRADA",
                        "guardadaEnMemoria=false"),
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "estado=PAYLOAD_INVALIDO"),
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "estado=SIN_CLIENTE"),
                linea -> assertThat(linea).contains("resultado=ERROR", "estado=ERROR"));
    }

    @Test
    void herramientasOkRechazadoErrorSinConsultaNiToken() throws Exception {
        when(conocimiento.buscar(CONSULTA, TipoBusqueda.HIBRIDA, 5))
                .thenReturn(new ResultadosBusqueda(CONSULTA, TipoBusqueda.HIBRIDA, List.of(), List.of()));
        when(sesiones.resolver(SESSION_TOKEN)).thenReturn(Optional.empty());
        when(pedidosVoz.precioPorSkuYPais("SKU-1", "MX"))
                .thenReturn(Optional.empty())
                .thenThrow(new MongoException(RESUMEN));

        tool("politicas", "{\"consulta\":\"" + CONSULTA + "\",\"locale\":\"es\"}")
                .andExpect(status().isOk());
        tool("politicas", "{}").andExpect(status().isBadRequest());
        tool("pedido", "{\"folio\":\"wm 0016\",\"sessionToken\":\"" + SESSION_TOKEN + "\"}")
                .andExpect(status().isOk());
        tool("precio", "{\"sku\":\"sku-1\",\"pais\":\"mx\"}").andExpect(status().isOk());
        tool("precio", "{\"sku\":\"sku-1\",\"pais\":\"mx\"}").andExpect(status().isServiceUnavailable());

        assertThat(de(EventoAuditoria.VOZ_TOOL_EJECUTADA)).hasSize(5).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=OK", "herramienta=politicas", "estado=SIN_RESULTADOS"),
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "herramienta=politicas",
                        "estado=consulta_requerida"),
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "herramienta=pedido",
                        "estado=REQUIERE_CLIENTE", "folio=WM-0016"),
                linea -> assertThat(linea).contains("resultado=OK", "herramienta=precio",
                        "estado=NO_ENCONTRADO", "sku=SKU-1"),
                linea -> assertThat(linea).contains("resultado=ERROR", "herramienta=precio",
                        "estado=SERVICIO_NO_DISPONIBLE"));
    }

    // ------------------------------------------------------------ AUD-07: pedidos, historial y catálogos

    @Test
    void pedidosHistorialCatalogosRegistranMetricasSinConsultaNiDatosDelCliente() throws Exception {
        when(clientes.revalidar(10L)).thenReturn(Optional.of(perfil()));
        when(pedidos.listarDeCliente(10L)).thenReturn(List.of());
        when(pedidos.detalleDeCliente("WM-1", 10L)).thenReturn(Optional.empty());
        when(historial.tamanoValido(anyInt())).thenReturn(50);
        var resumen = new ResumenConversacion("conv-1", RESUMEN, Instant.EPOCH, "op01");
        var pagina = new PaginaConversaciones(List.of(resumen), 1, 50, 1, 1, true);
        when(historial.buscar(eq(10L), eq(CONSULTA), any(), eq(1), eq(50)))
                .thenReturn(new HistorialService.ResultadoBusqueda(pagina, null));
        when(historial.abrir("conv-1", 10L)).thenReturn(Optional.of(
                new HistorialService.LecturaConversacion(resumen, List.of(), List.of())));
        when(faqs.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(new PaginaFaqs(List.of(), 0, 1, 25)));
        when(politicas.consultar(any())).thenReturn(CatalogoPoliticaService.Resultado.catalogo(
                new PaginaPoliticas(List.of(), 0, 1, 25)));
        MockHttpSession sesion = sesionCliente();

        mvc.perform(get("/pedidos").with(user("op01")).session(sesion)).andExpect(status().isOk());
        mvc.perform(get("/pedidos/WM-1").with(user("op01")).session(sesion)).andExpect(status().isOk());
        mvc.perform(get("/historial").with(user("op01")).session(sesion).param("consulta", CONSULTA))
                .andExpect(status().isOk());
        mvc.perform(get("/historial/panel").with(user("op01")).session(sesion).param("consulta", CONSULTA))
                .andExpect(status().isOk());
        mvc.perform(get("/historial/conv-1").with(user("op01")).session(sesion)).andExpect(status().isOk());
        mvc.perform(get("/faqs").with(user("op01")).session(sesion).param("consulta", CONSULTA))
                .andExpect(status().isOk());
        mvc.perform(get("/politicas").with(user("op01")).session(sesion).param("consulta", CONSULTA))
                .andExpect(status().isOk());
        MockHttpSession sinCliente = new MockHttpSession();
        mvc.perform(get("/pedidos").with(user("op01")).session(sinCliente)).andExpect(status().isOk());
        mvc.perform(get("/pedidos/WM-1").with(user("op01")).session(sinCliente)).andExpect(status().isOk());
        mvc.perform(get("/historial").with(user("op01")).session(sinCliente)).andExpect(status().isOk());

        assertThat(de(EventoAuditoria.PEDIDOS_LISTADOS)).hasSize(2).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=OK", "clienteId=10", "cantidad=0"),
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "motivo=cliente_requerido"));
        assertThat(de(EventoAuditoria.PEDIDO_DETALLE_CONSULTADO)).hasSize(2).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "folio=WM-1",
                        "motivo=pedido_no_encontrado"),
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "motivo=cliente_requerido"));
        assertThat(de(EventoAuditoria.HISTORIAL_BUSCADO)).hasSize(3).satisfiesExactly(
                linea -> assertThat(linea).contains("resultado=OK", "vista=pagina", "cantidad=1"),
                linea -> assertThat(linea).contains("resultado=OK", "vista=panel", "cantidad=1"),
                linea -> assertThat(linea).contains("resultado=RECHAZADO", "motivo=cliente_requerido"));
        assertThat(de(EventoAuditoria.HISTORIAL_CONVERSACION_ABIERTA)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "conversacionId=conv-1"));
        assertThat(de(EventoAuditoria.CATALOGO_FAQ_CONSULTADO)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "accion=buscar", "cantidad=0"));
        assertThat(de(EventoAuditoria.CATALOGO_POLITICA_CONSULTADA)).singleElement().satisfies(linea ->
                assertThat(linea).contains("resultado=OK", "accion=buscar", "cantidad=0"));
    }

    // ------------------------------------------------------------ apoyo

    private void identificar(MockHttpSession sesion, String campo, String criterio) throws Exception {
        mvc.perform(post("/clientes/identificar").with(user("op01")).with(csrf()).session(sesion)
                .param("campo", campo).param("criterio", criterio));
    }

    private org.springframework.test.web.servlet.ResultActions webhook(String cuerpo) throws Exception {
        return mvc.perform(post("/api/elevenlabs/webhooks/post-call")
                .header("X-ElevenLabs-Secret", SECRETO_WEBHOOK)
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private org.springframework.test.web.servlet.ResultActions tool(String herramienta, String cuerpo) throws Exception {
        return mvc.perform(post("/api/elevenlabs/tools/" + herramienta)
                .header("X-ElevenLabs-Secret", SECRETO_WEBHOOK)
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private static MockHttpSession sesionCliente() {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ClienteController.CLIENTE_SESION, 10L);
        return sesion;
    }

    /** Excepciones reales con traza propia: un Throwable mockeado no tiene stackTrace y rompe al relanzarse. */
    private static ElevenLabsApiException falloRemoto() {
        try {
            var constructor = ElevenLabsApiException.class.getDeclaredConstructor(
                    int.class, ElevenLabsApiException.Categoria.class);
            constructor.setAccessible(true);
            return constructor.newInstance(502, ElevenLabsApiException.Categoria.SERVIDOR);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static VozPipelineService.LecturaNoDisponible lecturaNoDisponible() {
        try {
            var constructor = VozPipelineService.LecturaNoDisponible.class.getDeclaredConstructor(String.class);
            constructor.setAccessible(true);
            return constructor.newInstance("turno_no_encontrado");
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ClientePerfil perfil() {
        return new ClientePerfil(10L, "Ana", "Solís", CORREO, "+525598765432", 1L);
    }

    private List<String> de(EventoAuditoria evento) {
        return lineas().stream().filter(linea -> linea.startsWith("evento=" + evento.name() + " ")).toList();
    }

    private List<String> lineas() {
        return captura.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }
}
