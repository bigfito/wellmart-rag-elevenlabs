package cloud.bigfito.rag.service.copiloto;

import java.util.Arrays;
import java.util.stream.Stream;

import cloud.bigfito.rag.model.copiloto.MotivoEscalamiento;
import cloud.bigfito.rag.model.copiloto.TipoFrase;

import static java.util.stream.Collectors.joining;

/** Esquema JSON estricto aceptado por el modo de salida estructurada de Anthropic. */
public final class EsquemaRespuesta {

    public static final String JSON = generar();

    private EsquemaRespuesta() {
    }

    private static String generar() {
        String frase = """
                {"type":"object","additionalProperties":false,"properties":{
                "texto":{"type":"string"},
                "tipo":{"type":"string","enum":[%s]},
                "fuenteId":{"type":["string","null"]},
                "citaTextual":{"type":["string","null"]}},
                "required":["texto","tipo","fuenteId","citaTextual"]}
                """.formatted(valores(Arrays.stream(TipoFrase.values()).map(TipoFrase::name)));
        String propuesta = """
                {"type":["object","null"],"additionalProperties":false,"properties":{
                "clave":{"type":"string"},"opcion":{"type":"string"}},
                "required":["clave","opcion"]}
                """;
        String motivos = valores(Arrays.stream(MotivoEscalamiento.values()).map(MotivoEscalamiento::codigo));
        return """
                {"type":"object","additionalProperties":false,"properties":{
                "informacionSuficiente":{"type":"boolean"},
                "respuestaDirecta":{"type":"array","items":%s},
                "detalles":{"type":"array","items":%s},
                "condiciones":{"type":"array","items":%s},
                "explicacion":{"type":["string","null"]},
                "propuestaMemoria":%s,
                "motivoEscalamiento":{"anyOf":[{"type":"string","enum":[%s]},{"type":"null"}]}}, 
                "required":["informacionSuficiente","respuestaDirecta","detalles","condiciones",
                "explicacion","propuestaMemoria","motivoEscalamiento"]}
                """.formatted(frase, frase, frase, propuesta, motivos);
    }

    private static String valores(Stream<String> valores) {
        return valores.map(valor -> "null".equals(valor) ? "null" : "\"" + valor + "\"")
                .collect(joining(","));
    }
}
