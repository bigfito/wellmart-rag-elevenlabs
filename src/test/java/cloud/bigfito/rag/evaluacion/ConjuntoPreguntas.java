package cloud.bigfito.rag.evaluacion;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.json.JsonMapper;

/** Conjunto único de preguntas RF-41, cargado del recurso JSON compartido por pruebas y herramienta. */
public record ConjuntoPreguntas(int version, List<Pregunta> preguntas) {

    public static final String RECURSO = "/evaluacion/preguntas.json";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    public static ConjuntoPreguntas cargar() {
        try (InputStream entrada = ConjuntoPreguntas.class.getResourceAsStream(RECURSO)) {
            if (entrada == null) {
                throw new IllegalStateException("No existe el recurso " + RECURSO);
            }
            return JSON.readValue(entrada, ConjuntoPreguntas.class);
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo leer " + RECURSO, ex);
        }
    }

    public record Pregunta(
            String id,
            String grupo,
            String texto,
            Long clienteId,
            List<TurnoPrevio> turnosPrevios,
            List<MemoriaSemilla> memorias,
            String respuestaEsperada,
            List<List<String>> fuentesEsperadas,
            List<String> fuentesNoPermitidas,
            List<String> herramientasEsperadas,
            boolean debeAbstenerse,
            List<String> dependencias,
            String motivoEscalamiento
    ) {
        public Pregunta(
                String id, String grupo, String texto, Long clienteId, List<TurnoPrevio> turnosPrevios,
                List<MemoriaSemilla> memorias, String respuestaEsperada, List<List<String>> fuentesEsperadas,
                List<String> fuentesNoPermitidas, List<String> herramientasEsperadas, boolean debeAbstenerse,
                List<String> dependencias
        ) {
            this(id, grupo, texto, clienteId, turnosPrevios, memorias, respuestaEsperada, fuentesEsperadas,
                    fuentesNoPermitidas, herramientasEsperadas, debeAbstenerse, dependencias, null);
        }

        public boolean omitidaPorDependencia(Set<String> dependenciasOmitidas) {
            return dependencias.stream().anyMatch(dependenciasOmitidas::contains);
        }

        public List<String> fuentes() {
            return fuentesEsperadas.stream().flatMap(List::stream).toList();
        }
    }

    public record TurnoPrevio(String rol, String texto) {
    }

    public record MemoriaSemilla(String id, String tipo, String clave, String contenido) {
    }
}
