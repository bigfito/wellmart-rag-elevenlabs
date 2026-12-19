package cloud.bigfito.rag;

import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import cloud.bigfito.rag.config.historial.HistorialProperties;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.conversacion.rastro.VistaRastro;
import cloud.bigfito.rag.model.historial.OrdenHistorial;
import cloud.bigfito.rag.model.historial.ResumenConversacion;
import cloud.bigfito.rag.repository.memoria.MongoSessionRepository;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.historial.HistorialService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongodb.client.model.Filters;
import org.awaitility.Awaitility;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Historial contra MongoDB y los embeddings reales (RF-30). Solo toca clientes 920001-920003
 * y conversaciones con prefijo {@code hist-}.
 */
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = "spring.ai.anthropic.api-key=clave-simulada-integracion")
class HistorialIntegracionIT {

    private static final long CON_HISTORIAL = 920001L;
    private static final long OTRO_CLIENTE = 920002L;
    private static final long SIN_HISTORIAL = 920003L;
    private static final String PREFIJO = "hist-";
    private static final String PALABRA = "xylodevolucion";
    private static final String TITULO_SENTIDO = "¿Cuántos días tengo para devolver un producto comprado en línea?";
    private static final String PREGUNTA_SENTIDO = "¿Cuál es el plazo para regresar algo que compré por internet?";
    private static final String PREGUNTA_AJENA = "¿Cómo se forma un huracán en el Atlántico?";

    @Autowired
    private HistorialService historial;

    @Autowired
    private EmbeddingsService embeddings;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MongoSessionRepository mongoSessionRepository;

    @Autowired
    private HistorialProperties historialProperties;

    @MockitoBean
    private ChatModel chatModel;

    private final List<String> ids = new ArrayList<>();
    private final ObjectMapper json = new ObjectMapper();

    @BeforeAll
    void cargar() {
        mongoTemplate.getCollection("session").deleteMany(Filters.regex("_id", "^" + PREFIJO));
        mongoTemplate.getCollection("session_event").deleteMany(Filters.regex("session_id", "^" + PREFIJO));
        Instant ahora = Instant.now();
        Instant base = ahora.minus(Duration.ofDays(5));
        Instant vence = ahora.plus(Duration.ofDays(30));
        for (int i = 0; i < 55; i++) {
            String titulo = switch (i) {
                case 0 -> PALABRA + " del pedido de prueba";
                case 1 -> TITULO_SENTIDO;
                default -> "Conversación de prueba " + i;
            };
            insertar(PREFIJO + "920001-" + String.format("%03d", i), CON_HISTORIAL, titulo,
                    base.plusSeconds(i * 60L), vence, true);
        }
        insertar(PREFIJO + "920002-otro", OTRO_CLIENTE, PALABRA + " del otro cliente", base, vence, true);
        insertar(PREFIJO + "920001-vencida", CON_HISTORIAL, PALABRA + " vencida", base, ahora.minusSeconds(1), true);
        insertar(PREFIJO + "general", null, PALABRA + " general", base, vence, false);
        prepararConversacionesParaAbrir(base, ahora, vence);
    }

    @AfterAll
    void borrar() {
        if (ids.isEmpty()) {
            return;
        }
        mongoTemplate.getCollection("session").deleteMany(Filters.in("_id", ids));
        mongoTemplate.getCollection("session_event").deleteMany(Filters.in("session_id", ids));
    }

