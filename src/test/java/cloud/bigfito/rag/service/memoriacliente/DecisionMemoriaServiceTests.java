package cloud.bigfito.rag.service.memoriacliente;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteProperties;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.ResultadoDecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.repository.memoriacliente.MemoriaClienteRepository;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas de la decisión del operador sobre una propuesta de memoria (RF-04, RF-28 y RF-44).
 */
class DecisionMemoriaServiceTests {

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-11T18:00:00Z"), ZONA);
    private static final Long CLIENTE = 910001L;
    private static final String OPERADOR = "prueba.it.mem";
    private static final String TURNO = "turno-propuesta";

    private static final String FRASE_TIENDA =
            "Prefiere devolver sus compras en la tienda física de su país.";
    private static final String FRASE_RECOGIDA =
            "Prefiere recoger sus compras en línea en la tienda.";

    private TurnoMemoriaSessionService sessionService;
    private ConversacionMemoriaService conversaciones;
    private MemoriaClienteRepository repositorio;
    private EmbeddingsService embeddingsService;
    private DecisionMemoriaService decisiones;

    @BeforeEach
    void preparar() {
        InMemorySessionRepository sesiones = InMemorySessionRepository.builder().build();
        sessionService = new TurnoMemoriaSessionService(sesiones, MemoriaProperties.porOmision());
        embeddingsService = mock(EmbeddingsService.class);
        when(embeddingsService.vectorizarDocumento(anyString())).thenReturn(Collections.nCopies(1024, 0.03125d));
        conversaciones = new ConversacionMemoriaService(sessionService, sesiones, embeddingsService,
                MemoriaProperties.porOmision(), RELOJ);
        repositorio = mock(MemoriaClienteRepository.class);
        when(repositorio.guardar(any(), any())).thenAnswer(inv -> ((NuevaMemoria) inv.getArgument(0)).id());
        ClienteService clienteService = mock(ClienteService.class);
        when(clienteService.revalidar(anyLong())).thenReturn(Optional.of(
                new ClientePerfil(CLIENTE, "Bruno", "Keller", "no-se-usa@example.test", "0000000", 1L)));
        MemoriaClienteService memorias = new MemoriaClienteService(repositorio, embeddingsService, clienteService,
                MemoriaClienteProperties.conPuntaje(0.66d), RELOJ);
        decisiones = new DecisionMemoriaService(conversaciones, memorias);
    }

    @Test
    void aprobarLeeElContenidoDeMongoGuardaElDatoYAgregaMemoryReviewedSinMensajeConElMismoTurno() {
        Session sesion = conversacionConPropuesta(CLIENTE, FRASE_TIENDA);
        Map<String, Object> metadataAntes = new LinkedHashMap<>(respuesta(sesion.id()).getMetadata());

        ResultadoDecisionMemoria resultado = decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.APROBADA);

        assertThat(resultado.decision()).isEqualTo(DecisionMemoria.APROBADA);
        assertThat(resultado.yaEstabaDecidida()).isFalse();
        ArgumentCaptor<NuevaMemoria> guardada = ArgumentCaptor.forClass(NuevaMemoria.class);
        verify(repositorio).guardar(guardada.capture(), any());
        assertThat(guardada.getValue().contenido()).isEqualTo(FRASE_TIENDA);
        assertThat(guardada.getValue().clienteId()).isEqualTo(CLIENTE);
        assertThat(guardada.getValue().tipo()).isEqualTo(TipoMemoria.DATO);
        assertThat(guardada.getValue().clave().codigo()).isEqualTo("return_preference");
        assertThat(guardada.getValue().aprobadaPor()).isEqualTo(OPERADOR);
        assertThat(guardada.getValue().sesionId()).isEqualTo(sesion.id());

