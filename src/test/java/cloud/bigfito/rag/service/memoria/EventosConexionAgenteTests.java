package cloud.bigfito.rag.service.memoria;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;

import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * RF-52/RF-53: persistencia y lectura de los eventos de conexión del agente
 * ({@code AGENT_CONNECTED} y {@code AGENT_DISCONNECTED}), distintos de una pregunta o turno.
 */
class EventosConexionAgenteTests {

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-13T18:00:00Z"), ZONA);
    private static final String OPERADOR = "prueba.it.conexion";

    private TurnoMemoriaSessionService sessionService;
    private ConversacionMemoriaService conversaciones;

    @BeforeEach
    void preparar() {
        InMemorySessionRepository sesiones = InMemorySessionRepository.builder().build();
        sessionService = new TurnoMemoriaSessionService(sesiones, MemoriaProperties.porOmision());
        EmbeddingsService embeddings = mock(EmbeddingsService.class);
        when(embeddings.vectorizarDocumento(anyString())).thenReturn(Collections.nCopies(1024, 0.03125d));
        conversaciones = new ConversacionMemoriaService(sessionService, sesiones, embeddings,
                MemoriaProperties.porOmision(), RELOJ);
    }

    private Session nuevaConversacion() {
        return conversaciones.asegurarConversacionActiva(null, OPERADOR, null);
    }

    @Test
    void guardaSaludoYDespedidaComoEventosSinMensajeYLosLeeEnOrden() {
        Session sesion = nuevaConversacion();
        conversaciones.registrarEventoConexionAgente(sesion.id(),
                ConversacionMemoriaService.EVENTO_AGENT_CONNECTED, "Hola, soy Copiloto ROC, el agente de IA de Wellmart.");
        conversaciones.registrarEventoConexionAgente(sesion.id(),
                ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED, "Gracias, la conversación termina.");

        List<ConversacionMemoriaService.EventoConexionAgente> eventos =
                conversaciones.listarEventosConexionAgente(sesion.id());
        assertThat(eventos).hasSize(2);
        assertThat(eventos.get(0).tipo()).isEqualTo(ConversacionMemoriaService.EVENTO_AGENT_CONNECTED);
        assertThat(eventos.get(0).texto()).contains("Copiloto ROC");
        assertThat(eventos.get(1).tipo()).isEqualTo(ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED);
        assertThat(eventos.get(1).texto()).isEqualTo("Gracias, la conversación termina.");

        List<SessionEvent> bitacora = sessionService.getEvents(sesion.id(), EventFilter.all());
        assertThat(bitacora)
                .filteredOn(ev -> ConversacionMemoriaService.EVENTO_AGENT_CONNECTED.equals(ev.getType())
                        || ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED.equals(ev.getType()))
                .hasSize(2)
                .allSatisfy(ev -> assertThat(ev.hasMessage()).isFalse());
    }

    @Test
    void alEscribirSoloSeGuardaTextoLegible() {
        String id = nuevaConversacion().id();
        assertThatThrownBy(() -> conversaciones.registrarEventoConexionAgente(id,
                ConversacionMemoriaService.EVENTO_AGENT_CONNECTED, "```json\n{"))
                .isInstanceOf(IllegalStateException.class);
        conversaciones.registrarEventoConexionAgente(id, ConversacionMemoriaService.EVENTO_AGENT_CONNECTED, """
                ```json
                {"respuestaDirecta":[{"tipo":"ENLACE","texto":"Hola, soy Copiloto ROC."}]}
                ```
                """);
        conversaciones.registrarEventoConexionAgente(id, ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED, "{}");

        assertThat(sessionService.getEvents(id, EventFilter.all()))
                .extracting(ev -> ev.getPayload().get("texto"))
                .containsExactly("Hola, soy Copiloto ROC.", CopilotoService.DESPEDIDA_FIJA);
    }

    @Test
    void losEventosAntiguosIlegiblesNoExponenContenidoNiImpidenReconocerElCierre() {
        String id = nuevaConversacion().id();
        List<SessionEvent> anteriores = List.of(
                SessionEvent.builder().id("saludo").sessionId(id).timestamp(RELOJ.instant())
                        .type(ConversacionMemoriaService.EVENTO_AGENT_CONNECTED)
                        .payload("texto", "```json\n{\"respuestaDirecta\":[").build(),
                SessionEvent.builder().id("despedida").sessionId(id).timestamp(RELOJ.instant())
                        .type(ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED)
                        .payload("texto", "{\"respuestaDirecta\":[{\"tipo\":\"DATO\",\"texto\":\"Dato privado\"}]}").build());
        assertThat(sessionService.appendEvents(id, anteriores, conversaciones.versionDeEventos(id))).isTrue();
        long version = conversaciones.versionDeEventos(id);

        var eventos = conversaciones.listarEventosConexionAgente(id);
        assertThat(eventos.getFirst().texto()).contains("Copiloto ROC").doesNotContain("respuestaDirecta", "```");
        assertThat(eventos.getLast().texto()).isEqualTo(CopilotoService.DESPEDIDA_FIJA);
        assertThat(conversaciones.estaCerrada(id)).isTrue();
        assertThat(conversaciones.versionDeEventos(id)).isEqualTo(version);
        assertThat(sessionService.getEvents(id, EventFilter.all())).extracting(SessionEvent::getPayload)
                .containsExactly(anteriores.getFirst().getPayload(), anteriores.getLast().getPayload());
    }

    @Test
    void losEventosDeConexionNoCreanTurnosNiEntranAlResumen() {
        Session sesion = nuevaConversacion();
        conversaciones.registrarEventoConexionAgente(sesion.id(),
                ConversacionMemoriaService.EVENTO_AGENT_CONNECTED, "Hola.");
        conversaciones.registrarEventoConexionAgente(sesion.id(),
                ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED, "Adiós.");

        assertThat(conversaciones.listarTurnosDeConversacion(sesion.id(), ZONA)).isEmpty();
        assertThat(conversaciones.turnosVerificados(sesion.id())).isEmpty();
    }

    @Test
    void rechazaUnTipoQueNoEsDeConexion() {
        Session sesion = nuevaConversacion();
        assertThatThrownBy(() -> conversaciones.registrarEventoConexionAgente(
                sesion.id(), EventType.of("TURN_FAILED"), "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
