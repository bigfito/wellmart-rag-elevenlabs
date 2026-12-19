package cloud.bigfito.rag.repository.memoria;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;

import com.mongodb.ClientSessionOptions;
import com.mongodb.client.ClientSession;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.TransactionBody;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.result.UpdateResult;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.data.mongodb.MongoDatabaseFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de {@link MongoSessionRepository}: verifica documentos BSON sin {@code _class},
 * raíz cerrada, {@code customer_id} en 64 bits ({@link Long}), concurrencia optimista por
 * {@code event_version}, bloqueo de lectura/escritura sobre conversaciones vencidas y
 * {@code ponerTitulo} con y sin vector (RF-03).
 */
class MongoSessionRepositoryTests {

    private static final Instant AHORA = Instant.parse("2026-12-11T18:00:00Z");
    private static final Clock RELOJ = Clock.fixed(AHORA, ZoneOffset.UTC);
    private static final Duration TREINTA_DIAS = Duration.ofDays(30);

    private MongoCollection<Document> coleccionSession;
    private MongoCollection<Document> coleccionEvent;
    private ClientSession clientSession;
    private MongoSessionRepository repository;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void configurar() {
        MongoDatabaseFactory factory = mock(MongoDatabaseFactory.class);
        MongoDatabase database = mock(MongoDatabase.class);
        coleccionSession = mock(MongoCollection.class);
        coleccionEvent = mock(MongoCollection.class);
        clientSession = mock(ClientSession.class);

        when(factory.getMongoDatabase()).thenReturn(database);
        when(factory.getSession(any(ClientSessionOptions.class))).thenReturn(clientSession);
        when(database.getCollection(MongoSessionRepository.COLECCION_SESSION)).thenReturn(coleccionSession);
        when(database.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)).thenReturn(coleccionEvent);

        doAnswer(invocacion -> {
            TransactionBody<?> body = invocacion.getArgument(0);
            return body.execute();
        }).when(clientSession).withTransaction(any(TransactionBody.class));

