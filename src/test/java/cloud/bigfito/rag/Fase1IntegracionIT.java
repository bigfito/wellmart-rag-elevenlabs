package cloud.bigfito.rag;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;

import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.awaitility.Awaitility;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Suite de pruebas de integración de la fase 1 contra los servicios reales de Docker
 * ({@code mongod}, {@code mongot} y {@code embeddings}) y un {@link ChatModel} simulado
 * para no consumir llamadas reales a Claude (T7: RF-01, RF-05, RF-08, RF-23, RF-34, RF-43 y RF-46).
 */
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(username = "prueba.it.memoria")
@TestPropertySource(properties = {
        "spring.ai.anthropic.api-key=clave-simulada-integracion"
})
class Fase1IntegracionIT {

    private static final String OPERADOR_PRUEBA = "prueba.it.memoria";
    private static Long conversacionesAlIniciarClase;
    private static MongoTemplate mongoTemplateParaCierre;
    private static final Set<String> conversacionesCreadasEnClase = new LinkedHashSet<>();
    private Set<String> idsDeOperadorAntesDelCaso = Set.of();

    private static final Logger log = LoggerFactory.getLogger(Fase1IntegracionIT.class);

    private record PreguntaEsperada(int numero, String pregunta, List<String> prefijosEsperados) {
    }

    /** Las diez preguntas de {@code knowledge-base/carga/verificar_mongodb.py}. */
    private static final List<PreguntaEsperada> PREGUNTAS_PRUEBA = List.of(
            new PreguntaEsperada(1, "¿cuántos días tengo para regresar algo que ya no quiero?", List.of("FAQ-DEVO-001", "POL-DEVO-001")),
            new PreguntaEsperada(2, "me cobraron el flete, ¿me lo regresan si mando de vuelta el paquete?", List.of("FAQ-DEVO-009")),
            new PreguntaEsperada(3, "quiero pagar una parte con mi monedero de regalo y lo demás con mi plástico", List.of("FAQ-COMP-006", "POL-PAGO-001")),
            new PreguntaEsperada(4, "la mensajería marca que ya me lo dejaron pero yo no tengo nada", List.of("POL-ENVI-004")),
            new PreguntaEsperada(5, "tengo un cupón de bienvenida, ¿en qué artículos me sirve?", List.of("FAQ-DESC-002", "POL-PROM-002")),
            new PreguntaEsperada(6, "¿qué aroma tiene la crema de flor de naranjo?", List.of("FAQ-PROD-003")),
            new PreguntaEsperada(7, "quiero que borren toda mi información personal de sus sistemas", List.of("POL-PRIV-003")),
            new PreguntaEsperada(8, "si compro tres lociones, ¿una me sale gratis?", List.of("POL-PROM-003", "FAQ-DESC")),
            new PreguntaEsperada(9, "the courier lost my parcel, what are my options?", List.of("POL-ENVI-004")),
            new PreguntaEsperada(10, "¿puedo cancelar mi compra si ya la están empacando?", List.of("POL-PEDI-002", "FAQ-COMP"))
    );

    private static final Set<String> PREFIJOS_NO_VIGENTES = Set.of(
            "FAQ-DESC-016", "FAQ-FIDE-016", "POL-DEVO-011", "POL-ENVI-006", "POL-PROM-006"
    );

    @Autowired
    private BusquedaConocimientoService busquedaService;

    @Autowired
    private EmbeddingsService embeddingsService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CopilotoProperties copilotoProperties;

    @Autowired
    private cloud.bigfito.rag.service.memoria.ConversacionMemoriaService conversaciones;

    @MockitoBean
    private ChatModel chatModel;

    @BeforeEach
    void esperarIndicesConsultables() {
        mongoTemplateParaCierre = mongoTemplate;
        if (conversacionesAlIniciarClase == null) {
            conversacionesAlIniciarClase = mongoTemplate.getCollection("session").countDocuments();
        }
        idsDeOperadorAntesDelCaso = listarIdsConversacionesDeOperador(mongoTemplate, OPERADOR_PRUEBA);
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        Awaitility.await()
                .atMost(Duration.ofSeconds(45))
                .pollInterval(Duration.ofSeconds(1))
                .ignoreExceptions()
                .until(() -> {
                    ResultadosBusqueda txt = busquedaService.buscar("devolución", TipoBusqueda.TEXTO, 1);
                    ResultadosBusqueda sem = busquedaService.buscar("devolución", TipoBusqueda.SEMANTICA, 1);
                    return !txt.faqs().isEmpty()
                            && !txt.politicas().isEmpty()
                            && !sem.faqs().isEmpty()
                            && !sem.politicas().isEmpty();
                });
    }

