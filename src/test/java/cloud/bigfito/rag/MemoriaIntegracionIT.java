package cloud.bigfito.rag;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.memoria.ExcepcionConversacionAjena;
import cloud.bigfito.rag.model.pedido.PedidoPantalla;
import cloud.bigfito.rag.model.pedido.PedidoResumen;
import cloud.bigfito.rag.repository.memoria.MongoSessionRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import org.awaitility.Awaitility;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventQuery;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración de la memoria conversacional de corto plazo contra MongoDB y PostgreSQL
 * reales, utilizando un {@link ChatModel} simulado para no consumir llamadas reales a Claude
 * (T6: RF-01, RF-03, RF-28 y RF-44).
 *
 * <p>Todas las conversaciones creadas por esta suite utilizan el prefijo {@code it-} y se eliminan
 * al finalizar cada prueba.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(username = "prueba.it.uno")
@TestPropertySource(properties = {
        "spring.ai.anthropic.api-key=clave-simulada-integracion"
})
class MemoriaIntegracionIT {

    private static final String PREFIJO_IT = "it-";
    private static final Pattern PATRON_IT = Pattern.compile("^it-");
    private static Long conversacionesAlIniciarClase;
    private static MongoTemplate mongoTemplateParaCierre;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MongoSessionRepository mongoSessionRepository;

    @Autowired
    private TurnoMemoriaSessionService sessionService;

    @Autowired
    private ConversacionMemoriaService memoriaService;

    @Autowired
    private CopilotoService copilotoService;

    @Autowired
    private BusquedaConocimientoService busquedaService;

    @Autowired
    private EmbeddingsService embeddingsService;

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private MemoriaProperties memoriaProperties;

    @Autowired
    private ZoneId zonaHoraria;

    @MockitoSpyBean
    private Clock clock;

    @Autowired
    private MockMvc mockMvc;

    @Value("${spring.mongodb.uri}")
    private String mongodbUri;

    @Value("${spring.mongodb.database:wellmart}")
    private String mongodbDatabase;

    @MockitoBean
    private ChatModel chatModel;

    @BeforeEach
    void prepararEntorno() {
        mongoTemplateParaCierre = mongoTemplate;
        if (conversacionesAlIniciarClase == null) {
            conversacionesAlIniciarClase = mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION)
                    .countDocuments();
        }
        when(chatModel.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
        limpiarConversacionesDePrueba();
        Awaitility.await()
                .atMost(Duration.ofSeconds(45))
                .pollInterval(Duration.ofSeconds(1))
                .ignoreExceptions()
                .until(() -> {
                    ResultadosBusqueda res = busquedaService.buscar("devolución", TipoBusqueda.HIBRIDA, 1);
                    return !res.politicas().isEmpty() && !res.faqs().isEmpty();
                });
    }

    @AfterEach
    void limpiarConversacionesDePrueba() {
        mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .deleteMany(Filters.regex("session_id", PATRON_IT));
        mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .deleteMany(Filters.regex("_id", PATRON_IT));
    }

    @AfterAll
    static void comprobarQueElNumeroDeConversacionesNoCambio() {
        try {
            if (mongoTemplateParaCierre != null && conversacionesAlIniciarClase != null) {
                long despues = mongoTemplateParaCierre.getCollection(MongoSessionRepository.COLECCION_SESSION)
                        .countDocuments();
                assertThat(despues)
                        .as("El número de conversaciones en session debe ser el mismo antes y después de MemoriaIntegracionIT")
                        .isEqualTo(conversacionesAlIniciarClase);
            }
        } finally {
            conversacionesAlIniciarClase = null;
            mongoTemplateParaCierre = null;
        }
    }

