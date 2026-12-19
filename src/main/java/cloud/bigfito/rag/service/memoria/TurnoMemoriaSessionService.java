package cloud.bigfito.rag.service.memoria;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.part.MessagePart;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventQuery;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.CompactionResult;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Implementación de {@link SessionService} que envuelve {@link DefaultSessionService} y propaga
 * los metadatos del turno activo ({@code turn_id} y {@code search_type}) a los eventos que
 * {@code SessionMemoryAdvisor} persiste durante la pregunta inicial y el ciclo de herramientas
 * (RF-03).
 */
@Service
public class TurnoMemoriaSessionService implements SessionService {

    private static final Set<String> METADATOS_RAZONAMIENTO_FIRMADO = Set.of(
            "thinking",
            "thinkingText",
            "signature",
            "redacted_thinking"
    );

    private final SessionService delegado;
    private final ThreadLocal<ContextoTurnoActivo> contextoActual = new ThreadLocal<>();

    @Autowired
    public TurnoMemoriaSessionService(SessionRepository sessionRepository, MemoriaProperties properties) {
        this(DefaultSessionService.builder()
                .sessionRepository(sessionRepository)
                .defaultTimeToLive(properties.duracionCaducidad())
                .build());
    }

    public TurnoMemoriaSessionService(SessionService delegado) {
        this.delegado = delegado;
    }

    /**
     * Abre un ámbito de turno en el hilo actual para etiquetar con {@code turn_id} y
     * {@code search_type} los eventos escritos por {@code SessionMemoryAdvisor}.
     */
    public AmbitoTurno abrirAmbitoTurno(String sessionId, String turnId, String searchType) {
        ContextoTurnoActivo anterior = contextoActual.get();
        ContextoTurnoActivo nuevo = new ContextoTurnoActivo(sessionId, turnId, searchType, new AtomicBoolean(false));
        contextoActual.set(nuevo);
        return new AmbitoTurno(nuevo, () -> {
            if (anterior != null) {
                contextoActual.set(anterior);
            } else {
                contextoActual.remove();
            }
        });
    }

    @Override
    public Session create(CreateSessionRequest request) {
        return delegado.create(request);
    }

    @Override
    public @Nullable Session findById(String sessionId) {
        return delegado.findById(sessionId);
    }

    @Override
    public List<Session> findByMetadata(String name, String value) {
        return delegado.findByMetadata(name, value);
    }

    @Override
    public void delete(String sessionId) {
        delegado.delete(sessionId);
    }

    @Override
    public int deleteExpiredSessions(Instant before) {
        return delegado.deleteExpiredSessions(before);
    }

    @Override
    public void appendEvent(SessionEvent event) {
        ContextoTurnoActivo ctx = contextoActual.get();
        SessionEvent enriquecido = event;
        boolean pregunta = false;
        if (ctx != null && ctx.sessionId().equals(event.getSessionId())) {
            enriquecido = enriquecerConTurno(event, ctx);
            pregunta = enriquecido.hasMessage() && enriquecido.getMessageType() == MessageType.USER;
        }
        if (!pregunta) {
            delegado.appendEvent(enriquecido);
            return;
        }
        SessionEvent preguntaEvento = enriquecido;
        ContextoTurnoActivo ambito = ctx;
        cloud.bigfito.rag.service.actividad.ActividadTurno.actual().enExclusiva(
                () -> confirmarPregunta(ambito, preguntaEvento));
    }

    private void confirmarPregunta(ContextoTurnoActivo ctx, SessionEvent evento) {
        if (cloud.bigfito.rag.service.actividad.ActividadTurno.actual().marcaTomada()) {
            return;
        }
        delegado.appendEvent(evento);
        ctx.preguntaGuardada().set(true);
        cloud.bigfito.rag.service.actividad.ActividadTurno.actual().preguntaGuardada(true);
    }

