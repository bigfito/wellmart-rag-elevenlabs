package cloud.bigfito.rag.service.embeddings;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import cloud.bigfito.rag.config.embeddings.EmbeddingsClientConfig;
import cloud.bigfito.rag.config.embeddings.EmbeddingsProperties;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings.Codigo;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Pruebas unitarias de {@link VoyageLocalEmbeddingsService} contra un servidor HTTP simulado (T3, RF-34).
 */
class VoyageLocalEmbeddingsServiceTests {

    private HttpServer servidor;
    private URI urlServidor;
    private final AtomicReference<String> ultimoCuerpoRecibido = new AtomicReference<>();
    private final AtomicInteger estadoRespuesta = new AtomicInteger(200);
    private final AtomicReference<String> cuerpoRespuesta = new AtomicReference<>();
    private final AtomicLong retardoMs = new AtomicLong(0L);

    @BeforeEach
    void iniciarServidorSimulado() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/v1/embeddings", exchange -> {
            String cuerpo = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            ultimoCuerpoRecibido.set(cuerpo);

            long pausa = retardoMs.get();
            if (pausa > 0L) {
                try {
                    Thread.sleep(pausa);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }

            byte[] bytes = cuerpoRespuesta.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(estadoRespuesta.get(), bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        servidor.start();
        urlServidor = URI.create("http://127.0.0.1:" + servidor.getAddress().getPort() + "/v1/embeddings");
    }

    @AfterEach
    void detenerServidorSimulado() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private VoyageLocalEmbeddingsService crearServicio(Duration timeout) {
        EmbeddingsProperties props = new EmbeddingsProperties(urlServidor, "voyage-4-nano", 1024, timeout);
        RestClient client = new EmbeddingsClientConfig().embeddingsRestClient(props);
        return new VoyageLocalEmbeddingsService(client, props);
    }

    private static String jsonVector2048(double v0, double v1, double colaDescartada) {
        List<Double> valores = new ArrayList<>(2048);
        valores.add(v0);
        valores.add(v1);
        for (int i = 2; i < 1024; i++) {
            valores.add(0.0d);
        }
        for (int i = 1024; i < 2048; i++) {
            valores.add(colaDescartada);
        }
        String arreglo = valores.stream().map(String::valueOf).collect(Collectors.joining(","));
        return "{\"data\":[{\"index\":0,\"embedding\":[" + arreglo + "]}]}";
    }

    @Test
    void normalizaTextoANfcAnteponePrefijoDePreguntaRecortaA1024YNormalizaANormaUno() {
        cuerpoRespuesta.set(jsonVector2048(3.0d, 4.0d, 999.0d));
        VoyageLocalEmbeddingsService servicio = crearServicio(Duration.ofSeconds(5));

        // Texto en NFD con acentos descompuestos, eñe descompuesta y salto de línea.
        String textoNfd = "devolucio\u0301n de locio\u0301n para nin\u0303os\nsegunda li\u0301nea";
        List<Double> vector = servicio.vectorizarPregunta(textoNfd);

        assertThat(ultimoCuerpoRecibido.get())
                .contains("Represent the query for retrieving supporting documents: devolución de loción para niños\\nsegunda línea");
        assertThat(ultimoCuerpoRecibido.get())
                .doesNotContain("\u0301")
                .doesNotContain("\u0303");

        assertThat(vector).hasSize(1024);
        assertThat(vector.get(0)).isCloseTo(0.6d, within(1e-12));
        assertThat(vector.get(1)).isCloseTo(0.8d, within(1e-12));
        assertThat(vector.get(2)).isCloseTo(0.0d, within(1e-12));

        double norma = Math.sqrt(vector.stream().mapToDouble(v -> v * v).sum());
        assertThat(norma).isCloseTo(1.0d, within(1e-12));
    }

    @Test
    void anteponePrefijoDeDocumentoAlVectorizarUnDocumento() {
        cuerpoRespuesta.set(jsonVector2048(0.0d, 5.0d, 42.0d));
        VoyageLocalEmbeddingsService servicio = crearServicio(Duration.ofSeconds(5));

        List<Double> vector = servicio.vectorizarDocumento("Política general de devoluciones");

        assertThat(ultimoCuerpoRecibido.get())
                .contains("Represent the document for retrieval: Política general de devoluciones");
        assertThat(vector).hasSize(1024);
        assertThat(vector.get(1)).isCloseTo(1.0d, within(1e-12));
    }

    @Test
    void rechazaTextoNuloOVacioSinLlamarAlServidor() {
        VoyageLocalEmbeddingsService servicio = crearServicio(Duration.ofSeconds(5));

        assertThatThrownBy(() -> servicio.vectorizarPregunta(null))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.TEXTO_VACIO);

        assertThatThrownBy(() -> servicio.vectorizarDocumento("   \n\t  "))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.TEXTO_VACIO);

