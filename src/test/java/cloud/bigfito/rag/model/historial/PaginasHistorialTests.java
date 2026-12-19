package cloud.bigfito.rag.model.historial;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaginasHistorialTests {

    @Test
    @DisplayName("parámetros no numéricos o negativos usan la página 1")
    void parametrosInvalidosUsanLaPaginaUno() {
        assertThat(PaginasHistorial.desdeParametro(null)).isEqualTo(1);
        assertThat(PaginasHistorial.desdeParametro("abc")).isEqualTo(1);
        assertThat(PaginasHistorial.desdeParametro("0")).isEqualTo(1);
        assertThat(PaginasHistorial.desdeParametro("")).isEqualTo(1);
    }

    @Test
    @DisplayName("números enormes se acotan a la última página disponible")
    void numerosEnormesSeAcotanALaUltimaPagina() {
        assertThat(PaginasHistorial.paginaEfectiva(999_999_999, 50, 55)).isEqualTo(2);
        assertThat(PaginasHistorial.desfaseSeguro(999_999_999, 50, 55)).isEqualTo(50);
    }
}