package cloud.bigfito.rag.repository.memoriacliente;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import com.mongodb.client.model.Filters;
import org.awaitility.Awaitility;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas del almacén de {@code customer_memory} contra MongoDB real y vectores reales de
 * voyage-4-nano (RF-04, RF-34 y RF-44). Usa los clientes 910001 y 910002 y memorias con el
 * prefijo {@code mem2-}, que se borran al terminar.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.ai.anthropic.api-key=clave-simulada-integracion",
        "wellmart.memoria-cliente.prefijo-identificador=mem2-"
})
class MemoriaClienteRepositoryIT {

    private static final Long CLIENTE_A = 910001L;
    private static final Long CLIENTE_B = 910002L;
    private static final String FRASE_TIENDA =
            "Prefiere devolver sus compras en la tienda física de su país.";
    private static final String FRASE_PAQUETERIA =
            "Prefiere devolver sus compras por paquetería.";
    private static final Pattern PREFIJO = Pattern.compile("^mem2-");
    private static MongoTemplate plantillaParaCierre;
    private static long memoriasAjenasAlIniciar = -1L;

    @Autowired
    private MongoMemoriaClienteRepository repositorio;

    @Autowired
    private EmbeddingsService embeddingsService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void prepararBase() {
        plantillaParaCierre = mongoTemplate;
        if (memoriasAjenasAlIniciar < 0) {
            memoriasAjenasAlIniciar = contarAjenas(mongoTemplate);
        }
        borrarMisMemorias(mongoTemplate);
    }

    @AfterEach
    void limpiar() {
        borrarMisMemorias(mongoTemplate);
    }

    @AfterAll
    static void comprobarQueNoQuedanMemoriasDePrueba() {
        if (plantillaParaCierre == null) {
            return;
        }
        borrarMisMemorias(plantillaParaCierre);
        assertThat(plantillaParaCierre.getCollection(MongoMemoriaClienteRepository.COLECCION)
                .countDocuments(Filters.regex("_id", PREFIJO))).isZero();
        assertThat(contarAjenas(plantillaParaCierre)).isEqualTo(memoriasAjenasAlIniciar);
    }

    @Test
    void guardarUnDatoConClaveExistenteReemplazaAlAnteriorEnUnaSolaOperacion() {
        Instant ahora = Instant.now();
        String primero = repositorio.guardar(dato(CLIENTE_A, FRASE_TIENDA), ahora);
        String segundo = repositorio.guardar(dato(CLIENTE_A, FRASE_PAQUETERIA), ahora.plusSeconds(5));

        assertThat(segundo).isEqualTo(primero);
        List<MemoriaCliente> vigentes = repositorio.listarVigentes(CLIENTE_A, Instant.now());
        assertThat(vigentes).hasSize(1);
        assertThat(vigentes.getFirst().contenido()).isEqualTo(FRASE_PAQUETERIA);
        assertThat(vigentes.getFirst().clave()).isEqualTo("return_preference");
        assertThat(vigentes.getFirst().aprobadaPor()).isEqualTo("prueba.it.mem");
    }

    @Test
    void cadaMemoriaGuardaClienteTipoFechaOperadorYCaducidadADoceMeses() {
        Instant ahora = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        String id = repositorio.guardar(dato(CLIENTE_A, FRASE_TIENDA), ahora);

        Document guardado = mongoTemplate.getCollection(MongoMemoriaClienteRepository.COLECCION)
                .find(Filters.eq("_id", id)).first();
        assertThat(guardado).isNotNull();
        assertThat(guardado.keySet()).containsExactlyInAnyOrder("_id", "content", "metadata", "memory_embedding");
        Document meta = guardado.get("metadata", Document.class);
        assertThat(meta.get("customer_id")).isInstanceOf(Long.class).isEqualTo(CLIENTE_A);
        assertThat(meta.getString("kind")).isEqualTo("fact");
        assertThat(meta.getString("approved_by")).isEqualTo("prueba.it.mem");
        assertThat(meta.getDate("approved_at").toInstant()).isEqualTo(ahora);
        assertThat(meta.getDate("expires_at").toInstant()).isEqualTo(repositorio.caducidad(ahora));
        assertThat(guardado.getList("memory_embedding", Double.class)).hasSize(1024);
    }