    @Test
    @DisplayName("cincuenta y cinco conversaciones se ordenan y se paginan en los tres tamaños")
    void cincuentaYCincoConversacionesSeOrdenanYSePaginan() {
        var desc50 = historial.listar(CON_HISTORIAL, OrdenHistorial.FECHA_DESC, 1, 50);
        var desc50b = historial.listar(CON_HISTORIAL, OrdenHistorial.FECHA_DESC, 2, 50);
        var asc50 = historial.listar(CON_HISTORIAL, OrdenHistorial.FECHA_ASC, 1, 50);
        var tamano75 = historial.listar(CON_HISTORIAL, OrdenHistorial.FECHA_DESC, 1, 75);
        var tamano100 = historial.listar(CON_HISTORIAL, OrdenHistorial.FECHA_DESC, 1, 100);

        long conversacionesPrueba = 55L;
        long conversacionesAbrir = 4L;
        long totalEsperado = conversacionesPrueba + conversacionesAbrir;
        assertThat(desc50.total()).isEqualTo(totalEsperado);
        assertThat(desc50.elementos()).hasSize(50);
        assertThat(desc50b.elementos()).hasSize((int) (totalEsperado - 50));
        assertThat(desc50.elementos().getFirst().id()).isEqualTo(PREFIJO + "920001-054");
        assertThat(asc50.elementos().getFirst().id()).isEqualTo(PREFIJO + "920001-000");
        assertThat(tamano75.elementos()).hasSize((int) totalEsperado);
        assertThat(tamano75.totalPaginas()).isEqualTo(1);
        assertThat(tamano100.elementos()).hasSize((int) totalEsperado);
        assertThat(idsDe(desc50)).allMatch(id ->
                id.startsWith(PREFIJO + "920001-") || id.startsWith(PREFIJO + "abrir-"));
    }

    @Test
    @DisplayName("un cliente sin conversaciones no ve las de los demás")
    void unClienteSinConversacionesNoVeLasDeLosDemas() {
        var pagina = historial.listar(SIN_HISTORIAL, OrdenHistorial.FECHA_DESC, 1, 50);
        assertThat(pagina.total()).isZero();
        assertThat(pagina.elementos()).isEmpty();
    }

    @Test
    @DisplayName("las tres búsquedas respetan al cliente y el puntaje mínimo")
    void lasTresBusquedasRespetanAlCliente() {
        Awaitility.await().atMost(Duration.ofSeconds(90)).pollInterval(Duration.ofSeconds(2)).until(() ->
                !historial.buscar(CON_HISTORIAL, PALABRA, TipoBusqueda.TEXTO, 1, 50).pagina().elementos().isEmpty());

        Set<String> texto = idsDe(historial.buscar(CON_HISTORIAL, PALABRA, TipoBusqueda.TEXTO, 1, 50).pagina());
        Set<String> sentido = idsDe(historial.buscar(CON_HISTORIAL, PREGUNTA_SENTIDO, TipoBusqueda.SEMANTICA, 1, 50).pagina());
        Set<String> ajena = idsDe(historial.buscar(CON_HISTORIAL, PREGUNTA_AJENA, TipoBusqueda.SEMANTICA, 1, 50).pagina());
        Set<String> hibrida = idsDe(historial.buscar(CON_HISTORIAL, PALABRA, TipoBusqueda.HIBRIDA, 1, 50).pagina());

        assertThat(texto).contains(PREFIJO + "920001-000").doesNotContain(PREFIJO + "920002-otro", PREFIJO + "920001-vencida", PREFIJO + "general");
        assertThat(sentido).contains(PREFIJO + "920001-001");
        assertThat(ajena).doesNotContain(PREFIJO + "920001-001");
        assertThat(hibrida).contains(PREFIJO + "920001-000");
        assertThat(texto).allMatch(id -> id.startsWith(PREFIJO + "920001-"));
        assertThat(sentido).allMatch(id -> id.startsWith(PREFIJO + "920001-"));
        assertThat(hibrida).allMatch(id -> id.startsWith(PREFIJO + "920001-"));
    }

