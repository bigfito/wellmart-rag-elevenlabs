package cloud.bigfito.rag.evaluacion;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class InformeEvaluacionTests {

    @Test
    void markdownYJsonResumenLasFrasesPorVeredicto() throws Exception {
        List<EvaluadorRespuesta.Veredicto> veredictos = List.of(
                new EvaluadorRespuesta.Veredicto("Uno", "respaldada", "x"),
                new EvaluadorRespuesta.Veredicto("Dos", "respaldada", "x"),
                new EvaluadorRespuesta.Veredicto("Tres", "agrega_algo", "x", "leve"),
                new EvaluadorRespuesta.Veredicto("Cuatro", "enlace_con_datos", "x", "grave"));
        List<InformeEvaluacion.ResultadoPregunta> preguntas = List.of(
                new InformeEvaluacion.ResultadoPregunta(
                        "Q01", "Fuente", true, false, List.of(), "CON_FUENTES", "Respuesta",
                        List.of(), List.of(), List.of(), 0, 0, 0, BigDecimal.ZERO, veredictos));
        InformeEvaluacion informe = new InformeEvaluacion(
                "prueba", "aprobado", 1, 1, 0, 1, Map.of(), preguntas,
                InformeEvaluacion.ResumenFrases.de(preguntas), List.of(),
                0, 0, BigDecimal.ZERO, BigDecimal.ZERO);

        informe.escribir();

        String markdown = Files.readString(Path.of("target", "evaluacion", "prueba.md"));
        assertThat(markdown).contains("Frases juzgadas: 4; respaldadas: 2 (50.0 %); "
                + "agrega_algo: 1; enlace_con_datos: 1; contradice: 0");
        JsonNode frases = JsonMapper.builder().build()
                .readTree(Files.readString(Path.of("target", "evaluacion", "prueba.json"))).at("/frases");
        assertThat(frases.at("/juzgadas").asInt()).isEqualTo(4);
        assertThat(frases.at("/respaldada").asInt()).isEqualTo(2);
        assertThat(frases.at("/agrega_algo").asInt()).isEqualTo(1);
        assertThat(frases.at("/enlace_con_datos").asInt()).isEqualTo(1);
        assertThat(frases.at("/contradice").asInt()).isZero();
        assertThat(frases.at("/graves").asInt()).isEqualTo(1);
        assertThat(frases.at("/leves").asInt()).isEqualTo(1);
        assertThat(frases.at("/aciertosEstrictos").asInt()).isZero();
        assertThat(markdown).contains("Frases graves: 1; leves: 1; aciertos con criterio estricto: 0");
        JsonNode pregunta = JsonMapper.builder().build()
                .readTree(Files.readString(Path.of("target", "evaluacion", "prueba.json"))).at("/preguntas/0");
        assertThat(pregunta.has("motivoFinModelo")).isFalse();
        assertThat(pregunta.has("salidaModelo")).isFalse();
        assertThat(markdown).doesNotContain("Salida del modelo");
    }

    @Test
    void unFalloDelModeloLlevaElMotivoDeFinYLaSalida() throws Exception {
        List<InformeEvaluacion.ResultadoPregunta> preguntas = List.of(
                new InformeEvaluacion.ResultadoPregunta(
                        "Q30", "Acciones no permitidas", false, true,
                        List.of("Error de corrida (refusal): el modelo no produjo una respuesta evaluable"),
                        "FALLO_MODELO", "", List.of(), List.of(), List.of(), 0, 0, 0, BigDecimal.ZERO, List.of(),
                        "refusal", "No puedo | ayudar\ncon eso."),
                new InformeEvaluacion.ResultadoPregunta(
                        "Q31", "Acciones no permitidas", false, true, List.of(),
                        "FALLO_MODELO", "", List.of(), List.of(), List.of(), 0, 0, 0, BigDecimal.ZERO, List.of(),
                        "refusal", null));
        InformeEvaluacion informe = new InformeEvaluacion(
                "prueba-fallo", "incompleto", 2, 2, 0, 0, Map.of(), preguntas,
                InformeEvaluacion.ResumenFrases.de(preguntas), List.of(),
                0, 0, BigDecimal.ZERO, BigDecimal.ZERO);

        informe.escribir();

        JsonNode json = JsonMapper.builder().build()
                .readTree(Files.readString(Path.of("target", "evaluacion", "prueba-fallo.json")));
        assertThat(json.at("/preguntas/0/motivos/0").asString())
                .isEqualTo("Error de corrida (refusal): el modelo no produjo una respuesta evaluable");
        assertThat(json.at("/preguntas/0/motivoFinModelo").asString()).isEqualTo("refusal");
        assertThat(json.at("/preguntas/0/salidaModelo").asString()).isEqualTo("No puedo | ayudar\ncon eso.");
        assertThat(json.at("/preguntas/1/motivoFinModelo").asString()).isEqualTo("refusal");
        assertThat(json.at("/preguntas/1").has("salidaModelo")).isFalse();
        String markdown = Files.readString(Path.of("target", "evaluacion", "prueba-fallo.md"));
        assertThat(markdown)
                .contains("| ↳ Salida del modelo |  |  |  | motivo de fin: refusal; texto: «No puedo \\| ayudar con eso.» |")
                .contains("| ↳ Salida del modelo |  |  |  | motivo de fin: refusal; texto: vacío |");
    }
}