    @AfterEach
    void borrarConversacionesDelCaso() {
        Set<String> actuales = listarIdsConversacionesDeOperador(mongoTemplate, OPERADOR_PRUEBA);
        for (String id : actuales) {
            if (!idsDeOperadorAntesDelCaso.contains(id)) {
                conversacionesCreadasEnClase.add(id);
            }
        }
        for (String id : conversacionesCreadasEnClase) {
            mongoTemplate.getCollection("session_event").deleteMany(Filters.eq("session_id", id));
            mongoTemplate.getCollection("session").deleteOne(Filters.eq("_id", id));
        }
        conversacionesCreadasEnClase.clear();
    }

    @AfterAll
    static void comprobarQueElNumeroDeConversacionesNoCambio() {
        try {
            if (mongoTemplateParaCierre != null && conversacionesAlIniciarClase != null) {
                long despues = mongoTemplateParaCierre.getCollection("session").countDocuments();
                assertThat(despues)
                        .as("El número de conversaciones en session debe ser el mismo antes y después de Fase1IntegracionIT")
                        .isEqualTo(conversacionesAlIniciarClase);
            }
        } finally {
            conversacionesCreadasEnClase.clear();
            conversacionesAlIniciarClase = null;
            mongoTemplateParaCierre = null;
        }
    }