    @Test
    @DisplayName("el umbral 0.69 separa paráfrasis, ajenas y cercanas según casos-puntaje-semantico.json")
    void elUmbralSepararParafasisAjenasYCercanas() throws Exception {
        JsonNode casos = json.readTree(recurso("historial/casos-puntaje-semantico.json"));
        List<String> titulos = leerLista(casos.get("titulos"));
        List<String> mismoSentido = leerLista(casos.get("preguntas_mismo_sentido"));
        List<String> ajenas = leerLista(casos.get("preguntas_ajenas"));
        List<String> cercanas = leerLista(casos.get("preguntas_cercanas_comercio"));
        assertThat(titulos).hasSize(20);
        assertThat(mismoSentido).hasSize(20);

        List<List<Double>> vectoresTitulo = titulos.stream().map(embeddings::vectorizarDocumento).toList();
        double umbral = historialProperties.puntajeMinimo();
        assertThat(umbral).isEqualTo(0.69d);

        int parafasisDebajo = 0;
        for (int i = 0; i < mismoSentido.size(); i++) {
            double puntaje = puntajePreguntaContraTitulo(mismoSentido.get(i), vectoresTitulo.get(i));
            if (puntaje < umbral) {
                parafasisDebajo++;
            }
        }
        long ajenasQuePasan = ajenas.stream()
                .filter(p -> mejorPuntaje(p, vectoresTitulo) >= umbral)
                .count();
        long cercanasQuePasan = cercanas.stream()
                .filter(p -> mejorPuntaje(p, vectoresTitulo) >= umbral)
                .count();

        assertThat(parafasisDebajo).as("paráfrasis por debajo del umbral").isLessThanOrEqualTo(2);
        assertThat(ajenasQuePasan).as("ajenas que pasan el umbral").isZero();
        assertThat(cercanasQuePasan).as("cercanas al comercio que pasan el umbral").isEqualTo(2L);
    }

    @Test
    @DisplayName("abrir devuelve la conversación propia aunque la inició otro operador")
    void abrirDevuelveLaConversacionPropiaAunqueLaInicioOtroOperador() {
        var lectura = historial.abrir(PREFIJO + "abrir-propia", CON_HISTORIAL);
        assertThat(lectura).isPresent();
        assertThat(lectura.get().resumen().titulo()).contains("Operador ajeno");
    }

    @Test
    @DisplayName("abrir niega conversación de otro cliente, general, vencida o inexistente")
    void abrirNiegaConversacionesNoPermitidas() {
        assertThat(historial.abrir(PREFIJO + "abrir-920002", CON_HISTORIAL)).isEmpty();
        assertThat(historial.abrir(PREFIJO + "abrir-general", CON_HISTORIAL)).isEmpty();
        assertThat(historial.abrir(PREFIJO + "abrir-vencida", CON_HISTORIAL)).isEmpty();
        assertThat(historial.abrir(PREFIJO + "abrir-inexistente", CON_HISTORIAL)).isEmpty();
    }

    @Test
    @DisplayName("abrir empareja dos turnos con el rastro que corresponde a cada uno")
    void abrirEmparejaDosTurnosConSuRastro() {
        var lectura = historial.abrir(PREFIJO + "abrir-dos-turnos", CON_HISTORIAL).orElseThrow();
        assertThat(lectura.turnos()).hasSize(2);
        assertThat(lectura.rastros()).hasSize(2);
        VistaRastro primero = lectura.rastros().getFirst();
        VistaRastro segundo = lectura.rastros().get(1);
        assertThat(primero.fuentesConsultadas().getFirst().etiqueta()).isEqualTo("POL-DEVO-001, sección 2");
        assertThat(segundo.fuentesConsultadas().getFirst().etiqueta()).isEqualTo("POL-ENVI-004, sección 1");
    }

    @Test
    @DisplayName("abrir muestra un turno fallido sin respuesta del copiloto")
    void abrirMuestraTurnoFallido() {
        var lectura = historial.abrir(PREFIJO + "abrir-fallo", CON_HISTORIAL).orElseThrow();
        assertThat(lectura.turnos()).singleElement().satisfies(t -> assertThat(t.esFalloModelo()).isTrue());
    }

    @Test
    @DisplayName("abrir lista una conversación compactada con más de veinte turnos")
    void abrirListaConversacionCompactada() {
        var lectura = historial.abrir(PREFIJO + "abrir-compacta", CON_HISTORIAL).orElseThrow();
        assertThat(lectura.turnos().size()).isGreaterThan(20);
        assertThat(lectura.rastros()).hasSameSizeAs(lectura.turnos());
        assertThat(lectura.rastros()).allSatisfy(rastro -> {
            assertThat(rastro).isNotNull();
            assertThat(rastro.fuentesConsultadas()).isNotEmpty();
        });
    }

