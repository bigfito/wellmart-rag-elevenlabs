package cloud.bigfito.rag;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.repository.memoria.MongoSessionRepository;
import cloud.bigfito.rag.repository.memoriacliente.MemoriaClienteRepository;
import cloud.bigfito.rag.repository.memoriacliente.MongoMemoriaClienteRepository;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoriacliente.DecisionMemoriaService;
import cloud.bigfito.rag.service.memoriacliente.FiltroPrivacidadMemoria;
import com.mongodb.client.model.Filters;
import org.awaitility.Awaitility;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * Memoria de largo plazo de principio a fin contra MongoDB y vectores reales, con Claude
 * simulado (RF-04, RF-28, RF-34 y RF-44). Usa los clientes 910020 y 910021, el operador
 * {@code prueba.it.mem} y sesiones y memorias con el prefijo {@code mem2-}, que se borran al terminar.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.ai.anthropic.api-key=clave-simulada-integracion",
        "wellmart.memoria-cliente.prefijo-identificador=mem2-"
})
class MemoriaClienteIntegracionIT {

    private static final Long CLIENTE_A = 910020L;
    private static final Long CLIENTE_B = 910021L;
    private static final String OPERADOR = "prueba.it.mem";
    private static final String FRASE_TIENDA =
            "Prefiere devolver sus compras en la tienda física de su país.";
    private static final Pattern PREFIJO = Pattern.compile("^mem2-");
    private static MongoTemplate plantillaParaCierre;
    private static long sesionesAlIniciar = -1L;
    private static long memoriasAlIniciar = -1L;

    @Autowired
    private CopilotoService copilotoService;

    @Autowired
    private ConversacionMemoriaService conversaciones;

    @Autowired
    private DecisionMemoriaService decisiones;

    @Autowired
    private MongoMemoriaClienteRepository repositorioReal;

    @Autowired
    private EmbeddingsService embeddingsService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @MockitoSpyBean
    private MemoriaClienteRepository repositorioEspia;

    @MockitoBean
    private ChatModel chatModel;

    @MockitoBean
    private ClienteService clienteService;

    private final AtomicReference<Function<Prompt, String>> respuestaModelo = new AtomicReference<>();
    private final List<Prompt> peticiones = new ArrayList<>();

    @BeforeEach
    void preparar() {
        plantillaParaCierre = mongoTemplate;
        if (sesionesAlIniciar < 0) {
            sesionesAlIniciar = mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION).countDocuments();
            memoriasAlIniciar = mongoTemplate.getCollection(MongoMemoriaClienteRepository.COLECCION).countDocuments();
        }
        borrarDatosDePrueba(mongoTemplate);
        peticiones.clear();
        when(clienteService.revalidar(anyLong())).thenAnswer(inv -> Optional.of(new ClientePerfil(
                inv.getArgument(0), "Bruno", "Keller", "no-se-usa@example.test", "0000000", 0L)));
        when(chatModel.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenAnswer(inv -> {
            Prompt prompt = inv.getArgument(0);
            peticiones.add(prompt);
            return respuesta(respuestaModelo.get().apply(prompt));
        });
    }

    @AfterEach
    void limpiar() {
        borrarDatosDePrueba(mongoTemplate);
    }

    @AfterAll
    static void comprobarQueNoQuedanDatos() {
        if (plantillaParaCierre == null) {
            return;
        }
        borrarDatosDePrueba(plantillaParaCierre);
        assertThat(plantillaParaCierre.getCollection(MongoSessionRepository.COLECCION_SESSION).countDocuments())
                .isEqualTo(sesionesAlIniciar);
        assertThat(plantillaParaCierre.getCollection(MongoMemoriaClienteRepository.COLECCION).countDocuments())
                .isEqualTo(memoriasAlIniciar);
    }