        SessionEvent revision = ultimoEvento(sesion.id());
        assertThat(revision.getType()).isEqualTo(ConversacionMemoriaService.EVENTO_MEMORY_REVIEWED);
        assertThat(revision.hasMessage()).isFalse();
        assertThat(revision.getPayload()).containsEntry("decision", "approved");
        assertThat(revision.getMetadata()).containsEntry("turn_id", TURNO);
        assertThat(respuesta(sesion.id()).getMetadata()).as("el evento de la respuesta no cambia").isEqualTo(metadataAntes);
    }

    @Test
    void descartarNoGuardaNadaYRegistraLaDecisionDescartada() {
        Session sesion = conversacionConPropuesta(CLIENTE, FRASE_TIENDA);

        decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.DESCARTADA);

        verify(repositorio, never()).guardar(any(), any());
        assertThat(ultimoEvento(sesion.id()).getPayload()).containsEntry("decision", "discarded");
    }

    @Test
    void repetirLaPeticionNoDuplicaNiCambiaLaPrimeraDecision() {
        Session sesion = conversacionConPropuesta(CLIENTE, FRASE_TIENDA);

        decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.APROBADA);
        ResultadoDecisionMemoria repetida = decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.APROBADA);
        ResultadoDecisionMemoria contraria = decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.DESCARTADA);

        assertThat(repetida.yaEstabaDecidida()).isTrue();
        assertThat(contraria.yaEstabaDecidida()).isTrue();
        assertThat(contraria.decision()).isEqualTo(DecisionMemoria.APROBADA);
        verify(repositorio, times(1)).guardar(any(), any());
        assertThat(sessionService.getEvents(sesion.id(), EventFilter.all()))
                .filteredOn(e -> ConversacionMemoriaService.EVENTO_MEMORY_REVIEWED.equals(e.getType()))
                .hasSize(1);
    }

    @Test
    void soloDecideElOperadorDuenoDeLaConversacionVigenteYConSuCliente() {
        Session sesion = conversacionConPropuesta(CLIENTE, FRASE_TIENDA);

        assertThatThrownBy(() -> decisiones.decidir(sesion.id(), "otro.operador", CLIENTE, TURNO, DecisionMemoria.APROBADA))
                .isInstanceOf(ExcepcionMemoriaCliente.class)
                .extracting(e -> ((ExcepcionMemoriaCliente) e).codigo())
                .isEqualTo(ExcepcionMemoriaCliente.Codigo.CONVERSACION_NO_VIGENTE);
        assertThatThrownBy(() -> decisiones.decidir(sesion.id(), OPERADOR, 910002L, TURNO, DecisionMemoria.APROBADA))
                .extracting(e -> ((ExcepcionMemoriaCliente) e).codigo())
                .isEqualTo(ExcepcionMemoriaCliente.Codigo.CONVERSACION_NO_VIGENTE);
        assertThatThrownBy(() -> decisiones.decidir(sesion.id(), OPERADOR, null, TURNO, DecisionMemoria.APROBADA))
                .extracting(e -> ((ExcepcionMemoriaCliente) e).codigo())
                .isEqualTo(ExcepcionMemoriaCliente.Codigo.SIN_CLIENTE);
        assertThatThrownBy(() -> decisiones.decidir(sesion.id(), OPERADOR, 0L, TURNO, DecisionMemoria.APROBADA))
                .extracting(e -> ((ExcepcionMemoriaCliente) e).codigo())
                .isEqualTo(ExcepcionMemoriaCliente.Codigo.CLIENTE_INVALIDO);
        verify(repositorio, never()).guardar(any(), any());
    }

    @Test
    void unTurnoSinPropuestaODeOtraConversacionNoSePuedeDecidir() {
        Session sesion = conversacionConPropuesta(CLIENTE, FRASE_TIENDA);
        Session otra = conversacionConPropuesta(CLIENTE, FRASE_RECOGIDA);

        assertThatThrownBy(() -> decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, "turno-inexistente", DecisionMemoria.APROBADA))
                .extracting(e -> ((ExcepcionMemoriaCliente) e).codigo())
                .isEqualTo(ExcepcionMemoriaCliente.Codigo.PROPUESTA_NO_ENCONTRADA);
        decisiones.decidir(otra.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.DESCARTADA);
        assertThat(conversaciones.buscarPropuesta(sesion.id(), TURNO)).get()
                .satisfies(p -> assertThat(p.pendiente()).as("decidir en otra conversación no cambia esta").isTrue());
    }

    @Test
    void siFallaElServicioDeVectoresNoSeGuardaNadaYLaPropuestaSiguePendiente() {
        Session sesion = conversacionConPropuesta(CLIENTE, FRASE_TIENDA);
        when(embeddingsService.vectorizarDocumento(anyString())).thenThrow(new IllegalStateException("embeddings caído"));

        assertThatThrownBy(() -> decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.APROBADA))
                .extracting(e -> ((ExcepcionMemoriaCliente) e).codigo())
                .isEqualTo(ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE);

        verify(repositorio, never()).guardar(any(), any());
        assertThat(conversaciones.buscarPropuesta(sesion.id(), TURNO)).get()
                .satisfies(p -> assertThat(p.pendiente()).isTrue());
        assertThat(ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE.mensajeOperador()).contains("sigue pendiente");
    }

    @Test
    void unaPropuestaGuardadaConTextoLibreODeOtraClaveSeRechazaAlAprobarAunqueLlegueDeMongo() {
        Session conDatosPersonales = conversacionConPropuesta(CLIENTE, "Bruno prefiere devolver en la tienda.");
        Session conTextoLibreLimpio = conversacionConPropuesta(CLIENTE, "Prefiere devolver en la tienda.");
        Session conFraseDeOtraClave = conversacionConPropuesta(CLIENTE, FRASE_RECOGIDA);

        for (Session sesion : List.of(conDatosPersonales, conTextoLibreLimpio, conFraseDeOtraClave)) {
            assertThatThrownBy(() -> decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.APROBADA))
                    .extracting(e -> ((ExcepcionMemoriaCliente) e).codigo())
                    .isEqualTo(ExcepcionMemoriaCliente.Codigo.PROPUESTA_NO_PERMITIDA);
        }
        verify(repositorio, never()).guardar(any(), any());
    }

    @Test
    void alVolverALaConversacionLaPropuestaDecididaSeMuestraAprobadaODescartada() {
        Session sesion = conversacionConPropuesta(CLIENTE, FRASE_TIENDA);
        assertThat(conversaciones.listarTurnosDeConversacion(sesion.id(), ZONA))
                .singleElement().satisfies(t -> assertThat(t.propuestaMemoria().esPendiente()).isTrue());

        decisiones.decidir(sesion.id(), OPERADOR, CLIENTE, TURNO, DecisionMemoria.DESCARTADA);

        List<VistaTurno> turnos = conversaciones.listarTurnosDeConversacion(sesion.id(), ZONA);
        assertThat(turnos).singleElement().satisfies(t -> {
            assertThat(t.propuestaMemoria().esDescartada()).isTrue();
            assertThat(t.propuestaMemoria().contenido()).isEqualTo(FRASE_TIENDA);
        });
    }

    /** Conversación con un turno cuya respuesta guardó una propuesta, como lo hace el copiloto. */
    private Session conversacionConPropuesta(Long cliente, String contenido) {
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, cliente);
        Map<String, Object> propuesta = new LinkedHashMap<>();
        propuesta.put("key", "return_preference");
        propuesta.put("content", contenido);
        long version = sessionService.getEventVersion(sesion.id());
        sessionService.appendEvents(sesion.id(), List.of(
                SessionEvent.builder().id(UUID.randomUUID().toString()).sessionId(sesion.id())
                        .timestamp(Instant.now(RELOJ)).message(new UserMessage("Prefiero devolver en tienda, ¿se puede?"))
                        .metadata("turn_id", TURNO).metadata("search_type", "hybrid").build(),
                SessionEvent.builder().id(UUID.randomUUID().toString()).sessionId(sesion.id())
                        .timestamp(Instant.now(RELOJ)).message(new AssistantMessage("Sí, en la tienda física del país."))
                        .metadata("turn_id", TURNO).metadata("search_type", "hybrid")
                        .metadata(ConversacionMemoriaService.METADATA_MEMORY_PROPOSAL, propuesta).build()
        ), version);
        return sesion;
    }

    private SessionEvent respuesta(String sesionId) {
        return sessionService.getEvents(sesionId, EventFilter.all()).stream()
                .filter(e -> e.hasMessage() && e.getMessage() instanceof AssistantMessage).findFirst().orElseThrow();
    }

    private SessionEvent ultimoEvento(String sesionId) {
        List<SessionEvent> eventos = sessionService.getEvents(sesionId, EventFilter.all());
        return eventos.getLast();
    }
}
