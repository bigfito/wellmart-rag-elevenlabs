package cloud.bigfito.rag.repository.memoria;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import com.mongodb.MongoWriteException;
import com.mongodb.ServerAddress;
import com.mongodb.WriteError;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.BsonDocument;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas de la exclusión por cliente de RF-33 (R1, P07-D): la valla se inserta y se retira en la transacción del
 * escritor, un cerrojo confirmado rechaza la escritura y una consulta general no se excluye.
 */
class ExclusionBorradoClienteTests {

    private ClientSession sesion;
    private MongoDatabase base;
    private MongoCollection<Document> eventos;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void configurar() {
        sesion = mock(ClientSession.class);
        base = mock(MongoDatabase.class);
        eventos = mock(MongoCollection.class);
        when(base.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT)).thenReturn(eventos);
    }

    @Test
    void unaConsultaGeneralSinClienteNoTocaLaValla() {
        ExclusionBorradoCliente.tocar(sesion, base, null);
        verifyNoInteractions(base, eventos);
    }

    @Test
    void insertaYRetiraLaVallaDelClienteEnLaMismaTransaccion() {
        ExclusionBorradoCliente.tocar(sesion, base, 7L);

        ArgumentCaptor<Document> valla = ArgumentCaptor.forClass(Document.class);
        verify(eventos).insertOne(same(sesion), valla.capture());
        Document doc = valla.getValue();
        assertThat(doc.getString("_id")).isEqualTo("rf33-cerrojo-7");
        assertThat(doc.getString("session_id")).isEqualTo("rf33-cerrojo-7");
        assertThat(doc.get("seq")).isEqualTo(1L);
        assertThat(doc.getString("event_type")).isEqualTo(ExclusionBorradoCliente.TIPO_CERROJO);
        assertThat(doc.get("payload", Document.class)).isEmpty();
        assertThat(doc.getDate("expires_at").toInstant().atZone(ZoneOffset.UTC).getYear()).isEqualTo(9999);
        assertThat(doc.containsKey("message_content")).isFalse();
        verify(eventos).deleteOne(same(sesion), any(Bson.class));
    }

    @Test
    void conElCerrojoPuestoLaEscrituraSeRechazaSinRetirarLaValla() {
        doThrow(duplicada()).when(eventos).insertOne(same(sesion), any(Document.class));

        assertThatThrownBy(() -> ExclusionBorradoCliente.tocar(sesion, base, 7L))
                .isInstanceOf(ClienteEnEliminacionException.class)
                .extracting(ex -> ((ClienteEnEliminacionException) ex).clienteId())
                .isEqualTo(7L);
        verify(eventos, never()).deleteOne(any(ClientSession.class), any(Bson.class));
    }

    @Test
    void otroErrorDeEscrituraNoSeConfundeConElCerrojo() {
        MongoWriteException validacion = new MongoWriteException(
                new WriteError(121, "Document failed validation", new BsonDocument()), new ServerAddress(), List.of());
        doThrow(validacion).when(eventos).insertOne(same(sesion), any(Document.class));

        assertThatThrownBy(() -> ExclusionBorradoCliente.tocar(sesion, base, 7L)).isSameAs(validacion);
    }

    @Test
    void elIdentificadorDelCerrojoExigeUnClientePositivo() {
        assertThat(ExclusionBorradoCliente.idCerrojo(910071L)).isEqualTo("rf33-cerrojo-910071");
        assertThatThrownBy(() -> ExclusionBorradoCliente.idCerrojo(0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExclusionBorradoCliente.idCerrojo(-7L)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Instant.parse("9999-12-31T23:59:59Z")).isAfter(Instant.now());
    }

    // ---------------------------------------------------------------- R2 · P07-D: coordinación separada de los datos

    @SuppressWarnings("unchecked")
    private void claveOcupadaPor(Document doc) {
        com.mongodb.client.FindIterable<Document> iterable = mock(com.mongodb.client.FindIterable.class);
        when(iterable.first()).thenReturn(doc);
        when(eventos.countDocuments(same(sesion), any(Bson.class))).thenReturn(1L);
        when(eventos.find(same(sesion), any(Bson.class))).thenReturn(iterable);
    }

    @Test
    void unCerrojoYaConfirmadoRechazaLaEscrituraSinInsertarNada() {
        claveOcupadaPor(new Document("_id", "rf33-cerrojo-7").append("session_id", "rf33-cerrojo-7")
                .append("event_type", ExclusionBorradoCliente.TIPO_CERROJO)
                .append("metadata", new Document("rf33", new Document("estado", "bloqueado").append("operacion", "op"))));

        assertThatThrownBy(() -> ExclusionBorradoCliente.tocar(sesion, base, 7L)).isInstanceOf(ClienteEnEliminacionException.class);
        verify(eventos, never()).insertOne(any(ClientSession.class), any(Document.class));
        verify(eventos, never()).deleteOne(any(ClientSession.class), any(Bson.class));
    }

    @Test
    void unDocumentoAjenoConLaClaveDeCoordinacionEsColisionYNoSeToca() {
        claveOcupadaPor(new Document("_id", "rf33-cerrojo-7").append("session_id", "ses-legado")
                .append("event_type", "MESSAGE").append("metadata", new Document()));

        assertThatThrownBy(() -> ExclusionBorradoCliente.tocar(sesion, base, 7L))
                .isInstanceOf(IllegalStateException.class)
                .isNotInstanceOf(ClienteEnEliminacionException.class);
        verify(eventos, never()).insertOne(any(ClientSession.class), any(Document.class));
        verify(eventos, never()).deleteOne(any(ClientSession.class), any(Bson.class));
    }

    @Test
    void laVallaSoloRetiraElDocumentoDeCoordinacionQueInserto() {
        ExclusionBorradoCliente.tocar(sesion, base, 7L);

        ArgumentCaptor<Bson> filtro = ArgumentCaptor.forClass(Bson.class);
        verify(eventos).deleteOne(same(sesion), filtro.capture());
        BsonDocument f = filtro.getValue().toBsonDocument(BsonDocument.class, com.mongodb.MongoClientSettings.getDefaultCodecRegistry());
        assertThat(f.toJson()).contains("rf33-cerrojo-7").contains(ExclusionBorradoCliente.TIPO_CERROJO).contains("metadata.rf33.estado").contains("escritura");
    }

    @Test
    void elPrefijoDeCoordinacionEstaReservadoYLosBorradosDeDatosLoExcluyen() {
        assertThatThrownBy(() -> ExclusionBorradoCliente.validarIdentificador("rf33-cerrojo-8")).isInstanceOf(IllegalArgumentException.class);
        ExclusionBorradoCliente.validarIdentificador("ses-normal");
        ExclusionBorradoCliente.validarIdentificador(null);
        BsonDocument f = ExclusionBorradoCliente.sinCerrojos().toBsonDocument(BsonDocument.class, com.mongodb.MongoClientSettings.getDefaultCodecRegistry());
        assertThat(f.toJson()).isEqualTo("{\"event_type\": {\"$ne\": \"RF33_CERROJO\"}}");
    }

    static MongoWriteException duplicada() {
        return new MongoWriteException(new WriteError(11000, "E11000 duplicate key error", new BsonDocument()), new ServerAddress(), List.of());
    }
}