        repository = new MongoSessionRepository(factory, TREINTA_DIAS, RELOJ);
    }

    @Test
    void guardaSesionConRaizCerradaSinClassYCustomerIdSiempreComoLong() {
        Session sesion = Session.builder()
                .id("ses-1")
                .createdAt(AHORA)
                .expiresAt(AHORA.plus(TREINTA_DIAS))
                .metadata(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, "maria.lopez")
                // Aunque llegue un Integer de 32 bits, el almacén debe convertirlo a Long de 64 bits.
                .metadata(MongoSessionRepository.METADATA_CUSTOMER_ID, 7)
                .build();

        mockFindPrimeroEnTransaccion(coleccionSession, null);
        assertThat(repository.saveIfAbsent(sesion)).isTrue();

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(coleccionSession).insertOne(any(ClientSession.class), captor.capture());
        Document doc = captor.getValue();

        assertThat(doc.keySet()).containsExactlyInAnyOrder(
                "_id", "created_at", "expires_at", "event_version", "last_seq", "metadata"
        );
        assertThat(doc.containsKey("_class")).isFalse();
        assertThat(doc.get("event_version")).isInstanceOf(Long.class).isEqualTo(0L);
        assertThat(doc.get("last_seq")).isInstanceOf(Long.class).isEqualTo(0L);

        Document meta = doc.get("metadata", Document.class);
        assertThat(meta.containsKey("_class")).isFalse();
        assertThat(meta.getString("principal_name")).isEqualTo("maria.lopez");
        assertThat(meta.get("customer_id")).isInstanceOf(Long.class).isEqualTo(7L);
    }

    @Test
    void rechazaCustomerIdNoPositivoBooleanoONoNumerico() {
        for (Object invalido : List.of(0, -5L, true, "abc", "0", "-1")) {
            Session sesionInvalida = Session.builder()
                    .id("ses-invalida")
                    .createdAt(AHORA)
                    .expiresAt(AHORA.plus(TREINTA_DIAS))
                    .metadata("principal_name", "maria.lopez")
                    .metadata("customer_id", invalido)
                    .build();
            assertThatThrownBy(() -> repository.saveIfAbsent(sesionInvalida))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void omiteCustomerIdEnConsultaGeneralSinCliente() {
        Session consultaGeneral = Session.builder()
                .id("ses-general")
                .createdAt(AHORA)
                .expiresAt(AHORA.plus(TREINTA_DIAS))
                .metadata("principal_name", "maria.lopez")
                .build();

        repository.saveIfAbsent(consultaGeneral);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(coleccionSession).insertOne(captor.capture());
        Document meta = captor.getValue().get("metadata", Document.class);
        assertThat(meta.containsKey("customer_id")).isFalse();
    }

    @Test
    void appendEventsDevuelveFalseSinEscribirCuandoLaVersionCambioOLaSesionVencio() {
        Document sesionConOtraVersion = new Document("_id", "ses-1")
                .append("created_at", Date.from(AHORA.minusSeconds(60)))
                .append("expires_at", Date.from(AHORA.plusSeconds(3600)))
                .append("event_version", 3L)
                .append("last_seq", 3L)
                .append("metadata", new Document("principal_name", "maria.lopez"));
        mockFindPrimeroEnTransaccion(coleccionSession, sesionConOtraVersion);

        SessionEvent evento = SessionEvent.builder()
                .id("ev-nuevo")
                .sessionId("ses-1")
                .message(new UserMessage("¿Y si ya lo abrió?"))
                .build();

        assertThat(repository.appendEvents("ses-1", List.of(evento), 2L)).isFalse();
        verify(coleccionEvent, never()).insertMany(any(ClientSession.class), any());

        Document sesionVencida = new Document("_id", "ses-vencida")
                .append("created_at", Date.from(AHORA.minus(Duration.ofDays(31))))
                .append("expires_at", Date.from(AHORA.minusSeconds(1)))
                .append("event_version", 1L)
                .append("last_seq", 1L)
                .append("metadata", new Document("principal_name", "maria.lopez"));
        mockFindPrimeroEnTransaccion(coleccionSession, sesionVencida);

        SessionEvent eventoEnVencida = SessionEvent.builder()
                .id("ev-vencida")
                .sessionId("ses-vencida")
                .message(new UserMessage("intento tardío"))
                .build();

        assertThat(repository.appendEvents("ses-vencida", List.of(eventoEnVencida), 1L)).isFalse();
        verify(coleccionEvent, never()).insertMany(any(ClientSession.class), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void appendEventsEscribeRaizCerradaAsignaSeqConsecutivoRenuevaCaducidadYOmiteArreglosVacios() {
        Instant expiraVieja = AHORA.plus(Duration.ofDays(10));
        Document sesionVigente = new Document("_id", "ses-2")
                .append("created_at", Date.from(AHORA.minusSeconds(120)))
                .append("expires_at", Date.from(expiraVieja))
                .append("event_version", 1L)
                .append("last_seq", 2L)
                .append("metadata", new Document("principal_name", "maria.lopez"));
        mockFindPrimeroEnTransaccion(coleccionSession, sesionVigente);
        when(coleccionEvent.countDocuments(any(ClientSession.class), any(Bson.class))).thenReturn(0L);

        Date caducidadRenovada = Date.from(AHORA.plus(TREINTA_DIAS));
        Document sesionActualizada = new Document(sesionVigente)
                .append("event_version", 2L)
                .append("last_seq", 4L)
                .append("expires_at", caducidadRenovada);
        when(coleccionSession.findOneAndUpdate(
                any(ClientSession.class), any(Bson.class), any(Bson.class), any(FindOneAndUpdateOptions.class)
        )).thenReturn(sesionActualizada);

        SessionEvent pregunta = SessionEvent.builder()
                .id("ev-3")
                .sessionId("ses-2")
                .timestamp(AHORA)
                .message(new UserMessage("¿Cuántos días tengo para devolver?"))
                .metadata("turn_id", "turno-2")
                .metadata("search_type", "hybrid")
                .build();
        SessionEvent respuesta = SessionEvent.builder()
                .id("ev-4")
                .sessionId("ses-2")
                .timestamp(AHORA)
                .message(new AssistantMessage("Tienes 30 días naturales desde la entrega."))
                .metadata("turn_id", "turno-2")
                .metadata("search_type", "hybrid")
                .metadata("sources", List.of())
                .metadata("retrieved", List.of(Map.of(
                        "id", "POL-DEVO-001#2",
                        "collection", "policy",
                        "rank_text", 1,
                        "rank_semantic", 2,
                        "status", "active",
                        "last_verified", "2026-12-10"
                )))
                .metadata("steps", List.of(Map.of(
                        "step", "answer",
                        "at", AHORA,
                        "status", "ok"
                )))
                .build();

        assertThat(repository.appendEvents("ses-2", List.of(pregunta, respuesta), 1L)).isTrue();

        ArgumentCaptor<List<Document>> captorLote = ArgumentCaptor.forClass(List.class);
        verify(coleccionEvent).insertMany(any(ClientSession.class), captorLote.capture());
        verify(coleccionEvent).updateMany(any(ClientSession.class), any(Bson.class), any(Bson.class));

        List<Document> insertados = captorLote.getValue();
        assertThat(insertados).hasSize(2);

        Document docPregunta = insertados.get(0);
        assertThat(docPregunta.containsKey("_class")).isFalse();
        assertThat(docPregunta.get("seq")).isInstanceOf(Long.class).isEqualTo(3L);
        assertThat(docPregunta.getString("event_type")).isEqualTo("MESSAGE");
        assertThat(docPregunta.getString("message_type")).isEqualTo("USER");
        assertThat(docPregunta.getString("message_content")).isEqualTo("¿Cuántos días tengo para devolver?");
        assertThat(docPregunta.getDate("expires_at")).isEqualTo(caducidadRenovada);

        Document docRespuesta = insertados.get(1);
        assertThat(docRespuesta.get("seq")).isInstanceOf(Long.class).isEqualTo(4L);
        Document metaRespuesta = docRespuesta.get("metadata", Document.class);
        // sources vacío debe omitirse para cumplir minItems: 1 del validador
        assertThat(metaRespuesta.containsKey("sources")).isFalse();
        List<Document> retrieved = metaRespuesta.getList("retrieved", Document.class);
        assertThat(retrieved).singleElement().satisfies(item -> {
            assertThat(item.get("rank_text")).isInstanceOf(Integer.class).isEqualTo(1);
            assertThat(item.get("rank_semantic")).isInstanceOf(Integer.class).isEqualTo(2);
        });
        List<Document> steps = metaRespuesta.getList("steps", Document.class);
        assertThat(steps).singleElement().satisfies(paso ->
                assertThat(paso.get("at")).isInstanceOf(Date.class).isEqualTo(Date.from(AHORA)));
    }

    @Test
    void guardaEventoTurnFailedSinMessageTypeNiMessageContent() {
        Document sesionVigente = new Document("_id", "ses-fallo")
                .append("created_at", Date.from(AHORA.minusSeconds(30)))
                .append("expires_at", Date.from(AHORA.plus(TREINTA_DIAS)))
                .append("event_version", 1L)
                .append("last_seq", 1L)
                .append("metadata", new Document("principal_name", "maria.lopez"));
        mockFindPrimeroEnTransaccion(coleccionSession, sesionVigente);
        when(coleccionEvent.countDocuments(any(ClientSession.class), any(Bson.class))).thenReturn(0L);
        when(coleccionSession.findOneAndUpdate(
                any(ClientSession.class), any(Bson.class), any(Bson.class), any(FindOneAndUpdateOptions.class)
        )).thenReturn(new Document(sesionVigente).append("event_version", 2L).append("last_seq", 2L));

        SessionEvent fallo = SessionEvent.builder()
                .id("ev-fallo")
                .sessionId("ses-fallo")
                .timestamp(AHORA)
                .type(EventType.of("TURN_FAILED"))
                .payload("reason", "timeout")
                .metadata("turn_id", "t-1")
                .build();

        assertThat(repository.appendEvents("ses-fallo", List.of(fallo), 1L)).isTrue();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(coleccionEvent).insertMany(any(ClientSession.class), captor.capture());
        Document docFallo = captor.getValue().getFirst();
        assertThat(docFallo.getString("event_type")).isEqualTo("TURN_FAILED");
        assertThat(docFallo.containsKey("message_type")).isFalse();
        assertThat(docFallo.containsKey("message_content")).isFalse();
        assertThat(docFallo.get("payload", Document.class).getString("reason")).isEqualTo("timeout");
    }

    @Test
    void ponerTituloGuardaConVectorOSinVectorSiEmbeddingsFalloYValidaDimensiones() {
        UpdateResult modificado = mock(UpdateResult.class);
        when(modificado.getModifiedCount()).thenReturn(1L);
        when(coleccionSession.updateOne(any(Bson.class), any(Bson.class))).thenReturn(modificado);

        List<Double> vectorValido = new ArrayList<>(Collections.nCopies(1024, 0.0d));
        vectorValido.set(0, 1.0d);
        assertThat(repository.ponerTitulo("ses-1", "  ¿Dónde está mi pedido?  ", vectorValido)).isTrue();
        assertThat(repository.ponerTitulo("ses-2", "Título sin vector por caída de embeddings", null)).isTrue();

        assertThatThrownBy(() -> repository.ponerTitulo("ses-1", "   ", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repository.ponerTitulo("ses-1", "Título", List.of(0.1d, 0.2d)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @SuppressWarnings("unchecked")
    // ---------------------------------------------------------------- R1 · P07-D: exclusión de RF-33

    private Session sesionDeCliente(String id, Object cliente) {
        return Session.builder().id(id).createdAt(AHORA).expiresAt(AHORA.plus(TREINTA_DIAS))
                .metadata(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, "maria.lopez")
                .metadata(MongoSessionRepository.METADATA_CUSTOMER_ID, cliente)
                .build();
    }

    private List<String> vallasTocadas() {
        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(coleccionEvent, org.mockito.Mockito.atLeast(0)).insertOne(any(ClientSession.class), captor.capture());
        return captor.getAllValues().stream()
                .filter(d -> ExclusionBorradoCliente.TIPO_CERROJO.equals(d.getString("event_type")))
                .map(d -> d.getString("_id"))
                .toList();
    }

    @Test
    void saveIfAbsentDeUnClienteEnEliminacionSeRechazaSinCrearLaConversacion() {
        mockFindPrimeroEnTransaccion(coleccionSession, null);
        org.mockito.Mockito.doThrow(ExclusionBorradoClienteTests.duplicada())
                .when(coleccionEvent).insertOne(any(ClientSession.class), any(Document.class));

        assertThatThrownBy(() -> repository.saveIfAbsent(sesionDeCliente("ses-bloqueada", 7L)))
                .isInstanceOf(ClienteEnEliminacionException.class);
        verify(coleccionSession, never()).insertOne(any(ClientSession.class), any(Document.class));
        verify(coleccionSession, never()).insertOne(any(Document.class));
    }

    @Test
    void saveIfAbsentDeOtroClienteYDeUnaConsultaGeneralSiguenOperando() {
        mockFindPrimeroEnTransaccion(coleccionSession, null);
        assertThat(repository.saveIfAbsent(sesionDeCliente("ses-b", 8L))).isTrue();
        assertThat(vallasTocadas()).containsExactly("rf33-cerrojo-8");
        verify(coleccionEvent).deleteOne(any(ClientSession.class), any(Bson.class));

        Session general = Session.builder().id("ses-general").createdAt(AHORA).expiresAt(AHORA.plus(TREINTA_DIAS))
                .metadata(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, "maria.lopez").build();
        assertThat(repository.saveIfAbsent(general)).isTrue();
        verify(coleccionSession).insertOne(any(Document.class));
        assertThat(vallasTocadas()).containsExactly("rf33-cerrojo-8");
    }

    @Test
    void saveDeUnaConversacionNuevaOReasignadaTocaLaVallaDeCadaCliente() {
        mockFindPrimeroEnTransaccion(coleccionSession, null);
        repository.save(sesionDeCliente("ses-nueva", 7L));
        assertThat(vallasTocadas()).containsExactly("rf33-cerrojo-7");

        Document existente = new Document("_id", "ses-reasignada")
                .append("created_at", Date.from(AHORA.minusSeconds(60)))
                .append("expires_at", Date.from(AHORA.plusSeconds(3600)))
                .append("event_version", 0L).append("last_seq", 0L)
                .append("metadata", new Document("principal_name", "maria.lopez").append("customer_id", 7L));
        mockFindPrimeroEnTransaccion(coleccionSession, existente);
        when(coleccionSession.findOneAndUpdate(any(ClientSession.class), any(Bson.class), any(Bson.class), any(FindOneAndUpdateOptions.class)))
                .thenReturn(new Document(existente).append("metadata", new Document("principal_name", "maria.lopez").append("customer_id", 8L)));
        repository.save(sesionDeCliente("ses-reasignada", 8L));
        assertThat(vallasTocadas()).containsExactly("rf33-cerrojo-7", "rf33-cerrojo-7", "rf33-cerrojo-8");
    }

    @Test
    void reasignarDesdeUnClienteEnEliminacionSeRechaza() {
        Document existente = new Document("_id", "ses-de-a")
                .append("created_at", Date.from(AHORA.minusSeconds(60)))
                .append("expires_at", Date.from(AHORA.plusSeconds(3600)))
                .append("event_version", 0L).append("last_seq", 0L)
                .append("metadata", new Document("principal_name", "maria.lopez").append("customer_id", 7L));
        mockFindPrimeroEnTransaccion(coleccionSession, existente);
        org.mockito.Mockito.doThrow(ExclusionBorradoClienteTests.duplicada())
                .when(coleccionEvent).insertOne(any(ClientSession.class), any(Document.class));

        assertThatThrownBy(() -> repository.save(sesionDeCliente("ses-de-a", 8L))).isInstanceOf(ClienteEnEliminacionException.class);
        verify(coleccionSession, never()).findOneAndUpdate(any(ClientSession.class), any(Bson.class), any(Bson.class), any(FindOneAndUpdateOptions.class));
    }

    @Test
    void appendEventsDeUnClienteEnEliminacionSeRechazaSinEscribirEventos() {
        Document sesionDeA = new Document("_id", "ses-a")
                .append("created_at", Date.from(AHORA.minusSeconds(60)))
                .append("expires_at", Date.from(AHORA.plusSeconds(3600)))
                .append("event_version", 1L).append("last_seq", 1L)
                .append("metadata", new Document("principal_name", "maria.lopez").append("customer_id", 7L));
        mockFindPrimeroEnTransaccion(coleccionSession, sesionDeA);
        when(coleccionEvent.countDocuments(any(ClientSession.class), any(Bson.class))).thenReturn(0L);
        org.mockito.Mockito.doThrow(ExclusionBorradoClienteTests.duplicada())
                .when(coleccionEvent).insertOne(any(ClientSession.class), any(Document.class));
        SessionEvent evento = SessionEvent.builder().id("ev-a").sessionId("ses-a").message(new UserMessage("hola")).build();

        assertThatThrownBy(() -> repository.appendEvents("ses-a", List.of(evento), 1L)).isInstanceOf(ClienteEnEliminacionException.class);
        verify(coleccionEvent, never()).insertMany(any(ClientSession.class), any());
        verify(coleccionSession, never()).findOneAndUpdate(any(ClientSession.class), any(Bson.class), any(Bson.class), any(FindOneAndUpdateOptions.class));
    }

    @Test
    void appendEventDeUnClienteEnEliminacionSeRechaza() {
        Document sesionDeA = new Document("_id", "ses-a")
                .append("created_at", Date.from(AHORA.minusSeconds(60)))
                .append("expires_at", Date.from(AHORA.plusSeconds(3600)))
                .append("event_version", 1L).append("last_seq", 1L)
                .append("metadata", new Document("principal_name", "maria.lopez").append("customer_id", 7L));
        mockFindPrimeroEnTransaccion(coleccionSession, sesionDeA);
        mockFindPrimeroEnTransaccion(coleccionEvent, null);
        org.mockito.Mockito.doThrow(ExclusionBorradoClienteTests.duplicada())
                .when(coleccionEvent).insertOne(any(ClientSession.class), any(Document.class));
        SessionEvent evento = SessionEvent.builder().id("ev-a").sessionId("ses-a").message(new UserMessage("hola")).build();

        assertThatThrownBy(() -> repository.appendEvent(evento)).isInstanceOf(ClienteEnEliminacionException.class);
        verify(coleccionSession, never()).findOneAndUpdate(any(ClientSession.class), any(Bson.class), any(Bson.class), any(FindOneAndUpdateOptions.class));
    }

    // ---------------------------------------------------------------- R2 · P07-D: coordinación separada de los datos

    @Test
    void borrarUnaConversacionNuncaBorraDocumentosDeCoordinacionAunqueCompartanSessionId() {
        repository.delete("rf33-cerrojo-8");

        ArgumentCaptor<Bson> filtro = ArgumentCaptor.forClass(Bson.class);
        verify(coleccionEvent).deleteMany(any(ClientSession.class), filtro.capture());
        String json = filtro.getValue().toBsonDocument(org.bson.BsonDocument.class, com.mongodb.MongoClientSettings.getDefaultCodecRegistry()).toJson();
        assertThat(json).contains("\"session_id\": \"rf33-cerrojo-8\"").contains("\"$ne\": \"RF33_CERROJO\"");
    }

    @Test
    void unIdentificadorDeCoordinacionNoSeAdmiteEnAltasNiEnEventos() {
        Session reservada = sesionDeCliente("rf33-cerrojo-9", 9L);
        assertThatThrownBy(() -> repository.saveIfAbsent(reservada)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repository.save(reservada)).isInstanceOf(IllegalArgumentException.class);
        SessionEvent enReservada = SessionEvent.builder().id("ev-1").sessionId("rf33-cerrojo-9").message(new UserMessage("hola")).build();
        assertThatThrownBy(() -> repository.appendEvents("rf33-cerrojo-9", List.of(enReservada), 0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repository.appendEvent(enReservada)).isInstanceOf(IllegalArgumentException.class);
        SessionEvent idReservado = SessionEvent.builder().id("rf33-cerrojo-9").sessionId("ses-normal").message(new UserMessage("hola")).build();
        assertThatThrownBy(() -> repository.appendEvents("ses-normal", List.of(idReservado), 0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repository.appendEvent(idReservado)).isInstanceOf(IllegalArgumentException.class);
        verify(coleccionSession, never()).insertOne(any(ClientSession.class), any(Document.class));
        verify(coleccionEvent, never()).insertOne(any(ClientSession.class), any(Document.class));
        verify(coleccionEvent, never()).insertMany(any(ClientSession.class), any());
    }

    private void mockFindPrimeroEnTransaccion(MongoCollection<Document> coleccion, Document resultado) {
        FindIterable<Document> iterable = mock(FindIterable.class);
        when(iterable.projection(any())).thenReturn(iterable);
        when(iterable.first()).thenReturn(resultado);
        MongoCursor<Document> cursor = mock(MongoCursor.class);
        when(cursor.hasNext()).thenReturn(resultado != null, false);
        when(cursor.next()).thenReturn(resultado);
        when(iterable.iterator()).thenReturn(cursor);
        when(coleccion.find(any(ClientSession.class), any(Bson.class))).thenReturn(iterable);
    }
}
