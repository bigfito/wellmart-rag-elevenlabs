package cloud.bigfito.rag.controller.conversacion;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteProperties;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.memoriacliente.PropuestaMemoriaController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.memoriacliente.CierrePendiente;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.repository.memoriacliente.MemoriaClienteRepository;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import cloud.bigfito.rag.service.memoriacliente.CierreConversacionService;
import cloud.bigfito.rag.service.memoriacliente.MemoriaClienteService;
import cloud.bigfito.rag.service.memoriacliente.ResumenConversacionService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pantalla principal con memoria del cliente (RF-04 y RF-44): propuesta en el turno, panel de
 * memorias y «Terminar conversación», con Claude simulado.
 */
@WebMvcTest(ConversacionController.class)
@WithMockUser(username = "prueba.it.mem")
@Import({PresentadorEstados.class, OperadorAutenticadoService.class, ControlConcurrenciaConversacion.class,
        MemoriaClientePantallaTests.Configuracion.class})
class MemoriaClientePantallaTests {

    private static final Long CLIENTE = 910001L;
    private static final String OPERADOR = "prueba.it.mem";
    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TurnoMemoriaSessionService sessionService;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private ConversacionMemoriaService conversaciones;

    @Autowired
    private ControlConcurrenciaConversacion controlConcurrencia;

    @Autowired
    private MemoriaClienteRepository repositorio;

    @Autowired
    private ModeloSimulado modelo;

    @MockitoBean
    private CopilotoService copilotoService;

    @MockitoBean
    private ClienteService clienteService;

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
        InMemorySessionRepository repositorioSesiones() {
            return InMemorySessionRepository.builder().build();
        }

        @Bean
        TurnoMemoriaSessionService turnoMemoriaSessionService(InMemorySessionRepository repositorio) {
            return new TurnoMemoriaSessionService(repositorio, MemoriaProperties.porOmision());
        }

        @Bean
        EmbeddingsService embeddingsService() {
            EmbeddingsService embeddings = mock(EmbeddingsService.class);
            when(embeddings.vectorizarDocumento(anyString())).thenReturn(Collections.nCopies(1024, 0.03125d));
            return embeddings;
        }

        @Bean
        ConversacionMemoriaService conversacionMemoriaService(
                TurnoMemoriaSessionService sesiones, InMemorySessionRepository repositorio,
                EmbeddingsService embeddings, Clock reloj) {
            return new ConversacionMemoriaService(sesiones, repositorio, embeddings, MemoriaProperties.porOmision(), reloj);
        }

        @Bean
        MemoriaClienteRepository memoriaClienteRepository() {
            return mock(MemoriaClienteRepository.class);
        }

        @Bean
        MemoriaClienteService memoriaClienteService(
                MemoriaClienteRepository repositorio, EmbeddingsService embeddings, ClienteService clientes, Clock reloj) {
            return new MemoriaClienteService(repositorio, embeddings, clientes, MemoriaClienteProperties.conPuntaje(0.66d), reloj);
        }

        @Bean
        ModeloSimulado modeloSimulado() {
            return new ModeloSimulado();
        }

        @Bean
        ResumenConversacionService resumenConversacionService(
                ModeloSimulado modelo, ConversacionMemoriaService conversaciones, MemoriaClienteService memorias) {
            return new ResumenConversacionService(ChatClient.builder(modelo).build(), conversaciones, memorias,
                    MemoriaClienteProperties.conPuntaje(0.66d));
        }

