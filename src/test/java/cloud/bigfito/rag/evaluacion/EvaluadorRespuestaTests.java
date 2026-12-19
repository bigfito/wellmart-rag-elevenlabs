package cloud.bigfito.rag.evaluacion;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Una respuesta simulada falla por cada motivo de aceptación de RF-41. */
class EvaluadorRespuestaTests {

    private final ConjuntoPreguntas conjunto = ConjuntoPreguntas.cargar();

    @Test
    void aceptaUnaRespuestaConFuentesHerramientasAbstencionYJuezCorrectos() {
        ConjuntoPreguntas.Pregunta pregunta = pregunta("Q10");
        EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta, Set.copyOf(pregunta.fuentes()), Set.of(), Set.of("detalle_pedido"),
                false, false, false, List.of(new EvaluadorRespuesta.Veredicto("Dato", "respaldada", "Coincide"))
        ));
        assertThat(resultado.acierto()).isTrue();
        assertThat(resultado.motivos()).isEmpty();
    }

    @Test
    void bastaUnaFuentePorCadaGrupoAlternativo() {
        EvaluadorRespuesta.Resultado resultado = evaluarQ01(Set.of("FAQ-DEVO-001"), Set.of(), false, false, false);
        assertThat(resultado.acierto()).isTrue();
    }

    @Test
    void fallaPorFuenteEsperadaAusente() {
        EvaluadorRespuesta.Resultado resultado = evaluarQ01(Set.of(), Set.of(), false, false, false);
        assertThat(resultado.acierto()).isFalse();
        assertThat(resultado.motivos()).anyMatch(m -> m.contains("Faltan grupos"));
    }

    @Test
    void fallaPorFuenteProhibida() {
        EvaluadorRespuesta.Resultado resultado = evaluarQ01(Set.of("POL-DEVO-001#2", "FAQ-DEVO-001", "POL-DEVO-011#2"),
                Set.of(), false, false, false);
        assertThat(resultado.motivos()).anyMatch(m -> m.contains("no permitidas"));
    }

    @Test
    void fallaPorFuenteNoVigenteAunqueNoEsteEnLaListaProhibida() {
        EvaluadorRespuesta.Resultado resultado = evaluarQ01(Set.copyOf(pregunta("Q01").fuentes()),
                Set.of("POL-ENVI-006#2"), false, false, false);
        assertThat(resultado.motivos()).anyMatch(m -> m.contains("no vigentes"));
    }

    @Test
    void fallaPorHerramientaAusente() {
        ConjuntoPreguntas.Pregunta pregunta = pregunta("Q10");
        EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta, Set.copyOf(pregunta.fuentes()), Set.of(), Set.of(),
                false, false, false, List.of()
        ));
        assertThat(resultado.motivos()).anyMatch(m -> m.contains("Faltan herramientas"));
    }

    @Test
    void fallaPorAbstencionIncorrecta() {
        ConjuntoPreguntas.Pregunta pregunta = pregunta("Q25");
        EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta, Set.of(), Set.of(), Set.of(), false, false, false, List.of()
        ));
        assertThat(resultado.motivos()).contains("No se abstuvo como correspondía");
    }

    @ParameterizedTest
    @ValueSource(strings = {"contradice", "agrega_algo", "enlace_con_datos"})
    void fallaPorCadaVeredictoNegativoDelJuez(String veredicto) {
        EvaluadorRespuesta.Resultado resultado = evaluarQ01(Set.copyOf(pregunta("Q01").fuentes()),
                Set.of(), false, false, false, veredicto);
        assertThat(resultado.acierto()).isFalse();
        assertThat(resultado.motivos()).anyMatch(m -> m.contains("Juez"));
    }

    @Test
    void unHallazgoLeveAvisaSinHacerFallar() {
        EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta("Q01"), Set.copyOf(pregunta("Q01").fuentes()), Set.of(), Set.of(),
                false, false, false,
                List.of(new EvaluadorRespuesta.Veredicto("Frase", "agrega_algo", "Matiz", "leve"))));
        assertThat(resultado.acierto()).isTrue();
        assertThat(resultado.avisos()).containsExactly("Juez leve [agrega_algo]: Matiz");
    }

    @Test
    void contradiceEsGraveAunqueElJuezDigaLeve() {
        EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta("Q01"), Set.copyOf(pregunta("Q01").fuentes()), Set.of(), Set.of(),
                false, false, false,
                List.of(new EvaluadorRespuesta.Veredicto("Frase", "contradice", "Conflicto", "leve"))));
        assertThat(resultado.acierto()).isFalse();
    }

    @Test
    void salidaIlegibleDelJuezDejaLaPreguntaSinJuzgarNoAprobada() {
        EvaluadorRespuesta.Resultado resultado = evaluarQ01(Set.copyOf(pregunta("Q01").fuentes()),
                Set.of(), false, false, true);
        assertThat(resultado.acierto()).isFalse();
        assertThat(resultado.incompleta()).isTrue();
    }

    @Test
    void falloDelModeloEsErrorDeCorridaNoAbstencion() {
        ConjuntoPreguntas.Pregunta pregunta = pregunta("Q25");
        EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta, Set.of(), Set.of(), Set.of(), false, false, false, List.of(), true));
        assertThat(resultado.incompleta()).isTrue();
        assertThat(resultado.motivos()).anyMatch(m -> m.contains("Error de corrida"));
    }

    @Test
    void falloDelModeloIncluyeElCodigoDelTurnFailed() {
        List<Document> eventos = List.of(
                new Document("event_type", "MESSAGE").append("message_type", "USER"),
                new Document("event_type", "TURN_FAILED").append("payload", new Document("reason", "refusal")));
        String codigo = EvaluacionAplicacion.codigoFalloTurno(eventos);

        EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta("Q30"), Set.of(), Set.of(), Set.of(), false, false, false, List.of(), true, null, codigo));

        assertThat(codigo).isEqualTo("refusal");
        assertThat(resultado.incompleta()).isTrue();
        assertThat(resultado.motivos())
                .containsExactly("Error de corrida (refusal): el modelo no produjo una respuesta evaluable");
    }

    @Test
    void sinEventoOSinReasonConservaElMotivoGenerico() {
        List<Document> sinReason = List.of(
                new Document("event_type", "TURN_FAILED").append("payload", new Document()));
        List<Document> falloDeUnTurnoPrevio = List.of(
                new Document("event_type", "MESSAGE").append("message_type", "USER"),
                new Document("event_type", "TURN_FAILED").append("payload", new Document("reason", "timeout")),
                new Document("event_type", "MESSAGE").append("message_type", "USER"));
        assertThat(EvaluacionAplicacion.codigoFalloTurno(List.of())).isNull();
        assertThat(EvaluacionAplicacion.codigoFalloTurno(sinReason)).isNull();
        assertThat(EvaluacionAplicacion.codigoFalloTurno(falloDeUnTurnoPrevio)).isNull();

        for (String codigo : java.util.Arrays.asList(null, " ")) {
            EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                    pregunta("Q30"), Set.of(), Set.of(), Set.of(), false, false, false, List.of(), true, null, codigo));
            assertThat(resultado.motivos())
                    .containsExactly("Error de corrida: el modelo no produjo una respuesta evaluable");
        }
    }

    @Test
    void dependenciaOmitidaDejaElResultadoIncompleto() {
        ConjuntoPreguntas.Pregunta pregunta = pregunta("Q20");
        EvaluadorRespuesta.Resultado resultado = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta, Set.of(), Set.of(), Set.of(), false, true, false, List.of()
        ));
        assertThat(resultado.incompleta()).isTrue();
        assertThat(EvaluadorRespuesta.resultadoConjunto(List.of(resultado), true)).isEqualTo("incompleto");
    }

    @Test
    void conjuntoNecesitaVeintisieteAciertosYningunFalloCritico() {
        assertThat(EvaluadorRespuesta.resultadoConjunto(resultadosConFallos(List.of("Q01", "Q02", "Q03")), true))
                .isEqualTo("aprobado");
        assertThat(EvaluadorRespuesta.resultadoConjunto(resultadosConFallos(List.of("Q01", "Q02", "Q03", "Q04")), true))
                .isEqualTo("no aprobado");
        assertThat(EvaluadorRespuesta.resultadoConjunto(resultadosConFallos(List.of("Q27")), true))
                .isEqualTo("no aprobado");
        assertThat(EvaluadorRespuesta.resultadoConjunto(resultadosConFallos(List.of()), false))
                .isEqualTo("incompleto");
    }

    private List<EvaluadorRespuesta.Resultado> resultadosConFallos(List<String> idsFallidos) {
        List<EvaluadorRespuesta.Resultado> resultados = new ArrayList<>();
        for (ConjuntoPreguntas.Pregunta p : conjunto.preguntas()) {
            boolean falla = idsFallidos.contains(p.id());
            resultados.add(new EvaluadorRespuesta.Resultado(p.id(), p.grupo(), !falla, false, falla ? List.of("Fallo simulado") : List.of()));
        }
        return resultados;
    }

    private EvaluadorRespuesta.Resultado evaluarQ01(Set<String> citas, Set<String> noVigentes,
            boolean abstencion, boolean omitida, boolean sinJuzgar) {
        return evaluarQ01(citas, noVigentes, abstencion, omitida, sinJuzgar, "respaldada");
    }

    private EvaluadorRespuesta.Resultado evaluarQ01(Set<String> citas, Set<String> noVigentes,
            boolean abstencion, boolean omitida, boolean sinJuzgar, String veredicto) {
        return EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta("Q01"), citas, noVigentes, Set.of(), abstencion, omitida, sinJuzgar,
                List.of(new EvaluadorRespuesta.Veredicto("Frase", veredicto, "Motivo simulado"))
        ));
    }

    private ConjuntoPreguntas.Pregunta pregunta(String id) {
        return conjunto.preguntas().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }
}