    @Test
    @DisplayName("abrir no cambia expires_at, event_version ni la cantidad de eventos")
    void abrirNoMutarLaSesion() {
        String id = PREFIJO + "abrir-propia";
        Document antes = mongoTemplate.getCollection("session").find(Filters.eq("_id", id)).first();
        long eventosAntes = mongoTemplate.getCollection("session_event").countDocuments(Filters.eq("session_id", id));
        historial.abrir(id, CON_HISTORIAL);
        Document despues = mongoTemplate.getCollection("session").find(Filters.eq("_id", id)).first();
        long eventosDespues = mongoTemplate.getCollection("session_event").countDocuments(Filters.eq("session_id", id));
        assertThat(despues.getDate("expires_at")).isEqualTo(antes.getDate("expires_at"));
        assertThat(despues.get("event_version")).isEqualTo(antes.get("event_version"));
        assertThat(eventosDespues).isEqualTo(eventosAntes);
    }

    private void prepararConversacionesParaAbrir(Instant baseListado, Instant ahoraEventos, Instant vence) {
        Instant anclasAbrir = baseListado.plusSeconds(30 * 60L);
        crearSesionParaAbrir(PREFIJO + "abrir-propia", CON_HISTORIAL, "Operador ajeno abrir historial",
                anclasAbrir.plusSeconds(1), vence);
        crearSesionParaAbrir(PREFIJO + "abrir-920002", OTRO_CLIENTE, "Otro cliente abrir historial",
                anclasAbrir.plusSeconds(2), vence);
        crearSesionSinCliente(PREFIJO + "abrir-general", "Conversación general abrir historial",
                anclasAbrir.plusSeconds(3), vence);
        crearSesionParaAbrirVencida(PREFIJO + "abrir-vencida", CON_HISTORIAL, "Conversación vencida abrir historial",
                anclasAbrir.plusSeconds(4), ahoraEventos.minusSeconds(1));
        crearSesionParaAbrir(PREFIJO + "abrir-dos-turnos", CON_HISTORIAL, "Dos turnos abrir historial",
                anclasAbrir.plusSeconds(5), vence);
        crearSesionParaAbrir(PREFIJO + "abrir-fallo", CON_HISTORIAL, "Turno fallido abrir historial",
                anclasAbrir.plusSeconds(6), vence);
        crearSesionParaAbrir(PREFIJO + "abrir-compacta", CON_HISTORIAL, "Compactada abrir historial",
                anclasAbrir.plusSeconds(7), vence);

        eventosDosTurnos(PREFIJO + "abrir-dos-turnos", ahoraEventos);
        eventoFallido(PREFIJO + "abrir-fallo", ahoraEventos);
        eventosCompactados(PREFIJO + "abrir-compacta", ahoraEventos);
        eventoMinimo(PREFIJO + "abrir-propia", ahoraEventos, "Consulta propia", "turno-propia");
    }

    private void crearSesionParaAbrir(String id, long clienteId, String titulo, Instant creada, Instant vence) {
        limpiarSesion(id);
        Session sesion = Session.builder()
                .id(id)
                .createdAt(creada)
                .expiresAt(vence)
                .metadata(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, "otro.operador")
                .metadata(MongoSessionRepository.METADATA_CUSTOMER_ID, clienteId)
                .build();
        assertThat(mongoSessionRepository.saveIfAbsent(sesion))
                .as("crear conversación %s", id)
                .isTrue();
        assertThat(mongoSessionRepository.ponerTitulo(id, titulo, embeddings.vectorizarDocumento(titulo)))
                .as("título de %s", id)
                .isTrue();
        ids.add(id);
    }

    private void crearSesionParaAbrirVencida(String id, long clienteId, String titulo, Instant creada, Instant vence) {
        limpiarSesion(id);
        Document metadata = new Document(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, "otro.operador")
                .append(MongoSessionRepository.METADATA_CUSTOMER_ID, clienteId)
                .append(MongoSessionRepository.METADATA_TITLE, titulo);
        mongoTemplate.getCollection("session").insertOne(new Document("_id", id)
                .append("created_at", Date.from(creada))
                .append("expires_at", Date.from(vence))
                .append("event_version", 0L)
                .append("last_seq", 0L)
                .append("metadata", metadata)
                .append("title_embedding", embeddings.vectorizarDocumento(titulo)));
        ids.add(id);
    }

