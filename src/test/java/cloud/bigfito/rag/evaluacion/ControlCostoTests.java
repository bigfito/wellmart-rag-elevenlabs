package cloud.bigfito.rag.evaluacion;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** El límite de costo no duplica la pregunta actual y deja identificadas las pendientes. */
class ControlCostoTests {

    @Test
    void pendientesExcluyeLaPreguntaYaEvaluada() {
        List<ConjuntoPreguntas.Pregunta> preguntas = ConjuntoPreguntas.cargar().preguntas().subList(0, 3);
        assertThat(EvaluacionAplicacion.pendientesDesde(preguntas, 0))
                .extracting(ConjuntoPreguntas.Pregunta::id)
                .containsExactly("Q02", "Q03");
    }

    @Test
    void paraSoloAlSuperarElLimite() {
        assertThat(EvaluacionAplicacion.superaLimiteCosto(new BigDecimal("0.50"), new BigDecimal("0.50"))).isFalse();
        assertThat(EvaluacionAplicacion.superaLimiteCosto(new BigDecimal("0.51"), new BigDecimal("0.50"))).isTrue();
    }

    @Test
    void lasHerramientasSumanLlamadasEstimadas() {
        ConfiguracionEvaluacion configuracion = ConfiguracionEvaluacion.cargar();
        ConjuntoPreguntas.Pregunta pregunta = ConjuntoPreguntas.cargar().preguntas().stream()
                .filter(p -> !p.omitidaPorDependencia(configuracion.dependenciasOmitidasSet()))
                .filter(p -> !p.herramientasEsperadas().isEmpty())
                .findFirst().orElseThrow();
        long turnosUsuario = pregunta.turnosPrevios().stream().filter(t -> t.rol().equals("usuario")).count();
        assertThat(EvaluacionAplicacion.llamadasEstimadas(List.of(pregunta), configuracion))
                .isEqualTo(2L + pregunta.herramientasEsperadas().size() + turnosUsuario);
    }
}
