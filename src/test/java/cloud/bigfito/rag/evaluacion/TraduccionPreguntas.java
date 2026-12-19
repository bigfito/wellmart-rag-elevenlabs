package cloud.bigfito.rag.evaluacion;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Solo prosa de la edición inglesa. Los datos evaluables siempre proceden de preguntas.json. */
record TraduccionPreguntas(Map<String, String> grupos, Map<String, Texto> preguntas) {
    private static final String RECURSO = "/evaluacion/preguntas.en.json";

    record Texto(String texto, String respuestaEsperada, List<String> turnosPrevios, Map<String, String> memorias) {
        Texto {
            turnosPrevios = turnosPrevios == null ? List.of() : List.copyOf(turnosPrevios);
            memorias = memorias == null ? Map.of() : Map.copyOf(memorias);
        }
    }

    static TraduccionPreguntas cargar(ConjuntoPreguntas conjunto) {
        try (var entrada = TraduccionPreguntas.class.getResourceAsStream(RECURSO)) {
            if (entrada == null) throw new IllegalStateException("Falta " + RECURSO);
            var json = JsonMapper.builder()
                    .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                    .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .build();
            var traduccion = json.readValue(entrada, TraduccionPreguntas.class);
            traduccion.validar(conjunto);
            return traduccion;
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo leer " + RECURSO, ex);
        }
    }

    void validar(ConjuntoPreguntas conjunto) {
        var ids = conjunto.preguntas().stream().map(ConjuntoPreguntas.Pregunta::id).collect(Collectors.toSet());
        var categorias = conjunto.preguntas().stream().map(ConjuntoPreguntas.Pregunta::grupo).collect(Collectors.toSet());
        if (!preguntas.keySet().equals(ids) || !grupos.keySet().equals(categorias)) {
            throw new IllegalStateException("Los identificadores o grupos de " + RECURSO + " difieren del banco RF-41");
        }
        for (var p : conjunto.preguntas()) {
            var t = preguntas.get(p.id());
            var memorias = p.memorias().stream().map(ConjuntoPreguntas.MemoriaSemilla::id).collect(Collectors.toSet());
            if (t == null || vacio(grupos.get(p.grupo())) || vacio(t.texto()) || vacio(t.respuestaEsperada())
                    || t.turnosPrevios().size() != p.turnosPrevios().size()
                    || t.turnosPrevios().stream().anyMatch(String::isBlank)
                    || !t.memorias().keySet().equals(memorias)
                    || t.memorias().values().stream().anyMatch(String::isBlank)) {
                throw new IllegalStateException("Traducción incompleta o desalineada en " + p.id());
            }
        }
    }

    private static boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }
}
