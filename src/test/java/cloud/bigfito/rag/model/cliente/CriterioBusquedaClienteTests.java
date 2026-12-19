package cloud.bigfito.rag.model.cliente;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CriterioBusquedaClienteTests {

    @Test
    void validaElCampoElegidoSinDetectarOtrosFormatos() {
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.NOMBRE, " Solís ").valor())
                .isEqualTo("Solís");
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.NOMBRE, "María-José O'Connor").valor())
                .isEqualTo("María-José O'Connor");
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.CORREO, "ana@correo.demo").valor())
                .isEqualTo("ana@correo.demo");
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.NUMERO, "100010003")
                .numeroDeCliente()).isEqualTo(100010003L);
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.TELEFONO, "+52 55 0000 1001").tipo())
                .isEqualTo(TipoCriterioCliente.TELEFONO);
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.FOLIO, "wm-0010").valor())
                .isEqualTo("WM-0010");
    }

    @ParameterizedTest
    @CsvSource({
            "NOMBRE,---", "NOMBRE,Ana ٢", "NOMBRE,WM-0010", "NOMBRE,ana@correo.demo",
            "CORREO,Ana", "CORREO,ana@correo",
            "NUMERO,0", "NUMERO,-2", "NUMERO,55 0001 0001", "NUMERO,999999999999999999999999",
            "TELEFONO,1234567", "TELEFONO,telefono12345678", "TELEFONO,++5212345678",
            "FOLIO,Ana Solís", "FOLIO,WM0010"
    })
    void rechazaFormatosIncompatiblesYExplicaElEsperado(TipoCriterioCliente tipo, String valor) {
        assertThatThrownBy(() -> CriterioBusquedaCliente.crear(tipo, valor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageMatching("(?s).*(Escribe|número de cliente).*");
    }

    @Test
    void numeroDeClienteExigeUnEnteroPositivoSinDesbordamiento() {
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.NUMERO, "1").numeroDeCliente())
                .isEqualTo(1L);
        assertThatThrownBy(() -> CriterioBusquedaCliente.crear(TipoCriterioCliente.NUMERO, "0"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mayor que cero");
        assertThatThrownBy(() -> CriterioBusquedaCliente.crear(TipoCriterioCliente.NUMERO, "999999999999999999999999")
                .numeroDeCliente())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mayor que cero");
    }

    @Test
    void telefonoSinCodigoPruebaLosSietePrefijosYConCodigoLoConserva() {
        List<String> candidatos = List.of(
                "+525500010001", "+575500010001", "+515500010001", "+565500010001",
                "+545500010001", "+345500010001", "+3515500010001"
        );
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.TELEFONO, "5500010001")
                .telefonosCandidatos()).isEqualTo(candidatos);
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.TELEFONO, "550-001-0001")
                .telefonosCandidatos()).isEqualTo(candidatos);
        assertThat(CriterioBusquedaCliente.crear(TipoCriterioCliente.TELEFONO, "+525500010001")
                .telefonosCandidatos()).containsExactly("+525500010001");
    }

    @Test
    void campoEsObligatorioYNoAdmiteValoresDesconocidos() {
        assertThat(TipoCriterioCliente.desde(" correo ")).isEqualTo(TipoCriterioCliente.CORREO);
        assertThatThrownBy(() -> TipoCriterioCliente.desde(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TipoCriterioCliente.desde("automatico"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("campo válido");
    }
}