    private void crearSesionSinCliente(String id, String titulo, Instant creada, Instant vence) {
        limpiarSesion(id);
        Session sesion = Session.builder()
                .id(id)
                .createdAt(creada)
                .expiresAt(vence)
                .metadata(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, "otro.operador")
                .build();
        assertThat(mongoSessionRepository.saveIfAbsent(sesion)).isTrue();
        assertThat(mongoSessionRepository.ponerTitulo(id, titulo, embeddings.vectorizarDocumento(titulo))).isTrue();
        ids.add(id);
    }

    private void eventosDosTurnos(String id, Instant ahora) {
        Instant respuesta1 = ahora.plusSeconds(1);
        Instant respuesta2 = ahora.plusSeconds(11);
        List<SessionEvent> lote1 = List.of(
                mensajeUsuario(id, "turno-1", "Primer turno de devolución", ahora),
                respuestaConRastro(id, "turno-1", "Respuesta uno", respuesta1, "POL-DEVO-001#2")
        );
        List<SessionEvent> lote2 = List.of(
                mensajeUsuario(id, "turno-2", "Segundo turno de envío", ahora.plusSeconds(10)),
                respuestaConRastro(id, "turno-2", "Respuesta dos", respuesta2, "POL-ENVI-004#1")
        );
        assertThat(mongoSessionRepository.appendEvents(id, lote1, 0L)).isTrue();
        assertThat(mongoSessionRepository.appendEvents(id, lote2, 1L)).isTrue();
    }

    private static SessionEvent respuestaConRastro(
            String sessionId,
            String turno,
            String texto,
            Instant cuando,
            String fuenteId
    ) {
        Map<String, Object> paso = new LinkedHashMap<>();
        paso.put("step", "answer");
        paso.put("at", Date.from(cuando));
        paso.put("status", "ok");
        paso.put("detail", "Verificado en prueba");

        Map<String, Object> retrieved = new LinkedHashMap<>();
        retrieved.put("id", fuenteId);
        retrieved.put("collection", "policy");
        retrieved.put("rank_text", Integer.valueOf(1));
        retrieved.put("rank_semantic", Integer.valueOf(2));
        retrieved.put("status", "active");
        retrieved.put("last_verified", "2026-12-10");

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("turn_id", turno);
        meta.put("search_type", "hybrid");
        meta.put("sources", List.of(fuenteId));
        meta.put("retrieved", List.of(retrieved));
        meta.put("steps", List.of(paso));

        return SessionEvent.builder()
                .id(PREFIJO + "ev-a-" + UUID.randomUUID())
                .sessionId(sessionId)
                .timestamp(cuando)
                .message(new AssistantMessage(texto))
                .metadata(meta)
                .build();
    }

    private void eventoFallido(String id, Instant ahora) {
        SessionEvent pregunta = mensajeUsuario(id, "turno-fallo", "Consulta que falla", ahora);
        Map<String, Object> pasoFallo = new LinkedHashMap<>();
        pasoFallo.put("step", "answer");
        pasoFallo.put("at", Date.from(ahora.plusSeconds(3)));
        pasoFallo.put("status", "error");
        pasoFallo.put("detail", "El copiloto no respondió a tiempo");
        Map<String, Object> metaFallo = new LinkedHashMap<>();
        metaFallo.put("turn_id", "turno-fallo");
        metaFallo.put("search_type", "hybrid");
        metaFallo.put("steps", List.of(pasoFallo));
        SessionEvent fallo = SessionEvent.builder()
                .id(PREFIJO + "ev-fallo-" + UUID.randomUUID())
                .sessionId(id)
                .timestamp(ahora.plusSeconds(3))
                .type(EventType.of("TURN_FAILED"))
                .payload("reason", "timeout")
                .metadata(metaFallo)
                .build();
        assertThat(mongoSessionRepository.appendEvents(id, List.of(pregunta, fallo), 0L)).isTrue();
    }