    @Test
    void unResumenNoLlevaClaveYUnClienteTieneVarios() {
        Instant ahora = Instant.now();
        repositorio.guardar(resumen(CLIENTE_A, "Preguntó por el plazo para devolver un perfume."), ahora);
        repositorio.guardar(resumen(CLIENTE_A, "Consultó cómo combinar tarjeta de regalo y tarjeta bancaria."), ahora);

        List<MemoriaCliente> vigentes = repositorio.listarVigentes(CLIENTE_A, Instant.now());
        assertThat(vigentes).hasSize(2).allSatisfy(m -> {
            assertThat(m.tipo()).isEqualTo(TipoMemoria.RESUMEN);
            assertThat(m.clave()).isNull();
        });
    }

    @Test
    void conElClienteANoSeLeenNiSeRenuevanMemoriasDelClienteBAunqueSeEnvieSuIdentificador() {
        Instant ahora = Instant.now();
        repositorio.guardar(dato(CLIENTE_A, FRASE_TIENDA), ahora);
        String idB = repositorio.guardar(dato(CLIENTE_B, FRASE_PAQUETERIA), ahora);
        Date caducidadB = caducidad(idB);

        List<Double> pregunta = embeddingsService.vectorizarPregunta("¿Cómo prefiere devolver sus compras?");
        // mongot indexa los documentos nuevos en segundo plano: se espera a que el de B sea buscable.
        esperarBuscables(CLIENTE_B, pregunta, 1);
        List<MemoriaCliente> deA = esperarBuscables(CLIENTE_A, pregunta, 1);

        assertThat(deA).isNotEmpty().allSatisfy(m -> assertThat(m.clienteId()).isEqualTo(CLIENTE_A));
        assertThat(deA).extracting(MemoriaCliente::id).doesNotContain(idB);
        assertThat(repositorio.listarVigentes(CLIENTE_A, Instant.now()))
                .extracting(MemoriaCliente::id).doesNotContain(idB);
        assertThat(repositorio.renovarUso(CLIENTE_A, List.of(idB), Instant.now().plusSeconds(60))).isZero();
        assertThat(caducidad(idB)).isEqualTo(caducidadB);
    }

    @Test
    void unaMemoriaVencidaHaceUnSegundoNoSeLeeNoSeBuscaYNoSeRenueva() {
        Instant ahora = Instant.now();
        String idVencida = "mem2-" + UUID.randomUUID();
        List<Double> vector = embeddingsService.vectorizarDocumento(FRASE_TIENDA);
        Date haceUnSegundo = Date.from(ahora.minusSeconds(1));
        mongoTemplate.getCollection(MongoMemoriaClienteRepository.COLECCION).insertOne(new Document("_id", idVencida)
                .append("content", FRASE_TIENDA)
                .append("metadata", new Document("customer_id", CLIENTE_A)
                        .append("kind", "fact")
                        .append("key", "return_preference")
                        .append("session_id", "mem2-sesion")
                        .append("approved_by", "prueba.it.mem")
                        .append("approved_at", Date.from(ahora.minusSeconds(3600)))
                        .append("last_used_at", Date.from(ahora.minusSeconds(3600)))
                        .append("expires_at", haceUnSegundo))
                .append("memory_embedding", vector));

        List<Double> pregunta = embeddingsService.vectorizarPregunta("¿Dónde prefiere devolver?");
        // Se espera a que mongot ya indexe la memoria vencida: sin el filtro de vigencia sí saldría.
        Awaitility.await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(250))
                .until(() -> buscarSinFiltroDeVigencia(pregunta).contains(idVencida));

