package cloud.bigfito.rag.repository.memoriacliente;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import com.mongodb.MongoWriteException;
import com.mongodb.ServerAddress;
import com.mongodb.WriteError;
import org.bson.BsonDocument;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Pruebas sin base de datos del almacén de {@code customer_memory} (RF-04 y RF-44).
 */
class MongoMemoriaClienteRepositoryTests {

    private static final Instant AHORA = Instant.parse("2026-12-11T18:00:00Z");
    private static final List<Double> VECTOR = Collections.nCopies(1024, 0.03125d);

    @Test
    void clienteVacioCeroONegativoSeRechazaAntesDeConsultar() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoMemoriaClienteRepository repositorio = new MongoMemoriaClienteRepository(mongoTemplate, 12);

        for (Long invalido : new Long[] {null, 0L, -1L, -910001L}) {
            assertThatThrownBy(() -> repositorio.buscarRelevantes(invalido, VECTOR, 5, AHORA))
                    .isInstanceOf(ExcepcionMemoriaCliente.class)
                    .extracting(ex -> ((ExcepcionMemoriaCliente) ex).codigo())
                    .isEqualTo(ExcepcionMemoriaCliente.Codigo.CLIENTE_INVALIDO);
            assertThatThrownBy(() -> repositorio.listarVigentes(invalido, AHORA))
                    .isInstanceOf(ExcepcionMemoriaCliente.class);
            assertThatThrownBy(() -> repositorio.renovarUso(invalido, List.of("mem2-a"), AHORA))
                    .isInstanceOf(ExcepcionMemoriaCliente.class);
            assertThatThrownBy(() -> repositorio.guardar(dato(invalido, "Prefiere devolver sus compras en la tienda física de su país."), AHORA))
                    .isInstanceOf(ExcepcionMemoriaCliente.class);
        }
        verifyNoInteractions(mongoTemplate);
    }

    @Test
    void dosOperadoresALaVezElQueChocaConLaLlaveUnicaReintentaUnaVez() {
        AtomicInteger intentos = new AtomicInteger();
        MongoMemoriaClienteRepository repositorio = new MongoMemoriaClienteRepository(mock(MongoTemplate.class), 12) {
            @Override
            protected <T> T enExclusion(Long clienteId, java.util.function.Function<com.mongodb.client.ClientSession, T> operacion) {
                return operacion.apply(null);
            }

            @Override
            protected String ejecutarReemplazo(com.mongodb.client.ClientSession sesion, Bson filtro, Bson cambio) {
                if (intentos.incrementAndGet() == 1) {
                    throw llaveDuplicada();
                }
                return "mem2-existente";
            }
        };

        String id = repositorio.guardar(dato(910001L, "Prefiere devolver sus compras en la tienda física de su país."), AHORA);

        assertThat(id).isEqualTo("mem2-existente");
        assertThat(intentos).hasValue(2);
    }

    @Test
    void unaSegundaLlaveDuplicadaSeguidaNoSeOcultaYSePropaga() {
        MongoMemoriaClienteRepository repositorio = new MongoMemoriaClienteRepository(mock(MongoTemplate.class), 12) {
            @Override
            protected <T> T enExclusion(Long clienteId, java.util.function.Function<com.mongodb.client.ClientSession, T> operacion) {
                return operacion.apply(null);
            }

            @Override
            protected String ejecutarReemplazo(com.mongodb.client.ClientSession sesion, Bson filtro, Bson cambio) {
                throw llaveDuplicada();
            }
        };

        assertThatThrownBy(() -> repositorio.guardar(dato(910001L, "Prefiere devolver sus compras en la tienda física de su país."), AHORA))
                .isInstanceOf(MongoWriteException.class);
    }

    @Test
    void laCaducidadEsDoceMesesDespuesEnUtcComoCaducidadDeMemoria() {
        MongoMemoriaClienteRepository repositorio = new MongoMemoriaClienteRepository(mock(MongoTemplate.class), 12);

        assertThat(repositorio.caducidad(Instant.parse("2026-12-11T18:00:00.123456Z")))
                .isEqualTo(Instant.parse("2027-12-11T18:00:00.123Z"));
        assertThat(repositorio.caducidad(Instant.parse("2028-02-29T10:00:00Z")))
                .isEqualTo(Instant.parse("2029-02-28T10:00:00Z"));
    }

    @Test
    void unDatoSinClaveOUnResumenConClaveNoSePuedenConstruir() {
        assertThatThrownBy(() -> new NuevaMemoria("mem2-x", 910001L, TipoMemoria.DATO, null,
                "Prefiere devolver sus compras en la tienda física de su país.", VECTOR, "mem2-s", "prueba.it.mem"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NuevaMemoria("mem2-x", 910001L, TipoMemoria.RESUMEN,
                ClaveMemoria.PREFERENCIA_DEVOLUCION, "Resumen.", VECTOR, "mem2-s", "prueba.it.mem"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---------------------------------------------------------------- R1 · P07-D: exclusión de RF-33

    @Test
    @SuppressWarnings("unchecked")
    void lasAltasYReemplazosDeUnClienteEnEliminacionSeRechazanSinEscribirYOtroClienteSigue() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        org.springframework.data.mongodb.MongoDatabaseFactory fabrica = mock(org.springframework.data.mongodb.MongoDatabaseFactory.class);
        com.mongodb.client.ClientSession sesion = mock(com.mongodb.client.ClientSession.class);
        com.mongodb.client.MongoDatabase base = mock(com.mongodb.client.MongoDatabase.class);
        com.mongodb.client.MongoCollection<org.bson.Document> memorias = mock(com.mongodb.client.MongoCollection.class);
        com.mongodb.client.MongoCollection<org.bson.Document> eventos = mock(com.mongodb.client.MongoCollection.class);
        org.mockito.Mockito.when(mongo.getMongoDatabaseFactory()).thenReturn(fabrica);
        org.mockito.Mockito.when(fabrica.getSession(org.mockito.ArgumentMatchers.any(com.mongodb.ClientSessionOptions.class))).thenReturn(sesion);
        org.mockito.Mockito.when(fabrica.getMongoDatabase()).thenReturn(base);
        org.mockito.Mockito.when(base.getCollection("session_event")).thenReturn(eventos);
        org.mockito.Mockito.when(mongo.getCollection(MongoMemoriaClienteRepository.COLECCION)).thenReturn(memorias);
        org.mockito.Mockito.doAnswer(inv -> ((com.mongodb.client.TransactionBody<?>) inv.getArgument(0)).execute())
                .when(sesion).withTransaction(org.mockito.ArgumentMatchers.any(com.mongodb.client.TransactionBody.class));
        // El cliente 910001 tiene el cerrojo puesto; el 910002 no.
        org.mockito.Mockito.doThrow(llaveDuplicada()).when(eventos).insertOne(org.mockito.ArgumentMatchers.same(sesion),
                org.mockito.ArgumentMatchers.argThat((org.bson.Document d) -> "rf33-cerrojo-910001".equals(d.getString("_id"))));
        MongoMemoriaClienteRepository repositorio = new MongoMemoriaClienteRepository(mongo, 12);

        NuevaMemoria resumenSinVector = new NuevaMemoria("mem2-r", 910001L, TipoMemoria.RESUMEN, null,
                "Consultó un envío.", List.of(), "mem2-s", "prueba.mem");
        assertThatThrownBy(() -> repositorio.guardar(resumenSinVector, AHORA))
                .isInstanceOf(cloud.bigfito.rag.repository.memoria.ClienteEnEliminacionException.class);
        assertThatThrownBy(() -> repositorio.guardar(dato(910001L, "Prefiere devolver sus compras en la tienda física de su país."), AHORA))
                .isInstanceOf(cloud.bigfito.rag.repository.memoria.ClienteEnEliminacionException.class);
        org.mockito.Mockito.verify(memorias, org.mockito.Mockito.never()).insertOne(org.mockito.ArgumentMatchers.any(com.mongodb.client.ClientSession.class), org.mockito.ArgumentMatchers.any(org.bson.Document.class));
        org.mockito.Mockito.verify(memorias, org.mockito.Mockito.never()).findOneAndUpdate(org.mockito.ArgumentMatchers.any(com.mongodb.client.ClientSession.class),
                org.mockito.ArgumentMatchers.any(Bson.class), org.mockito.ArgumentMatchers.any(Bson.class), org.mockito.ArgumentMatchers.any(com.mongodb.client.model.FindOneAndUpdateOptions.class));

        NuevaMemoria deB = new NuevaMemoria("mem2-b", 910002L, TipoMemoria.RESUMEN, null, "Consultó un envío.", VECTOR, "mem2-s", "prueba.mem");
        assertThat(repositorio.guardar(deB, AHORA)).isEqualTo("mem2-b");
        org.mockito.Mockito.verify(memorias).insertOne(org.mockito.ArgumentMatchers.same(sesion), org.mockito.ArgumentMatchers.any(org.bson.Document.class));
    }

    private static NuevaMemoria dato(Long clienteId, String contenido) {
        return new NuevaMemoria("mem2-nuevo", clienteId, TipoMemoria.DATO, ClaveMemoria.PREFERENCIA_DEVOLUCION,
                contenido, VECTOR, "mem2-sesion", "prueba.it.mem");
    }

    private static MongoWriteException llaveDuplicada() {
        return new MongoWriteException(
                new WriteError(11000, "E11000 duplicate key error", new BsonDocument()),
                new ServerAddress(),
                List.of());
    }
}