    @Test
    void unaPreferenciaGuardadaEnUnaConversacionSeUsaEnOtraDelMismoClienteYNuncaConOtroCliente() {
        // Conversación 1 del cliente A: expresa la preferencia y el copiloto la propone.
        String conversacion1 = nuevaConversacion(CLIENTE_A);
        respuestaModelo.set(prompt -> respuestaConFuenteYPropuesta(prompt, "POL-DEVO-002"));
        RespuestaCopiloto r1 = copilotoService.responder(
                "Prefiero devolver en la tienda, ¿puedo devolver ahí una compra en línea?",
                TipoBusqueda.HIBRIDA, CLIENTE_A, conversacion1);
        assertThat(r1.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(r1.propuestaMemoria()).as("la política POL-DEVO-002 salió vigente y la propuesta es válida").isNotNull();
        String turno1 = conversaciones.listarTurnosDeConversacion(conversacion1, java.time.ZoneOffset.UTC)
                .getFirst().propuestaMemoria().turnId();

        // El operador la aprueba.
        decisiones.decidir(conversacion1, OPERADOR, CLIENTE_A, turno1, DecisionMemoria.APROBADA);
        Document guardada = memoriaDe(CLIENTE_A);
        String idMemoria = guardada.getString("_id");
        Date ultimoUsoAntes = guardada.get("metadata", Document.class).getDate("last_used_at");
        esperarIndexada(CLIENTE_A, "¿Cómo prefiere devolver?");

        // Conversación 2 del mismo cliente, con otras palabras: la memoria llega al modelo y se usa.
        String conversacion2 = nuevaConversacion(CLIENTE_A);
        respuestaModelo.set(prompt -> """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "El cliente prefiere devolver sus compras en la tienda física de su país.", "tipo": "MEMORIA",
                   "fuenteId": "memoria:M1", "citaTextual": ""}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """);
        peticiones.clear();
        RespuestaCopiloto r2 = copilotoService.responder(
                "Quiere devolver un perfume, ¿cuál opción le acomoda más?", TipoBusqueda.HIBRIDA, CLIENTE_A, conversacion2);

        assertThat(textoDe(peticiones.getFirst())).contains("<memoria>" + FRASE_TIENDA + "</memoria>")
                .doesNotContain(idMemoria);
        assertThat(r2.memoriasUsadas()).containsExactly(idMemoria);
        assertThat(r2.respuestaDirecta()).singleElement().satisfies(f -> assertThat(f.esMemoria()).isTrue());
        Date ultimoUsoDespues = memoriaDe(CLIENTE_A).get("metadata", Document.class).getDate("last_used_at");
        assertThat(ultimoUsoDespues).as("usarla en una respuesta la renueva").isAfter(ultimoUsoAntes);

        // Conversación del cliente B con la misma pregunta: nunca recibe la memoria de A.
        String conversacionB = nuevaConversacion(CLIENTE_B);
        respuestaModelo.set(prompt -> respuestaConFuente(prompt, "POL-DEVO-002"));
        peticiones.clear();
        RespuestaCopiloto rB = copilotoService.responder(
                "Quiere devolver un perfume, ¿cuál opción le acomoda más?", TipoBusqueda.HIBRIDA, CLIENTE_B, conversacionB);
        assertThat(rB.memoriasDelTurno().estado()).isEqualTo(RecuperacionMemorias.Estado.VACIO);
        peticiones.forEach(p -> assertThat(textoDe(p)).doesNotContain(FRASE_TIENDA)
                .doesNotContain("MEMORIAS APROBADAS"));
    }

    @Test
    void unaConsultaGeneralNoLeeNiEscribeCustomerMemory() {
        String general = nuevaConversacion(null);
        respuestaModelo.set(prompt -> respuestaConFuenteYPropuesta(prompt, "POL-DEVO-002"));
        Mockito.clearInvocations(repositorioEspia);

        RespuestaCopiloto respuesta = copilotoService.responder(
                "Prefiero devolver en la tienda, ¿puedo devolver ahí una compra en línea?",
                TipoBusqueda.HIBRIDA, null, general);

        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.propuestaMemoria()).isNull();
        Mockito.verifyNoInteractions(repositorioEspia);
        assertThat(mongoTemplate.getCollection(MongoMemoriaClienteRepository.COLECCION)
                .countDocuments(Filters.regex("_id", PREFIJO))).isZero();
    }

    @Test
    void elDocumentoGuardadoNoTieneDatosPersonalesNiCamposFueraDelModelo() {
        String conversacion = nuevaConversacion(CLIENTE_A);
        respuestaModelo.set(prompt -> respuestaConFuenteYPropuesta(prompt, "POL-DEVO-002"));
        copilotoService.responder("Prefiero devolver en la tienda, ¿puedo devolver ahí una compra en línea?",
                TipoBusqueda.HIBRIDA, CLIENTE_A, conversacion);
        String turno = conversaciones.listarTurnosDeConversacion(conversacion, java.time.ZoneOffset.UTC)
                .getFirst().propuestaMemoria().turnId();
        decisiones.decidir(conversacion, OPERADOR, CLIENTE_A, turno, DecisionMemoria.APROBADA);

        Document doc = memoriaDe(CLIENTE_A);
        assertThat(doc.keySet()).containsExactlyInAnyOrder("_id", "content", "metadata", "memory_embedding");
        assertThat(doc.get("metadata", Document.class).keySet()).containsExactlyInAnyOrder(
                "customer_id", "kind", "key", "session_id", "approved_by", "approved_at", "last_used_at", "expires_at");
        assertThat(doc.get("metadata", Document.class).get("customer_id")).isEqualTo(CLIENTE_A);
        String contenido = doc.getString("content");
        assertThat(contenido).isEqualTo(FRASE_TIENDA);
        assertThat(FiltroPrivacidadMemoria.motivoDeRechazo(contenido, List.of("Bruno", "Keller"))).isEmpty();
        assertThat(doc.toJson()).doesNotContain("Bruno").doesNotContain("Keller").doesNotContain("@")
                .doesNotContain("no-se-usa");
    }