        @Bean
        CierreConversacionService cierreConversacionService(
                ConversacionMemoriaService conversaciones, ResumenConversacionService resumen, MemoriaClienteService memorias) {
            return new CierreConversacionService(conversaciones, resumen, memorias);
        }
    }

    /** Claude simulado: cuenta las llamadas y responde lo que diga la prueba. */
    static class ModeloSimulado implements ChatModel {
        final AtomicInteger llamadas = new AtomicInteger();
        final AtomicReference<Function<Prompt, String>> respuesta =
                new AtomicReference<>(p -> "El cliente preguntó si puede devolver en la tienda y se le explicó que sí.");

        @Override
        public ChatResponse call(Prompt prompt) {
            llamadas.incrementAndGet();
            ChatGenerationMetadata meta = ChatGenerationMetadata.builder()
                    .finishReason("end_turn").finishReasonCategory(FinishReasonCategory.COMPLETED).build();
            return new ChatResponse(List.of(new Generation(new AssistantMessage(respuesta.get().apply(prompt)), meta)));
        }
    }

    @BeforeEach
    void preparar() {
        modelo.llamadas.set(0);
        modelo.respuesta.set(p -> "El cliente preguntó si puede devolver en la tienda y se le explicó que sí.");
        reset(repositorio);
        when(repositorio.guardar(any(), any())).thenAnswer(inv -> ((NuevaMemoria) inv.getArgument(0)).id());
        when(repositorio.listarVigentes(anyLong(), any())).thenReturn(List.of());
        when(clienteService.revalidar(anyLong())).thenReturn(Optional.of(
                new ClientePerfil(CLIENTE, "Bruno", "Keller", "no-se-usa@example.test", "0000000", 1L)));
    }

    private static RequestPostProcessor conversacionVisible() {
        return request -> {
            if ("/home/desconectar".equals(request.getRequestURI())
                    && request.getParameter("conversacionId") == null && request.getSession() != null
                    && request.getSession().getAttribute(ConversacionController.CONVERSACION_SESION) instanceof String id) {
                request.addParameter("conversacionId", id);
            }
            return request;
        };
    }

    @AfterEach
    void liberar() {
        controlConcurrencia.liberar("ninguna");
    }

    // ------------------------------------------------------------------ propuesta (T4)

    @Test
    void unaPropuestaPendienteSeMuestraConUnFormularioQueSoloEnviaElTurnoYLaDecisionConCsrf() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, true, "Prefiere devolver sus compras en la tienda física de su país.");

        String html = pagina(get("/home").session(sesionHttp(sesion.id(), CLIENTE)));

        String formulario = fragmento(html, "class=\"cluster memory-proposal-form\"", "</form>");
        assertThat(html).contains("Propuesta de memoria").contains("Prefiere devolver sus compras en la tienda física de su país.");
        assertThat(formulario).contains("action=\"/memoria-cliente/decision\"").contains("method=\"post\"")
                .contains("name=\"_csrf\"").contains("name=\"turnId\" value=\"turno-1\"")
                .contains("value=\"approved\"").contains("value=\"discarded\"")
                .doesNotContain("name=\"contenido\"").doesNotContain("name=\"clienteId\"");
        assertThat(html).contains("id=\"memory-dialog\"").contains("Aprobar y guardar memoria");
    }

    @Test
    void alVolverALaConversacionUnaPropuestaDecididaSeMuestraAprobada() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, true, "Prefiere devolver sus compras en la tienda física de su país.");
        conversaciones.registrarDecisionMemoria(sesion.id(), "turno-1",
                cloud.bigfito.rag.model.memoriacliente.DecisionMemoria.APROBADA, sessionService.getEventVersion(sesion.id()));

        String html = pagina(get("/home").session(sesionHttp(sesion.id(), CLIENTE)));

        assertThat(html).contains("Memoria aprobada").doesNotContain("class=\"cluster memory-proposal-form\"");
    }

    // ------------------------------------------------------------------ panel (T5)

    @Test
    void elPanelMuestraLasMemoriasVigentesConTipoContenidoFechaOperadorYVigencia() throws Exception {
        Instant aprobada = Instant.parse("2026-12-10T23:44:52Z");
        when(repositorio.listarVigentes(anyLong(), any())).thenReturn(List.of(
                new MemoriaCliente("mem2-1", CLIENTE, TipoMemoria.DATO, "return_preference", "Prefiere devolver sus compras en la tienda física de su país.",
                        "s", "teresa.aguilar", aprobada, aprobada, Instant.parse("2027-12-10T23:44:52Z"), 0d),
                new MemoriaCliente("mem2-2", CLIENTE, TipoMemoria.RESUMEN, null, "Preguntó por el envío a Chile.",
                        "s", "prueba.it.mem", aprobada, aprobada, Instant.parse("2027-12-10T23:44:52Z"), 0d)));

        String html = pagina(get("/home").session(sesionHttp(null, CLIENTE)));

        assertThat(html.indexOf("id=\"memorias-cliente\""))
                .as("la memoria va dentro de su pestaña del panel lateral")
                .isGreaterThan(html.indexOf("id=\"panel-memoria\""));
        String panel = fragmento(html, "id=\"memorias-cliente\"", "</section>");
        var doc = Jsoup.parse(html);
        assertThat(doc.select("head link[rel=stylesheet]").eachAttr("href")).contains("/css/conversacion.css");
        assertThat(doc.select("#panel-lateral #panel-memoria[aria-labelledby=tab-memoria] #memorias-cliente .memory-item"))
                .hasSize(2);
        assertThat(panel).contains("Memoria del cliente")
                .contains("Dato o preferencia").contains("Prefiere devolver sus compras en la tienda física de su país.")
                .contains("Resumen de conversación").contains("Preguntó por el envío a Chile.")
                .contains("teresa.aguilar").contains("10 dic 2026, 17:44:52").contains("Vigente hasta")
                .contains("10 dic 2027").doesNotContain("mem2-1");
        verify(repositorio).listarVigentes(org.mockito.ArgumentMatchers.eq(CLIENTE), any());
    }

    @Test
    void sinMemoriasElPanelLoDiceYEnUnaConsultaGeneralNoSeMuestraNiSeConsulta() throws Exception {
        assertThat(pagina(get("/home").session(sesionHttp(null, CLIENTE))))
                .contains("no tiene preferencias ni resúmenes vigentes");

        reset(repositorio);
        String general = pagina(get("/home").session(sesionHttp(null, null)));
        assertThat(general).doesNotContain("id=\"memorias-cliente\"")
                .contains("Identifica al cliente para ver su memoria.");
        org.mockito.Mockito.verifyNoInteractions(repositorio);
    }

    // ------------------------------------------------------------------ terminar (T5)

    @Test
    void elBotonDesconectarSeHabilitaSoloConAgenteConectado() throws Exception {
        String desconectado = pagina(get("/home").session(sesionHttp(null, CLIENTE)));
        assertThat(fragmento(desconectado, "id=\"desconectar\"", ">")).contains("disabled");

        Session sesion = conversacionConTurno(CLIENTE, false, null);
        String conectado = pagina(get("/home").session(sesionHttp(sesion.id(), CLIENTE)));
        assertThat(fragmento(conectado, "id=\"desconectar\"", ">")).doesNotContain("disabled");
        assertThat(conectado).contains("action=\"/home/desconectar\"");
    }

    @Test
    void siElOperadorNoPulsaTerminarNoSeProponeResumen() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);

        String html = pagina(get("/home").session(sesionHttp(sesion.id(), CLIENTE)));

        assertThat(modelo.llamadas).hasValue(0);
        assertThat(html).doesNotContain("id=\"end-dialog\"");
    }

    @Test
    void conClienteTerminarRedactaElResumenYElDialogoOfreceGuardarTerminarSinGuardarOSeguir() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);

        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/home?cierre=1"));
        String html = pagina(get("/home").param("cierre", "1").session(http));

        assertThat(modelo.llamadas).hasValue(1);
        String decision = fragmento(html, "id=\"cierre-inline\"", "id=\"query-form\"");
        assertThat(decision).contains("Resumen propuesto para").contains("Bruno Keller")
                .contains("El cliente preguntó si puede devolver en la tienda y se le explicó que sí.")
                .contains("Guardar resumen").contains("No guardar").contains("action=\"/home/desconectar/guardar\"");
        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isInstanceOf(CierrePendiente.class);
    }

    @Test
    void guardarElResumenLoGuardaComoSummaryAprobadoYTerminaLaConversacion() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));

        mockMvc.perform(post("/home/terminar/guardar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/home"))
                .andExpect(flash().attributeExists(PropuestaMemoriaController.AVISO_MEMORIA));

        ArgumentCaptor<NuevaMemoria> guardada = ArgumentCaptor.forClass(NuevaMemoria.class);
        verify(repositorio).guardar(guardada.capture(), any());
        assertThat(guardada.getValue().tipo()).isEqualTo(TipoMemoria.RESUMEN);
        assertThat(guardada.getValue().clave()).isNull();
        assertThat(guardada.getValue().clienteId()).isEqualTo(CLIENTE);
        assertThat(guardada.getValue().aprobadaPor()).isEqualTo(OPERADOR);
        assertThat(guardada.getValue().contenido()).hasSizeLessThanOrEqualTo(400);
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
        assertThat(http.getAttribute(ClienteController.CLIENTE_SESION)).as("el cliente sigue identificado").isEqualTo(CLIENTE);
    }

    @Test
    void siLlegaOtroTurnoElResumenPendienteDejaDeValerYNoSeGuarda() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        agregarTurno(sesion.id(), "turno-2", null);

        mockMvc.perform(post("/home/terminar/guardar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute(PropuestaMemoriaController.ERROR_MEMORIA,
                        ExcepcionMemoriaCliente.Codigo.RESUMEN_NO_VIGENTE.mensajeOperador()));
        verify(repositorio, never()).guardar(any(), any());
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isEqualTo(sesion.id());
    }

    @Test
    void siClaudeFallaElOperadorPuedeReintentarOTerminarSinGuardar() throws Exception {
        modelo.respuesta.set(p -> {
            throw new IllegalStateException("HTTP 529 Overloaded");
        });
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);

        var resultado = mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(redirectedUrl("/home?cierre=1")).andReturn();
        String html = pagina(get("/home").param("cierre", "1").session(http)
                .flashAttrs(resultado.getFlashMap()));

        assertThat(html).contains("No hay resumen para guardar")
                .contains(ExcepcionMemoriaCliente.Codigo.RESUMEN_NO_DISPONIBLE.mensajeOperador())
                .contains("Reintentar resumen")
                .contains("No guardar").doesNotContain("Guardar resumen")
                .doesNotContain("HTTP 529").doesNotContain("Overloaded");
        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isNull();
    }

    @Test
    void unResumenDescartadoPorPrivacidadLoIndicaSinMostrarElTextoNiElDatoYSinReintentar() throws Exception {
        modelo.respuesta.set(p -> "El cliente preguntó por devoluciones y dio su RFC KEBR800101AB1 y su clave Gato2024.");
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);

        var resultado = mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(redirectedUrl("/home?cierre=1")).andReturn();
        assertThat(resultado.getFlashMap().get(ConversacionController.ERROR_CIERRE))
                .isEqualTo(ExcepcionMemoriaCliente.Codigo.RESUMEN_DESCARTADO_PRIVACIDAD.mensajeOperador());
        assertThat(resultado.getFlashMap().get(ConversacionController.REINTENTAR_CIERRE)).isEqualTo(false);
        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isNull();

        String html = pagina(get("/home").param("cierre", "1").session(http)
                .flashAttrs(resultado.getFlashMap()));
        String decision = fragmento(html, "id=\"cierre-inline\"", "id=\"query-form\"");

        assertThat(decision)
                .contains("se descartó por privacidad")
                .contains("No guardar")
                .doesNotContain("Reintentar resumen")
                .doesNotContain("Guardar resumen");
        assertThat(html)
                .doesNotContain("KEBR800101AB1")
                .doesNotContain("Gato2024")
                .doesNotContain("dio su RFC");
    }

    @Test
    void enUnaConsultaGeneralSoloSeConfirmaElCierreSinResumenYSinLlamarAlModelo() throws Exception {
        Session sesion = conversacionConTurno(null, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), null);

        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http)).andExpect(redirectedUrl("/home?cierre=1"));
        String html = pagina(get("/home").param("cierre", "1").session(http));

        assertThat(modelo.llamadas).hasValue(0);
        assertThat(html).contains("consulta general sin cliente identificado").doesNotContain("Guardar resumen");
        mockMvc.perform(post("/home/terminar/sin-guardar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(redirectedUrl("/home"));
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
        org.mockito.Mockito.verifyNoInteractions(repositorio);
    }

    @Test
    void noSePuedeTerminarMientrasUnTurnoEstaEnCursoYResponde409() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        controlConcurrencia.intentarAdquirir(sesion.id());
        try {
            mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(sesionHttp(sesion.id(), CLIENTE)))
                    .andExpect(status().isConflict());
            mockMvc.perform(post("/home/terminar/sin-guardar").with(csrf()).with(conversacionVisible()).session(sesionHttp(sesion.id(), CLIENTE)))
                    .andExpect(status().isConflict());
        } finally {
            controlConcurrencia.liberar(sesion.id());
        }
        assertThat(modelo.llamadas).hasValue(0);
    }

    @Test
    void terminarSinGuardarNoGuardaNadaYLaSiguienteConsultaEmpiezaOtraConversacion() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));

        mockMvc.perform(post("/home/terminar/sin-guardar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(redirectedUrl("/home"));

        verify(repositorio, never()).guardar(any(), any());
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isNull();
    }

    @Test
    void guardarDesdeLaDecisionInlineCierraLaConversacionUnaVez() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        String html = pagina(get("/home").param("cierre", "1").session(http));
        assertThat(html).contains("action=\"/home/desconectar/guardar\"");

        mockMvc.perform(post("/home/desconectar/guardar").with(csrf()).with(conversacionVisible()).session(http)
                        .param("conversacionId", campoOculto(html, "conversacionId"))
                        .param("version", campoOculto(html, "version")))
                .andExpect(redirectedUrl("/home"));

        verify(repositorio).guardar(any(), any());
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
        String tras = pagina(get("/home").param("conversacionId", sesion.id()).session(http));
        assertThat(tras).contains("id=\"despedida-agente\"").doesNotContain("Agente conectado");
    }

    @Test
    void noGuardarDesdeLaDecisionInlineCierraLaConversacionUnaVez() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        String html = pagina(get("/home").param("cierre", "1").session(http));
        assertThat(html).contains("action=\"/home/desconectar/sin-guardar\"");

        mockMvc.perform(post("/home/desconectar/sin-guardar").with(csrf()).with(conversacionVisible()).session(http)
                        .param("conversacionId", campoOculto(html, "conversacionId"))
                        .param("version", campoOculto(html, "version")))
                .andExpect(redirectedUrl("/home"));

        verify(repositorio, never()).guardar(any(), any());
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
        String tras = pagina(get("/home").param("conversacionId", sesion.id()).session(http));
        assertThat(tras).doesNotContain("Agente conectado");
    }

    @Test
    void falloDeCierreEnTerminarGuardarNoFingeExitoYReintentaConUnSoloGuardado() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        org.mockito.Mockito.doThrow(new com.mongodb.MongoException("mongo"))
                .doCallRealMethod()
                .when(conversaciones).registrarEventoConexionAgente(
                        org.mockito.ArgumentMatchers.eq(sesion.id()),
                        org.mockito.ArgumentMatchers.eq(ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED),
                        anyString());

        mockMvc.perform(post("/home/terminar/guardar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(redirectedUrl("/home"))
                .andExpect(flash().attributeExists(ConversacionController.ERROR_CONEXION));
        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());

        mockMvc.perform(post("/home/terminar/guardar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(redirectedUrl("/home"));
        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());

        // Reintento real del cierre desde GET /home → Desconectar: solo la despedida, sin re-guardar.
        pagina(get("/home").session(http));
        mockMvc.perform(post("/home/desconectar").with(csrf()).with(conversacionVisible()).session(http))
                .andExpect(redirectedUrl("/home"));
        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());
        assertThat(eventosDespedida(sesion.id())).hasSize(1);
        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isNull();
        assertThat(http.getAttribute(ConversacionController.RESUMEN_GUARDADO_SESION)).isNull();
    }

    @Test
    void guardarDeAConservaLaPropuestaNuevaDeB() throws Exception {
        Session a = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(a.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        String html = pagina(get("/home").param("cierre", "1").session(http));
        String idA = campoOculto(html, "conversacionId");
        String verA = campoOculto(html, "version");
        org.mockito.Mockito.doAnswer(inv -> {
            // Durante el guardado de A aparece la propuesta nueva de B (otra pestaña ya conectada y cerrada).
            Session b = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);
            agregarTurno(b.id(), "turno-b", null);
            long verB = conversaciones.versionDeEventos(b.id());
            http.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, b.id());
            http.setAttribute(CierrePendiente.ATRIBUTO_SESION, new CierrePendiente(b.id(), verB, "Resumen B."));
            return ((NuevaMemoria) inv.getArgument(0)).id();
        }).when(repositorio).guardar(any(), any());

        mockMvc.perform(post("/home/desconectar/guardar").with(csrf()).with(conversacionVisible()).session(http)
                        .param("conversacionId", idA).param("version", verA))
                .andExpect(redirectedUrl("/home"));

        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isInstanceOf(CierrePendiente.class);
        assertThat(((CierrePendiente) http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).conversacionId()).isNotEqualTo(idA);
    }

    @Test
    void guardarYNoGuardarSimultaneosProducenUnaSolaDecision() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        String html = pagina(get("/home").param("cierre", "1").session(http));
        String id = campoOculto(html, "conversacionId");
        String ver = campoOculto(html, "version");
        org.mockito.Mockito.doAnswer(inv -> {
            mockMvc.perform(post("/home/desconectar/sin-guardar").with(csrf()).with(conversacionVisible()).session(http)
                            .param("conversacionId", id).param("version", ver))
                    .andExpect(status().isConflict());
            return ((NuevaMemoria) inv.getArgument(0)).id();
        }).when(repositorio).guardar(any(), any());

        mockMvc.perform(post("/home/desconectar/guardar").with(csrf()).with(conversacionVisible()).session(http)
                        .param("conversacionId", id).param("version", ver))
                .andExpect(redirectedUrl("/home"));

        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
    }

    private List<SessionEvent> eventosDespedida(String conversacionId) {
        return sessionService.getEvents(conversacionId, org.springframework.ai.session.EventFilter.all()).stream()
                .filter(ev -> ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED.equals(ev.getType())).toList();
    }

    @Test
    void guardarLuegoNoGuardarSobreLaMismaPropuestaSoloConfirmaUnaVez() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/desconectar").with(csrf()).with(conversacionVisible()).session(http)).andExpect(redirectedUrl("/home?cierreInline=1"));
        String html = pagina(get("/home").param("cierreInline", "1").session(http));
        String id = campoOculto(html, "conversacionId");
        String ver = campoOculto(html, "version");

        mockMvc.perform(post("/home/desconectar/guardar").with(csrf()).with(conversacionVisible()).session(http).param("conversacionId", id).param("version", ver))
                .andExpect(redirectedUrl("/home")).andExpect(flash().attributeExists(PropuestaMemoriaController.AVISO_MEMORIA));
        pagina(get("/home").session(http));
        mockMvc.perform(post("/home/desconectar/sin-guardar").with(csrf()).with(conversacionVisible()).session(http).param("conversacionId", id).param("version", ver))
                .andExpect(redirectedUrl("/home")).andExpect(flash().attribute(PropuestaMemoriaController.AVISO_MEMORIA, org.hamcrest.Matchers.nullValue()));

        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());
        assertThat(eventosDespedida(sesion.id())).hasSize(1);
    }

    @Test
    void noGuardarLuegoGuardarSobreLaMismaPropuestaNoGuardaNiConfirma() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/desconectar").with(csrf()).with(conversacionVisible()).session(http)).andExpect(redirectedUrl("/home?cierreInline=1"));
        String html = pagina(get("/home").param("cierreInline", "1").session(http));
        String id = campoOculto(html, "conversacionId");
        String ver = campoOculto(html, "version");

        mockMvc.perform(post("/home/desconectar/sin-guardar").with(csrf()).with(conversacionVisible()).session(http).param("conversacionId", id).param("version", ver))
                .andExpect(redirectedUrl("/home"));
        mockMvc.perform(post("/home/desconectar/guardar").with(csrf()).with(conversacionVisible()).session(http).param("conversacionId", id).param("version", ver))
                .andExpect(redirectedUrl("/home")).andExpect(flash().attribute(PropuestaMemoriaController.AVISO_MEMORIA, org.hamcrest.Matchers.nullValue()));

        verify(repositorio, org.mockito.Mockito.never()).guardar(any(), any());
        assertThat(eventosDespedida(sesion.id())).hasSize(1);
    }

    @Test
    void reintentoDeMismaVersionSoloCierraSinNuevaTarjeta() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        String html = pagina(get("/home").param("cierre", "1").session(http));
        String id = campoOculto(html, "conversacionId");
        String ver = campoOculto(html, "version");
        org.mockito.Mockito.doThrow(new com.mongodb.MongoException("mongo")).doCallRealMethod()
                .when(conversaciones).registrarEventoConexionAgente(
                        org.mockito.ArgumentMatchers.eq(id),
                        org.mockito.ArgumentMatchers.eq(ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED), anyString());
        mockMvc.perform(post("/home/desconectar/guardar").with(csrf()).with(conversacionVisible()).session(http).param("conversacionId", id).param("version", ver))
                .andExpect(redirectedUrl("/home"));
        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());

        modelo.respuesta.set(p -> "Otro texto que no debe persistirse.");
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http)).andExpect(redirectedUrl("/home"));

        assertThat(modelo.llamadas).hasValue(1);
        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());
        assertThat(eventosDespedida(sesion.id())).hasSize(1);
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isNull();
        assertThat(http.getAttribute(ConversacionController.RESUMEN_GUARDADO_SESION)).isNull();
        assertThat(pagina(get("/home").param("cierre", "1").session(http))).doesNotContain("id=\"cierre-inline\"");
    }

    @Test
    void reintentoDeMismaVersionConGuardadoLegacySoloCierra() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        String html = pagina(get("/home").param("cierre", "1").session(http));
        String id = campoOculto(html, "conversacionId");
        String ver = campoOculto(html, "version");
        org.mockito.Mockito.doThrow(new com.mongodb.MongoException("mongo")).doCallRealMethod()
                .when(conversaciones).registrarEventoConexionAgente(
                        org.mockito.ArgumentMatchers.eq(id),
                        org.mockito.ArgumentMatchers.eq(ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED), anyString());
        mockMvc.perform(post("/home/terminar/guardar").with(csrf()).with(conversacionVisible()).session(http)).andExpect(redirectedUrl("/home"));
        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());

        modelo.respuesta.set(p -> "Otro texto que no debe persistirse.");
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http)).andExpect(redirectedUrl("/home"));

        assertThat(modelo.llamadas).hasValue(1);
        verify(repositorio, org.mockito.Mockito.times(1)).guardar(any(), any());
        assertThat(eventosDespedida(sesion.id())).hasSize(1);
        assertThat(http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isNull();
        assertThat(http.getAttribute(ConversacionController.RESUMEN_GUARDADO_SESION)).isNull();
    }

    @Test
    void nuevoTurnoTrasFalloOfreceNuevaPropuesta() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(sesion.id(), CLIENTE);
        mockMvc.perform(post("/home/terminar").with(csrf()).with(conversacionVisible()).session(http));
        String html = pagina(get("/home").param("cierre", "1").session(http));
        org.mockito.Mockito.doThrow(new com.mongodb.MongoException("mongo")).doCallRealMethod()
                .when(conversaciones).registrarEventoConexionAgente(
                        org.mockito.ArgumentMatchers.eq(sesion.id()),
                        org.mockito.ArgumentMatchers.eq(ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED), anyString());
        mockMvc.perform(post("/home/desconectar/guardar").with(csrf()).with(conversacionVisible()).session(http)
                        .param("conversacionId", campoOculto(html, "conversacionId")).param("version", campoOculto(html, "version")))
                .andExpect(redirectedUrl("/home"));

        agregarTurno(sesion.id(), "turno-2", null);
        mockMvc.perform(post("/home/desconectar").with(csrf()).with(conversacionVisible()).session(http)).andExpect(redirectedUrl("/home?cierreInline=1"));

        assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isInstanceOf(CierrePendiente.class);
    }

    @Test
    void alVolverARedactarASeConservaLaPropuestaDeB() throws Exception {
        Session a = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(a.id(), CLIENTE);
        when(copilotoService.generarSaludo(CLIENTE, java.util.Locale.forLanguageTag("es"))).thenReturn(
                "Hola, soy Copiloto ROC, el agente de IA de Wellmart. ¿En qué puedo ayudarte?");
        java.util.concurrent.CountDownLatch redactando = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch liberar = new java.util.concurrent.CountDownLatch(1);
        modelo.respuesta.set(p -> {
            redactando.countDown();
            try {
                assertThat(liberar.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            return "Resumen de A.";
        });
        java.util.concurrent.ExecutorService ejecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
        org.springframework.security.core.context.SecurityContext ctx =
                org.springframework.security.core.context.SecurityContextHolder.getContext();
        try {
            java.util.concurrent.Future<?> fa = ejecutor.submit(() -> {
                org.springframework.security.core.context.SecurityContextHolder.setContext(ctx);
                try {
                    mockMvc.perform(post("/home/desconectar").session(http).with(csrf()).with(conversacionVisible())).andExpect(redirectedUrl("/home"));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    org.springframework.security.core.context.SecurityContextHolder.clearContext();
                }
            });
            assertThat(redactando.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            mockMvc.perform(post("/home/conectar").session(http).with(csrf()).with(conversacionVisible())).andExpect(status().isOk());
            String idB = (String) http.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION);
            assertThat(idB).isNotBlank().isNotEqualTo(a.id());
            agregarTurno(idB, "turno-b", null);
            modelo.respuesta.set(p -> "Resumen de B.");
            mockMvc.perform(post("/home/desconectar").session(http).with(csrf()).with(conversacionVisible())).andExpect(redirectedUrl("/home?cierreInline=1"));
            assertThat(((CierrePendiente) http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).conversacionId()).isEqualTo(idB);
            liberar.countDown();
            fa.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(((CierrePendiente) http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).conversacionId()).isEqualTo(idB);
        } finally {
            liberar.countDown();
            ejecutor.shutdownNow();
        }
    }

    @Test
    void quitarClienteDuranteLaRedaccionNoPublicaLaPropuestaDeA() throws Exception {
        Session a = conversacionConTurno(CLIENTE, false, null);
        MockHttpSession http = sesionHttp(a.id(), CLIENTE);
        java.util.concurrent.CountDownLatch redactando = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch liberar = new java.util.concurrent.CountDownLatch(1);
        modelo.respuesta.set(p -> {
            redactando.countDown();
            try {
                assertThat(liberar.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            return "Resumen de A.";
        });
        java.util.concurrent.ExecutorService ejecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
        org.springframework.security.core.context.SecurityContext ctx =
                org.springframework.security.core.context.SecurityContextHolder.getContext();
        try {
            java.util.concurrent.Future<?> fa = ejecutor.submit(() -> {
                org.springframework.security.core.context.SecurityContextHolder.setContext(ctx);
                try {
                    mockMvc.perform(post("/home/desconectar").session(http).with(csrf()).with(conversacionVisible())).andExpect(redirectedUrl("/home"));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    org.springframework.security.core.context.SecurityContextHolder.clearContext();
                }
            });
            assertThat(redactando.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            http.removeAttribute(ClienteController.CLIENTE_SESION);
            liberar.countDown();
            fa.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(http.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isNull();
        } finally {
            liberar.countDown();
            ejecutor.shutdownNow();
        }
    }

    @Test
    void terminarSinCsrfSeRechaza() throws Exception {
        Session sesion = conversacionConTurno(CLIENTE, false, null);
        mockMvc.perform(post("/home/terminar").session(sesionHttp(sesion.id(), CLIENTE)))
                .andExpect(status().isForbidden());
        assertThat(modelo.llamadas).hasValue(0);
    }

    // ------------------------------------------------------------------ ayudantes

    private Session conversacionConTurno(Long cliente, boolean conPropuesta, String contenido) {
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, cliente);
        agregarTurno(sesion.id(), "turno-1", conPropuesta ? contenido : null);
        return sesion;
    }

    private void agregarTurno(String sesionId, String turnId, String propuesta) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("turn_id", turnId);
        meta.put("search_type", "hybrid");
        if (propuesta != null) {
            meta.put(ConversacionMemoriaService.METADATA_MEMORY_PROPOSAL,
                    Map.of("key", "return_preference", "content", propuesta));
        }
        sessionService.appendEvents(sesionId, List.of(
                SessionEvent.builder().id(UUID.randomUUID().toString()).sessionId(sesionId).timestamp(Instant.now())
                        .message(new UserMessage("¿Puedo devolver en la tienda?")).metadata("turn_id", turnId)
                        .metadata("search_type", "hybrid").build(),
                SessionEvent.builder().id(UUID.randomUUID().toString()).sessionId(sesionId).timestamp(Instant.now())
                        .message(new AssistantMessage("Sí, puedes devolver en la tienda física del país.")).metadata(meta).build()
        ), sessionService.getEventVersion(sesionId));
    }

    private static MockHttpSession sesionHttp(String conversacionId, Long cliente) {
        MockHttpSession sesion = new MockHttpSession();
        if (conversacionId != null) {
            sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, conversacionId);
        }
        if (cliente != null) {
            sesion.setAttribute(ClienteController.CLIENTE_SESION, cliente);
        }
        return sesion;
    }

    private String pagina(org.springframework.test.web.servlet.RequestBuilder peticion) throws Exception {
        return mockMvc.perform(peticion).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    /** Valor de un campo oculto de la tarjeta de cierre inline (action real de home.html). */
    private static String campoOculto(String html, String name) {
        int cierre = html.indexOf("id=\"cierre-inline\"");
        int i = html.indexOf("name=\"" + name + "\"", Math.max(cierre, 0));
        int v = html.indexOf("value=\"", i);
        int inicio = v + "value=\"".length();
        return html.substring(inicio, html.indexOf('"', inicio));
    }

    private static String fragmento(String html, String desde, String hasta) {
        int inicio = html.indexOf(desde);
        assertThat(inicio).as("la página contiene %s", desde).isGreaterThanOrEqualTo(0);
        int fin = html.indexOf(hasta, inicio + desde.length());
        return html.substring(inicio, fin < 0 ? html.length() : fin + hasta.length());
    }
}