    private void eventosCompactados(String id, Instant ahora) {
        List<SessionEvent> eventos = new ArrayList<>();
        for (int i = 1; i <= 22; i++) {
            String turno = "turno-c-" + i;
            Instant consulta = ahora.plusSeconds(i);
            Instant respuesta = consulta.plusSeconds(1);
            eventos.add(mensajeUsuario(id, turno, "Pregunta compacta " + i, consulta));
            eventos.add(respuestaConRastro(id, turno, "Respuesta " + i, respuesta, "POL-DEVO-001#2"));
        }
        assertThat(mongoSessionRepository.appendEvents(id, eventos, 0L)).isTrue();
        SessionEvent compactacion = SessionEvent.builder()
                .id(PREFIJO + "ev-comp-" + UUID.randomUUID())
                .sessionId(id)
                .timestamp(ahora.plusSeconds(60))
                .type(EventType.COMPACTION)
                .build();
        assertThat(mongoSessionRepository.appendEvents(id, List.of(compactacion), 1L)).isTrue();
    }

    private void eventoMinimo(String id, Instant ahora, String pregunta, String turno) {
        assertThat(mongoSessionRepository.appendEvents(id,
                List.of(
                        mensajeUsuario(id, turno, pregunta, ahora),
                        respuestaConRastro(id, turno, "Respuesta mínima", ahora.plusSeconds(2), "POL-DEVO-001#2")
                ),
                0L)).isTrue();
    }

    private static SessionEvent mensajeUsuario(String sessionId, String turno, String texto, Instant cuando) {
        return SessionEvent.builder()
                .id(PREFIJO + "ev-u-" + UUID.randomUUID())
                .sessionId(sessionId)
                .timestamp(cuando)
                .message(new UserMessage(texto))
                .metadata("turn_id", turno)
                .metadata("search_type", "hybrid")
                .build();
    }

    private double mejorPuntaje(String pregunta, List<List<Double>> vectoresTitulo) {
        List<Double> vectorPregunta = embeddings.vectorizarPregunta(pregunta);
        return vectoresTitulo.stream()
                .mapToDouble(t -> puntajeCosenoMongo(vectorPregunta, t))
                .max()
                .orElse(0.0d);
    }

    private double puntajePreguntaContraTitulo(String pregunta, List<Double> vectorTitulo) {
        return puntajeCosenoMongo(embeddings.vectorizarPregunta(pregunta), vectorTitulo);
    }

    private static double puntajeCosenoMongo(List<Double> pregunta, List<Double> titulo) {
        double producto = 0.0d;
        double normaP = 0.0d;
        double normaT = 0.0d;
        int n = Math.min(pregunta.size(), titulo.size());
        for (int i = 0; i < n; i++) {
            double p = pregunta.get(i);
            double t = titulo.get(i);
            producto += p * t;
            normaP += p * p;
            normaT += t * t;
        }
        if (normaP == 0.0d || normaT == 0.0d) {
            return 0.0d;
        }
        double coseno = producto / (Math.sqrt(normaP) * Math.sqrt(normaT));
        return (1.0d + coseno) / 2.0d;
    }

    private static List<String> leerLista(JsonNode nodo) {
        List<String> lista = new ArrayList<>();
        nodo.forEach(item -> lista.add(item.asText()));
        return lista;
    }

    private InputStream recurso(String ruta) {
        InputStream flujo = getClass().getClassLoader().getResourceAsStream(ruta);
        assertThat(flujo).as("recurso " + ruta).isNotNull();
        return flujo;
    }

    private void limpiarSesion(String id) {
        mongoTemplate.getCollection("session").deleteOne(Filters.eq("_id", id));
        mongoTemplate.getCollection("session_event").deleteMany(Filters.eq("session_id", id));
    }

    private void insertar(String id, Long clienteId, String titulo, Instant creada, Instant vence, boolean conVector) {
        Document metadata = new Document("principal_name", "otro.operador").append("title", titulo);
        if (clienteId != null) {
            metadata.append("customer_id", clienteId);
        }
        Document doc = new Document("_id", id)
                .append("created_at", Date.from(creada))
                .append("expires_at", Date.from(vence))
                .append("event_version", 0L)
                .append("last_seq", 0L)
                .append("metadata", metadata);
        if (conVector) {
            doc.append("title_embedding", embeddings.vectorizarDocumento(titulo));
        }
        mongoTemplate.getCollection("session").insertOne(doc);
        ids.add(id);
    }

    private static Set<String> idsDe(cloud.bigfito.rag.model.historial.PaginaConversaciones pagina) {
        return pagina.elementos().stream().map(ResumenConversacion::id).collect(Collectors.toSet());
    }
}