    // ------------------------------------------------------------------ ayudantes

    private String nuevaConversacion(Long cliente) {
        return conversaciones.asegurarConversacionConIdReservado("mem2-" + UUID.randomUUID(), OPERADOR, cliente).id();
    }

    private Document memoriaDe(Long cliente) {
        Document doc = mongoTemplate.getCollection(MongoMemoriaClienteRepository.COLECCION)
                .find(Filters.and(Filters.regex("_id", PREFIJO), Filters.eq("metadata.customer_id", cliente))).first();
        assertThat(doc).as("la memoria aprobada quedó guardada").isNotNull();
        return doc;
    }

    private void esperarIndexada(Long cliente, String pregunta) {
        List<Double> vector = embeddingsService.vectorizarPregunta(pregunta);
        Awaitility.await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(250))
                .until(() -> !repositorioReal.buscarRelevantes(cliente, vector, 5, Instant.now()).isEmpty());
    }

    private static String respuestaConFuente(Prompt prompt, String prefijoPolitica) {
        String[] fuente = fuenteDelPrompt(prompt, prefijoPolitica);
        return """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Puedes devolverlo según la política vigente.", "tipo": "FUENTE",
                   "fuenteId": "%s", "citaTextual": "%s"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """.formatted(fuente[0], fuente[1]);
    }

    private static String respuestaConFuenteYPropuesta(Prompt prompt, String prefijoPolitica) {
        String[] fuente = fuenteDelPrompt(prompt, prefijoPolitica);
        return """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Puedes devolverlo según la política vigente.", "tipo": "FUENTE",
                   "fuenteId": "%s", "citaTextual": "%s"}],
                 "detalles": [], "condiciones": [], "explicacion": "",
                 "propuestaMemoria": {"clave": "return_preference", "opcion": "tienda"}}
                """.formatted(fuente[0], fuente[1]);
    }

    /** El identificador de la primera sección de la política en el prompt y cinco palabras de su contenido. */
    private static String[] fuenteDelPrompt(Prompt prompt, String prefijoPolitica) {
        String texto = textoDe(prompt);
        int idx = texto.indexOf("[ID: " + prefijoPolitica);
        assertThat(idx).as("el prompt incluye una sección de %s", prefijoPolitica).isGreaterThanOrEqualTo(0);
        String id = texto.substring(idx + 5, texto.indexOf(']', idx)).trim();
        int contenido = texto.indexOf("Contenido:\n", idx) + "Contenido:\n".length();
        String[] palabras = texto.substring(contenido).strip().split("\\s+");
        String cita = String.join(" ", java.util.Arrays.copyOf(palabras, 5)).replace("\"", "");
        return new String[] {id, cita};
    }

    private static String textoDe(Prompt prompt) {
        StringBuilder sb = new StringBuilder();
        for (Message m : prompt.getInstructions()) {
            if (m.getMessageType() == MessageType.SYSTEM || m.getMessageType() == MessageType.USER) {
                sb.append(m.getText()).append('\n');
            }
        }
        return sb.toString();
    }

    private static ChatResponse respuesta(String json) {
        ChatGenerationMetadata meta = ChatGenerationMetadata.builder()
                .finishReason("end_turn").finishReasonCategory(FinishReasonCategory.COMPLETED).build();
        return new ChatResponse(List.of(new Generation(new AssistantMessage(json), meta)));
    }

    private static void borrarDatosDePrueba(MongoTemplate plantilla) {
        plantilla.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT).deleteMany(Filters.regex("session_id", PREFIJO));
        plantilla.getCollection(MongoSessionRepository.COLECCION_SESSION).deleteMany(Filters.regex("_id", PREFIJO));
        plantilla.getCollection(MongoMemoriaClienteRepository.COLECCION).deleteMany(Filters.regex("_id", PREFIJO));
    }
}
