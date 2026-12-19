package cloud.bigfito.rag.repository.memoria;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventQuery;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.compaction.CompactionBoundary;
import org.springframework.ai.test.session.AbstractSessionRepositoryContractTests;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.MongoDatabaseFactory;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba de contrato oficial de Spring AI 2.1.0 ({@link AbstractSessionRepositoryContractTests})
 * ejecutada contra el MongoDB real ({@code wellmart}, usuario {@code wellmart_app}) con los
 * validadores estrictos activos (RF-03).
 *
 * <p>Todas las sesiones y eventos creados durante las pruebas se almacenan en MongoDB con el
 * prefijo {@code it-} y se eliminan al finalizar cada caso.</p>
 */
@SpringBootTest
class MongoSessionRepositoryContractIT extends AbstractSessionRepositoryContractTests {

    private static final String PREFIJO_IT = "it-";
    private static final Pattern PATRON_IT = Pattern.compile("^it-");
    private static Long conversacionesAlIniciarClase;
    private static MongoDatabaseFactory factoryParaCierre;

    @Autowired
    private MongoSessionRepository mongoSessionRepository;

    @Autowired
    private MongoDatabaseFactory databaseFactory;

    @Override
    protected SessionRepository createRepository() {
        return new SessionRepositoryConPrefijoIt(mongoSessionRepository);
    }

    @BeforeEach
    void registrarConteoInicialConversaciones() {
        factoryParaCierre = databaseFactory;
        if (conversacionesAlIniciarClase == null) {
            conversacionesAlIniciarClase = databaseFactory.getMongoDatabase()
                    .getCollection(MongoSessionRepository.COLECCION_SESSION)
                    .countDocuments();
        }
    }

    @AfterEach
    void limpiarSesionesDePrueba() {
        MongoDatabase base = databaseFactory.getMongoDatabase();
        base.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .deleteMany(Filters.regex("session_id", PATRON_IT));
        base.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .deleteMany(Filters.regex("_id", PATRON_IT));
        base.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .deleteMany(Filters.regex("_id", PATRON_IT));
    }

    @AfterAll
    static void comprobarQueElNumeroDeConversacionesNoCambio() {
        try {
            if (factoryParaCierre != null && conversacionesAlIniciarClase != null) {
                long despues = factoryParaCierre.getMongoDatabase()
                        .getCollection(MongoSessionRepository.COLECCION_SESSION)
                        .countDocuments();
                assertThat(despues)
                        .as("El número de conversaciones en session debe ser el mismo antes y después de MongoSessionRepositoryContractIT")
                        .isEqualTo(conversacionesAlIniciarClase);
            }
        } finally {
            conversacionesAlIniciarClase = null;
            factoryParaCierre = null;
        }
    }

