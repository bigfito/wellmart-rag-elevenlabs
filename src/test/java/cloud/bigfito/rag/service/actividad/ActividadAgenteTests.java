package cloud.bigfito.rag.service.actividad;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.copiloto.herramientas.EjecutorHerramientas;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import cloud.bigfito.rag.service.memoriacliente.MemoriaClienteService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessResourceFailureException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class ActividadAgenteTests {

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-13T18:00:00Z"), ZONA);

    @Test
    void reconexionRepetidosDosPestanasYRetencion() {
        AtomicInteger llamadas = new AtomicInteger();
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            llamadas.incrementAndGet();
            NotificadorActividad actual = ActividadTurno.actual();
            actual.completar("short_term_memory", "Conversación leída");
            actual.completar("short_term_memory", "Conversación leída");
            actual.iniciar("order_tool", "Consultando pedidos o productos");
            actual.fallar("order_tool", "No se pudo consultar pedidos o productos");
            actual.iniciar("order_tool", "Consultando pedidos o productos");
            actual.completar("order_tool", "Pedidos o productos consultados");
            return respuestaLocal(inv.getArgument(0));
        });
        Reloj reloj = new Reloj(Instant.parse("2026-12-13T18:00:00Z"));
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), reloj, ZONA, Runnable::run);
        ServicioEjecucionAgente.Arranque primera = servicio.iniciar("ana", 7L, "conv-1", "envio-1", "hola", TipoBusqueda.HIBRIDA);
        ServicioEjecucionAgente.Arranque repetida = servicio.iniciar("ana", 7L, "conv-1", "envio-1", "hola", TipoBusqueda.HIBRIDA);
        assertThat(repetida.repetido()).isTrue();
        assertThat(repetida.executionId()).isEqualTo(primera.executionId());
        assertThat(llamadas).hasValue(1);

        ServicioEjecucionAgente.Ejecucion ejecucion = servicio.buscar(primera.executionId());
        List<EventoAgente> todos = ejecucion.desde(0);
        List<EventoAgente> otraPestana = ejecucion.desde(0);
        assertThat(otraPestana).containsExactlyElementsOf(todos);
        assertThat(todos).filteredOn(e -> "COMPLETED".equals(e.status()) && "short_term_memory".equals(e.activityType()))
                .hasSize(1);
        assertThat(todos).extracting(EventoAgente::activityId).contains("order_tool-1", "order_tool-2");
        long ultimo = Long.parseLong(todos.get(2).eventId());
        assertThat(ejecucion.desde(ultimo)).allMatch(e -> Long.parseLong(e.eventId()) > ultimo);
        assertThat(todos).extracting(EventoAgente::eventType).contains("AGENT_STARTED", "RESPONSE_COMPLETED", "AGENT_COMPLETED");
        assertThat(todos).extracting(EventoAgente::json).noneMatch(json -> json.contains("hola"));
        servicio.simularCorte(ejecucion);
        assertThat(ejecucion.cancelado()).isFalse();
        reloj.avanzar(Duration.ofMinutes(4));
        assertThat(ejecucion.eventosVigentes()).isFalse();
        assertThat(ejecucion.desde(0)).isEmpty();
        assertThat(ejecucion.resultado()).isNull();
        assertThat(ejecucion.turnId()).isNotBlank();
        assertThat(servicio.iniciar("ana", 7L, "conv-1", "envio-1", "hola", TipoBusqueda.HIBRIDA).executionId())
                .isEqualTo(primera.executionId());
        assertThat(llamadas).hasValue(1);
    }

    @Test
    void otroTurnoSimultaneoRecibe409YOtroOperadorNoEscucha() throws Exception {
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenReturn(respuestaLocal("hola"));
        ControlConcurrenciaConversacion control = new ControlConcurrenciaConversacion();
        ServicioEjecucionAgente bloqueado = new ServicioEjecucionAgente(
                copiloto, control, RELOJ, ZONA, tarea -> { });
        assertThat(bloqueado.iniciar("ana", 7L, "conv-1", "envio-1", "hola", TipoBusqueda.HIBRIDA).error()).isNull();
        assertThat(bloqueado.iniciar("ana", 7L, "conv-1", "envio-2", "otra", TipoBusqueda.HIBRIDA).error())
                .isEqualTo("turno_en_curso");

        ConversacionMemoriaService memoria = mock(ConversacionMemoriaService.class);
        when(memoria.obtenerConversacionVigentePropia(eq("conv-1"), eq("ana"), eq(7L))).thenReturn(Optional.of(mock(Session.class)));
        when(memoria.estaCerrada("conv-1")).thenReturn(false);
        OperadorAutenticadoService ana = mock(OperadorAutenticadoService.class);
        when(ana.obtenerUsernameActual()).thenReturn(Optional.of("ana"));
        OperadorAutenticadoService otro = mock(OperadorAutenticadoService.class);
        when(otro.obtenerUsernameActual()).thenReturn(Optional.of("luis"));
        ServicioEjecucionAgente directo = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA, Runnable::run);
        ClienteService clientes = mock(ClienteService.class);
        cloud.bigfito.rag.model.cliente.ClientePerfil perfil = mock(cloud.bigfito.rag.model.cliente.ClientePerfil.class);
        when(perfil.clienteId()).thenReturn(7L);
        when(clientes.revalidar(7L)).thenReturn(Optional.of(perfil));
        ControlConcurrenciaConversacion controlLibre = new ControlConcurrenciaConversacion();
        ConversacionController controlador = new ConversacionController(
                copiloto, clientes, new PresentadorEstados(), ZONA, memoria, controlLibre, ana, directo);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controlador)
                .setMessageConverters(new MappingJackson2HttpMessageConverter()).build();
        MockHttpSession sesion = sesion("conv-1", 7L);
        String cuerpo = mvc.perform(post("/home/ejecuciones")
                        .session(sesion)
                        .param("consulta", "hola")
                        .param("modo", "hibrida")
                        .param("conversacionId", "conv-1")
                        .param("envioId", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String executionId = new ObjectMapper().readTree(cuerpo).get("executionId").asText();
        ConversacionController ajeno = new ConversacionController(
                copiloto, clientes, new PresentadorEstados(), ZONA, memoria, control, otro, directo);
        MockMvc mvcAjeno = MockMvcBuilders.standaloneSetup(ajeno)
                .setMessageConverters(new MappingJackson2HttpMessageConverter()).build();
        mvcAjeno.perform(get("/home/ejecuciones/" + executionId + "/eventos").session(sesion("conv-1", 7L))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isForbidden());
        sesion.setAttribute(ClienteController.CLIENTE_SESION, 8L);
        mvc.perform(get("/home/ejecuciones/" + executionId).session(sesion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("contexto_desactualizado"));
    }

    @Test
    void turnoSinModeloFalloRecuperableYCifraSinRespaldo() {
        BusquedaConocimientoService busqueda = mock(BusquedaConocimientoService.class);
        when(busqueda.esFuenteVigente(any(), any())).thenReturn(true);
        when(busqueda.buscar(anyString(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("q", TipoBusqueda.HIBRIDA, List.of(), List.of(politica())));
        AtomicInteger modelo = new AtomicInteger();
        ChatModel chat = (Prompt prompt) -> {
            modelo.incrementAndGet();
            return new ChatResponse(List.of(new Generation(new AssistantMessage("""
                    {"informacionSuficiente":true,"respuestaDirecta":[
                      {"texto":"El costo de envío es de 987654 pesos.","tipo":"FUENTE",
                       "fuenteId":"POL-ENVI-001#1","citaTextual":"El costo de envío es de 50 pesos."}],
                     "detalles":[],"condiciones":[],"explicacion":""}
                    """))));
        };
        CopilotoService copiloto = new CopilotoService(
                busqueda, ChatClient.builder(chat).build(), CopilotoProperties.basicas(5, Duration.ofSeconds(30)),
                RELOJ, () -> true, new org.springframework.core.io.ClassPathResource("prompts/instrucciones-sistema.txt"));
        Grabacion sinModelo = new Grabacion();
        ActividadTurno.ejecutar(sinModelo, () -> copiloto.responder("precio del bitcoin", TipoBusqueda.HIBRIDA));
        assertThat(modelo).hasValue(0);
        assertThat(sinModelo.tipos).contains("knowledge_search").doesNotContain("drafting", "validity_check");

        MemoriaClienteService memorias = mock(MemoriaClienteService.class);
        when(memorias.recuperarParaTurno(anyLong(), anyString())).thenReturn(RecuperacionMemorias.conError());
        CopilotoService conCliente = new CopilotoService(
                busqueda, ChatClient.builder(chat).build(), CopilotoProperties.basicas(5, Duration.ofSeconds(30)),
                RELOJ, () -> true, new org.springframework.core.io.ClassPathResource("prompts/instrucciones-sistema.txt"),
                null, null, null, null, ZONA, memorias);
        Grabacion fallo = new Grabacion();
        ActividadTurno.ejecutar(fallo, () -> conCliente.responder("precio del bitcoin", TipoBusqueda.HIBRIDA, 7L, null));
        assertThat(fallo.estados).contains("long_term_memory:FAILED");
        assertThat(fallo.estados).contains("knowledge_search:COMPLETED");

        Grabacion cifra = new Grabacion();
        java.util.concurrent.atomic.AtomicReference<RespuestaCopiloto> respuestaCifra = new java.util.concurrent.atomic.AtomicReference<>();
        ActividadTurno.ejecutar(cifra, () -> respuestaCifra.set(
                copiloto.responder("¿Cuál es el costo de envío?", TipoBusqueda.HIBRIDA)));
        RespuestaCopiloto respuesta = respuestaCifra.get();
        assertThat(respuesta.respuestaDirecta()).noneMatch(f -> f.texto().contains("987654"));
        assertThat(respuesta.mensaje() == null || !respuesta.mensaje().contains("987654")).isTrue();
        assertThat(cifra.textos).noneMatch(t -> t.contains("987654"));
        assertThat(cifra.estados).contains("validity_check:FAILED");
    }

    @Test
    void cancelarAntesDuranteYDespuesConservaLaMarca() throws Exception {
        BusquedaConocimientoService busqueda = mock(BusquedaConocimientoService.class);
        when(busqueda.esFuenteVigente(any(), any())).thenReturn(true);
        when(busqueda.buscar(anyString(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("q", TipoBusqueda.HIBRIDA, List.of(), List.of(politica())));
        AtomicInteger modelo = new AtomicInteger();
        ChatModel chat = prompt -> {
            modelo.incrementAndGet();
            return new ChatResponse(List.of(new Generation(new AssistantMessage(
                    "{\"informacionSuficiente\":true,\"respuestaDirecta\":[{\"texto\":\"El costo de envío es de 50 pesos.\",\"tipo\":\"FUENTE\",\"fuenteId\":\"POL-ENVI-001#1\",\"citaTextual\":\"El costo de envío es de 50 pesos.\"}],\"detalles\":[],\"condiciones\":[],\"explicacion\":\"\"}"))));
        };
        List<SessionEvent> guardados = new ArrayList<>();
        TurnoMemoriaSessionService sesiones = mock(TurnoMemoriaSessionService.class);
        when(sesiones.getEventVersion(anyString())).thenReturn(0L);
        when(sesiones.appendEvents(anyString(), any(), anyLong())).thenAnswer(inv -> {
            guardados.addAll(inv.getArgument(1));
            return true;
        });
        when(sesiones.getEvents(anyString(), any(EventFilter.class))).thenAnswer(inv -> List.copyOf(guardados));
        ConversacionMemoriaService memoria = new ConversacionMemoriaService(
                sesiones, mock(SessionRepository.class), mock(cloud.bigfito.rag.service.embeddings.EmbeddingsService.class),
                MemoriaProperties.porOmision(), RELOJ);
        CopilotoService copiloto = new CopilotoService(
                busqueda, ChatClient.builder(chat).build(), CopilotoProperties.basicas(5, Duration.ofSeconds(30)),
                RELOJ, () -> true, new org.springframework.core.io.ClassPathResource("prompts/instrucciones-sistema.txt"),
                null, null, null, memoria, ZONA);
        Grabacion antes = new Grabacion();
        antes.cancelarEn = "knowledge_search:COMPLETED";
        ActividadTurno.ejecutar(antes, () -> copiloto.responder("¿Cuál es el costo de envío?", TipoBusqueda.HIBRIDA, null, "conv-1"));
        assertThat(modelo).hasValue(0);
        assertThat(guardados).anyMatch(e -> Boolean.TRUE.equals(e.getMetadata().get("cancelled")));
        assertThat(memoria.listarTurnosDeConversacion("conv-1", ZONA))
                .anyMatch(v -> ConversacionMemoriaService.MENSAJE_PREGUNTA_CANCELADA.equals(v.mensaje()));

        modelo.set(0);
        Grabacion durante = new Grabacion();
        durante.cancelarEn = "drafting:RUNNING";
        java.util.concurrent.atomic.AtomicReference<RespuestaCopiloto> enCursoRef = new java.util.concurrent.atomic.AtomicReference<>();
        ActividadTurno.ejecutar(durante, () -> enCursoRef.set(
                copiloto.responder("¿Cuál es el costo de envío?", TipoBusqueda.HIBRIDA)));
        RespuestaCopiloto enCurso = enCursoRef.get();
        assertThat(modelo).hasValue(1);
        assertThat(enCurso.respuestaDirecta()).isEmpty();
        assertThat(enCurso.mensaje()).isEqualTo(ConversacionMemoriaService.MENSAJE_PREGUNTA_CANCELADA);

        Grabacion despues = new Grabacion();
        despues.cancelarEn = "drafting:COMPLETED";
        java.util.concurrent.atomic.AtomicReference<RespuestaCopiloto> tardiaRef = new java.util.concurrent.atomic.AtomicReference<>();
        ActividadTurno.ejecutar(despues, () -> tardiaRef.set(
                copiloto.responder("¿Cuál es el costo de envío?", TipoBusqueda.HIBRIDA)));
        RespuestaCopiloto tardia = tardiaRef.get();
        assertThat(tardia.respuestaDirecta()).isEmpty();
        assertThat(tardia.mensaje()).isEqualTo(ConversacionMemoriaService.MENSAJE_PREGUNTA_CANCELADA);
        assertThat(despues.textos).noneMatch(t -> t.contains("50 pesos"));
    }

    @Test
    void laHerramientaQueFallaNoDetieneElTurno() {
        EjecutorHerramientas ejecutor = new EjecutorHerramientas(3);
        Grabacion grabacion = new Grabacion();
        org.springframework.ai.chat.model.ToolContext contexto = ejecutor.nuevoContexto(7L,
                new cloud.bigfito.rag.service.copiloto.herramientas.RegistroHerramientas());
        ActividadTurno.ejecutar(grabacion, () -> {
            var fallo = ejecutor.ejecutar(contexto, "pedido", () -> {
                throw new DataAccessResourceFailureException("caído");
            });
            assertThat(fallo.estado()).isEqualTo("ERROR");
            var ok = ejecutor.ejecutar(contexto, "producto", () ->
                    cloud.bigfito.rag.service.copiloto.herramientas.ResultadoHerramienta.noEncontrado());
            assertThat(ok.estado()).isEqualTo("NO_ENCONTRADO");
        });
        assertThat(grabacion.estados).contains("order_tool:FAILED", "order_tool:COMPLETED");
    }

    @Test
    void cambiarDeConversacionDuranteElCierreNoArrancaLaNueva() throws Exception {
        AtomicInteger llamadas = new AtomicInteger();
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            llamadas.incrementAndGet();
            return respuestaLocal(inv.getArgument(0));
        });
        ConversacionMemoriaService memoria = mock(ConversacionMemoriaService.class);
        MockHttpSession sesion = sesion("A", 7L);
        when(memoria.obtenerConversacionVigentePropia(eq("A"), eq("ana"), eq(7L))).thenReturn(Optional.of(mock(Session.class)));
        when(memoria.estaCerrada(eq("A"))).thenAnswer(inv -> {
            sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, "B");
            return false;
        });
        OperadorAutenticadoService ana = mock(OperadorAutenticadoService.class);
        when(ana.obtenerUsernameActual()).thenReturn(Optional.of("ana"));
        ClienteService clientes = mock(ClienteService.class);
        cloud.bigfito.rag.model.cliente.ClientePerfil perfil = mock(cloud.bigfito.rag.model.cliente.ClientePerfil.class);
        when(perfil.clienteId()).thenReturn(7L);
        when(clientes.revalidar(7L)).thenReturn(Optional.of(perfil));
        ControlConcurrenciaConversacion control = new ControlConcurrenciaConversacion();
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, control, RELOJ, ZONA, Runnable::run, memoria);
        ConversacionController controlador = new ConversacionController(
                copiloto, clientes, new PresentadorEstados(), ZONA, memoria, control, ana, servicio);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controlador)
                .setMessageConverters(new MappingJackson2HttpMessageConverter()).build();
        mvc.perform(post("/home/ejecuciones").session(sesion)
                        .param("consulta", "hola")
                        .param("conversacionId", "A")
                        .param("envioId", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("contexto_desactualizado"));
        assertThat(llamadas).hasValue(0);
        assertThat(control.estaEnCurso("A")).isFalse();
        assertThat(control.estaEnCurso("B")).isFalse();
        verify(memoria, never()).estaCerrada("B");
        verify(memoria, never()).asignarTituloSiFalta(anyString(), anyString());
    }

    @Test
    void elMismoEnvioNoSeEjecutaDosVecesYOtroTextoSi() {
        AtomicInteger llamadas = new AtomicInteger();
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            llamadas.incrementAndGet();
            return respuestaLocal(inv.getArgument(0));
        });
        ControlConcurrenciaConversacion control = new ControlConcurrenciaConversacion();
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, control, RELOJ, ZONA, Runnable::run);
        servicio.iniciar("ana", null, "conv-1", "envio-1", "hola", TipoBusqueda.HIBRIDA);
        ServicioEjecucionAgente.Arranque repetido = servicio.iniciar(
                "ana", null, "conv-1", "envio-1", "hola", TipoBusqueda.TEXTO);
        assertThat(repetido.repetido()).isFalse();
        assertThat(llamadas).hasValue(2);
        ServicioEjecucionAgente.Arranque mismo = servicio.iniciar(
                "ana", null, "conv-1", "envio-1", "hola", TipoBusqueda.HIBRIDA);
        assertThat(mismo.repetido()).isTrue();
        assertThat(llamadas).hasValue(2);
        java.util.concurrent.Executor retenido = tarea -> { };
        ServicioEjecucionAgente paralelo = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA, retenido);
        paralelo.iniciar("ana", null, "conv-2", "envio-9", "hola", TipoBusqueda.HIBRIDA);
        assertThat(paralelo.iniciar("ana", null, "conv-2", "envio-9", "hola", TipoBusqueda.HIBRIDA).repetido()).isTrue();
        assertThat(paralelo.iniciar("ana", null, "conv-2", "envio-8", "hola", TipoBusqueda.HIBRIDA).error())
                .isEqualTo("turno_en_curso");
        ControlConcurrenciaConversacion controlFallo = new ControlConcurrenciaConversacion();
        ServicioEjecucionAgente roto = new ServicioEjecucionAgente(
                copiloto, controlFallo, RELOJ, ZONA, tarea -> {
                    throw new java.util.concurrent.RejectedExecutionException("no");
                });
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        roto.iniciar("ana", null, "conv-9", "envio-9", "hola", TipoBusqueda.HIBRIDA))
                .isInstanceOf(java.util.concurrent.RejectedExecutionException.class);
        assertThat(controlFallo.estaEnCurso("conv-9")).isFalse();
    }

    @Test
    void cancelarAntesDeArrancarGuardaEsaPreguntaYNoLaAnterior() throws Exception {
        List<SessionEvent> guardados = new ArrayList<>();
        TurnoMemoriaSessionService sesiones = mock(TurnoMemoriaSessionService.class);
        when(sesiones.getEventVersion(anyString())).thenReturn(0L);
        when(sesiones.appendEvents(anyString(), any(), anyLong())).thenAnswer(inv -> {
            guardados.addAll(inv.getArgument(1));
            return true;
        });
        when(sesiones.getEvents(anyString(), any(EventFilter.class))).thenAnswer(inv -> List.copyOf(guardados));
        ConversacionMemoriaService memoria = new ConversacionMemoriaService(
                sesiones, mock(SessionRepository.class), mock(cloud.bigfito.rag.service.embeddings.EmbeddingsService.class),
                MemoriaProperties.porOmision(), RELOJ);
        memoria.marcarPreguntaCancelada("conv-1", "turno-viejo", false, "pregunta vieja", TipoBusqueda.HIBRIDA, RELOJ.instant());
        CopilotoService copiloto = mock(CopilotoService.class);
        ControlConcurrenciaConversacion control = new ControlConcurrenciaConversacion();
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, control, RELOJ, ZONA, tarea -> { }, memoria);
        ServicioEjecucionAgente.Arranque arranque = servicio.iniciar(
                "ana", null, "conv-1", "envio-1", "pregunta nueva", TipoBusqueda.HIBRIDA);
        assertThat(servicio.cancelar(servicio.buscar(arranque.executionId()))).isTrue();
        assertThat(control.estaEnCurso("conv-1")).isFalse();
        var turno = memoria.vistaDelTurno("conv-1", servicio.buscar(arranque.executionId()).turnId(), ZONA);
        assertThat(turno).isPresent();
        assertThat(turno.get().consulta()).isEqualTo("pregunta nueva");
        assertThat(turno.get().mensaje()).isEqualTo(ConversacionMemoriaService.MENSAJE_PREGUNTA_CANCELADA);
        verify(copiloto, never()).responder(anyString(), any(), any(), anyString());
    }

    @Test
    void unaHerramientaNoArrancaDespuesDeCancelar() {
        EjecutorHerramientas ejecutor = new EjecutorHerramientas(3);
        AtomicInteger corridas = new AtomicInteger();
        NotificadorActividad cancelado = new NotificadorActividad() {
            @Override
            public boolean cancelado() {
                return true;
            }
        };
        ActividadTurno.ejecutar(cancelado, () -> {
            var resultado = ejecutor.ejecutar(
                    ejecutor.nuevoContexto(7L, new cloud.bigfito.rag.service.copiloto.herramientas.RegistroHerramientas()),
                    "pedido", () -> {
                        corridas.incrementAndGet();
                        return cloud.bigfito.rag.service.copiloto.herramientas.ResultadoHerramienta.noEncontrado();
                    });
            assertThat(resultado.estado()).isEqualTo("ERROR");
        });
        assertThat(corridas).hasValue(0);
    }

    @Test
    void elCanalSeCierraAlTerminarYElFalloNoEsCompleted() throws Exception {
        java.util.concurrent.CountDownLatch dentro = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch seguir = new java.util.concurrent.CountDownLatch(1);
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            dentro.countDown();
            assertThat(seguir.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            return respuestaLocal("hola");
        });
        ControlConcurrenciaConversacion control = new ControlConcurrenciaConversacion();
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, control, RELOJ, ZONA,
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                    Thread hilo = new Thread(r, "turno-prueba");
                    hilo.setDaemon(true);
                    return hilo;
                }));
        ConversacionMemoriaService memoria = mock(ConversacionMemoriaService.class);
        when(memoria.obtenerConversacionVigentePropia(eq("conv-1"), eq("ana"), eq(7L))).thenReturn(Optional.of(mock(Session.class)));
        when(memoria.estaCerrada("conv-1")).thenReturn(false);
        OperadorAutenticadoService ana = mock(OperadorAutenticadoService.class);
        when(ana.obtenerUsernameActual()).thenReturn(Optional.of("ana"));
        ConversacionController controlador = new ConversacionController(
                copiloto, clientesIdentificados(), new PresentadorEstados(), ZONA, memoria, control, ana, servicio);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controlador)
                .setMessageConverters(new MappingJackson2HttpMessageConverter()).build();
        MockHttpSession sesion = sesion("conv-1", 7L);
        String cuerpo = mvc.perform(post("/home/ejecuciones").session(sesion)
                        .param("consulta", "hola").param("conversacionId", "conv-1")
                        .param("envioId", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        assertThat(dentro.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        String id = new ObjectMapper().readTree(cuerpo).get("executionId").asText();
        var async = mvc.perform(get("/home/ejecuciones/" + id + "/eventos").session(sesion)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();
        seguir.countDown();
        mvc.perform(asyncDispatch(async)).andExpect(status().isOk());
        assertThat(async.getResponse().getContentAsString()).contains("AGENT_COMPLETED");

        CopilotoService fallo = mock(CopilotoService.class);
        when(fallo.responder(anyString(), any(), any(), anyString())).thenReturn(new RespuestaCopiloto(
                cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto.FALLO_MODELO, "hola", TipoBusqueda.HIBRIDA,
                RELOJ.instant(), List.of(), List.of(), List.of(), null, "fallo", List.of(), List.of(),
                new ResultadosBusqueda("hola", TipoBusqueda.HIBRIDA, List.of(), List.of())));
        ServicioEjecucionAgente servicioFallo = new ServicioEjecucionAgente(
                fallo, new ControlConcurrenciaConversacion(), RELOJ, ZONA, Runnable::run);
        String idFallo = servicioFallo.iniciar("ana", null, "conv-3", "envio-3", "hola", TipoBusqueda.HIBRIDA).executionId();
        assertThat(servicioFallo.buscar(idFallo).desde(0)).extracting(EventoAgente::eventType)
                .contains("AGENT_FAILED")
                .doesNotContain("AGENT_COMPLETED");
    }

    @Test
    void cancelarDespuesDeGuardarNoDejaElTurnoEnCursoNiMarcaUnaFallida() throws Exception {
        ConversacionMemoriaService memoria = mock(ConversacionMemoriaService.class);
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            assertThat(ActividadTurno.actual().aceptarResultado()).isTrue();
            return respuestaLocal(inv.getArgument(0));
        });
        java.util.concurrent.CountDownLatch dentro = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch seguir = new java.util.concurrent.CountDownLatch(1);
        when(copiloto.responder(anyString(), any(), any(), eq("conv-guardar"))).thenAnswer(inv -> {
            ActividadTurno.actual().aceptarResultado();
            dentro.countDown();
            assertThat(seguir.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            return respuestaLocal("guardar");
        });
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA,
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                    Thread hilo = new Thread(r, "guardar");
                    hilo.setDaemon(true);
                    return hilo;
                }), memoria);
        String id = servicio.iniciar("ana", null, "conv-guardar", "envio-g", "guardar", TipoBusqueda.HIBRIDA).executionId();
        org.assertj.core.api.Assertions.assertThat(dentro.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        assertThat(servicio.cancelar(servicio.buscar(id))).isFalse();
        assertThat(servicio.buscar(id).cancelado()).isFalse();
        seguir.countDown();
        for (int i = 0; i < 50 && !"COMPLETADA".equals(servicio.buscar(id).estado()); i++) {
            Thread.sleep(20);
        }
        assertThat(servicio.buscar(id).estado()).isEqualTo("COMPLETADA");
        assertThat(servicio.buscar(id).desde(0)).extracting(EventoAgente::eventType).contains("AGENT_COMPLETED");
        verify(memoria, never()).marcarPreguntaCancelada(any(), any(), anyBoolean(), any(), any(), any());

        ServicioEjecucionAgente fallos = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA, tarea -> { }, memoria);
        String idFallo = fallos.iniciar("ana", null, "conv-fallo", "envio-f", "fallo", TipoBusqueda.HIBRIDA).executionId();
        assertThat(fallos.buscar(idFallo).reclamar(ServicioEjecucionAgente.Estado.FALLIDA)).isTrue();
        assertThat(fallos.cancelar(fallos.buscar(idFallo))).isFalse();
        verify(memoria, never()).marcarPreguntaCancelada(any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    void unaPestanaLentaNoAbreHuecoEnLaOtra() throws Exception {
        java.util.concurrent.CountDownLatch dentro = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch seguir = new java.util.concurrent.CountDownLatch(1);
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            ActividadTurno.actual().iniciar("short_term_memory", "Leyendo la conversación");
            dentro.countDown();
            assertThat(seguir.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            ActividadTurno.actual().completar("short_term_memory", "Conversación leída");
            return respuestaLocal("hola");
        });
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA,
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                    Thread hilo = new Thread(r, "lento");
                    hilo.setDaemon(true);
                    return hilo;
                }));
        ServicioEjecucionAgente.Ejecucion ejecucion = servicio.buscar(servicio.iniciar(
                "ana", null, "conv-lenta", "envio-l", "hola", TipoBusqueda.HIBRIDA).executionId());
        assertThat(dentro.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter lento =
                new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(0L);
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter rapido =
                new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(0L);
        java.util.List<String> idsLento = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.List<String> idsRapido = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        long ultimoVisto = Long.parseLong(ejecucion.desde(0).getFirst().eventId());
        String pausa = ejecucion.desde(ultimoVisto).getLast().eventId();
        var lentoEnPausa = new java.util.concurrent.CountDownLatch(1);
        var finRapido = new java.util.concurrent.CountDownLatch(1);
        var finLento = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch soltar = new java.util.concurrent.CountDownLatch(1);
        ServicioEjecucionAgente.pausaEnvio = (emisor, evento) -> {
            (emisor == lento ? idsLento : idsRapido).add(evento.eventId());
            if ("AGENT_COMPLETED".equals(evento.eventType())) {
                (emisor == lento ? finLento : finRapido).countDown();
            }
            if (emisor == lento && pausa.equals(evento.eventId())) {
                lentoEnPausa.countDown();
                try {
                    soltar.await(5, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        try {
            ejecucion.reproducir(lento, ultimoVisto);
            ejecucion.reproducir(rapido, ultimoVisto);
            assertThat(lentoEnPausa.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            seguir.countDown();
            assertThat(finRapido.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(idsLento).endsWith(pausa);
            var esperados = ejecucion.desde(ultimoVisto).stream().map(EventoAgente::eventId).toList();
            assertThat(idsRapido).containsExactlyElementsOf(esperados).doesNotHaveDuplicates();
            soltar.countDown();
            assertThat(finLento.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(idsLento).containsExactlyElementsOf(esperados).doesNotHaveDuplicates();
            assertThat(Long.parseLong(idsLento.getFirst())).isEqualTo(ultimoVisto + 1);
            for (int i = 1; i < idsLento.size(); i++) {
                assertThat(Integer.parseInt(idsLento.get(i))).isEqualTo(Integer.parseInt(idsLento.get(i - 1)) + 1);
            }
        } finally {
            ServicioEjecucionAgente.pausaEnvio = null;
            seguir.countDown();
            soltar.countDown();
        }
    }

    @Test
    void cancelarConPreguntaYaGuardadaNoLaRepiteYElSegundoPostEspera() throws Exception {
        java.util.List<org.springframework.ai.session.SessionEvent> guardados = new java.util.ArrayList<>();
        cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService sesiones =
                mock(cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService.class);
        when(sesiones.getEventVersion(anyString())).thenReturn(0L);
        when(sesiones.appendEvents(anyString(), any(), anyLong())).thenAnswer(inv -> {
            guardados.addAll(inv.getArgument(1));
            return true;
        });
        when(sesiones.getEvents(anyString(), any(org.springframework.ai.session.EventFilter.class)))
                .thenAnswer(inv -> java.util.List.copyOf(guardados));
        ConversacionMemoriaService memoria = new ConversacionMemoriaService(
                sesiones, mock(org.springframework.ai.session.SessionRepository.class),
                mock(cloud.bigfito.rag.service.embeddings.EmbeddingsService.class),
                cloud.bigfito.rag.config.memoria.MemoriaProperties.porOmision(), RELOJ);
        memoria.marcarPreguntaCancelada("conv-1", "turno-previo", false, "ya pregunté", TipoBusqueda.HIBRIDA, RELOJ.instant());
        int usuariosPrevios = (int) guardados.stream().filter(e -> e.hasMessage()
                && e.getMessageType() == org.springframework.ai.chat.messages.MessageType.USER).count();
        CopilotoService copiloto = mock(CopilotoService.class);
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA, tarea -> { }, memoria);
        String id = servicio.iniciar("ana", null, "conv-1", "envio-c", "pregunta nueva", TipoBusqueda.HIBRIDA).executionId();
        ServicioEjecucionAgente.Ejecucion ejecucion = servicio.buscar(id);
        ejecucion.preguntaGuardada(true);
        guardados.add(org.springframework.ai.session.SessionEvent.builder()
                .id(java.util.UUID.randomUUID().toString()).sessionId("conv-1").timestamp(RELOJ.instant())
                .message(new org.springframework.ai.chat.messages.UserMessage("pregunta nueva"))
                .metadata("turn_id", ejecucion.turnId()).build());
        assertThat(servicio.cancelar(ejecucion)).isTrue();
        long usuarios = guardados.stream().filter(e -> e.hasMessage()
                && e.getMessageType() == org.springframework.ai.chat.messages.MessageType.USER
                && ejecucion.turnId().equals(String.valueOf(e.getMetadata().get("turn_id")))).count();
        long marcas = guardados.stream().filter(e -> "TURN_CANCELLED".equals(String.valueOf(e.getType()))
                && ejecucion.turnId().equals(String.valueOf(e.getMetadata().get("turn_id")))).count();
        assertThat(usuarios).isEqualTo(1);
        assertThat(marcas).isEqualTo(1);
        assertThat(usuariosPrevios).isEqualTo(1);

        java.util.concurrent.CountDownLatch dentro = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch soltar = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger exitos = new java.util.concurrent.atomic.AtomicInteger();
        ConversacionMemoriaService bloqueada = mock(ConversacionMemoriaService.class);
        org.mockito.Mockito.doAnswer(inv -> {
            dentro.countDown();
            try {
                soltar.await(2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("falló la marca");
        }).when(bloqueada).marcarPreguntaCancelada(any(), any(), anyBoolean(), any(), any(), any());
        ServicioEjecucionAgente pendiente = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA, tarea -> { }, bloqueada);
        String idPendiente = pendiente.iniciar("ana", null, "conv-p", "envio-p", "hola", TipoBusqueda.HIBRIDA).executionId();
        java.util.concurrent.Future<?> primero = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread hilo = new Thread(r, "cancel-1");
            hilo.setDaemon(true);
            return hilo;
        }).submit(() -> exitos.addAndGet(pendiente.cancelar(pendiente.buscar(idPendiente)) ? 1 : 0));
        assertThat(dentro.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        assertThat(pendiente.cancelar(pendiente.buscar(idPendiente))).isFalse();
        soltar.countDown();
        primero.get(2, java.util.concurrent.TimeUnit.SECONDS);
        assertThat(exitos).hasValue(0);
        assertThat(pendiente.buscar(idPendiente).estado()).isEqualTo("EN_CURSO");
        assertThat(pendiente.buscar(idPendiente).cancelado()).isFalse();
    }

    @Test
    void registrarNoEscribeSiLaCancelacionYaGano() {
        java.util.List<org.springframework.ai.session.SessionEvent> guardados = new java.util.ArrayList<>();
        cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService sesiones =
                mock(cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService.class);
        when(sesiones.appendEvents(anyString(), any(), anyLong())).thenAnswer(inv -> {
            guardados.addAll(inv.getArgument(1));
            return true;
        });
        ConversacionMemoriaService memoria = new ConversacionMemoriaService(
                sesiones, mock(org.springframework.ai.session.SessionRepository.class),
                mock(cloud.bigfito.rag.service.embeddings.EmbeddingsService.class),
                cloud.bigfito.rag.config.memoria.MemoriaProperties.porOmision(), RELOJ);
        CopilotoService copiloto = mock(CopilotoService.class);
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA, tarea -> { }, memoria);
        ServicioEjecucionAgente.Ejecucion ejecucion = servicio.buscar(servicio.iniciar(
                "ana", null, "conv-r", "envio-r", "hola", TipoBusqueda.HIBRIDA).executionId());
        assertThat(ejecucion.aceptarCancelacion()).isTrue();
        ActividadTurno.ejecutar(ejecucion, ejecucion.turnId(), () -> memoria.registrarRespuestaVerificada(
                "conv-r", ejecucion.turnId(), true, respuestaLocal("hola"), RELOJ.instant(), 0, java.util.List.of(), ZONA));
        assertThat(guardados).isEmpty();
    }

    @Test
    void elHistorialSeEncolaAntesDeLosEventosEnVivo() throws Exception {
        java.util.concurrent.CountDownLatch listo = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch seguir = new java.util.concurrent.CountDownLatch(1);
        var completadoEnRegistro = new java.util.concurrent.CountDownLatch(1);
        var finalizar = new java.util.concurrent.CountDownLatch(1);
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            ActividadTurno.actual().iniciar("short_term_memory", "Leyendo la conversación");
            listo.countDown();
            assertThat(seguir.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            ActividadTurno.actual().completar("short_term_memory", "Conversación leída");
            completadoEnRegistro.countDown();
            assertThat(finalizar.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            return respuestaLocal("hola");
        });
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA,
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                    Thread hilo = new Thread(r, "historial");
                    hilo.setDaemon(true);
                    return hilo;
                }));
        ServicioEjecucionAgente.Ejecucion ejecucion = servicio.buscar(servicio.iniciar(
                "ana", null, "conv-h", "envio-h", "hola", TipoBusqueda.HIBRIDA).executionId());
        assertThat(listo.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        java.util.concurrent.CountDownLatch enPausa = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch soltar = new java.util.concurrent.CountDownLatch(1);
        ServicioEjecucionAgente.antesDeRegistrar = () -> {
            enPausa.countDown();
            try {
                soltar.await(2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        };
        java.util.List<String> ids = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        var entregado = new java.util.concurrent.CountDownLatch(1);
        ServicioEjecucionAgente.pausaEnvio = (emisor, evento) -> {
            ids.add(evento.eventId());
            if ("AGENT_COMPLETED".equals(evento.eventType())) {
                entregado.countDown();
            }
        };
        long ultimoVisto = Long.parseLong(ejecucion.desde(0).getFirst().eventId());
        try (var suscriptor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            var canal = new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(0L);
            var suscripcion = suscriptor.submit(() -> ejecucion.reproducir(canal, ultimoVisto));
            assertThat(enPausa.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            seguir.countDown();
            assertThat(completadoEnRegistro.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            soltar.countDown();
            suscripcion.get(2, java.util.concurrent.TimeUnit.SECONDS);
            finalizar.countDown();
            assertThat(entregado.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            var eventos = ejecucion.desde(ultimoVisto);
            assertThat(eventos).extracting(EventoAgente::eventType)
                    .endsWith("AGENT_ACTIVITY", "AGENT_ACTIVITY", "RESPONSE_COMPLETED", "AGENT_COMPLETED");
            assertThat(ids).containsExactlyElementsOf(eventos.stream().map(EventoAgente::eventId).toList())
                    .doesNotHaveDuplicates();
            for (int i = 0; i < ids.size(); i++) {
                assertThat(Long.parseLong(ids.get(i))).isEqualTo(ultimoVisto + i + 1);
            }
        } finally {
            ServicioEjecucionAgente.antesDeRegistrar = null;
            ServicioEjecucionAgente.pausaEnvio = null;
            seguir.countDown();
            soltar.countDown();
            finalizar.countDown();
        }
    }

    @Test
    void siFallaLaMarcaElTurnoTerminadoNoQuedaHuérfano() throws Exception {
        java.util.concurrent.CountDownLatch dentro = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch soltar = new java.util.concurrent.CountDownLatch(1);
        ConversacionMemoriaService memoria = mock(ConversacionMemoriaService.class);
        org.mockito.Mockito.doAnswer(inv -> {
            dentro.countDown();
            try {
                soltar.await(2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("falló la marca");
        }).when(memoria).marcarPreguntaCancelada(any(), any(), anyBoolean(), any(), any(), any());
        java.util.concurrent.CountDownLatch enRespuesta = new java.util.concurrent.CountDownLatch(1);
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            enRespuesta.countDown();
            assertThat(dentro.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            return respuestaLocal("hola");
        });
        ControlConcurrenciaConversacion control = new ControlConcurrenciaConversacion();
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, control, RELOJ, ZONA,
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                    Thread hilo = new Thread(r, "marca");
                    hilo.setDaemon(true);
                    return hilo;
                }), memoria);
        String id = servicio.iniciar("ana", null, "conv-m", "envio-m", "hola", TipoBusqueda.HIBRIDA).executionId();
        assertThat(enRespuesta.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        java.util.concurrent.Future<Boolean> primero = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread hilo = new Thread(r, "cancel");
            hilo.setDaemon(true);
            return hilo;
        }).submit(() -> servicio.cancelar(servicio.buscar(id)));
        assertThat(dentro.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        assertThat(servicio.buscar(id).cancelacionPendiente()).isTrue();
        assertThat(servicio.cancelar(servicio.buscar(id))).isFalse();
        assertThat(servicio.iniciar("ana", null, "conv-m", "envio-otro", "otra", TipoBusqueda.HIBRIDA).error())
                .isEqualTo("turno_en_curso");
        assertThat(control.estaEnCurso("conv-m")).isTrue();
        soltar.countDown();
        assertThat(primero.get(2, java.util.concurrent.TimeUnit.SECONDS)).isFalse();
        for (int i = 0; i < 50 && (control.estaEnCurso("conv-m")
                || !"COMPLETADA".equals(servicio.buscar(id).estado())); i++) {
            Thread.sleep(20);
        }
        assertThat(servicio.buscar(id).estado()).isEqualTo("COMPLETADA");
        assertThat(servicio.buscar(id).cancelado()).isFalse();
        assertThat(control.estaEnCurso("conv-m")).isFalse();
        assertThat(servicio.buscar(id).desde(0)).extracting(EventoAgente::eventType)
                .contains("AGENT_COMPLETED").doesNotContain("AGENT_CANCELLED");
    }

    @Test
    void nuevosEnviosDepuranVistasVencidasSinReleerlas() {
        Reloj reloj = new Reloj(Instant.parse("2026-12-13T18:00:00Z"));
        AtomicInteger llamadas = new AtomicInteger();
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            llamadas.incrementAndGet();
            return respuestaLocal(inv.getArgument(0));
        });
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), reloj, ZONA, Runnable::run);
        java.util.List<String> ids = new java.util.ArrayList<>();
        java.util.List<String> turnos = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ServicioEjecucionAgente.Ejecucion creada = servicio.buscar(servicio.iniciar(
                    "ana", null, "c" + i, "e" + i, "texto-" + i, TipoBusqueda.HIBRIDA).executionId());
            ids.add(creada.executionId());
            turnos.add(creada.turnId());
        }
        reloj.avanzar(Duration.ofMinutes(4));
        for (int i = 0; i < 20; i++) {
            servicio.iniciar("ana", null, "n" + i, "en" + i, "nueva-" + i, TipoBusqueda.HIBRIDA);
        }
        for (int i = 0; i < ids.size(); i++) {
            ServicioEjecucionAgente.Ejecucion vieja = servicio.buscar(ids.get(i));
            assertThat(vieja).isNotNull();
            assertThat(vieja.resultado()).isNull();
            assertThat(vieja.eventosVigentes()).isFalse();
            assertThat(vieja.turnId()).isEqualTo(turnos.get(i));
        }
        assertThat(servicio.iniciar("ana", null, "c0", "e0", "texto-0", TipoBusqueda.HIBRIDA).executionId())
                .isEqualTo(ids.getFirst());
        assertThat(llamadas).hasValue(40);
        reloj.avanzar(Duration.ofMinutes(4));
        for (int i = 0; i < ServicioEjecucionAgente.TOPE_INDICE; i++) {
            servicio.iniciar("ana", null, "x" + i, "ex" + i, "extra-" + i, TipoBusqueda.HIBRIDA);
        }
        assertThat(servicio.buscar(ids.getFirst())).isNull();
    }

    @Test
    void suscribirTrasReclamarNoCierraAntesDelTerminal() throws Exception {
        java.util.concurrent.CountDownLatch enHueco = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch seguir = new java.util.concurrent.CountDownLatch(1);
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenReturn(respuestaLocal("hola"));
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, new ControlConcurrenciaConversacion(), RELOJ, ZONA,
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                    Thread hilo = new Thread(r, "cierre");
                    hilo.setDaemon(true);
                    return hilo;
                }));
        ServicioEjecucionAgente.despuesDeReclamar = () -> {
            enHueco.countDown();
            try {
                seguir.await(2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        };
        java.util.List<String> rapidos = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.List<String> lentos = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter rapido =
                new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(0L);
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter lento =
                new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(0L);
        java.util.concurrent.CountDownLatch soltarLento = new java.util.concurrent.CountDownLatch(1);
        ServicioEjecucionAgente.pausaEnvio = (canal, evento) -> {
            if (canal == lento) {
                lentos.add(evento.eventId());
                if (lentos.size() == 1) {
                    try {
                        soltarLento.await(2, java.util.concurrent.TimeUnit.SECONDS);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
            } else if (canal == rapido) {
                rapidos.add(evento.eventId());
            }
        };
        try {
            String id = servicio.iniciar("ana", null, "conv-cierre", "envio-cierre", "hola", TipoBusqueda.HIBRIDA).executionId();
            assertThat(enHueco.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(servicio.buscar(id).desde(0)).extracting(EventoAgente::eventType)
                    .doesNotContain("AGENT_COMPLETED");
            servicio.buscar(id).reproducir(lento, 1);
            servicio.buscar(id).reproducir(rapido, 1);
            seguir.countDown();
            java.util.List<String> esperados = java.util.List.of();
            for (int i = 0; i < 50; i++) {
                var tipos = servicio.buscar(id).desde(0).stream().map(EventoAgente::eventType).toList();
                esperados = servicio.buscar(id).desde(1).stream().map(EventoAgente::eventId).toList();
                if (!tipos.isEmpty() && "AGENT_COMPLETED".equals(tipos.getLast()) && rapidos.equals(esperados)) {
                    break;
                }
                Thread.sleep(20);
            }
            assertThat(servicio.buscar(id).desde(0)).extracting(EventoAgente::eventType).endsWith("AGENT_COMPLETED");
            assertThat(rapidos).containsExactlyElementsOf(esperados);
            assertThat(rapidos).doesNotHaveDuplicates();
            soltarLento.countDown();
            for (int i = 0; i < 50 && !lentos.equals(esperados); i++) {
                Thread.sleep(20);
            }
            assertThat(lentos).containsExactlyElementsOf(esperados);
            assertThat(lentos).doesNotHaveDuplicates();
        } finally {
            ServicioEjecucionAgente.despuesDeReclamar = null;
            ServicioEjecucionAgente.pausaEnvio = null;
            seguir.countDown();
            soltarLento.countDown();
        }
    }

    @Test
    void suscribirEnElHuecoDeFalloYCancelacionRecibeElTerminal() throws Exception {
        java.util.List<String> tipos = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.concurrent.CountDownLatch enHueco = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch seguir = new java.util.concurrent.CountDownLatch(1);
        CopilotoService fallo = mock(CopilotoService.class);
        when(fallo.responder(anyString(), any(), any(), anyString())).thenReturn(new RespuestaCopiloto(
                EstadoRespuestaCopiloto.FALLO_MODELO, "hola", TipoBusqueda.HIBRIDA, RELOJ.instant(),
                List.of(), List.of(), List.of(), null, "fallo", List.of(), List.of(),
                new ResultadosBusqueda("hola", TipoBusqueda.HIBRIDA, List.of(), List.of())));
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                fallo, new ControlConcurrenciaConversacion(), RELOJ, ZONA,
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                    Thread hilo = new Thread(r, "fallo-cierre");
                    hilo.setDaemon(true);
                    return hilo;
                }));
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter emisor =
                new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(0L);
        ServicioEjecucionAgente.pausaEnvio = (canal, evento) -> {
            if (canal == emisor) {
                tipos.add(evento.eventType());
            }
        };
        ServicioEjecucionAgente.despuesDeReclamar = () -> {
            enHueco.countDown();
            try {
                seguir.await(2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        };
        try {
            String id = servicio.iniciar("ana", null, "conv-f", "envio-f", "hola", TipoBusqueda.HIBRIDA).executionId();
            assertThat(enHueco.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            servicio.buscar(id).reproducir(emisor, 1);
            seguir.countDown();
            for (int i = 0; i < 50 && !tipos.contains("AGENT_FAILED"); i++) {
                Thread.sleep(20);
            }
            assertThat(tipos).contains("AGENT_FAILED").doesNotContain("AGENT_COMPLETED");
            assertThat(tipos).endsWith("AGENT_FAILED");
        } finally {
            ServicioEjecucionAgente.despuesDeReclamar = null;
            ServicioEjecucionAgente.pausaEnvio = null;
            seguir.countDown();
        }

        java.util.List<String> cancelados = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        ServicioEjecucionAgente quieto = new ServicioEjecucionAgente(
                mock(CopilotoService.class), new ControlConcurrenciaConversacion(), RELOJ, ZONA, tarea -> { });
        String idCancel = quieto.iniciar("ana", null, "conv-x", "envio-x", "hola", TipoBusqueda.HIBRIDA).executionId();
        ServicioEjecucionAgente.Ejecucion ejecucion = quieto.buscar(idCancel);
        org.springframework.web.servlet.mvc.method.annotation.SseEmitter canal =
                new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(0L);
        ServicioEjecucionAgente.pausaEnvio = (emisorCancel, evento) -> {
            if (emisorCancel == canal) {
                cancelados.add(evento.eventType());
            }
        };
        ServicioEjecucionAgente.despuesDeReclamar = () -> ejecucion.reproducir(canal, 0);
        try {
            assertThat(quieto.cancelar(ejecucion)).isTrue();
            for (int i = 0; i < 50 && !cancelados.contains("AGENT_CANCELLED"); i++) {
                Thread.sleep(20);
            }
            assertThat(cancelados).endsWith("AGENT_CANCELLED");
        } finally {
            ServicioEjecucionAgente.despuesDeReclamar = null;
            ServicioEjecucionAgente.pausaEnvio = null;
        }
    }

    @Test
    void cancelarDuranteAppendEventDejaUnaPreguntaYSuMarca() throws Exception {
        java.util.List<String> orden = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.concurrent.CountDownLatch enMarca = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch soltar = new java.util.concurrent.CountDownLatch(1);
        org.springframework.ai.session.SessionService delegado = mock(org.springframework.ai.session.SessionService.class);
        when(delegado.getEventVersion(anyString())).thenReturn(0L);
        when(delegado.appendEvents(anyString(), any(), anyLong())).thenAnswer(inv -> {
            enMarca.countDown();
            assertThat(soltar.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            for (SessionEvent evento : inv.<List<SessionEvent>>getArgument(1)) {
                orden.add(etiqueta(evento));
            }
            return true;
        });
        TurnoMemoriaSessionService sesiones = new TurnoMemoriaSessionService(delegado);
        ConversacionMemoriaService memoria = new ConversacionMemoriaService(
                sesiones, mock(SessionRepository.class),
                mock(cloud.bigfito.rag.service.embeddings.EmbeddingsService.class),
                MemoriaProperties.porOmision(), RELOJ);
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                mock(CopilotoService.class), new ControlConcurrenciaConversacion(), RELOJ, ZONA, tarea -> { }, memoria);
        ServicioEjecucionAgente.Ejecucion ejecucion = servicio.buscar(servicio.iniciar(
                "ana", null, "conv-u", "envio-u", "hola", TipoBusqueda.HIBRIDA).executionId());
        java.util.concurrent.Future<Boolean> marca = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread hilo = new Thread(r, "marca-user");
            hilo.setDaemon(true);
            return hilo;
        }).submit((java.util.concurrent.Callable<Boolean>) () -> servicio.cancelar(ejecucion));
        assertThat(enMarca.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        java.util.concurrent.Future<?> pregunta = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread hilo = new Thread(r, "pregunta-user");
            hilo.setDaemon(true);
            return hilo;
        }).submit(() -> ActividadTurno.ejecutar(ejecucion, ejecucion.turnId(), () -> {
            try (TurnoMemoriaSessionService.AmbitoTurno ambito = sesiones.abrirAmbitoTurno(
                    "conv-u", ejecucion.turnId(), "hibrida")) {
                sesiones.appendEvent(SessionEvent.builder()
                        .id(java.util.UUID.randomUUID().toString())
                        .sessionId("conv-u")
                        .timestamp(RELOJ.instant())
                        .message(new org.springframework.ai.chat.messages.UserMessage("hola"))
                        .build());
            }
        }));
        Thread.sleep(30);
        soltar.countDown();
        assertThat(marca.get(2, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(true);
        pregunta.get(2, java.util.concurrent.TimeUnit.SECONDS);
        assertThat(orden).containsExactly("USER", "TURN_CANCELLED");

        org.springframework.ai.session.SessionService roto = mock(org.springframework.ai.session.SessionService.class);
        when(roto.getEventVersion(anyString())).thenReturn(0L);
        org.mockito.Mockito.doThrow(new IllegalStateException("falló la pregunta")).when(roto).appendEvent(any());
        java.util.List<String> lote = new java.util.ArrayList<>();
        when(roto.appendEvents(anyString(), any(), anyLong())).thenAnswer(inv -> {
            for (SessionEvent evento : inv.<List<SessionEvent>>getArgument(1)) {
                lote.add(etiqueta(evento));
            }
            return true;
        });
        TurnoMemoriaSessionService sesionesRotas = new TurnoMemoriaSessionService(roto);
        ConversacionMemoriaService memoriaRota = new ConversacionMemoriaService(
                sesionesRotas, mock(SessionRepository.class),
                mock(cloud.bigfito.rag.service.embeddings.EmbeddingsService.class),
                MemoriaProperties.porOmision(), RELOJ);
        ServicioEjecucionAgente servicioRoto = new ServicioEjecucionAgente(
                mock(CopilotoService.class), new ControlConcurrenciaConversacion(), RELOJ, ZONA, tarea -> { }, memoriaRota);
        ServicioEjecucionAgente.Ejecucion sinPregunta = servicioRoto.buscar(servicioRoto.iniciar(
                "ana", null, "conv-r2", "envio-r2", "hola", TipoBusqueda.HIBRIDA).executionId());
        ActividadTurno.ejecutar(sinPregunta, sinPregunta.turnId(), () -> {
            try (TurnoMemoriaSessionService.AmbitoTurno ambito = sesionesRotas.abrirAmbitoTurno(
                    "conv-r2", sinPregunta.turnId(), "hibrida")) {
                org.assertj.core.api.Assertions.assertThatThrownBy(() -> sesionesRotas.appendEvent(SessionEvent.builder()
                                .id(java.util.UUID.randomUUID().toString())
                                .sessionId("conv-r2")
                                .timestamp(RELOJ.instant())
                                .message(new org.springframework.ai.chat.messages.UserMessage("hola"))
                                .build()))
                        .isInstanceOf(IllegalStateException.class);
            }
        });
        assertThat(sinPregunta.preguntaYaGuardada()).isFalse();
        assertThat(servicioRoto.cancelar(sinPregunta)).isTrue();
        assertThat(lote).containsExactly("USER", "TURN_CANCELLED");
    }

    @Test
    void trasVencerSseYHomeReutilizanElMismoTurno() throws Exception {
        Reloj reloj = new Reloj(Instant.parse("2026-12-13T18:00:00Z"));
        AtomicInteger llamadas = new AtomicInteger();
        CopilotoService copiloto = mock(CopilotoService.class);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            llamadas.incrementAndGet();
            return respuestaLocal(inv.getArgument(0));
        });
        ConversacionMemoriaService memoria = mock(ConversacionMemoriaService.class);
        when(memoria.obtenerConversacionVigentePropia(anyString(), eq("ana"), eq(7L)))
                .thenReturn(Optional.of(mock(Session.class)));
        when(memoria.estaCerrada(anyString())).thenReturn(false);
        when(memoria.listarEventosConexionAgente(anyString())).thenReturn(List.of());
        cloud.bigfito.rag.model.conversacion.VistaTurno vista = cloud.bigfito.rag.model.conversacion.VistaTurno.desde(
                respuestaLocal("hola"), ZONA);
        when(memoria.vistaDelTurno(anyString(), anyString(), eq(ZONA))).thenReturn(Optional.of(vista));
        when(memoria.listarTurnosDeConversacion(anyString(), eq(ZONA))).thenReturn(List.of(vista));
        when(memoria.asegurarConversacionConIdReservado(anyString(), anyString(), eq(7L))).thenAnswer(inv -> {
            Session sesionActiva = mock(Session.class);
            when(sesionActiva.id()).thenReturn(inv.getArgument(0));
            return sesionActiva;
        });
        ControlConcurrenciaConversacion control = new ControlConcurrenciaConversacion();
        ServicioEjecucionAgente servicio = new ServicioEjecucionAgente(
                copiloto, control, reloj, ZONA, Runnable::run, memoria);
        OperadorAutenticadoService ana = mock(OperadorAutenticadoService.class);
        when(ana.obtenerUsernameActual()).thenReturn(Optional.of("ana"));
        ConversacionController controlador = new ConversacionController(
                copiloto, clientesIdentificados(), new PresentadorEstados(), ZONA, memoria, control, ana, servicio);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controlador)
                .setMessageConverters(new MappingJackson2HttpMessageConverter())
                .setViewResolvers((nombre, locale) -> (modelo, peticion, respuesta) -> { })
                .build();
        MockHttpSession sesion = sesion("conv-1", 7L);
        String envio = "22222222-2222-2222-2222-222222222222";
        String cuerpo = mvc.perform(post("/home/ejecuciones").session(sesion)
                        .param("consulta", "hola").param("conversacionId", "conv-1").param("envioId", envio))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String id = new ObjectMapper().readTree(cuerpo).get("executionId").asText();
        String turnId = servicio.buscar(id).turnId();
        reloj.avanzar(Duration.ofMinutes(4));
        mvc.perform(get("/home/ejecuciones/" + id + "/eventos").session(sesion)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isGone());
        mvc.perform(get("/home/ejecuciones/" + id).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("COMPLETADA"));
        mvc.perform(post("/home").session(sesion)
                        .param("consulta", "hola").param("modo", "hibrida")
                        .param("conversacionId", "conv-1").param("envioId", envio))
                .andExpect(status().isOk())
                .andExpect(view().name("home"));
        assertThat(llamadas).hasValue(1);
        assertThat(servicio.buscar(id).turnId()).isEqualTo(turnId);

        MockHttpSession otra = sesion("conv-2", 7L);
        String envio2 = "33333333-3333-3333-3333-333333333333";
        mvc.perform(post("/home").session(otra)
                        .param("consulta", "hola").param("modo", "hibrida")
                        .param("conversacionId", "conv-2").param("envioId", envio2))
                .andExpect(status().isOk())
                .andExpect(view().name("home"));
        reloj.avanzar(Duration.ofMinutes(4));
        mvc.perform(post("/home/ejecuciones").session(otra)
                        .param("consulta", "hola").param("conversacionId", "conv-2").param("envioId", envio2))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.repetido").value(true));
        mvc.perform(post("/home").session(otra)
                        .param("consulta", "hola").param("modo", "hibrida")
                        .param("conversacionId", "conv-2").param("envioId", envio2))
                .andExpect(status().isOk());
        assertThat(llamadas).hasValue(2);
    }

    @Test
    void siFallaLaMarcaConElTrabajadorPendienteNoSeAnunciaUnaTerminacion() {
        var tareas = new ArrayDeque<Runnable>();
        var caso = new TurnosLocales(tareas::add);
        var turno = caso.iniciar();
        org.mockito.Mockito.doThrow(new DataAccessResourceFailureException("falló la marca"))
                .when(caso.memoria).marcarPreguntaCancelada(anyString(), anyString(), anyBoolean(),
                        anyString(), any(), any());
        var respuesta = caso.controlador.cancelarEjecucion(turno.executionId(), caso.id, caso.http);
        assertThat(respuesta.getStatusCode().value()).isEqualTo(409);
        assertThat(respuesta.getBody()).containsEntry("estado", "EN_CURSO")
                .containsEntry("error", "cancelacion_no_confirmada").doesNotContainKey("marca");
        assertThat(caso.control.estaEnCurso(caso.id)).isTrue();
        tareas.remove().run();
        caso.verificarTerminal(turno, "AGENT_COMPLETED", "COMPLETADA");
        assertThat(caso.historial()).containsExactly("USER", "ASSISTANT");
    }

    @Test
    void siFallanTrabajadorYMarcaSePublicaUnFalloYSeAdmiteElSiguienteEnvio() throws Exception {
        var tareas = new ArrayDeque<Runnable>();
        var caso = new TurnosLocales(tareas::add);
        var fallo = new CountDownLatch(1);
        doAnswer(inv -> {
            fallo.countDown();
            throw new DataAccessResourceFailureException("falló el trabajador");
        }).doCallRealMethod().when(caso.memoria).contarMensajesVistaActiva(caso.id);
        var turno = caso.iniciar();
        var cancelacion = caso.iniciarMarca(turno, false);
        Thread trabajo = Thread.startVirtualThread(tareas.remove());
        try {
            esperar(fallo);
            assertThat(trabajo.join(Duration.ofMillis(100))).isFalse();
            assertThat(caso.control.estaEnCurso(caso.id)).isTrue();
        } finally {
            caso.soltarMarca.countDown();
        }
        assertThat(cancelacion.get(5, TimeUnit.SECONDS)).isFalse();
        assertThat(trabajo.join(Duration.ofSeconds(5))).isTrue();
        caso.verificarTerminal(turno, "AGENT_FAILED", "FALLIDA");
        assertThat(caso.recuperar(turno)).doesNotContainKeys("turno", "marca");
        assertThat(caso.llamadas).hasValue(0);
        caso.enviarOtro();
        tareas.remove().run();
        assertThat(caso.llamadas).hasValue(1);
    }

    @Test
    void laRespuestaVerificadaEsperaLaMarcaYSeGuardaUnaSolaVezSiFalla() throws Exception {
        comprobarEscrituraConcurrente(false);
    }

    @Test
    void laMarcaConfirmadaDescartaLaRespuestaVerificadaYDejaUnaSolaPregunta() throws Exception {
        comprobarEscrituraConcurrente(true);
    }

    private static void comprobarEscrituraConcurrente(boolean confirmar) throws Exception {
        var tareas = new ArrayDeque<Runnable>();
        var caso = new TurnosLocales(tareas::add);
        var enModelo = new CountDownLatch(1);
        var soltarModelo = new CountDownLatch(1);
        var enEscritura = new CountDownLatch(1);
        caso.duranteModelo = () -> {
            enModelo.countDown();
            esperar(soltarModelo);
        };
        doAnswer(inv -> {
            enEscritura.countDown();
            return inv.callRealMethod();
        }).when(caso.memoria).registrarRespuestaVerificada(anyString(), anyString(), anyBoolean(),
                any(), any(), anyInt(), any(), any());
        var turno = caso.iniciar();
        var trabajo = Thread.startVirtualThread(tareas.remove());
        esperar(enModelo);
        var cancelacion = caso.iniciarMarca(turno, confirmar);
        try {
            soltarModelo.countDown();
            esperar(enEscritura);
            assertThat(trabajo.join(Duration.ofMillis(100))).isFalse();
            assertThat(turno.terminal()).isFalse();
            assertThat(caso.control.estaEnCurso(caso.id)).isTrue();
            assertThat(caso.historial()).containsExactly("USER");
        } finally {
            caso.soltarMarca.countDown();
        }
        assertThat(cancelacion.get(5, TimeUnit.SECONDS)).isEqualTo(confirmar);
        assertThat(trabajo.join(Duration.ofSeconds(5))).isTrue();
        assertThat(caso.llamadas).hasValue(1);
        assertThat(caso.historial()).containsExactly("USER", confirmar ? "TURN_CANCELLED" : "ASSISTANT");
        assertThat(caso.sesiones.getEvents(caso.id, EventFilter.all()))
                .allMatch(evento -> turno.turnId().equals(evento.getMetadata().get("turn_id")));
        caso.verificarTerminal(turno, confirmar ? "AGENT_CANCELLED" : "AGENT_COMPLETED",
                confirmar ? "CANCELADA" : "COMPLETADA");
        caso.reloj.avanzar(Duration.ofMinutes(4));
        var recuperado = caso.recuperar(turno);
        assertThat(turno.resultado()).isNull();
        if (confirmar) {
            assertThat(recuperado).containsEntry("marca", ServicioEjecucionAgente.MARCA)
                    .containsEntry("consulta", TurnosLocales.CONSULTA).doesNotContainKey("turno");
        } else {
            var vista = caso.memoria.vistaDelTurno(caso.id, turno.turnId(), ZONA).orElseThrow();
            assertThat(vista.consulta()).isEqualTo(TurnosLocales.CONSULTA);
            assertThat(vista.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
            assertThat(recuperado).containsEntry("turno", vista).doesNotContainKey("marca");
        }
    }

    @Test
    void unClasicoRepetidoPorSseCierraCon410YPermiteRecuperarElResultado() throws Exception {
        var caso = new TurnosLocales(Runnable::run);
        var vista = caso.clasico();
        var turno = caso.iniciar();
        MockMvc mvc = MockMvcBuilders.standaloneSetup(caso.controlador).build();
        mvc.perform(get("/home/ejecuciones/{id}/eventos", turno.executionId()).session(caso.http)
                        .param("conversacionId", caso.id).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isGone())
                .andExpect(request().asyncNotStarted());
        mvc.perform(get("/home/ejecuciones/{id}", turno.executionId()).session(caso.http))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turno.consulta").value(vista.consulta()));
        assertThat(caso.llamadas).hasValue(1);
    }

    @Test
    void ambosCanalesRecuperanAEnLugarDeBTrasDesalojarLosDosIndices() throws Exception {
        for (boolean clasico : List.of(false, true)) {
            var caso = new TurnosLocales(Runnable::run);
            if (clasico) {
                caso.clasico();
            }
            var turno = clasico ? caso.porClave() : caso.iniciar();
            caso.enviarOtro();
            assertThat(caso.llamadas).hasValue(2);
            caso.desalojar();
            assertThat(caso.servicio.buscar(turno.executionId())).isNull();
            int antes = caso.llamadas.get();
            if (clasico) {
                assertThat(caso.iniciar().executionId()).isEqualTo(turno.executionId());
            } else {
                assertThat(caso.clasico().consulta()).isEqualTo(TurnosLocales.CONSULTA);
            }
            var repetido = caso.iniciar();
            assertThat(repetido.executionId()).isEqualTo(turno.executionId());
            assertThat(repetido.turnId()).isEqualTo(turno.turnId());
            var vista = caso.memoria.vistaDelTurno(caso.id, turno.turnId(), ZONA).orElseThrow();
            assertThat(caso.recuperar(turno)).containsEntry("turno", vista);
            assertThat(vista.consulta()).isEqualTo(TurnosLocales.CONSULTA);
            assertThat(caso.historial()).containsExactly("USER", "ASSISTANT", "USER", "ASSISTANT");
            assertThat(caso.llamadas).hasValue(antes);
            verificarIndices(caso.servicio);
        }
    }

    @Test
    void elIdOriginalCanceladoConservaLaMarcaYLaTitularidadTrasElDesalojo() throws Exception {
        var tareas = new ArrayDeque<Runnable>();
        var caso = new TurnosLocales(tareas::add);
        var turno = caso.iniciar();
        assertThat(caso.servicio.cancelar(turno)).isTrue();
        tareas.remove().run();
        caso.enviarOtro();
        tareas.remove().run();
        caso.reloj.avanzar(Duration.ofMinutes(4));
        for (int i = 0; i < 49; i++) {
            caso.iniciarAuxiliar();
            tareas.remove().run();
        }
        assertThat(caso.servicio.buscar(turno.executionId())).isNull();
        when(caso.operador.obtenerUsernameActual()).thenReturn(Optional.of("otro"));
        assertThat(caso.controlador.recuperarEjecucion(turno.executionId(), caso.id, caso.http)
                .getStatusCode().value()).isEqualTo(403);
        when(caso.operador.obtenerUsernameActual()).thenReturn(Optional.of("ana"));
        assertThat(caso.recuperar(turno)).containsEntry("estado", "CANCELADA")
                .containsEntry("marca", ServicioEjecucionAgente.MARCA)
                .containsEntry("consulta", TurnosLocales.CONSULTA).doesNotContainKey("turno");
        assertThat(caso.iniciar().turnId()).isEqualTo(turno.turnId());
        assertThat(caso.historial()).containsExactly("USER", "TURN_CANCELLED", "USER", "ASSISTANT");
    }

    @Test
    void sesentaYSeisClasicosRespetanAmbosTopesYLaEjecucionActiva() throws Exception {
        var tareas = new ArrayDeque<Runnable>();
        var caso = new TurnosLocales(tareas::add);
        var activa = caso.iniciarAuxiliar();
        for (int i = 0; i < 66; i++) {
            caso.reloj.avanzar(Duration.ofMinutes(4));
            caso.envio = UUID.randomUUID().toString();
            caso.clasico();
            verificarIndices(caso.servicio);
        }
        assertThat(caso.servicio.buscar(activa.executionId()).terminal()).isFalse();
        assertThat(caso.llamadas).hasValue(66);
        tareas.remove().run();
        assertThat(caso.servicio.buscar(activa.executionId()).terminal()).isTrue();
    }

    private static void verificarIndices(ServicioEjecucionAgente servicio) throws Exception {
        var porId = ServicioEjecucionAgente.class.getDeclaredField("porId");
        var porEnvio = ServicioEjecucionAgente.class.getDeclaredField("porEnvio");
        porId.setAccessible(true);
        porEnvio.setAccessible(true);
        Map<?, ?> ids = (Map<?, ?>) porId.get(servicio);
        Map<?, ?> envios = (Map<?, ?>) porEnvio.get(servicio);
        assertThat(ids.size()).isBetween(1, ServicioEjecucionAgente.TOPE_INDICE);
        assertThat(envios.size()).isEqualTo(ids.size());
        assertThat(ids.keySet().equals(java.util.Set.copyOf(envios.values()))).isTrue();
    }

    private static void esperar(CountDownLatch barrera) {
        try {
            assertThat(barrera.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError(ex);
        }
    }

    private static final class TurnosLocales {
        static final String CONSULTA = "¿Cuál es el costo de envío?";
        final AtomicInteger llamadas = new AtomicInteger();
        final CountDownLatch soltarMarca = new CountDownLatch(1);
        final ControlConcurrenciaConversacion control = new ControlConcurrenciaConversacion();
        final Reloj reloj = new Reloj(RELOJ.instant());
        final MockHttpSession http = new MockHttpSession();
        final OperadorAutenticadoService operador = mock(OperadorAutenticadoService.class);
        final TurnoMemoriaSessionService sesiones;
        final ConversacionMemoriaService memoria;
        final ServicioEjecucionAgente servicio;
        final ConversacionController controlador;
        final String id;
        String envio = UUID.randomUUID().toString();
        Runnable duranteModelo = () -> { };

        TurnosLocales(Executor executor) {
            var repo = InMemorySessionRepository.builder().build();
            var propiedades = MemoriaProperties.porOmision();
            sesiones = new TurnoMemoriaSessionService(repo, propiedades);
            var vectores = mock(EmbeddingsService.class);
            when(vectores.vectorizarDocumento(anyString())).thenReturn(Collections.nCopies(1024, 0.03125d));
            memoria = spy(new ConversacionMemoriaService(sesiones, repo, vectores, propiedades, RELOJ));
            id = memoria.asegurarConversacionActiva(null, "ana", 7L).id();
            http.setAttribute(ClienteController.CLIENTE_SESION, 7L);
            http.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, id);
            when(operador.obtenerUsernameActual()).thenReturn(Optional.of("ana"));
            var busqueda = mock(BusquedaConocimientoService.class);
            when(busqueda.esFuenteVigente(any(), any())).thenReturn(true);
            when(busqueda.buscar(anyString(), any(), anyInt())).thenReturn(
                    new ResultadosBusqueda(CONSULTA, TipoBusqueda.HIBRIDA, List.of(), List.of(politica())));
            ChatModel modelo = prompt -> {
                llamadas.incrementAndGet();
                duranteModelo.run();
                String texto = """
                        {"informacionSuficiente":true,"respuestaDirecta":[{"texto":"El costo de envío es de 50 pesos.",
                        "tipo":"FUENTE","fuenteId":"POL-ENVI-001#1","citaTextual":"El costo de envío es de 50 pesos."}],
                        "detalles":[],"condiciones":[],"explicacion":""}
                        """;
                return new ChatResponse(List.of(new Generation(new AssistantMessage(texto))));
            };
            var copiloto = new CopilotoService(busqueda, ChatClient.builder(modelo).build(),
                    CopilotoProperties.basicas(5, Duration.ofSeconds(30)), RELOJ, () -> true,
                    new ClassPathResource("prompts/instrucciones-sistema.txt"), null, null, null, memoria, ZONA);
            servicio = new ServicioEjecucionAgente(copiloto, control, reloj, ZONA, executor, memoria);
            controlador = new ConversacionController(copiloto, clientesIdentificados(), new PresentadorEstados(),
                    ZONA, memoria, control, operador, servicio);
        }

        ServicioEjecucionAgente.Ejecucion iniciar() {
            var respuesta = controlador.iniciarEjecucion(CONSULTA, "hibrida", id, envio, http);
            assertThat(respuesta.getStatusCode().value()).isEqualTo(202);
            return servicio.buscar((String) respuesta.getBody().get("executionId"));
        }

        ServicioEjecucionAgente.Ejecucion porClave() {
            String clave = ServicioEjecucionAgente.claveEnvio(id, envio, CONSULTA, TipoBusqueda.HIBRIDA);
            return servicio.buscar(servicio.arranqueDeClave(clave).executionId());
        }

        VistaTurno clasico() {
            var modelo = new ExtendedModelMap();
            var respuesta = new MockHttpServletResponse();
            controlador.procesarConsulta(CONSULTA, "hibrida", id, envio, modelo, http, respuesta);
            assertThat(respuesta.getStatus()).isEqualTo(200);
            assertThat(modelo.getAttribute("vista")).isInstanceOf(VistaTurno.class);
            return (VistaTurno) modelo.getAttribute("vista");
        }

        void enviarOtro() {
            var respuesta = controlador.iniciarEjecucion("¿Cuánto cuesta el envío a domicilio?",
                    "hibrida", id, UUID.randomUUID().toString(), http);
            assertThat(respuesta.getStatusCode().value()).isEqualTo(202);
            assertThat(respuesta.getBody()).containsEntry("repetido", false);
        }

        ServicioEjecucionAgente.Arranque iniciarAuxiliar() {
            var otra = memoria.asegurarConversacionActiva(null, "ana", null).id();
            return servicio.iniciar("ana", null, otra, UUID.randomUUID().toString(), "hola", TipoBusqueda.HIBRIDA);
        }

        void desalojar() {
            reloj.avanzar(Duration.ofMinutes(4));
            for (int i = 0; i < 49; i++) {
                iniciarAuxiliar();
            }
        }

        FutureTask<Boolean> iniciarMarca(ServicioEjecucionAgente.Ejecucion turno, boolean confirmar) {
            var dentro = new CountDownLatch(1);
            doAnswer(inv -> {
                dentro.countDown();
                esperar(soltarMarca);
                if (!confirmar) {
                    throw new DataAccessResourceFailureException("falló la marca");
                }
                return inv.callRealMethod();
            }).when(memoria).marcarPreguntaCancelada(anyString(), anyString(), anyBoolean(), anyString(), any(), any());
            var tarea = new FutureTask<>(() -> servicio.cancelar(turno));
            Thread.startVirtualThread(tarea);
            esperar(dentro);
            return tarea;
        }

        List<String> historial() {
            return sesiones.getEvents(id, EventFilter.all()).stream()
                    .map(e -> e.hasMessage() ? e.getMessageType().toString() : e.getType().toString()).toList();
        }

        Map<String, Object> recuperar(ServicioEjecucionAgente.Ejecucion turno) {
            var respuesta = controlador.recuperarEjecucion(turno.executionId(), id, http);
            assertThat(respuesta.getStatusCode().value()).isEqualTo(200);
            return respuesta.getBody();
        }

        void verificarTerminal(ServicioEjecucionAgente.Ejecucion turno, String terminal, String estado) {
            assertThat(control.estaEnCurso(id)).isFalse();
            assertThat(recuperar(turno)).containsEntry("estado", estado);
            assertThat(turno.desde(0)).extracting(EventoAgente::eventType)
                    .filteredOn(tipo -> List.of("AGENT_CANCELLED", "AGENT_FAILED", "AGENT_COMPLETED").contains(tipo))
                    .containsExactly(terminal);
        }
    }

    private static String etiqueta(SessionEvent evento) {
        if (evento.hasMessage() && evento.getMessageType() == org.springframework.ai.chat.messages.MessageType.USER) {
            return "USER";
        }
        return String.valueOf(evento.getType());
    }

    private static RespuestaCopiloto respuestaLocal(String consulta) {
        return new RespuestaCopiloto(
                EstadoRespuestaCopiloto.SIN_INFORMACION, consulta, TipoBusqueda.HIBRIDA, RELOJ.instant(),
                List.of(), List.of(), List.of(), "listo", null, List.of(), List.of(),
                new ResultadosBusqueda(consulta, TipoBusqueda.HIBRIDA, List.of(), List.of()));
    }

    private static ResultadoFuente politica() {
        return new ResultadoFuente(
                1, 0.95d, "POL-ENVI-001#1", ColeccionConocimiento.POLICY, "POL-ENVI-001", 1,
                "Envío", "Costo", "El costo de envío es de 50 pesos.", null, "El costo de envío es de 50 pesos.",
                "policy", "shipping", null, null, "es", "2026-01-01", null, null,
                "activo", 4, false, new OrigenHibrido(1, 1, 0.95d));
    }

    private static ClienteService clientesIdentificados() {
        var clientes = mock(ClienteService.class);
        var perfil = mock(cloud.bigfito.rag.model.cliente.ClientePerfil.class);
        when(perfil.clienteId()).thenReturn(7L);
        when(clientes.revalidar(7L)).thenReturn(Optional.of(perfil));
        return clientes;
    }

    private static MockHttpSession sesion(String conversacionId, long clienteId) {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, conversacionId);
        sesion.setAttribute(ClienteController.CLIENTE_SESION, clienteId);
        return sesion;
    }

    private static final class Grabacion implements NotificadorActividad {
        private final List<String> tipos = new ArrayList<>();
        private final List<String> estados = new ArrayList<>();
        private final List<String> textos = new ArrayList<>();
        private boolean cancelada;
        private String cancelarEn;

        @Override
        public void iniciar(String tipo, String mensaje) {
            anotar(tipo, "RUNNING", mensaje);
        }

        @Override
        public void completar(String tipo, String mensaje) {
            anotar(tipo, "COMPLETED", mensaje);
        }

        @Override
        public void fallar(String tipo, String mensaje) {
            anotar(tipo, "FAILED", mensaje);
        }

        @Override
        public boolean cancelado() {
            return cancelada;
        }

        private void anotar(String tipo, String estado, String mensaje) {
            tipos.add(tipo);
            estados.add(tipo + ":" + estado);
            textos.add(mensaje);
            if ((tipo + ":" + estado).equals(cancelarEn)) {
                cancelada = true;
            }
        }
    }

    private static final class Reloj extends Clock {
        private Instant ahora;

        private Reloj(Instant ahora) {
            this.ahora = ahora;
        }

        private void avanzar(Duration delta) {
            ahora = ahora.plus(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    @Test
    void soloUnFalloDeVectoresEnBusquedaHibridaOfreceTextoYConservaElHilo() {
        var copiloto = mock(CopilotoService.class);
        var memoria = mock(ConversacionMemoriaService.class);
        var operador = mock(OperadorAutenticadoService.class);
        when(operador.obtenerUsernameActual()).thenReturn(Optional.of("ana"));
        when(memoria.obtenerConversacionVigentePropia("conv-1", "ana", 7L))
                .thenReturn(Optional.of(mock(Session.class)));
        var causa = new cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings(
                cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings.Codigo.SERVICIO_NO_DISPONIBLE,
                "detalle interno de prueba");
        when(copiloto.responder("plazo", TipoBusqueda.HIBRIDA, 7L, "conv-1"))
                .thenThrow(new IllegalStateException(causa));
        when(copiloto.responder("plazo", TipoBusqueda.TEXTO, 7L, "conv-1"))
                .thenReturn(respuestaLocal("plazo"));
        when(copiloto.responder("otra", TipoBusqueda.HIBRIDA, 7L, "conv-1"))
                .thenThrow(new IllegalStateException("fallo ajeno"));
        when(copiloto.responder("otra", TipoBusqueda.TEXTO, 7L, "conv-1")).thenThrow(causa);
        var clientes = mock(ClienteService.class);
        var perfil = mock(cloud.bigfito.rag.model.cliente.ClientePerfil.class);
        when(perfil.clienteId()).thenReturn(7L);
        when(clientes.revalidar(7L)).thenReturn(Optional.of(perfil));
        var control = new ControlConcurrenciaConversacion();
        var servicio = new ServicioEjecucionAgente(copiloto, control, RELOJ, ZONA, Runnable::run);
        var controlador = new ConversacionController(copiloto, clientes,
                new PresentadorEstados(), ZONA, memoria, control, operador, servicio);
        var http = sesion("conv-1", 7L);
        var inicio = servicio.iniciar("ana", 7L, "conv-1", "envio-1", "plazo", TipoBusqueda.HIBRIDA);
        var sinCliente = sesion("conv-1", 7L);
        sinCliente.removeAttribute(ClienteController.CLIENTE_SESION);
        var rechazo = controlador.recuperarEjecucion(inicio.executionId(), "conv-1", sinCliente);
        assertThat(rechazo.getStatusCode().value()).isEqualTo(409);
        assertThat(rechazo.getBody()).containsEntry("error", "contexto_desactualizado")
                .doesNotContainKeys("motivo", "mensaje");

        var recuperada = controlador.recuperarEjecucion(inicio.executionId(), "conv-1", http);
        assertThat(recuperada.getStatusCode().value()).isEqualTo(200);
        assertThat(recuperada.getBody()).containsEntry("estado", "FALLIDA")
                .containsEntry("motivo", "VECTORES_NO_DISPONIBLES").doesNotContainKeys("error", "turno");
        assertThat(recuperada.getBody().toString()).doesNotContain("detalle interno");
        assertThat(servicio.buscar(inicio.executionId()).desde(0)).extracting(EventoAgente::eventType)
                .endsWith("AGENT_FAILED");

        var texto = servicio.iniciar("ana", 7L, "conv-1", "envio-2", "plazo", TipoBusqueda.TEXTO);
        assertThat(servicio.buscar(texto.executionId()).estado()).isEqualTo("COMPLETADA");
        for (TipoBusqueda modo : List.of(TipoBusqueda.HIBRIDA, TipoBusqueda.TEXTO)) {
            var fallo = servicio.iniciar("ana", 7L, "conv-1", UUID.randomUUID().toString(), "otra", modo);
            assertThat(controlador.recuperarEjecucion(fallo.executionId(), "conv-1", http).getBody())
                    .containsEntry("estado", "FALLIDA").doesNotContainKey("motivo");
        }
    }
}