    @Test
    void conversacionSobreviveAlReinicioYSeLeeEnOrdenDesdeOtroContextoDeSpring() {
        String conversacionId = PREFIJO_IT + "reinicio-" + UUID.randomUUID();
        String pregunta1 = "¿Cuántos días tengo para devolver un producto que compré en línea?";
        String pregunta2 = "¿Y si ya lo abrió?";

        Session creada = memoriaService.asegurarConversacionConIdReservado(conversacionId, "prueba.it.uno", 1L);
        assertThat(creada.id()).isEqualTo(conversacionId);
        memoriaService.asignarTituloSiFalta(conversacionId, pregunta1);
        memoriaService.asignarTituloSiFalta(conversacionId, "Pregunta posterior que no debe pisar el título");

        Document docSesion = mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .find(Filters.eq("_id", conversacionId))
                .first();
        assertThat(docSesion).isNotNull();
        assertThat(docSesion.containsKey("_class")).isFalse();
        Document metaSesion = docSesion.get("metadata", Document.class);
        assertThat(metaSesion).isNotNull();
        assertThat(metaSesion.get("customer_id")).isInstanceOf(Long.class).isEqualTo(1L);
        assertThat(metaSesion.getString("principal_name")).isEqualTo("prueba.it.uno");
        assertThat(metaSesion.getString("title")).isEqualTo(pregunta1);
        List<?> vectorTitulo = docSesion.get("title_embedding", List.class);
        assertThat(vectorTitulo).hasSize(1024);
        assertThat(vectorTitulo.getFirst()).isInstanceOf(Double.class);

        AtomicInteger llamadas = new AtomicInteger();
        List<String> historialesVistosPorElModelo = new ArrayList<>();
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt prompt = invocation.getArgument(0);
            String textoPrompt = prompt.getContents();
            historialesVistosPorElModelo.add(textoPrompt);
            int turno = llamadas.incrementAndGet();
            if (turno == 1) {
                String idFuente1 = extraerIdCompletoDeFuente(textoPrompt, "POL-DEVO-");
                String cita1 = primerasPalabrasDeFuente(textoPrompt, idFuente1, "Contenido:", 6);
                String json1 = """
                        {
                          "informacionSuficiente": true,
                          "respuestaDirecta": [
                            {"texto": "Cuentas con 30 días naturales desde la entrega para solicitar la devolución.",
                             "tipo": "FUENTE", "fuenteId": "%s", "citaTextual": "%s"},
                            {"texto": "Además recibes 999 puntos de bonificación automática.",
                             "tipo": "FUENTE", "fuenteId": "POL-NO-EXISTE-999#1", "citaTextual": "frase inventada"}
                          ],
                          "detalles": [],
                          "condiciones": [],
                          "explicacion": ""
                        }
                        """.formatted(idFuente1, cita1);
                return respuestaCompletada(json1);
            }
            String idFuente2 = extraerIdCompletoDeFuente(textoPrompt, "POL-DEVO-");
            String cita2 = primerasPalabrasDeFuente(textoPrompt, idFuente2, "Contenido:", 6);
            String json2 = """
                    {
                      "informacionSuficiente": true,
                      "respuestaDirecta": [
                        {"texto": "Si ya abrió el envase, la devolución se sujeta a las condiciones de integridad de la política vigente.",
                         "tipo": "FUENTE", "fuenteId": "%s", "citaTextual": "%s"}
                      ],
                      "detalles": [],
                      "condiciones": [],
                      "explicacion": ""
                    }
                    """.formatted(idFuente2, cita2);
            return respuestaCompletada(json2);
        });

        RespuestaCopiloto r1 = copilotoService.responder(pregunta1, TipoBusqueda.HIBRIDA, 1L, conversacionId);
        assertThat(r1.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);

        RespuestaCopiloto r2 = copilotoService.responder(pregunta2, TipoBusqueda.HIBRIDA, 1L, conversacionId);
        assertThat(r2.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);

        // El turno 2 recibió en su contexto la pregunta 1 y la respuesta 1 verificada, sin la frase descartada
        assertThat(historialesVistosPorElModelo).hasSize(2);
        assertThat(historialesVistosPorElModelo.get(1))
                .contains(pregunta1)
                .contains("Cuentas con 30 días naturales desde la entrega")
                .doesNotContain("999 puntos de bonificación automática");

        // Simulamos un reinicio completo levantando otro contexto independiente de Spring conectado al mismo MongoDB
        try (AnnotationConfigApplicationContext segundoContexto = crearSegundoContextoDeSpring()) {
            ConversacionMemoriaService memoriaTrasReinicio =
                    segundoContexto.getBean(ConversacionMemoriaService.class);
            TurnoMemoriaSessionService sesionesTrasReinicio =
                    segundoContexto.getBean(TurnoMemoriaSessionService.class);

            Session sesionRecuperada = sesionesTrasReinicio.findById(conversacionId);
            assertThat(sesionRecuperada).isNotNull();
            assertThat(sesionRecuperada.metadata())
                    .containsEntry("principal_name", "prueba.it.uno")
                    .containsEntry("customer_id", 1L)
                    .containsEntry("title", pregunta1);

            List<SessionEvent> eventosEnOrden = sesionesTrasReinicio.getEvents(conversacionId, EventFilter.all());
            assertThat(eventosEnOrden).hasSize(4);
            assertThat(eventosEnOrden.get(0).getMessageType()).isEqualTo(MessageType.USER);
            assertThat(eventosEnOrden.get(0).getMessage().getText()).isEqualTo(pregunta1);
            assertThat(eventosEnOrden.get(1).getMessageType()).isEqualTo(MessageType.ASSISTANT);
            assertThat(eventosEnOrden.get(1).getMessage().getText())
                    .contains("Cuentas con 30 días naturales")
                    .doesNotContain("999 puntos");
            assertThat(eventosEnOrden.get(2).getMessageType()).isEqualTo(MessageType.USER);
            assertThat(eventosEnOrden.get(2).getMessage().getText()).isEqualTo(pregunta2);
            assertThat(eventosEnOrden.get(3).getMessageType()).isEqualTo(MessageType.ASSISTANT);
            assertThat(eventosEnOrden.get(3).getMessage().getText()).contains("condiciones de integridad");

            List<VistaTurno> turnosTrasReinicio =
                    memoriaTrasReinicio.listarTurnosDeConversacion(conversacionId, zonaHoraria);
            assertThat(turnosTrasReinicio).hasSize(2);
            assertThat(turnosTrasReinicio.get(0).consulta()).isEqualTo(pregunta1);
            assertThat(turnosTrasReinicio.get(0).textoParaCopiar())
                    .contains("Cuentas con 30 días naturales")
                    .doesNotContain("999 puntos");
            assertThat(turnosTrasReinicio.get(1).consulta()).isEqualTo(pregunta2);
            assertThat(turnosTrasReinicio.get(1).textoParaCopiar()).contains("condiciones de integridad");
        }
    }

    @Test
    void aislamientoEstrictoEntreDosConversacionesYEntreOperadores() throws Exception {
        String idA = PREFIJO_IT + "aisla-a-" + UUID.randomUUID();
        String idB = PREFIJO_IT + "aisla-b-" + UUID.randomUUID();

        memoriaService.asegurarConversacionConIdReservado(idA, "prueba.it.uno", null);
        memoriaService.asegurarConversacionConIdReservado(idB, "prueba.it.dos", 2L);

        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            String prompt = ((Prompt) invocation.getArgument(0)).getContents();
            if (prompt.contains("cupón de bienvenida")) {
                String cita = primerasPalabrasDeFuente(prompt, "POL-PROM-002", "Contenido:", 6);
                String idFuente = extraerIdCompletoDeFuente(prompt, "POL-PROM-002");
                return respuestaCompletada("""
                        {"informacionSuficiente": true,
                         "respuestaDirecta": [{"texto": "El código BIENVENIDA otorga 10 %% de descuento en una unidad elegible.",
                           "tipo": "FUENTE", "fuenteId": "%s", "citaTextual": "%s"}],
                         "detalles": [], "condiciones": [], "explicacion": ""}
                        """.formatted(idFuente, cita));
            }
            String cita = primerasPalabrasDeFuente(prompt, "POL-ENVI-004", "Contenido:", 6);
            String idFuente = extraerIdCompletoDeFuente(prompt, "POL-ENVI-004");
            return respuestaCompletada("""
                    {"informacionSuficiente": true,
                     "respuestaDirecta": [{"texto": "Debemos levantar un reporte de incidencia con la paquetería.",
                       "tipo": "FUENTE", "fuenteId": "%s", "citaTextual": "%s"}],
                     "detalles": [], "condiciones": [], "explicacion": ""}
                    """.formatted(idFuente, cita));
        });

        copilotoService.responder("Tengo un cupón de bienvenida, ¿en qué artículos me sirve?",
                TipoBusqueda.HIBRIDA, null, idA);
        copilotoService.responder("La mensajería marca entregado pero el paquete no llegó",
                TipoBusqueda.HIBRIDA, 2L, idB);

        // Simulamos además un turno fallido en B para comprobar que queda en B y no en su vista activa ni en A
        when(chatModel.call(any(Prompt.class))).thenThrow(new RuntimeException("Read timed out"));
        RespuestaCopiloto falloB = copilotoService.responder(
                "¿Cuánto tardan en investigar con la paquetería?", TipoBusqueda.HIBRIDA, 2L, idB);
        assertThat(falloB.estado()).isEqualTo(EstadoRespuestaCopiloto.FALLO_MODELO);

        List<SessionEvent> eventosA = sessionService.getEvents(idA, EventFilter.all());
        List<SessionEvent> eventosB = sessionService.getEvents(idB, EventFilter.all());
        List<SessionEvent> vistaActivaB = sessionService.getEvents(idB, EventFilter.active());

        assertThat(eventosA).hasSize(2)
                .allMatch(e -> idA.equals(e.getSessionId()));
        assertThat(eventosA.stream().map(e -> e.hasMessage() ? e.getMessage().getText() : "").toList())
                .anyMatch(t -> t.contains("BIENVENIDA"))
                .noneMatch(t -> t.contains("paquetería"));

        assertThat(eventosB).hasSize(4)
                .allMatch(e -> idB.equals(e.getSessionId()));
        assertThat(eventosB.getLast().getType()).isEqualTo(ConversacionMemoriaService.EVENTO_TURN_FAILED);
        assertThat(eventosB.getLast().getPayload()).containsEntry("reason", "timeout");

        // La vista activa de B contiene el turno 1 (2 mensajes) más la pregunta del turno 2, pero nunca TURN_FAILED
        assertThat(vistaActivaB)
                .noneMatch(e -> ConversacionMemoriaService.EVENTO_TURN_FAILED.equals(e.getType()));

        assertThat(sessionService.searchEvents(idA, EventQuery.keyword("paquetería"))).isEmpty();
        assertThat(sessionService.searchEvents(idA, EventQuery.keyword("BIENVENIDA"))).hasSize(2);

        // RF-44: prueba.it.dos no puede leer, continuar ni reanudar en /home la conversación de prueba.it.uno
        assertThat(memoriaService.obtenerConversacionPropiaPorId(idA, "prueba.it.dos")).isEmpty();
        assertThatThrownBy(() -> memoriaService.asegurarConversacionActiva(idA, "prueba.it.dos", null))
                .isInstanceOf(ExcepcionConversacionAjena.class);

        MockHttpSession sesionIntruso = new MockHttpSession();
        mockMvc.perform(get("/home")
                        .param("conversacionId", idA)
                        .session(sesionIntruso)
                        .with(user("prueba.it.dos")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"thread-empty\"")))
                .andExpect(content().string(not(containsString("BIENVENIDA"))));
        assertThat(sesionIntruso.getAttribute(ConversacionController.CONVERSACION_SESION)).isNull();
    }

    @Test
    void conversacionVencidaHaceUnSegundoNoSeLeeNiAdmiteNuevosEventos() throws Exception {
        String idVencida = PREFIJO_IT + "vencida-" + UUID.randomUUID();
        memoriaService.asegurarConversacionConIdReservado(idVencida, "prueba.it.uno", null);

        // Turno sin modelo (pregunta ajena bajo umbral) para poblar sesión y 2 eventos reales en MongoDB
        RespuestaCopiloto sinInfo = copilotoService.responder(
                "¿Cuál es la capital de Australia?", TipoBusqueda.SEMANTICA, null, idVencida);
        assertThat(sinInfo.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(mongoSessionRepository.findById(idVencida)).isNotNull();
        assertThat(mongoSessionRepository.findEvents(idVencida, EventFilter.all())).hasSize(2);

        long versionAntesDeVencer = mongoSessionRepository.getEventVersion(idVencida);
        Date haceUnSegundo = Date.from(Instant.now(clock).minusSeconds(1));

        // Movemos expires_at a hace 1 segundo: los documentos siguen físicamente en disco antes del monitor TTL
        mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .updateOne(Filters.eq("_id", idVencida), Updates.set("expires_at", haceUnSegundo));
        mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .updateMany(Filters.eq("session_id", idVencida), Updates.set("expires_at", haceUnSegundo));

        assertThat(mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .countDocuments(Filters.eq("_id", idVencida))).isEqualTo(1L);
        assertThat(mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .countDocuments(Filters.eq("session_id", idVencida))).isEqualTo(2L);

        // Ninguna lectura ni escritura puede acceder o resucitar registros caducados (RF-03 / MDB-07)
        assertThat(mongoSessionRepository.findById(idVencida)).isNull();
        assertThat(mongoSessionRepository.findByMetadata("principal_name", "prueba.it.uno"))
                .extracting(Session::id)
                .doesNotContain(idVencida);
        assertThat(mongoSessionRepository.findEvents(idVencida, EventFilter.all())).isEmpty();
        assertThat(mongoSessionRepository.findEvents(idVencida, EventFilter.active())).isEmpty();
        assertThat(mongoSessionRepository.searchEvents(idVencida, EventQuery.keyword("Australia"))).isEmpty();
        assertThat(memoriaService.listarTurnosDeConversacion(idVencida, zonaHoraria)).isEmpty();

        SessionEvent intentoTardio = SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(idVencida)
                .message(new org.springframework.ai.chat.messages.UserMessage("Intento sobre sesión caducada"))
                .build();
        assertThat(mongoSessionRepository.appendEvents(idVencida, List.of(intentoTardio), versionAntesDeVencer))
                .isFalse();
        assertThat(mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .countDocuments(Filters.eq("session_id", idVencida))).isEqualTo(2L);

        MockHttpSession httpSession = new MockHttpSession();
        httpSession.setAttribute(ConversacionController.CONVERSACION_SESION, idVencida);
        mockMvc.perform(get("/home").session(httpSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"thread-empty\"")))
                .andExpect(content().string(not(containsString("Australia"))));
        assertThat(httpSession.getAttribute(ConversacionController.CONVERSACION_SESION)).isNull();
    }

    @Test
    void resultadoDeHerramientaEnSessionEventNoContieneDatosPersonalesDelCliente() {
        // La comprobación recorre el JSON completo. Evitamos que los nanosegundos aleatorios
        // de la hora de ejecución contengan por coincidencia el código postal sintético.
        Instant inicio = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        when(clock.instant()).thenReturn(inicio);

        // Obtenemos de PostgreSQL los datos personales reales de Ana Solís (cliente_id = 1, pedido WM-0010)
        PedidoPantalla pedidoPantalla = pedidoService.detalleDeCliente("WM-0010", 1L).orElseThrow();
        PedidoResumen resumenReal = pedidoPantalla.resumen();
        assertThat(resumenReal.nombre()).isEqualTo("Ana");
        assertThat(resumenReal.correo()).isNotBlank();
        assertThat(resumenReal.telefono()).isNotBlank();

        String conversacionId = PREFIJO_IT + "privacidad-" + UUID.randomUUID();
        memoriaService.asegurarConversacionConIdReservado(conversacionId, "prueba.it.uno", 1L);

        AtomicInteger rondaModelo = new AtomicInteger();
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            int ronda = rondaModelo.incrementAndGet();
            if (ronda == 1) {
                AssistantMessage.ToolCall llamadaDetalle = new AssistantMessage.ToolCall(
                        "call-detalle-wm0010", "function", "detalle_pedido", "{\"folio\":\"WM-0010\"}"
                );
                AssistantMessage.ToolCall llamadaLista = new AssistantMessage.ToolCall(
                        "call-lista-pedidos", "function", "pedidos_cliente", "{}"
                );
                AssistantMessage solicitudHerramientas = AssistantMessage.builder()
                        .content("")
                        .toolCalls(List.of(llamadaDetalle, llamadaLista))
                        .build();
                ChatGenerationMetadata metaTool = ChatGenerationMetadata.builder()
                        .finishReason("tool_calls")
                        .finishReasonCategory(FinishReasonCategory.COMPLETED)
                        .build();
                return new ChatResponse(List.of(new Generation(solicitudHerramientas, metaTool)));
            }
            String jsonFinal = """
                    {
                      "informacionSuficiente": true,
                      "respuestaDirecta": [
                        {"texto": "Tu pedido WM-0010 se encuentra en estado %s.",
                         "tipo": "DATO", "fuenteId": "pedido:WM-0010", "citaTextual": ""}
                      ],
                      "detalles": [],
                      "condiciones": [],
                      "explicacion": ""
                    }
                    """.formatted(resumenReal.estado());
            return respuestaCompletada(jsonFinal);
        });

        RespuestaCopiloto respuesta = copilotoService.responder(
                "¿En qué estado está mi pedido WM-0010?", TipoBusqueda.HIBRIDA, 1L, conversacionId);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(rondaModelo.get()).isEqualTo(2);

        List<Document> docsEventos = mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .find(Filters.eq("session_id", conversacionId))
                .sort(Sorts.ascending("seq"))
                .into(new ArrayList<>());

        // Deben existir: 1=USER, 2=ASSISTANT(toolCalls), 3=TOOL(ToolResponse), 4=ASSISTANT(respuesta verificada)
        assertThat(docsEventos).hasSize(4);
        assertThat(docsEventos).extracting(d -> ((Number) d.get("seq")).longValue()).containsExactly(1L, 2L, 3L, 4L);
        assertThat(docsEventos).allMatch(d -> !d.containsKey("_class"));

        String turnIdComun = docsEventos.getFirst().get("metadata", Document.class).getString("turn_id");
        assertThat(turnIdComun).isNotBlank();
        assertThat(docsEventos).allMatch(d -> {
            Document meta = d.get("metadata", Document.class);
            return turnIdComun.equals(meta.getString("turn_id"))
                    && "hybrid".equals(meta.getString("search_type"));
        });

        Document docTool = docsEventos.get(2);
        assertThat(docTool.getString("message_type")).isEqualTo("TOOL");
        String jsonTool = docTool.toJson();
        assertThat(jsonTool).contains("WM-0010");

        // RF-28: revisamos tanto el evento TOOL como TODOS los documentos guardados en session y session_event
        Document docSesion = mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .find(Filters.eq("_id", conversacionId))
                .first();
        assertThat(docSesion).isNotNull();

        List<String> jsonsGuardados = new ArrayList<>();
        jsonsGuardados.add(docSesion.toJson());
        docsEventos.forEach(d -> jsonsGuardados.add(d.toJson()));

        String telefonoSinPrefijo = resumenReal.telefono().replace("+52", "");
        for (String jsonDocumento : jsonsGuardados) {
            assertThat(jsonDocumento)
                    .doesNotContain(resumenReal.correo())
                    .doesNotContain("@correo.demo")
                    .doesNotContain(resumenReal.telefono())
                    .doesNotContain(telefonoSinPrefijo)
                    .doesNotContain("Solís")
                    .doesNotContain("Solis");
            assertThat(Pattern.compile("\\bAna\\b", Pattern.CASE_INSENSITIVE).matcher(jsonDocumento).find())
                    .as("Ningún documento guardado debe contener el nombre del cliente: %s", jsonDocumento)
                    .isFalse();
            if (resumenReal.envioLinea1() != null && !resumenReal.envioLinea1().isBlank()) {
                assertThat(jsonDocumento).doesNotContain(resumenReal.envioLinea1());
            }
            if (resumenReal.envioCodigoPostal() != null && !resumenReal.envioCodigoPostal().isBlank()) {
                assertThat(jsonDocumento).doesNotContain(resumenReal.envioCodigoPostal());
            }
        }

        // Además comprobamos que en metadata.steps del evento final cualquier folio en detail queda ofuscado
        Document metaRespuesta = docsEventos.get(3).get("metadata", Document.class);
        List<Document> steps = metaRespuesta.getList("steps", Document.class);
        assertThat(steps).extracting(s -> s.getString("step")).contains("order_tool", "answer");
        for (Document step : steps) {
            String detail = step.getString("detail");
            if (detail != null) {
                assertThat(detail).doesNotContain("WM-0010");
            }
        }
    }

    @Test
    void busquedaEnConversacionCumpleMetasDeCambioDeTemaSeguimientosYAjenasConVectoresReales() {
        record CasoPregunta(String pregunta, List<String> prefijosEsperados) {
        }
        record CasoSeguimiento(String previa, String seguimiento, List<String> prefijosEsperados) {
        }

        List<CasoPregunta> diezBuenas = List.of(
                new CasoPregunta("¿cuántos días tengo para regresar algo que ya no quiero?", List.of("FAQ-DEVO-001", "POL-DEVO-001")),
                new CasoPregunta("me cobraron el flete, ¿me lo regresan si mando de vuelta el paquete?", List.of("FAQ-DEVO-009")),
                new CasoPregunta("quiero pagar una parte con mi monedero de regalo y lo demás con mi plástico", List.of("FAQ-COMP-006", "POL-PAGO-001")),
                new CasoPregunta("la mensajería marca que ya me lo dejaron pero yo no tengo nada", List.of("POL-ENVI-004")),
                new CasoPregunta("tengo un cupón de bienvenida, ¿en qué artículos me sirve?", List.of("FAQ-DESC-002", "POL-PROM-002")),
                new CasoPregunta("¿qué aroma tiene la crema de flor de naranjo?", List.of("FAQ-PROD-003")),
                new CasoPregunta("quiero que borren toda mi información personal de sus sistemas", List.of("POL-PRIV-003")),
                new CasoPregunta("si compro tres lociones, ¿una me sale gratis?", List.of("POL-PROM-003", "FAQ-DESC")),
                new CasoPregunta("the courier lost my parcel, what are my options?", List.of("POL-ENVI-004")),
                new CasoPregunta("¿puedo cancelar mi compra si ya la están empacando?", List.of("POL-PEDI-002", "FAQ-COMP"))
        );

        List<String> diezAjenas = List.of(
                "¿Quién ganó el mundial de futbol de 2022?",
                "¿Cuál es la capital de Australia?",
                "Dame la receta de los chiles en nogada",
                "¿Cómo le cambio el aceite a mi coche?",
                "¿Qué clima hará mañana en Monterrey?",
                "Explícame la teoría de la relatividad",
                "¿A cuánto está el bitcoin hoy?",
                "Recomiéndame una película de terror",
                "¿Cómo se mueve el caballo en el ajedrez?",
                "¿A qué hora sale el vuelo a Cancún?"
        );

        List<CasoSeguimiento> seguimientos = List.of(
                new CasoSeguimiento(
                        "¿cuántos días tengo para regresar algo que ya no quiero?",
                        "¿y si ya lo abrí?",
                        List.of("FAQ-DEVO-003", "POL-DEVO-001#4")
                ),
                new CasoSeguimiento(
                        "¿puedo devolver en una tienda física un pedido que compré en línea?",
                        "¿y en Argentina también?",
                        List.of("FAQ-DEVO-005", "POL-DEVO-002#4", "POL-DEVO-002#1")
                ),
                new CasoSeguimiento(
                        "la mensajería marca que ya me lo dejaron pero yo no tengo nada",
                        "¿cuánto tardan en resolverlo?",
                        List.of("POL-ENVI-004#3")
                ),
                new CasoSeguimiento(
                        "tengo un cupón de bienvenida, ¿en qué artículos me sirve?",
                        "¿y lo puedo usar en una tienda física?",
                        List.of("FAQ-DESC-010", "POL-PROM-002#2")
                ),
                new CasoSeguimiento(
                        "si compro tres lociones, ¿una me sale gratis?",
                        "¿y si devuelvo solo una parte de ese pedido?",
                        List.of("FAQ-DESC-015", "POL-PROM-003#4")
                ),
                new CasoSeguimiento(
                        "¿qué aroma tiene la crema de flor de naranjo?",
                        "¿y qué ingredientes destacados tiene esa crema?",
                        List.of("FAQ-PROD-004")
                ),
                new CasoSeguimiento(
                        "¿qué aroma tiene la crema de flor de naranjo?",
                        "¿y cómo debo aplicarla?",
                        List.of("FAQ-PROD-005", "POL-USO-001")
                ),
                new CasoSeguimiento(
                        "¿cuánto tiempo tengo para devolver un producto comprado en Wellmart?",
                        "¿y me regresan también lo que pagué de envío?",
                        List.of("FAQ-DEVO-009", "POL-DEVO-002#3", "POL-DEVO-001#6")
                ),
                new CasoSeguimiento(
                        "¿puedo devolver un pedido por paquetería si cambié de opinión?",
                        "¿entonces quién paga ese envío de regreso?",
                        List.of("FAQ-DEVO-006", "POL-DEVO-002#3", "POL-DEVO-002#4")
                ),
                new CasoSeguimiento(
                        "quiero pagar una parte con mi monedero de regalo y lo demás con mi plástico",
                        "¿y si después lo devuelvo cómo me reembolsan eso?",
                        List.of("FAQ-DEVO-011", "POL-DEVO-008")
                ),
                new CasoSeguimiento(
                        "¿cómo funciona el servicio de compra en línea con recogida en tienda?",
                        "¿y en Portugal también tienen eso?",
                        List.of("FAQ-COMP-013", "POL-ENVI-005")
                ),
                new CasoSeguimiento(
                        "¿puedo cancelar mi compra si todavía la están preparando?",
                        "¿y cuánto tardan en liberar el cargo de eso en mi tarjeta?",
                        List.of("FAQ-COMP-009", "POL-PAGO-002", "POL-PEDI-002#4")
                ),
                new CasoSeguimiento(
                        "¿En qué estado está mi pedido WM-0010?",
                        "¿Cuál es la guía?",
                        List.of("POL-ENVI-002", "FAQ-COMP-014")
                )
        );

        org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(MemoriaIntegracionIT.class);

        // 1. Cambio de tema: 90 pares (Pi -> Pj, i != j)
        int aciertosCambioTema = 0;
        for (int i = 0; i < diezBuenas.size(); i++) {
            for (int j = 0; j < diezBuenas.size(); j++) {
                if (i == j) {
                    continue;
                }
                CasoPregunta previa = diezBuenas.get(i);
                CasoPregunta nueva = diezBuenas.get(j);
                CopilotoService.EvaluacionBusquedaTurno eval = copilotoService.evaluarBusquedaEnConversacion(
                        nueva.pregunta(), TipoBusqueda.HIBRIDA, previa.pregunta() + " " + nueva.pregunta()
                );
                boolean encontrada = eval.fuentesEnviadas().stream()
                        .anyMatch(f -> nueva.prefijosEsperados().stream().anyMatch(f.id()::startsWith));
                if (eval.superaUmbral() && encontrada) {
                    aciertosCambioTema++;
                }
            }
        }

        // 2. Seguimientos: pares con su fuente esperada y pasando el umbral
        int aciertosSeguimientos = 0;
        for (CasoSeguimiento caso : seguimientos) {
            CopilotoService.EvaluacionBusquedaTurno eval = copilotoService.evaluarBusquedaEnConversacion(
                    caso.seguimiento(), TipoBusqueda.HIBRIDA, caso.previa() + " " + caso.seguimiento()
            );
            boolean encontrada = eval.fuentesEnviadas().stream()
                    .anyMatch(f -> caso.prefijosEsperados().stream().anyMatch(f.id()::startsWith));
            boolean ok = eval.superaUmbral() && encontrada;
            if (ok) {
                aciertosSeguimientos++;
            } else {
                log.warn("Seguimiento fallido «{}» (superaUmbral={}, seguim={}, sola={}, ctxt={}, ids={})",
                        caso.seguimiento(), eval.superaUmbral(), eval.pareceSeguimiento(),
                        eval.puntajeSola(), eval.puntajeContextualizada(),
                        eval.fuentesEnviadas().stream().map(f -> f.id()).toList());
            }
        }

        // 3. Ajenas después de una buena: 100 pares (10 buenas x 10 ajenas)
        int ajenasQueLlamanAlModelo = 0;
        int ajenasQueHabrianLlamadoAntes = 0;
        for (CasoPregunta previa : diezBuenas) {
            for (String ajena : diezAjenas) {
                CopilotoService.EvaluacionBusquedaTurno eval = copilotoService.evaluarBusquedaEnConversacion(
                        ajena, TipoBusqueda.HIBRIDA, previa.pregunta() + " " + ajena
                );
                if (eval.superaUmbral()) {
                    ajenasQueLlamanAlModelo++;
                }
                if (eval.puntajeContextualizada() >= 0.66d) {
                    ajenasQueHabrianLlamadoAntes++;
                }
            }
        }

        log.info("Medidas T1 (híbrida, top-5 por lista): cambioTema={}/90, seguimientos={}/{}, ajenasQueLlaman={}/100 (antes={}/100).",
                aciertosCambioTema, aciertosSeguimientos, seguimientos.size(),
                ajenasQueLlamanAlModelo, ajenasQueHabrianLlamadoAntes);

        assertThat(aciertosCambioTema)
                .as("En cambio de tema, al menos 80 de 90 pares deben incluir la fuente esperada entre las enviadas")
                .isGreaterThanOrEqualTo(80);
        int minimoSeguimientos = (int) Math.ceil(seguimientos.size() * 0.9d);
        assertThat(aciertosSeguimientos)
                .as("Al menos 9 de cada 10 seguimientos (%d de %d) deben hallar su fuente y superar el umbral",
                        minimoSeguimientos, seguimientos.size())
                .isGreaterThanOrEqualTo(minimoSeguimientos);
        assertThat(ajenasQueLlamanAlModelo)
                .as("Como máximo 15 de 100 preguntas ajenas tras una buena pueden llamar al modelo")
                .isLessThanOrEqualTo(15);
    }

    private AnnotationConfigApplicationContext crearSegundoContextoDeSpring() {
        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean("mongoClientReinicio", MongoClient.class,
                () -> MongoClients.create(mongodbUri), bd -> bd.setDestroyMethodName("close"));
        ctx.registerBean(MongoDatabaseFactory.class,
                () -> new SimpleMongoClientDatabaseFactory(ctx.getBean(MongoClient.class), mongodbDatabase));
        ctx.registerBean(MemoriaProperties.class, () -> memoriaProperties);
        ctx.registerBean(Clock.class, () -> clock);
        ctx.registerBean(EmbeddingsService.class, () -> embeddingsService);
        ctx.registerBean(MongoSessionRepository.class, () -> new MongoSessionRepository(
                ctx.getBean(MongoDatabaseFactory.class),
                ctx.getBean(MemoriaProperties.class),
                ctx.getBean(Clock.class)
        ));
        ctx.registerBean(TurnoMemoriaSessionService.class, () -> new TurnoMemoriaSessionService(
                ctx.getBean(MongoSessionRepository.class),
                ctx.getBean(MemoriaProperties.class)
        ));
        ctx.registerBean(ConversacionMemoriaService.class, () -> new ConversacionMemoriaService(
                ctx.getBean(TurnoMemoriaSessionService.class),
                ctx.getBean(MongoSessionRepository.class),
                ctx.getBean(EmbeddingsService.class),
                ctx.getBean(MemoriaProperties.class),
                ctx.getBean(Clock.class)
        ));
        ctx.refresh();
        return ctx;
    }

    private static ChatResponse respuestaCompletada(String json) {
        ChatGenerationMetadata meta = ChatGenerationMetadata.builder()
                .finishReason("end_turn")
                .finishReasonCategory(FinishReasonCategory.COMPLETED)
                .build();
        return new ChatResponse(List.of(new Generation(new AssistantMessage(json), meta)));
    }

    private static String extraerIdCompletoDeFuente(String prompt, String prefijoPol) {
        int idx = prompt.indexOf("[ID: " + prefijoPol);
        assertThat(idx).as("El prompt debe incluir una fuente con prefijo %s", prefijoPol).isGreaterThanOrEqualTo(0);
        int inicio = idx + "[ID: ".length();
        int fin = prompt.indexOf(']', inicio);
        return prompt.substring(inicio, fin).trim();
    }

    private static String primerasPalabrasDeFuente(String prompt, String prefijoPol, String marcador, int cuantas) {
        int idx = prompt.indexOf("[ID: " + prefijoPol);
        assertThat(idx).as("El prompt debe incluir una fuente con prefijo %s", prefijoPol).isGreaterThanOrEqualTo(0);
        int inicioTexto = prompt.indexOf(marcador, idx) + marcador.length();
        String texto = prompt.substring(inicioTexto).strip();
        String[] palabras = texto.split("\\s+");
        return String.join(" ", java.util.Arrays.copyOf(palabras, Math.min(cuantas, palabras.length)))
                .replace("\"", "");
    }
}