        assertThat(repositorio.buscarRelevantes(CLIENTE_A, pregunta, 5, Instant.now())).isEmpty();
        assertThat(repositorio.listarVigentes(CLIENTE_A, Instant.now())).isEmpty();
        assertThat(repositorio.renovarUso(CLIENTE_A, List.of(idVencida), Instant.now())).isZero();
        assertThat(caducidad(idVencida)).isEqualTo(haceUnSegundo);
    }

    @Test
    void renovarUsoMueveLaCaducidadADoceMesesDelUsoSoloEnLasIndicadas() {
        Instant ahora = Instant.now();
        String usada = repositorio.guardar(dato(CLIENTE_A, FRASE_TIENDA), ahora);
        String noUsada = repositorio.guardar(resumen(CLIENTE_A, "Preguntó por el envío a Chile."), ahora);
        Date caducidadNoUsada = caducidad(noUsada);
        Instant uso = ahora.plus(30, ChronoUnit.DAYS);

        assertThat(repositorio.renovarUso(CLIENTE_A, List.of(usada), uso)).isEqualTo(1L);

        assertThat(caducidad(usada).toInstant()).isEqualTo(repositorio.caducidad(uso));
        assertThat(caducidad(noUsada)).isEqualTo(caducidadNoUsada);
    }

    @Test
    void laBusquedaDevuelvePuntajeSinVectorYComoMaximoElLimite() {
        Instant ahora = Instant.now();
        for (int i = 0; i < 7; i++) {
            repositorio.guardar(resumen(CLIENTE_A, "Consulta número " + i + " sobre devoluciones en tienda."), ahora);
        }
        List<Double> pregunta = embeddingsService.vectorizarPregunta("devoluciones en tienda");

        List<MemoriaCliente> encontradas = esperarBuscables(CLIENTE_A, pregunta, 5);

        assertThat(encontradas).hasSize(5).allSatisfy(m -> assertThat(m.puntaje()).isBetween(0.0d, 1.0d));
    }

    @Test
    void dosGuardadosSimultaneosDeLaMismaClaveDejanUnSoloDato() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(6);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<String>> futuros = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String contenido = i % 2 == 0 ? FRASE_TIENDA : FRASE_PAQUETERIA;
            Callable<String> tarea = () -> {
                salida.await();
                return repositorio.guardar(dato(CLIENTE_A, contenido), Instant.now());
            };
            futuros.add(hilos.submit(tarea));
        }
        salida.countDown();
        List<String> ids = new ArrayList<>();
        for (Future<String> futuro : futuros) {
            ids.add(futuro.get(30, TimeUnit.SECONDS));
        }
        hilos.shutdown();

        assertThat(ids).containsOnly(ids.getFirst());
        assertThat(mongoTemplate.getCollection(MongoMemoriaClienteRepository.COLECCION).countDocuments(Filters.and(
                Filters.eq("metadata.customer_id", CLIENTE_A),
                Filters.eq("metadata.key", "return_preference")))).isEqualTo(1L);
    }

    private NuevaMemoria dato(Long cliente, String contenido) {
        return new NuevaMemoria("mem2-" + UUID.randomUUID(), cliente, TipoMemoria.DATO,
                ClaveMemoria.PREFERENCIA_DEVOLUCION, contenido, embeddingsService.vectorizarDocumento(contenido),
                "mem2-sesion", "prueba.it.mem");
    }

    private NuevaMemoria resumen(Long cliente, String contenido) {
        return new NuevaMemoria("mem2-" + UUID.randomUUID(), cliente, TipoMemoria.RESUMEN, null, contenido,
                embeddingsService.vectorizarDocumento(contenido), "mem2-sesion", "prueba.it.mem");
    }

    private List<MemoriaCliente> esperarBuscables(Long cliente, List<Double> pregunta, int cuantas) {
        return Awaitility.await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(250))
                .until(() -> repositorio.buscarRelevantes(cliente, pregunta, 5, Instant.now()),
                        lista -> lista.size() >= cuantas);
    }

    private List<String> buscarSinFiltroDeVigencia(List<Double> pregunta) {
        List<String> ids = new ArrayList<>();
        mongoTemplate.getCollection(MongoMemoriaClienteRepository.COLECCION).aggregate(List.of(
                new Document("$vectorSearch", new Document("index", "memory_vector_index")
                        .append("path", "memory_embedding")
                        .append("queryVector", pregunta)
                        .append("exact", true)
                        .append("limit", 5)
                        .append("filter", new Document("metadata.customer_id", CLIENTE_A))),
                new Document("$project", new Document("_id", 1))))
                .forEach(doc -> ids.add(doc.getString("_id")));
        return ids;
    }

    private Date caducidad(String id) {
        Document doc = mongoTemplate.getCollection(MongoMemoriaClienteRepository.COLECCION)
                .find(Filters.eq("_id", id)).first();
        assertThat(doc).isNotNull();
        return doc.get("metadata", Document.class).getDate("expires_at");
    }

    private static void borrarMisMemorias(MongoTemplate plantilla) {
        plantilla.getCollection(MongoMemoriaClienteRepository.COLECCION).deleteMany(Filters.regex("_id", PREFIJO));
    }

    private static long contarAjenas(MongoTemplate plantilla) {
        return plantilla.getCollection(MongoMemoriaClienteRepository.COLECCION)
                .countDocuments(Filters.not(Filters.regex("_id", PREFIJO)));
    }
}
