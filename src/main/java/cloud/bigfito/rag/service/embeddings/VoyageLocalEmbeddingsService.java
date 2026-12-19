package cloud.bigfito.rag.service.embeddings;

import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cloud.bigfito.rag.config.embeddings.EmbeddingsProperties;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings.Codigo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Implementación de {@link EmbeddingsService} sobre el servidor local {@code llama.cpp}
 * con {@code voyage-4-nano} (RF-34).
 */
@Service
public class VoyageLocalEmbeddingsService implements EmbeddingsService {

    static final String PREFIJO_DOCUMENTO = "Represent the document for retrieval: ";
    static final String PREFIJO_PREGUNTA = "Represent the query for retrieving supporting documents: ";

    private static final Logger log = LoggerFactory.getLogger(VoyageLocalEmbeddingsService.class);

    private final RestClient restClient;
    private final EmbeddingsProperties properties;

    public VoyageLocalEmbeddingsService(
            @Qualifier("embeddingsRestClient") RestClient restClient,
            EmbeddingsProperties properties
    ) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public List<Double> vectorizarDocumento(String texto) {
        return calcularVector(texto, PREFIJO_DOCUMENTO, "documento");
    }

    @Override
    public List<Double> vectorizarPregunta(String pregunta) {
        return calcularVector(pregunta, PREFIJO_PREGUNTA, "pregunta");
    }

    private List<Double> calcularVector(String texto, String prefijo, String tipoOperacion) {
        if (texto == null || texto.isBlank()) {
            throw new ExcepcionEmbeddings(
                    Codigo.TEXTO_VACIO,
                    "El texto para vectorizar como " + tipoOperacion + " no puede estar vacío."
            );
        }

        String textoNfc = Normalizer.normalize(texto, Normalizer.Form.NFC);
        String entradaConPrefijo = prefijo + textoNfc;

        PeticionEmbeddings peticion = new PeticionEmbeddings(List.of(entradaConPrefijo));
        RespuestaEmbeddings respuesta = enviarPeticion(peticion, tipoOperacion);

        List<Double> vectorCrudo = extraerVectorCrudo(respuesta);
        return recortarYNormalizar(vectorCrudo);
    }

    private RespuestaEmbeddings enviarPeticion(PeticionEmbeddings peticion, String tipoOperacion) {
        long inicioNs = System.nanoTime();
        try {
            RespuestaEmbeddings respuesta = restClient.post()
                    .uri(properties.url())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(peticion)
                    .retrieve()
                    .body(RespuestaEmbeddings.class);

            long duracionMs = (System.nanoTime() - inicioNs) / 1_000_000L;
            log.debug("Vector de {} calculado con {} en {} ms.", tipoOperacion, properties.modelo(), duracionMs);
            return respuesta;
        } catch (ResourceAccessException ex) {
            if (esTimeout(ex)) {
                log.error("Tiempo máximo agotado ({}) esperando al servicio de embeddings en {}.",
                        properties.tiempoMaximo(), properties.url());
                throw new ExcepcionEmbeddings(
                        Codigo.TIEMPO_AGOTADO,
                        "El servicio de embeddings superó el tiempo máximo configurado ("
                                + properties.tiempoMaximo() + ").",
                        ex
                );
            }
            log.error("No se pudo conectar al servicio de embeddings en {}: {}", properties.url(), ex.getMessage());
            throw new ExcepcionEmbeddings(
                    Codigo.SERVICIO_NO_DISPONIBLE,
                    "No se pudo conectar con el servicio local de embeddings.",
                    ex
            );
        } catch (RestClientException ex) {
            if (esCausaDeLecturaInvalida(ex)) {
                log.error("Respuesta ilegible del servicio de embeddings en {}: {}", properties.url(), ex.getMessage());
                throw new ExcepcionEmbeddings(
                        Codigo.RESPUESTA_INVALIDA,
                        "El servicio de embeddings devolvió una respuesta ilegible o con valores no numéricos.",
                        ex
                );
            }
            log.error("Fallo HTTP del servicio de embeddings en {}: {}", properties.url(), ex.getMessage());
            throw new ExcepcionEmbeddings(
                    Codigo.SERVICIO_NO_DISPONIBLE,
                    "El servicio local de embeddings respondió con un error.",
                    ex
            );
        }
    }

    private List<Double> extraerVectorCrudo(RespuestaEmbeddings respuesta) {
        if (respuesta == null || respuesta.data() == null || respuesta.data().size() != 1) {
            throw new ExcepcionEmbeddings(
                    Codigo.RESPUESTA_INVALIDA,
                    "El servicio de embeddings no devolvió exactamente un vector en el campo 'data'."
            );
        }
        DatoEmbedding dato = respuesta.data().getFirst();
        if (dato == null || dato.embedding() == null || dato.embedding().isEmpty()) {
            throw new ExcepcionEmbeddings(
                    Codigo.VECTOR_INVALIDO,
                    "El servicio de embeddings entregó un vector nulo o vacío."
            );
        }
        return dato.embedding();
    }

    private List<Double> recortarYNormalizar(List<Double> vectorCrudo) {
        int dimensionObjetivo = properties.dimension();
        if (vectorCrudo.size() < dimensionObjetivo) {
            throw new ExcepcionEmbeddings(
                    Codigo.VECTOR_INVALIDO,
                    "El servicio de embeddings entregó un vector incompleto de "
                            + vectorCrudo.size() + " dimensiones; se requieren al menos " + dimensionObjetivo + "."
            );
        }

        for (int i = 0; i < vectorCrudo.size(); i++) {
            Double valor = vectorCrudo.get(i);
            if (valor == null || !Double.isFinite(valor)) {
                throw new ExcepcionEmbeddings(
                        Codigo.VECTOR_INVALIDO,
                        "El vector recibido contiene un componente nulo, NaN o infinito en la posición " + i + "."
                );
            }
        }

        double sumaCuadrados = 0.0d;
        for (int i = 0; i < dimensionObjetivo; i++) {
            double componente = vectorCrudo.get(i);
            sumaCuadrados += componente * componente;
        }

        double norma = Math.sqrt(sumaCuadrados);
        if (!Double.isFinite(norma) || norma <= 0.0d) {
            throw new ExcepcionEmbeddings(
                    Codigo.VECTOR_INVALIDO,
                    "El vector recortado tiene norma cero o no finita."
            );
        }

        List<Double> normalizado = new ArrayList<>(dimensionObjetivo);
        for (int i = 0; i < dimensionObjetivo; i++) {
            normalizado.add(vectorCrudo.get(i) / norma);
        }
        return Collections.unmodifiableList(normalizado);
    }

    private static boolean esTimeout(Throwable error) {
        Throwable actual = error;
        while (actual != null) {
            if (actual instanceof HttpTimeoutException
                    || actual instanceof SocketTimeoutException
                    || actual instanceof InterruptedIOException) {
                return true;
            }
            actual = actual.getCause();
        }
        return false;
    }

    private static boolean esCausaDeLecturaInvalida(Throwable error) {
        Throwable actual = error;
        while (actual != null) {
            String nombre = actual.getClass().getName();
            if (nombre.contains("Jackson") || nombre.contains("HttpMessageNotReadable")) {
                return true;
            }
            actual = actual.getCause();
        }
        return false;
    }

    record PeticionEmbeddings(List<String> input) {
    }

    record RespuestaEmbeddings(List<DatoEmbedding> data) {
    }

    record DatoEmbedding(Integer index, List<Double> embedding) {
    }
}
