package cloud.bigfito.rag;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteProperties;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.repository.memoriacliente.MongoMemoriaClienteRepository;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoriacliente.MemoriaClienteService;
import com.mongodb.client.model.Filters;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mediciones de la memoria de largo plazo con vectores reales de voyage-4-nano y MongoDB real
 * (RF-04, RF-08 y RF-34). Usa el cliente 910010 y memorias con el prefijo {@code mem2-}.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.ai.anthropic.api-key=clave-simulada-integracion",
        "wellmart.memoria-cliente.prefijo-identificador=mem2-"
})
class MemoriaClienteMedicionIT {

    private static final Long CLIENTE = 910010L;
    private static final Pattern PREFIJO = Pattern.compile("^mem2-");
    private static final Logger log = LoggerFactory.getLogger(MemoriaClienteMedicionIT.class);
    private static MongoTemplate plantillaParaCierre;

    /** Memorias típicas de un cliente: las dos preferencias con sus frases fijas (C2) y dos resúmenes. */
    private static final List<String[]> MEMORIAS = List.of(
            new String[] {"fact", "return_preference",
                    ClaveMemoria.PREFERENCIA_DEVOLUCION.fraseDeOpcion("tienda").orElseThrow()},
            new String[] {"fact", "delivery_preference",
                    ClaveMemoria.PREFERENCIA_ENTREGA.fraseDeOpcion("recogida").orElseThrow()},
            new String[] {"summary", null, "Preguntó cuánto tiempo tiene para devolver una crema corporal; se le explicó el plazo de devolución desde la entrega."},
            new String[] {"summary", null, "Consultó cómo combinar tarjeta de regalo y tarjeta bancaria en un mismo pedido."}
    );

    /** Preguntas del mismo sentido, escritas con otras palabras, y el texto de la memoria que deben recuperar. */
    private static final List<String[]> RELACIONADAS = List.of(
            new String[] {"¿Cómo prefiere hacer sus devoluciones?", "devolver sus compras en la tienda física de su país"},
            new String[] {"Quiere devolver un perfume, ¿cuál opción le acomoda más?", "devolver sus compras en la tienda física de su país"},
            new String[] {"¿Dónde suele regresar los productos que no le gustan?", "devolver sus compras en la tienda física de su país"},
            new String[] {"¿Le conviene devolverlo en sucursal o mandarlo por mensajería?", "devolver sus compras en la tienda física de su país"},
            new String[] {"¿Quiere devolver el pedido, cómo lo hacemos?", "devolver sus compras en la tienda física de su país"},
            new String[] {"¿Cómo le gusta recibir lo que compra por internet?", "recoger sus compras en línea en la tienda"},
            new String[] {"¿Se lo enviamos a su casa o pasa a la tienda por él?", "recoger sus compras en línea en la tienda"},
            new String[] {"¿De qué hablamos con este cliente la vez pasada?", "Preguntó cuánto tiempo"},
            new String[] {"¿Ya había preguntado antes por el tiempo para devolver?", "Preguntó cuánto tiempo"},
            new String[] {"¿Qué le explicamos sobre pagar con su tarjeta de regalo?", "tarjeta de regalo y tarjeta bancaria"}
    );

    static final List<String> DIEZ_AJENAS = List.of(
            "¿Quién ganó el mundial de futbol de 2022?",
            "¿Cuál es la capital de Australia?",
            "Dame la receta de los chiles en nogada",
            "¿Cómo le cambio el aceite a mi coche?",
            "¿Qué clima hará mañana en Monterrey?",
            "Explícame la teoría de la relatividad",
            "¿A cuánto está el bitcoin hoy?",
            "Recomiéndame una película de terror",
            "¿Cómo se mueve el caballo en el ajedrez?",
            "¿A qué hora sale el vuelo a Cancún?"
    );

    static final List<String> DIEZ_BUENAS = List.of(
            "¿cuántos días tengo para regresar algo que ya no quiero?",
            "me cobraron el flete, ¿me lo regresan si mando de vuelta el paquete?",
            "quiero pagar una parte con mi monedero de regalo y lo demás con mi plástico",
            "la mensajería marca que ya me lo dejaron pero yo no tengo nada",
            "tengo un cupón de bienvenida, ¿en qué artículos me sirve?",
            "¿qué aroma tiene la crema de flor de naranjo?",
            "quiero que borren toda mi información personal de sus sistemas",
            "si compro tres lociones, ¿una me sale gratis?",
            "the courier lost my parcel, what are my options?",
            "¿puedo cancelar mi compra si ya la están empacando?"
    );

    @Autowired
    private MongoMemoriaClienteRepository repositorio;

    @Autowired
    private MemoriaClienteService memoriaClienteService;

    @Autowired
    private MemoriaClienteProperties properties;

    @Autowired
    private CopilotoService copilotoService;

    @Autowired
    private EmbeddingsService embeddingsService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void sembrarMemorias() {
        plantillaParaCierre = mongoTemplate;
        borrar(mongoTemplate);
        for (String[] m : MEMORIAS) {
            TipoMemoria tipo = TipoMemoria.desdeCodigo(m[0]);
            ClaveMemoria clave = m[1] == null ? null : ClaveMemoria.desdeCodigo(m[1]).orElseThrow();
            memoriaClienteService.guardarAprobada(CLIENTE, tipo, clave, m[2], "mem2-sesion-medicion", "prueba.it.mem");
        }
        List<Double> pregunta = embeddingsService.vectorizarPregunta("preferencias del cliente");
        Awaitility.await().atMost(java.time.Duration.ofSeconds(20)).pollInterval(java.time.Duration.ofMillis(250))
                .until(() -> repositorio.buscarRelevantes(CLIENTE, pregunta, 5, Instant.now()).size() == MEMORIAS.size());
    }