        assertThat(ultimoCuerpoRecibido.get()).isNull();
    }

    @Test
    void lanzaErrorClaroCuandoElServidorRespondeConErrorHttpOEstaApagado() {
        estadoRespuesta.set(503);
        cuerpoRespuesta.set("{\"error\":\"cargando modelo\"}");
        VoyageLocalEmbeddingsService servicio = crearServicio(Duration.ofSeconds(2));

        assertThatThrownBy(() -> servicio.vectorizarPregunta("plazo de devolución"))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.SERVICIO_NO_DISPONIBLE);

        servidor.stop(0);
        servidor = null;

        assertThatThrownBy(() -> servicio.vectorizarPregunta("plazo de devolución"))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.SERVICIO_NO_DISPONIBLE);
    }

    @Test
    void lanzaErrorClaroCuandoElServidorSuperaElTiempoMaximo() {
        retardoMs.set(700L);
        cuerpoRespuesta.set(jsonVector2048(1.0d, 0.0d, 0.0d));
        VoyageLocalEmbeddingsService servicio = crearServicio(Duration.ofMillis(150));

        assertThatThrownBy(() -> servicio.vectorizarPregunta("consulta lenta"))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.TIEMPO_AGOTADO);
    }

    @Test
    void lanzaErrorClaroConVectorIncompletoNuloConNanODeNormaCero() {
        VoyageLocalEmbeddingsService servicio = crearServicio(Duration.ofSeconds(2));

        // 1. Vector incompleto (< 1024 dimensiones)
        cuerpoRespuesta.set("{\"data\":[{\"index\":0,\"embedding\":[0.5,0.5,0.5]}]}");
        assertThatThrownBy(() -> servicio.vectorizarPregunta("incompleto"))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.VECTOR_INVALIDO);

        // 2. Vector nulo
        cuerpoRespuesta.set("{\"data\":[{\"index\":0,\"embedding\":null}]}");
        assertThatThrownBy(() -> servicio.vectorizarPregunta("nulo"))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.VECTOR_INVALIDO);

        // 3. Componente nulo dentro del arreglo
        String conElementoNulo = "{\"data\":[{\"index\":0,\"embedding\":[null,"
                + "1.0,".repeat(1022) + "1.0]}]}";
        cuerpoRespuesta.set(conElementoNulo);
        assertThatThrownBy(() -> servicio.vectorizarPregunta("elemento nulo"))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.VECTOR_INVALIDO);

        // 4. Respuesta con NaN literal o JSON inválido
        cuerpoRespuesta.set("{\"data\":[{\"index\":0,\"embedding\":[NaN]}]}");
        assertThatThrownBy(() -> servicio.vectorizarPregunta("con NaN"))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .satisfies(ex -> assertThat(((ExcepcionEmbeddings) ex).codigo())
                        .isIn(Codigo.RESPUESTA_INVALIDA, Codigo.VECTOR_INVALIDO));

        // 5. Vector de norma cero
        cuerpoRespuesta.set(jsonVector2048(0.0d, 0.0d, 10.0d));
        assertThatThrownBy(() -> servicio.vectorizarPregunta("norma cero"))
                .isInstanceOf(ExcepcionEmbeddings.class)
                .extracting("codigo")
                .isEqualTo(Codigo.VECTOR_INVALIDO);
    }
}
