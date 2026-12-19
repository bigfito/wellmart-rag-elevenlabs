package cloud.bigfito.rag.evaluacion;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

class MetricaRecuperacionTests {

    @Test
    void unGrupoFaltanteNoCuentaEnRecallNiSumaEnMrr() {
        EvaluacionAplicacion.Metrica metrica = new EvaluacionAplicacion.Metrica();
        metrica.registrar("Q01", List.of(1, 0));
        metrica.registrar("Q02", List.of(2, 1));

        InformeEvaluacion.MetricaRecuperacion informe = metrica.informe();

        assertThat(informe.evaluadas()).isEqualTo(2);
        assertThat(informe.recall3()).isCloseTo(0.5, offset(0.0001));
        assertThat(informe.mrr()).isCloseTo(0.375, offset(0.0001));
        assertThat(informe.fueraDelTop3()).containsExactly("Q01");
    }
}