    @AfterEach
    void limpiar() {
        borrar(mongoTemplate);
    }

    @AfterAll
    static void comprobarLimpieza() {
        if (plantillaParaCierre != null) {
            borrar(plantillaParaCierre);
            assertThat(plantillaParaCierre.getCollection(MongoMemoriaClienteRepository.COLECCION)
                    .countDocuments(Filters.regex("_id", PREFIJO))).isZero();
        }
    }

    @Test
    void elPuntajeMinimoSeparaLasPreguntasDelMismoSentidoDeLasAjenasConVectoresReales() {
        double minimo = properties.puntajeMinimo();
        List<String> tabla = new ArrayList<>();
        int relacionadasQuePasan = 0;
        double peorRelacionada = 1.0d;
        for (String[] caso : RELACIONADAS) {
            MemoriaCliente objetivo = memoriaEsperada(caso[0], caso[1]);
            RecuperacionMemorias recuperadas = memoriaClienteService.recuperarParaTurno(CLIENTE, caso[0]);
            boolean pasa = objetivo.puntaje() >= minimo
                    && recuperadas.memorias().stream().anyMatch(m -> m.memoria().contenido().contains(caso[1]));
            relacionadasQuePasan += pasa ? 1 : 0;
            peorRelacionada = Math.min(peorRelacionada, objetivo.puntaje());
            tabla.add(String.format(Locale.ROOT, "| relacionada | %.4f | %s | %s |", objetivo.puntaje(), pasa ? "pasa" : "NO", caso[0]));
        }
        int ajenasQuePasan = 0;
        double peorAjena = 0.0d;
        for (String ajena : DIEZ_AJENAS) {
            MemoriaCliente mejor = mejorMemoria(ajena);
            ajenasQuePasan += mejor.puntaje() >= minimo ? 1 : 0;
            peorAjena = Math.max(peorAjena, mejor.puntaje());
            tabla.add(String.format(Locale.ROOT, "| ajena | %.4f | %s | %s |", mejor.puntaje(),
                    mejor.puntaje() >= minimo ? "PASA" : "se detiene", ajena));
        }
        log.info("Medición del puntaje mínimo de memorias ({}): relacionadas {}/10 (la más baja {}), "
                        + "ajenas que pasan {}/10 (la más alta {}).\n{}",
                minimo, relacionadasQuePasan, String.format(Locale.ROOT, "%.4f", peorRelacionada),
                ajenasQuePasan, String.format(Locale.ROOT, "%.4f", peorAjena), String.join("\n", tabla));

        assertThat(relacionadasQuePasan).as("las 10 preguntas con otras palabras recuperan su memoria").isEqualTo(10);
        assertThat(ajenasQuePasan).as("ninguna pregunta ajena pasa el puntaje mínimo").isZero();
    }

    @Test
    void conEstasMemoriasComoMaximoDiezDeLasCienPreguntasAjenasLlamanAlModelo() {
        int llamanAlModelo = 0;
        int llamanPorMemoria = 0;
        for (String ajena : DIEZ_AJENAS) {
            RecuperacionMemorias memorias = memoriaClienteService.recuperarParaTurno(CLIENTE, ajena);
            assertThat(memorias.estado()).isNotEqualTo(RecuperacionMemorias.Estado.ERROR);
            for (String previa : DIEZ_BUENAS) {
                CopilotoService.EvaluacionBusquedaTurno evaluacion = copilotoService.evaluarBusquedaEnConversacion(
                        ajena, TipoBusqueda.HIBRIDA, previa + " " + ajena);
                if (CopilotoService.debeLlamarAlModelo(evaluacion, memorias)) {
                    llamanAlModelo++;
                    if (!evaluacion.superaUmbral()) {
                        llamanPorMemoria++;
                    }
                }
            }
        }
        log.info("Ajenas después de una buena, con memorias del cliente: {}/100 llaman al modelo ({} solo por memoria).",
                llamanAlModelo, llamanPorMemoria);
        assertThat(llamanAlModelo).as("como máximo 10 de 100 preguntas ajenas llaman al modelo").isLessThanOrEqualTo(10);
        assertThat(llamanPorMemoria).as("ninguna ajena llama al modelo por una memoria").isZero();
    }

    private MemoriaCliente memoriaEsperada(String pregunta, String fragmentoEsperado) {
        List<MemoriaCliente> encontradas = repositorio.buscarRelevantes(
                CLIENTE, embeddingsService.vectorizarPregunta(pregunta), 5, Instant.now());
        return encontradas.stream()
                .filter(m -> m.contenido().contains(fragmentoEsperado))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "No apareció la memoria esperada («" + fragmentoEsperado + "») para: " + pregunta));
    }

    private MemoriaCliente mejorMemoria(String pregunta) {
        List<MemoriaCliente> encontradas = repositorio.buscarRelevantes(
                CLIENTE, embeddingsService.vectorizarPregunta(pregunta), 5, Instant.now());
        assertThat(encontradas).isNotEmpty();
        return encontradas.getFirst();
    }

    private static void borrar(MongoTemplate plantilla) {
        plantilla.getCollection(MongoMemoriaClienteRepository.COLECCION).deleteMany(Filters.and(
                Filters.regex("_id", PREFIJO), Filters.eq("metadata.customer_id", CLIENTE)));
    }
}