    @Override
    public boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion) {
        return delegado.appendEvents(sessionId, events, expectedVersion);
    }

    @Override
    public long getEventVersion(String sessionId) {
        return delegado.getEventVersion(sessionId);
    }

    @Override
    public List<SessionEvent> getEvents(String sessionId, EventFilter filter) {
        List<SessionEvent> eventos = delegado.getEvents(sessionId, filter);
        if (filter == null || !filter.activeView() || eventos.isEmpty()) {
            return eventos;
        }
        ContextoTurnoActivo ctx = contextoActual.get();
        String turnIdEnCurso = (ctx != null && ctx.sessionId().equals(sessionId)) ? ctx.turnId() : null;
        List<SessionEvent> saneados = new ArrayList<>(eventos.size());
        for (SessionEvent evento : eventos) {
            saneados.add(quitarRazonamientoSiEsDeTurnoAnterior(evento, turnIdEnCurso));
        }
        return List.copyOf(saneados);
    }

    @Override
    public List<SessionEvent> searchEvents(String sessionId, EventQuery query) {
        return delegado.searchEvents(sessionId, query);
    }

    @Override
    public CompactionResult compact(String sessionId, CompactionTrigger trigger, CompactionStrategy strategy) {
        return delegado.compact(sessionId, trigger, strategy);
    }

    private static SessionEvent enriquecerConTurno(SessionEvent event, ContextoTurnoActivo ctx) {
        Map<String, Object> meta = new LinkedHashMap<>(event.getMetadata());
        meta.putIfAbsent("turn_id", ctx.turnId());
        meta.putIfAbsent("search_type", ctx.searchType());

        SessionEvent.Builder builder = SessionEvent.builder()
                .id(event.getId())
                .sessionId(event.getSessionId())
                .timestamp(event.getTimestamp())
                .type(event.getType())
                .metadata(meta);
        if (event.hasMessage()) {
            builder.message(event.getMessage());
        } else {
            builder.payload(event.getPayload());
        }
        return builder.build();
    }

    private static SessionEvent quitarRazonamientoSiEsDeTurnoAnterior(
            SessionEvent event,
            @Nullable String turnIdEnCurso
    ) {
        if (!event.hasMessage() || !(event.getMessage() instanceof AssistantMessage assistantMessage)) {
            return event;
        }
        Object turnIdEvento = event.getMetadata().get("turn_id");
        if (turnIdEnCurso != null && Objects.equals(turnIdEnCurso, turnIdEvento)) {
            return event;
        }
        boolean tieneRazonamiento = !assistantMessage.getReasoning().isEmpty();
        boolean tieneMetadatosThinking = assistantMessage.getMetadata().keySet().stream()
                .anyMatch(METADATOS_RAZONAMIENTO_FIRMADO::contains);
        if (!tieneRazonamiento && !tieneMetadatosThinking) {
            return event;
        }

        List<MessagePart> partesSinRazonamiento = assistantMessage.getParts().stream()
                .filter(parte -> !(parte instanceof ReasoningPart))
                .toList();
        Map<String, Object> metadatosLimpios = new LinkedHashMap<>(assistantMessage.getMetadata());
        METADATOS_RAZONAMIENTO_FIRMADO.forEach(metadatosLimpios::remove);

        AssistantMessage mensajeSinRazonamiento = AssistantMessage.builder()
                .parts(partesSinRazonamiento)
                .properties(metadatosLimpios)
                .build();

        return SessionEvent.builder()
                .id(event.getId())
                .sessionId(event.getSessionId())
                .timestamp(event.getTimestamp())
                .type(event.getType())
                .message(mensajeSinRazonamiento)
                .metadata(event.getMetadata())
                .build();
    }

    public record ContextoTurnoActivo(
            String sessionId,
            String turnId,
            String searchType,
            AtomicBoolean preguntaGuardada
    ) {
    }

    public static final class AmbitoTurno implements AutoCloseable {

        private final ContextoTurnoActivo contexto;
        private final Runnable restaurar;

        private AmbitoTurno(ContextoTurnoActivo contexto, Runnable restaurar) {
            this.contexto = contexto;
            this.restaurar = restaurar;
        }

        public boolean seGuardoPregunta() {
            return contexto.preguntaGuardada().get();
        }

        @Override
        public void close() {
            restaurar.run();
        }
    }
}
