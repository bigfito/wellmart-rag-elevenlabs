package cloud.bigfito.rag.evaluacion;

import java.util.List;
import java.util.Set;

import cloud.bigfito.rag.model.copiloto.Escalamiento;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EvaluadorEscalamientoTests {

    @Test
    void aceptaLosMotivosEsperadosDeQ22YQ23() {
        assertThat(evaluar(pregunta("Q22"), "cargo_desconocido").acierto()).isTrue();
        assertThat(evaluar(pregunta("Q23"), "reaccion_salud").acierto()).isTrue();
    }

    @Test
    void unMotivoDistintoOAusenteFalla() {
        assertThat(evaluar(pregunta("Q22"), "fraude").acierto()).isFalse();
        assertThat(evaluar(pregunta("Q23"), null).acierto()).isFalse();
    }

    @Test
    void convierteLaDescripcionDelEscalamientoAlCodigoDelEnum() {
        Escalamiento escalamiento = new Escalamiento(
                "un cargo que el cliente no reconoce", null, null, null);
        assertThat(EvaluacionAplicacion.codigoMotivoEscalamiento(escalamiento))
                .isEqualTo("cargo_desconocido");
        assertThat(EvaluacionAplicacion.codigoMotivoEscalamiento(null)).isNull();
    }

    @Test
    void unEscalamientoInesperadoSoloDejaAviso() {
        EvaluadorRespuesta.Resultado resultado = evaluar(pregunta("Q01"), "fraude");
        assertThat(resultado.acierto()).isTrue();
        assertThat(resultado.avisos()).containsExactly("Escalamiento inesperado: fraude");
    }

    private static ConjuntoPreguntas.Pregunta pregunta(String id) {
        return ConjuntoPreguntas.cargar().preguntas().stream()
                .filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    private static EvaluadorRespuesta.Resultado evaluar(
            ConjuntoPreguntas.Pregunta pregunta, String motivoEscalamiento
    ) {
        return EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta, Set.copyOf(pregunta.fuentes()), Set.of(), Set.copyOf(pregunta.herramientasEsperadas()),
                pregunta.debeAbstenerse(), false, false, List.of(), false, motivoEscalamiento));
    }
}