    private static Set<String> listarIdsConversacionesDeOperador(MongoTemplate template, String operador) {
        Set<String> ids = new HashSet<>();
        for (Document doc : template.getCollection("session")
                .find(Filters.eq("metadata.principal_name", operador))
                .projection(Projections.include("_id"))) {
            String id = doc.getString("_id");
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    @Test
    void diezPreguntasDePruebaCumplenUmbralEnSemanticaEHibridaYReportanTexto() {
        int aciertosSemantica = evaluarPreguntas(TipoBusqueda.SEMANTICA);
        int aciertosHibrida = evaluarPreguntas(TipoBusqueda.HIBRIDA);
        int aciertosTexto = evaluarPreguntas(TipoBusqueda.TEXTO);

        log.info("Resumen PREGUNTAS_PRUEBA (top-3): Semántica={}/10, Híbrida={}/10, Texto={}/10.",
                aciertosSemantica, aciertosHibrida, aciertosTexto);

        // Ninguna búsqueda llama a Claude (RF-46)
        verify(chatModel, never()).call(any(Prompt.class));

        assertThat(aciertosSemantica)
                .as("La búsqueda semántica debe acertar al menos 9 de las 10 preguntas")
                .isGreaterThanOrEqualTo(9);
        assertThat(aciertosHibrida)
                .as("La búsqueda híbrida debe acertar al menos 9 de las 10 preguntas")
                .isGreaterThanOrEqualTo(9);
    }

    @Test
    void busquedaDeTextoEncuentraElCodigoExactoBienvenida() {
        ResultadosBusqueda resultados = busquedaService.buscar("BIENVENIDA", TipoBusqueda.TEXTO, 3);

        assertThat(resultados.faqs())
                .extracting(ResultadoFuente::id)
                .contains("FAQ-DESC-002");
        assertThat(resultados.politicas())
                .extracting(ResultadoFuente::documentoId)
                .contains("POL-PROM-002");
    }

    @Test
    void cincoDocumentosNoVigentesEstanCargadosPeroNuncaAparecenEnNingunaBusqueda() {
        List<String> sondasExactas = new ArrayList<>();

        for (String faqId : List.of("FAQ-DESC-016", "FAQ-FIDE-016")) {
            Document doc = mongoTemplate.findById(faqId, Document.class, "faq");
            assertThat(doc).as("La FAQ no vigente %s debe existir en MongoDB", faqId).isNotNull();
            sondasExactas.add(faqId);
            sondasExactas.add(doc.getString("content"));
        }

        for (String policyId : List.of("POL-DEVO-011", "POL-ENVI-006", "POL-PROM-006")) {
            List<Document> secciones = mongoTemplate.find(
                    Query.query(Criteria.where("metadata.policy_id").is(policyId)),
                    Document.class,
                    "policy"
            );
            assertThat(secciones).as("Las secciones no vigentes de %s deben existir en MongoDB", policyId).isNotEmpty();
            sondasExactas.add(policyId);
            sondasExactas.add(secciones.getFirst().getString("_id"));
            sondasExactas.add(secciones.getFirst().getString("content"));
        }

        for (String sonda : sondasExactas) {
            for (TipoBusqueda modalidad : TipoBusqueda.values()) {
                ResultadosBusqueda res = busquedaService.buscar(sonda, modalidad, 10);
                List<String> idsDevueltos = new ArrayList<>();
                res.faqs().forEach(f -> idsDevueltos.add(f.id()));
                res.politicas().forEach(p -> idsDevueltos.add(p.id()));

                for (String idDevuelto : idsDevueltos) {
                    for (String prohibido : PREFIJOS_NO_VIGENTES) {
                        assertThat(idDevuelto)
                                .as("El documento no vigente %s no debe aparecer en modalidad %s", idDevuelto, modalidad)
                                .doesNotStartWith(prohibido);
                    }
                }
            }
        }
    }

    @Test
    void vectoresDeDocumentosRealesConAcentosEneYSaltosDeLineaCoincidenConLosGuardados() {
        comprobarSimilitudVectorGuardado("faq", "FAQ-DEVO-009", "faq_embedding");
        comprobarSimilitudVectorGuardado("faq", "FAQ-PROD-003", "faq_embedding");
        comprobarSimilitudVectorGuardado("policy", "POL-DEVO-002#5", "policy_embedding");
    }

    @Test
    void unaConsultaGeneralDeDevolucionesRecibeOrientacionCitadaYUnaPreguntaDeSeguimiento() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt prompt = invocation.getArgument(0);
            assertThat(prompt.getContents()).contains("POL-DEVO-001#1");
            String respuesta = """
                    {"informacionSuficiente":true,"respuestaDirecta":[
                      {"tipo":"ENLACE","texto":"¿Qué desea saber el cliente?"}],
                     "detalles":[],"condiciones":[],"explicacion":""}
                    """;
            var meta = ChatGenerationMetadata.builder().finishReason("end_turn")
                    .finishReasonCategory(FinishReasonCategory.COMPLETED).build();
            return new ChatResponse(List.of(new Generation(new AssistantMessage(respuesta), meta)));
        });
        var sesion = sesionConectada();
        String id = (String) sesion.getAttribute(
                cloud.bigfito.rag.service.memoria.ConversacionMemoriaService.CONVERSACION_SESION);
        mockMvc.perform(post("/home").with(csrf()).session(sesion).param("conversacionId", id)
                        .param("consulta", "El cliente tiene preguntas sobre nuestras políticas de devolución de productos.")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("el pedido ya haya sido entregado al cliente")))
                .andExpect(content().string(containsString("data-cite=\"POL-DEVO-001-1\"")))
                .andExpect(content().string(containsString("¿Qué necesita aclarar el cliente")));
        mockMvc.perform(get("/home").session(sesion))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"retrieved-sources\"")))
                .andExpect(content().string(containsString("id=\"fuente-POL-DEVO-001-1\"")))
                .andExpect(content().string(containsString("Solo las citadas (1)")));
        mockMvc.perform(post("/home").with(csrf()).session(sesion).param("conversacionId", id)
                        .param("consulta", "Hey. En qué me puedes ayudar?").param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Puedo consultar políticas y preguntas frecuentes")));
        String recarga = mockMvc.perform(get("/home").session(sesion))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-cite=\"POL-DEVO-001-1\"")))
                .andExpect(content().string(not(containsString("id=\"retrieved-sources\""))))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(recarga).containsOnlyOnce("Búsqueda de conocimiento");
        assertThat(recarga.substring(recarga.indexOf("Hey. En qué me puedes ayudar?")))
                .contains("Cómo se obtuvo la respuesta").doesNotContain("Búsqueda de conocimiento");
        verify(chatModel).call(any(Prompt.class));
    }

    @Test
    void recorridoCompletoConMockMvcYClaudeSimuladoMuestraPreguntaDosListasRespuestaYCita() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt promptRecibido = invocation.getArgument(0);
            String contenido = promptRecibido.getContents();
            assertThat(contenido).contains("FAQ-DEVO-009");
            assertThat(contenido).contains("POL-DEVO-002#3");

            // La frase copiada se toma del contenido real que recibió el modelo (RF-08).
            String citaPolitica = primerasPalabras(contenido, "POL-DEVO-002#3", "Contenido:", 6);
            String citaFaq = primerasPalabras(contenido, "FAQ-DEVO-009", "Respuesta:", 6);
            String jsonRespuesta = """
                    {
                      "informacionSuficiente": true,
                      "respuestaDirecta": [
                        {"texto": "No, el costo de envío original no se reembolsa cuando devuelves un pedido por cambio de opinión.",
                         "tipo": "FUENTE", "fuenteId": "FAQ-DEVO-009", "citaTextual": "%s"}
                      ],
                      "detalles": [
                        {"texto": "Únicamente se reembolsa el importe neto pagado por las unidades devueltas.",
                         "tipo": "FUENTE", "fuenteId": "POL-DEVO-002#3", "citaTextual": "%s"},
                        {"texto": "Revisa con el cliente el motivo de la devolución.", "tipo": "ENLACE"}
                      ],
                      "condiciones": [],
                      "explicacion": ""
                    }
                    """.formatted(citaFaq, citaPolitica);
            ChatGenerationMetadata meta = ChatGenerationMetadata.builder()
                    .finishReason("end_turn")
                    .finishReasonCategory(FinishReasonCategory.COMPLETED)
                    .build();
            return new ChatResponse(List.of(new Generation(new AssistantMessage(jsonRespuesta), meta)));
        });

        String pregunta = "me cobraron el flete, ¿me lo regresan si mando de vuelta el paquete?";
        org.springframework.mock.web.MockHttpSession sesion = sesionConectada();
        String html = mockMvc.perform(post("/home")
                        .with(csrf())
                        .session(sesion)
                        .param("conversacionId", (String) sesion.getAttribute(
                                cloud.bigfito.rag.service.memoria.ConversacionMemoriaService.CONVERSACION_SESION))
                        .param("consulta", pregunta)
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(pregunta)))
                .andExpect(content().string(containsString("Fuentes vigentes recuperadas")))
                .andExpect(content().string(containsString("Políticas")))
                .andExpect(content().string(containsString("Preguntas frecuentes")))
                .andExpect(content().string(containsString("No, el costo de envío original no se reembolsa")))
                .andExpect(content().string(containsString("POL-DEVO-002, sección 3")))
                .andExpect(content().string(containsString("FAQ-DEVO-009")))
                .andExpect(content().string(containsString("id=\"fuente-POL-DEVO-002-3\"")))
                .andExpect(content().string(containsString("id=\"fuente-FAQ-DEVO-009\"")))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("Respuesta generada con fuentes");
        assertThat(html).contains("data-cita-textual=");
        assertThat(html).contains("Revisa con el cliente el motivo de la devolución.");
    }

    @Test
    void umbralDeRelevanciaDejaPasarLasDiezPreguntasYDetieneLasAjenas() {
        List<String> ajenas = List.of(
                "¿Quién ganó el mundial de futbol de 2022?", "¿Cuál es la capital de Australia?",
                "Dame la receta de los chiles en nogada", "¿Cómo le cambio el aceite a mi coche?",
                "¿Qué clima hará mañana en Monterrey?", "Explícame la teoría de la relatividad",
                "¿A cuánto está el bitcoin hoy?", "Recomiéndame una película de terror",
                "¿Cómo se mueve el caballo en el ajedrez?", "¿A qué hora sale el vuelo a Cancún?");

        for (TipoBusqueda modalidad : List.of(TipoBusqueda.SEMANTICA, TipoBusqueda.HIBRIDA)) {
            double umbral = copilotoProperties.umbralRelevancia().para(modalidad);
            assertThat(umbral).as("El umbral de %s debe estar configurado", modalidad).isPositive();

            int buenasQuePasan = 0;
            for (PreguntaEsperada item : PREGUNTAS_PRUEBA) {
                double mejor = mejorPuntaje(item.pregunta(), modalidad);
                log.info("[umbral {}] buena P{} -> {}", modalidad.codigo(), item.numero(), String.format("%.4f", mejor));
                if (mejor >= umbral) {
                    buenasQuePasan++;
                }
            }
            int ajenasDetenidas = 0;
            for (String ajena : ajenas) {
                double mejor = mejorPuntaje(ajena, modalidad);
                log.info("[umbral {}] ajena «{}» -> {}", modalidad.codigo(), ajena, String.format("%.4f", mejor));
                if (mejor < umbral) {
                    ajenasDetenidas++;
                }
            }
            log.info("Umbral {} = {}: pasan {}/10 buenas y se detienen {}/10 ajenas.",
                    modalidad.codigo(), umbral, buenasQuePasan, ajenasDetenidas);
            assertThat(buenasQuePasan).as("Con %s deben pasar las diez preguntas buenas", modalidad).isEqualTo(10);
            assertThat(ajenasDetenidas).as("Con %s deben detenerse al menos 9 preguntas ajenas", modalidad).isGreaterThanOrEqualTo(9);
        }
    }

    @Test
    void unaPreguntaAjenaNoLlamaAlModeloYRedirigeAWellmartSinContestarLaPregunta() throws Exception {
        org.springframework.mock.web.MockHttpSession sesion = sesionConectada();
        mockMvc.perform(post("/home")
                        .with(csrf())
                        .session(sesion)
                        .param("conversacionId", (String) sesion.getAttribute(
                                cloud.bigfito.rag.service.memoria.ConversacionMemoriaService.CONVERSACION_SESION))
                        .param("consulta", "¿Cuál es la capital de Australia?")
                        .param("modo", "semantica"))
                .andExpect(status().isOk())
                // RF-56: el tema ajeno se redirige a Wellmart; no se contesta la pregunta ajena.
                .andExpect(content().string(containsString("Solo puedo ayudarte con temas de Wellmart Care Stores")))
                .andExpect(content().string(not(containsString("Respuesta del copiloto"))))
                .andExpect(content().string(not(containsString("Canberra"))));
        verify(chatModel, never()).call(any(Prompt.class));
    }

    /** RF-52 y RF-67: precondición de agente conectado con cliente identificado y conversación activa real. */
    private org.springframework.mock.web.MockHttpSession sesionConectada() {
        long clienteId = 2L;
        org.springframework.ai.session.Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR_PRUEBA, clienteId);
        org.springframework.mock.web.MockHttpSession http = new org.springframework.mock.web.MockHttpSession();
        http.setAttribute(cloud.bigfito.rag.controller.cliente.ClienteController.CLIENTE_SESION, clienteId);
        http.setAttribute(cloud.bigfito.rag.service.memoria.ConversacionMemoriaService.CONVERSACION_SESION, sesion.id());
        return http;
    }

    private double mejorPuntaje(String pregunta, TipoBusqueda modalidad) {
        ResultadosBusqueda res = busquedaService.buscar(pregunta, modalidad, copilotoProperties.fuentesPorLista());
        List<ResultadoFuente> fuentes = new ArrayList<>(res.politicas());
        fuentes.addAll(res.faqs());
        return CopilotoService.mejorPuntaje(modalidad, fuentes);
    }

    /** Las primeras palabras del contenido de una fuente tal como aparece en el mensaje al modelo. */
    private static String primerasPalabras(String mensaje, String id, String marcador, int cuantas) {
        int inicioFuente = mensaje.indexOf("[ID: " + id + "]");
        assertThat(inicioFuente).as("La fuente %s debe estar en el mensaje", id).isGreaterThanOrEqualTo(0);
        int inicioTexto = mensaje.indexOf(marcador, inicioFuente) + marcador.length();
        String texto = mensaje.substring(inicioTexto).strip();
        String[] palabras = texto.split("\\s+");
        return String.join(" ", java.util.Arrays.copyOf(palabras, Math.min(cuantas, palabras.length)))
                .replace("\"", "");
    }

    @Test
    void busquedaYPantallaSiguenFuncionandoCuandoClaudeFallaONoResponde() throws Exception {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new RuntimeException("401 Unauthorized - invalid x-api-key"));

        String pregunta = "¿cuántos días tengo para regresar algo que ya no quiero?";
        org.springframework.mock.web.MockHttpSession sesion = sesionConectada();
        String conversacionId = (String) sesion.getAttribute(
                cloud.bigfito.rag.service.memoria.ConversacionMemoriaService.CONVERSACION_SESION);
        mockMvc.perform(post("/home")
                        .with(csrf())
                        .session(sesion)
                        .param("conversacionId", conversacionId)
                        .param("consulta", pregunta)
                        .param("modo", "semantica"))
                .andExpect(status().isOk())
                // Conserva la consulta en el textarea para reintentar
                .andExpect(content().string(containsString(">" + pregunta + "</textarea>")))
                // Muestra aviso claro sin filtrar detalles técnicos ni claves, sin tarjeta vacía
                .andExpect(content().string(containsString("No pudimos generar la respuesta")))
                .andExpect(content().string(not(containsString("Respuesta del copiloto"))))
                // IT-401 (R2): los UUID aleatorios de conversación y de envío se renderizan en
                // home.html en varias posiciones técnicas (atributo data-conversacion-id y campos
                // ocultos conversacionId/envioId) y pueden contener "401" en sus dígitos hex.
                // x-api-key se comprueba sobre la respuesta original; para "401" solo se omiten
                // UUID completos y válidos en esas ubicaciones benignas, preservando el texto
                // visible y cualquier otro valor o atributo.
                .andExpect(content().string(sinFugaTecnicaFueraDeIdentificadores()))
                // Y aun así muestra las dos listas reales recuperadas de MongoDB
                .andExpect(content().string(containsString("Fuentes vigentes recuperadas")))
                .andExpect(content().string(containsString("POL-DEVO-001")))
                .andExpect(content().string(containsString("FAQ-DEVO-001")));
    }

    /**
     * IT-401 (R2): comprueba que la respuesta no filtra la clave x-api-key ni un 401 técnico.
     *
     * <p>La clave x-api-key se busca sobre la respuesta ORIGINAL, antes de cualquier normalización.
     * Para el código 401 se omiten únicamente UUID completos y válidos (8-4-4-4-12) que aparecen en
     * las ubicaciones técnicas benignas reconocidas: el atributo {@code data-conversacion-id} y los
     * campos de formulario OCULTOS {@code name="conversacionId"} y {@code name="envioId"} (generados
     * con UUID.randomUUID() por ConversacionController y renderizados por home.html incluso cuando el
     * modelo falla). Un nombre de campo no basta: el valor debe ser un UUID válido y el campo debe ser
     * oculto, de modo que un campo visible con el mismo nombre, un valor no UUID, vacío o acompañado
     * de texto adicional, y cualquier otro atributo o texto visible NO se excluyen. Robusto al orden
     * de atributos y a saltos de línea dentro de la etiqueta.
     *
     * <p>Rescate CC05T-A: los atributos se reconocen por su nombre COMPLETO dentro de una etiqueta de
     * apertura analizada entera (atributos con comillas dobles o sin valor), nunca por sufijo, de modo
     * que {@code data-value}, {@code data-type}, {@code data-name} o un nombre con prefijo no cuentan.
     * Un atributo repetido (sin distinguir mayúsculas) o una etiqueta que no se puede analizar es
     * ambigua y conserva la comprobación. Solo se retira el tramo exacto del UUID comprobado.
     */
    private static org.hamcrest.Matcher<String> sinFugaTecnicaFueraDeIdentificadores() {
        return new org.hamcrest.TypeSafeMatcher<String>() {
            private final java.util.regex.Pattern uuidCompleto = java.util.regex.Pattern.compile(
                    "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
            private final java.util.regex.Pattern etiqueta = java.util.regex.Pattern.compile(
                    "<([a-zA-Z][a-zA-Z0-9-]*+)((?:\\s++[^\\s\"'<>/=]++(?:\\s*+=\\s*+\"[^\"]*+\")?+)*+)\\s*+/?>");
            private final java.util.regex.Pattern atributo = java.util.regex.Pattern.compile(
                    "\\G\\s++([^\\s\"'<>/=]++)(?:\\s*+=\\s*+\"([^\"]*+)\")?+");

            @Override
            protected boolean matchesSafely(String html) {
                // 1) x-api-key sobre la respuesta original, antes de normalizar.
                if (html.contains("x-api-key")) {
                    return false;
                }
                // 2) Retirar solo el tramo de cada UUID válido en una ubicación técnica benigna.
                StringBuilder sinIds = new StringBuilder(html.length());
                int copiado = 0;
                java.util.regex.Matcher t = etiqueta.matcher(html);
                while (t.find()) {
                    for (int[] tramo : tramosUuidBenignos(html, t)) {
                        sinIds.append(html, copiado, tramo[0]);
                        copiado = tramo[1];
                    }
                }
                sinIds.append(html, copiado, html.length());
                // 3) Ningún 401 fuera de los identificadores benignos omitidos.
                return !sinIds.toString().contains("401");
            }

            /** Tramos [inicio, fin) de los UUID admitidos en la etiqueta {@code t}, en orden. */
            private java.util.List<int[]> tramosUuidBenignos(String html, java.util.regex.Matcher t) {
                // Nombre en minúsculas -> tramo del valor; null si el nombre no es exacto o no tiene valor.
                java.util.Map<String, int[]> valores = new java.util.HashMap<>();
                java.util.Set<String> repetidos = new java.util.HashSet<>();
                java.util.regex.Matcher a = atributo.matcher(html).region(t.start(2), t.end(2));
                while (a.find()) {
                    String clave = a.group(1).toLowerCase(java.util.Locale.ROOT);
                    if (repetidos.contains(clave) || valores.containsKey(clave)) {
                        repetidos.add(clave);
                        valores.remove(clave);
                    } else {
                        valores.put(clave, a.group(1).equals(clave) && a.group(2) != null
                                ? new int[] {a.start(2), a.end(2)} : null);
                    }
                }
                java.util.List<int[]> tramos = new java.util.ArrayList<>();
                agregarSiEsUuid(html, valores.get("data-conversacion-id"), tramos);
                String tipo = texto(html, valores.get("type"));
                String nombre = texto(html, valores.get("name"));
                if (t.group(1).equals("input") && "hidden".equals(tipo)
                        && ("conversacionId".equals(nombre) || "envioId".equals(nombre))) {
                    agregarSiEsUuid(html, valores.get("value"), tramos);
                }
                tramos.sort(java.util.Comparator.comparingInt(tramo -> tramo[0]));
                return tramos;
            }

            private String texto(String html, int[] tramo) {
                return tramo == null ? null : html.substring(tramo[0], tramo[1]);
            }

            private void agregarSiEsUuid(String html, int[] tramo, java.util.List<int[]> tramos) {
                if (tramo != null && uuidCompleto.matcher(html).region(tramo[0], tramo[1]).matches()) {
                    tramos.add(tramo);
                }
            }

            @Override
            public void describeTo(org.hamcrest.Description description) {
                description.appendText("no contiene 'x-api-key' en la respuesta original ni '401' fuera de "
                        + "UUID válidos en data-conversacion-id o en campos ocultos conversacionId/envioId");
            }
        };
    }

    private int evaluarPreguntas(TipoBusqueda modalidad) {
        int aciertos = 0;
        for (PreguntaEsperada item : PREGUNTAS_PRUEBA) {
            ResultadosBusqueda res = busquedaService.buscar(item.pregunta(), modalidad, 3);
            List<String> idsTop3 = new ArrayList<>();
            res.faqs().forEach(f -> idsTop3.add(f.id()));
            res.politicas().forEach(p -> idsTop3.add(p.id()));

            // Comprobación adicional de vigencia en cada resultado
            for (String id : idsTop3) {
                for (String prohibido : PREFIJOS_NO_VIGENTES) {
                    assertThat(id).doesNotStartWith(prohibido);
                }
            }

            boolean acierto = idsTop3.stream().anyMatch(
                    id -> item.prefijosEsperados().stream().anyMatch(id::startsWith)
            );
            if (acierto) {
                aciertos++;
            }
            log.info("[{}] P{} -> {} (top3={})",
                    modalidad.codigo(), item.numero(), acierto ? "ACIERTO" : "FALLO", idsTop3);
        }
        return aciertos;
    }

    private void comprobarSimilitudVectorGuardado(String coleccion, String id, String campoVector) {
        Document doc = mongoTemplate.findById(id, Document.class, coleccion);
        assertThat(doc).isNotNull();

        String content = doc.getString("content");
        assertThat(content).contains("\n");

        List<?> guardadoCrudo = doc.get(campoVector, List.class);
        assertThat(guardadoCrudo).hasSize(1024);

        List<Double> calculado = embeddingsService.vectorizarDocumento(content);
        assertThat(calculado).hasSize(1024);

        double productoPunto = 0.0d;
        for (int i = 0; i < 1024; i++) {
            double vGuardado = ((Number) guardadoCrudo.get(i)).doubleValue();
            productoPunto += vGuardado * calculado.get(i);
        }

        assertThat(productoPunto)
                .as("Similitud coseno de %s debe ser al menos 0.9999", id)
                .isGreaterThanOrEqualTo(0.9999d);
    }
}