    @Test
    void cumpleValidadoresCerradosDeWellmartConCustomerIdLongTituloYTurnFailed() {
        String sessionId = PREFIJO_IT + "wellmart-" + UUID.randomUUID();
        Instant ahora = Instant.now();
        Session sesion = Session.builder()
                .id(sessionId)
                .createdAt(ahora)
                .expiresAt(ahora.plusSeconds(86_400))
                .metadata(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, "prueba.it.memoria")
                .metadata(MongoSessionRepository.METADATA_CUSTOMER_ID, 7L)
                .build();

        assertThat(mongoSessionRepository.saveIfAbsent(sesion)).isTrue();

        List<Double> vector = new ArrayList<>(Collections.nCopies(1024, 0.0d));
        vector.set(0, 1.0d);
        assertThat(mongoSessionRepository.ponerTitulo(sessionId, "¿Dónde está el pedido WM-0010?", vector)).isTrue();
        // Segunda llamada no pisa el título existente
        assertThat(mongoSessionRepository.ponerTitulo(sessionId, "Otro título", null)).isFalse();

        SessionEvent pregunta = SessionEvent.builder()
                .id(PREFIJO_IT + "ev-1-" + UUID.randomUUID())
                .sessionId(sessionId)
                .message(new UserMessage("¿Dónde está el pedido WM-0010?"))
                .metadata("turn_id", "turno-1")
                .metadata("search_type", "hybrid")
                .build();
        SessionEvent respuesta = SessionEvent.builder()
                .id(PREFIJO_IT + "ev-2-" + UUID.randomUUID())
                .sessionId(sessionId)
                .message(new AssistantMessage("El pedido WM-0010 fue entregado."))
                .metadata("turn_id", "turno-1")
                .metadata("search_type", "hybrid")
                .metadata("sources", List.of("POL-ENVI-004#1"))
                .metadata("retrieved", List.of(Map.of(
                        "id", "POL-ENVI-004#1",
                        "collection", "policy",
                        "rank_text", 1,
                        "rank_semantic", 2,
                        "status", "active",
                        "last_verified", "2026-12-10"
                )))
                .metadata("steps", List.of(Map.of(
                        "step", "answer",
                        "at", ahora,
                        "status", "ok",
                        "detail", "Pedido WM-••10 verificado"
                )))
                .build();
        SessionEvent turnoFallido = SessionEvent.builder()
                .id(PREFIJO_IT + "ev-3-" + UUID.randomUUID())
                .sessionId(sessionId)
                .type(EventType.of("TURN_FAILED"))
                .payload("reason", "timeout")
                .metadata("turn_id", "turno-2")
                .metadata("search_type", "hybrid")
                .metadata("steps", List.of(Map.of(
                        "step", "answer",
                        "at", ahora,
                        "status", "error",
                        "detail", "El copiloto no respondió a tiempo"
                )))
                .build();

        assertThat(mongoSessionRepository.appendEvents(sessionId, List.of(pregunta, respuesta), 0L)).isTrue();
        assertThat(mongoSessionRepository.appendEvents(sessionId, List.of(turnoFallido), 1L)).isTrue();

        MongoDatabase base = databaseFactory.getMongoDatabase();
        Document docSesion = base.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .find(Filters.eq("_id", sessionId))
                .first();
        assertThat(docSesion).isNotNull();
        assertThat(docSesion.containsKey("_class")).isFalse();
        assertThat(docSesion.get("metadata", Document.class).get("customer_id"))
                .isInstanceOf(Long.class)
                .isEqualTo(7L);
        assertThat(docSesion.getList("title_embedding", Double.class)).hasSize(1024);

        List<Document> docsEvento = base.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .find(Filters.eq("session_id", sessionId))
                .into(new ArrayList<>());
        assertThat(docsEvento).hasSize(3);
        assertThat(docsEvento).allSatisfy(d -> assertThat(d.containsKey("_class")).isFalse());

        assertThat(mongoSessionRepository.eventosDeTurno(sessionId, "turno-1")).hasSize(2);
        // La vista activa para el modelo excluye TURN_FAILED
        assertThat(mongoSessionRepository.findEvents(sessionId, EventFilter.active())).hasSize(2);

        // Y el respaldo de ponerTitulo sin vector (cuando EmbeddingsService falla) también pasa el validador
        String sessionSinVector = PREFIJO_IT + "sin-vec-" + UUID.randomUUID();
        mongoSessionRepository.saveIfAbsent(Session.builder()
                .id(sessionSinVector)
                .createdAt(ahora)
                .expiresAt(ahora.plusSeconds(86_400))
                .metadata(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, "prueba.it.memoria")
                .build());
        assertThat(mongoSessionRepository.ponerTitulo(sessionSinVector, "Pregunta sin vector", null)).isTrue();
        Document docSinVector = base.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .find(Filters.eq("_id", sessionSinVector))
                .first();
        assertThat(docSinVector).isNotNull();
        assertThat(docSinVector.containsKey("title_embedding")).isFalse();
        assertThat(docSinVector.get("metadata", Document.class).getString("title")).isEqualTo("Pregunta sin vector");
    }

    /**
     * Decorador transparente de prueba que antepone {@code it-} a los identificadores generados por
     * {@link AbstractSessionRepositoryContractTests} en MongoDB y los restaura al leer, garantizando
     * que ningún documento escrito en la base real carezca del prefijo {@code it-}.
     */
    private static final class SessionRepositoryConPrefijoIt implements SessionRepository {

        private final MongoSessionRepository delegado;

        private SessionRepositoryConPrefijoIt(MongoSessionRepository delegado) {
            this.delegado = delegado;
        }

        @Override
        public Session save(Session session) {
            return quitarPrefijoSesion(delegado.save(ponerPrefijoSesion(session)));
        }

        @Override
        public boolean saveIfAbsent(Session session) {
            return delegado.saveIfAbsent(ponerPrefijoSesion(session));
        }

        @Override
        public Session findById(String sessionId) {
            Session encontrada = delegado.findById(prefijar(sessionId));
            return encontrada != null ? quitarPrefijoSesion(encontrada) : null;
        }

        @Override
        public List<Session> findByMetadata(String name, String value) {
            return delegado.findByMetadata(name, value).stream()
                    .filter(s -> s.id().startsWith(PREFIJO_IT))
                    .map(SessionRepositoryConPrefijoIt::quitarPrefijoSesion)
                    .toList();
        }

        @Override
        public void delete(String sessionId) {
            delegado.delete(prefijar(sessionId));
        }

