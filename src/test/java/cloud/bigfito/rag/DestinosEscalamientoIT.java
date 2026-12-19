package cloud.bigfito.rag;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.Escalamiento;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.MotivoEscalamiento;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.repository.memoria.MongoSessionRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comprueba contra MongoDB real que los destinos de {@link MotivoEscalamiento} existen, están
 * vigentes y documentan el equipo y el correo, y que el validador acepta eventos con
 * {@code metadata.escalation} con y sin {@code channel} (RF-21). Solo lectura del corpus;
 * las conversaciones de prueba usan el prefijo {@code esc3-} y se borran al terminar.
 */
@SpringBootTest
@WithMockUser(username = "prueba.it.esc")
@TestPropertySource(properties = "spring.ai.anthropic.api-key=clave-simulada-integracion")
class DestinosEscalamientoIT {

    private static final String PREFIJO_IT = "esc3-";

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private BusquedaConocimientoService busquedaService;

    @Autowired
    private ConversacionMemoriaService memoriaService;

    @Autowired
    private ZoneId zonaHoraria;

    @Autowired
    private Clock clock;

    @MockitoBean
    private ChatModel chatModel;

    @AfterEach
    void limpiarConversacionesDePrueba() {
        mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .deleteMany(Filters.regex("session_id", "^esc3-"));
        mongoTemplate.getCollection(MongoSessionRepository.COLECCION_SESSION)
                .deleteMany(Filters.regex("_id", "^esc3-"));
    }

    @Test
    void cadaDestinoDelEnumExisteVigenteYContieneElEquipoYElCorreo() {
        for (MotivoEscalamiento motivo : MotivoEscalamiento.values()) {
            if (motivo.seccion() == null) {
                continue;
            }
            Optional<ResultadoFuente> seccion = busquedaService.politicaVigente(motivo.seccion());
            assertThat(seccion).as("sección vigente %s", motivo.seccion()).isPresent();
            assertThat(seccion.get().contenidoCompleto())
                    .as("destino documentado en %s", motivo.seccion())
                    .contains(motivo.equipo())
                    .contains(motivo.correo());
        }
    }

    @Test
    void eventoConEscalamientoPasaElValidadorConYSinChannel() {
        String conversacionId = PREFIJO_IT + UUID.randomUUID();
        memoriaService.asegurarConversacionConIdReservado(conversacionId, "prueba.it.esc", 940001L);

        Instant inicio = Instant.now(clock);
        RespuestaCopiloto conCanal = respuestaDePrueba(inicio).conEscalamiento(
                new Escalamiento("posible fraude", "Seguridad y Prevención de Fraude",
                        "seguridad@wellmart.example", "POL-ATEN-002#2"));
        memoriaService.registrarRespuestaVerificada(conversacionId, UUID.randomUUID().toString(),
                false, conCanal, inicio, 0, List.of(), zonaHoraria);

        RespuestaCopiloto sinCanal = respuestaDePrueba(Instant.now(clock)).conEscalamiento(
                new Escalamiento("un conflicto entre políticas", null, null, null));
        memoriaService.registrarRespuestaVerificada(conversacionId, UUID.randomUUID().toString(),
                true, sinCanal, Instant.now(clock), 0, List.of(), zonaHoraria);

        List<Document> eventosConEscalamiento = mongoTemplate
                .getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .find(Filters.and(
                        Filters.eq("session_id", conversacionId),
                        Filters.exists("metadata.escalation")))
                .into(new java.util.ArrayList<>());
        assertThat(eventosConEscalamiento).hasSize(2);

        Document conChannel = eventosConEscalamiento.stream()
                .filter(e -> e.get("metadata", Document.class)
                        .get("escalation", Document.class).containsKey("channel"))
                .findFirst().orElseThrow();
        Document escalationConChannel = conChannel.get("metadata", Document.class)
                .get("escalation", Document.class);
        assertThat(escalationConChannel.getBoolean("required")).isTrue();
        assertThat(escalationConChannel.getString("reason")).isEqualTo("posible fraude");
        assertThat(escalationConChannel.getString("channel"))
                .isEqualTo("Seguridad y Prevención de Fraude (seguridad@wellmart.example)");

        Document sinChannel = eventosConEscalamiento.stream()
                .filter(e -> !e.get("metadata", Document.class)
                        .get("escalation", Document.class).containsKey("channel"))
                .findFirst().orElseThrow();
        Document escalationSinChannel = sinChannel.get("metadata", Document.class)
                .get("escalation", Document.class);
        assertThat(escalationSinChannel.getBoolean("required")).isTrue();
        assertThat(escalationSinChannel.getString("reason")).isEqualTo("un conflicto entre políticas");
        assertThat(escalationSinChannel).hasSize(2);
    }

    @Test
    void eventoConDescartesPasaElValidadorYGuardaElDetalleDelPasoAnswer() {
        String conversacionId = PREFIJO_IT + UUID.randomUUID();
        memoriaService.asegurarConversacionConIdReservado(conversacionId, "prueba.it.esc", 940001L);

        Instant inicio = Instant.now(clock);
        RespuestaCopiloto conDescartes = respuestaDePrueba(inicio).conDescartes(List.of(
                "respuesta #1: cita POL-DEVO-001#2 no se envió en este turno",
                "detalles #1: frase de enlace con cifras"));
        memoriaService.registrarRespuestaVerificada(conversacionId, UUID.randomUUID().toString(),
                false, conDescartes, inicio, 0, List.of(), zonaHoraria);

        List<Document> eventos = mongoTemplate
                .getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)
                .find(Filters.eq("session_id", conversacionId))
                .into(new java.util.ArrayList<>());
        assertThat(eventos).hasSize(2);

        Document respuesta = eventos.stream()
                .filter(e -> e.get("metadata", Document.class).containsKey("steps"))
                .findFirst().orElseThrow();
        @SuppressWarnings("unchecked")
        List<Document> steps = (List<Document>) respuesta.get("metadata", Document.class).get("steps");
        Document answer = steps.stream()
                .filter(paso -> "answer".equals(paso.getString("step")))
                .findFirst().orElseThrow();
        assertThat(answer.getString("detail")).isEqualTo(
                "2 frases descartadas por la comprobación: "
                + "respuesta #1: cita POL-DEVO-001#2 no se envió en este turno; "
                + "detalles #1: frase de enlace con cifras");
    }

    private RespuestaCopiloto respuestaDePrueba(Instant instante) {
        return new RespuestaCopiloto(
                EstadoRespuestaCopiloto.SIN_INFORMACION,
                "consulta de prueba de escalamiento",
                TipoBusqueda.TEXTO,
                instante,
                List.of(),
                List.of(),
                List.of(),
                "Las fuentes consultadas no documentan el dato solicitado.",
                null,
                List.of(),
                List.of(),
                new ResultadosBusqueda("consulta de prueba de escalamiento", TipoBusqueda.TEXTO,
                        List.of(), List.of())
        );
    }
}