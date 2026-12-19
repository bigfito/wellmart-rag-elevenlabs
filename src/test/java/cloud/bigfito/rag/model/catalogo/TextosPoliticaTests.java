package cloud.bigfito.rag.model.catalogo;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextosPoliticaTests {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 13);

    @Test
    void laVigenciaUsaEstadoYFechasInclusivas() {
        assertThat(TextosPolitica.etiquetaVigencia("active", "2020-01-01", "2020-06-01", HOY)).isEqualTo("No vigente");
        assertThat(TextosPolitica.etiquetaVigencia("active", "2099-01-01", null, HOY)).isEqualTo("No vigente");
        assertThat(TextosPolitica.etiquetaVigencia("active", HOY.toString(), HOY.toString(), HOY)).isEqualTo("Vigente");
        assertThat(TextosPolitica.etiquetaVigencia("active", "2020-01-01", null, HOY)).isEqualTo("Vigente");
        assertThat(TextosPolitica.etiquetaVigencia("active", "2020-01-01", "", HOY)).isEqualTo("Vigente");
        assertThat(TextosPolitica.etiquetaVigencia("under_review", "2020-01-01", null, HOY)).isEqualTo("En revisión");
        assertThat(TextosPolitica.etiquetaVigencia("active", "fecha-mala", null, HOY)).isEqualTo("No vigente");
    }
}