        @Override
        public int deleteExpiredSessions(Instant before) {
            return delegado.deleteExpiredSessions(before, PATRON_IT);
        }

        @Override
        public void appendEvent(SessionEvent event) {
            delegado.appendEvent(ponerPrefijoEvento(event));
        }

        @Override
        public boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion) {
            List<SessionEvent> prefijados = events.stream()
                    .map(SessionRepositoryConPrefijoIt::ponerPrefijoEvento)
                    .toList();
            return delegado.appendEvents(prefijar(sessionId), prefijados, expectedVersion);
        }

        @Override
        public long getEventVersion(String sessionId) {
            return delegado.getEventVersion(prefijar(sessionId));
        }

        @Override
        public List<SessionEvent> findEvents(String sessionId, EventFilter filter) {
            return delegado.findEvents(prefijar(sessionId), filter).stream()
                    .map(SessionRepositoryConPrefijoIt::quitarPrefijoEvento)
                    .toList();
        }

        @Override
        public List<SessionEvent> searchEvents(String sessionId, EventQuery query) {
            return delegado.searchEvents(prefijar(sessionId), query).stream()
                    .map(SessionRepositoryConPrefijoIt::quitarPrefijoEvento)
                    .toList();
        }

        private static String prefijar(String id) {
            return id.startsWith(PREFIJO_IT) ? id : PREFIJO_IT + id;
        }

        private static String desprefijar(String id) {
            return id.startsWith(PREFIJO_IT) ? id.substring(PREFIJO_IT.length()) : id;
        }

        private static Session ponerPrefijoSesion(Session s) {
            return Session.builder()
                    .id(prefijar(s.id()))
                    .createdAt(s.createdAt())
                    .expiresAt(s.expiresAt())
                    .metadata(s.metadata())
                    .build();
        }

        private static Session quitarPrefijoSesion(Session s) {
            return Session.builder()
                    .id(desprefijar(s.id()))
                    .createdAt(s.createdAt())
                    .expiresAt(s.expiresAt())
                    .metadata(s.metadata())
                    .build();
        }

        private static SessionEvent ponerPrefijoEvento(SessionEvent e) {
            SessionEvent.Builder b = SessionEvent.builder()
                    .id(prefijar(e.getId()))
                    .sessionId(prefijar(e.getSessionId()))
                    .timestamp(e.getTimestamp())
                    .type(e.getType())
                    .metadata(e.getMetadata());
            if (e.hasMessage()) {
                b.message(e.getMessage());
            } else if (EventType.COMPACTION.equals(e.getType())) {
                CompactionBoundary frontera = CompactionBoundary.from(e);
                CompactionBoundary fronteraPrefijada = new CompactionBoundary(
                        prefijar(frontera.id()),
                        frontera.pinnedEventIds().stream().map(SessionRepositoryConPrefijoIt::prefijar).toList(),
                        frontera.summaryEventIds().stream().map(SessionRepositoryConPrefijoIt::prefijar).toList(),
                        frontera.preservedEventIds().stream().map(SessionRepositoryConPrefijoIt::prefijar).toList(),
                        frontera.coveredEventCount(),
                        frontera.tokensEstimatedSaved(),
                        frontera.strategy()
                );
                b.payload(fronteraPrefijada.toPayload());
            } else {
                b.payload(e.getPayload());
            }
            return b.build();
        }

        private static SessionEvent quitarPrefijoEvento(SessionEvent e) {
            SessionEvent.Builder b = SessionEvent.builder()
                    .id(desprefijar(e.getId()))
                    .sessionId(desprefijar(e.getSessionId()))
                    .timestamp(e.getTimestamp())
                    .type(e.getType())
                    .metadata(e.getMetadata());
            if (e.hasMessage()) {
                b.message(e.getMessage());
            } else if (EventType.COMPACTION.equals(e.getType())) {
                CompactionBoundary frontera = CompactionBoundary.from(e);
                CompactionBoundary fronteraSinPrefijo = new CompactionBoundary(
                        desprefijar(frontera.id()),
                        frontera.pinnedEventIds().stream().map(SessionRepositoryConPrefijoIt::desprefijar).toList(),
                        frontera.summaryEventIds().stream().map(SessionRepositoryConPrefijoIt::desprefijar).toList(),
                        frontera.preservedEventIds().stream().map(SessionRepositoryConPrefijoIt::desprefijar).toList(),
                        frontera.coveredEventCount(),
                        frontera.tokensEstimatedSaved(),
                        frontera.strategy()
                );
                b.payload(fronteraSinPrefijo.toPayload());
            } else {
                b.payload(e.getPayload());
            }
            return b.build();
        }
    }
}
