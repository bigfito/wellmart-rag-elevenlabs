package cloud.bigfito.rag.model.conversacion.rastro;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class OfuscadorRastroTests {

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "2026-12-10 | 2026-12-10",
            "2026-12-10 13:16:44 | 2026-12-10 13:16:44",
            "2026-12-10T13:16:44Z | 2026-12-10T13:16:44Z",
            "12-12-2026 | 12-12-2026",
            "10/12/2026 | 10/12/2026",
            "vigente del 2026-11-01 al 2026-12-31 | vigente del 2026-11-01 al 2026-12-31",
            "WM-0016 | WM-0016",
            "602.10 MXN | 602.10 MXN",
            "1,250.00 MXN | 1,250.00 MXN",
            "30 días | 30 días",
            "12 dic 2026, 13:16:44 | 12 dic 2026, 13:16:44",
            "CE-20261234 | CE-20261234",
            "POL-DEVO-001, sección 2 | POL-DEVO-001, sección 2",
            "5512345678 5587654321 | teléfono oculto teléfono oculto",
            "(55) 1234 5678 | teléfono oculto",
            "55.1234.5678 | teléfono oculto",
            "55  1234 5678 | teléfono oculto",
            "4111 1111 1111 1111 | número oculto",
            "el 2026-12-10 5512345678 | el 2026-12-10 teléfono oculto",
            "12-12-2026 5512345678 | 12-12-2026 teléfono oculto",
            "52 55 1234 5678 | teléfono oculto",
            "01 55 1234 5678 | teléfono oculto",
            "56 9 1234 5678 | teléfono oculto",
            "54 11 1234 5678 | teléfono oculto",
            "57 1 3456789 | teléfono oculto",
            "55 12 2026 1234 | teléfono oculto",
            "10 12 2026 | teléfono oculto",
            "guía 1234567890 | guía teléfono oculto",
            "seguía 5512345678 | seguía teléfono oculto",
            "código postal 06600 | código postal 06600",
            "55 1234 5678 | teléfono oculto",
            "5512345678 | teléfono oculto",
            "55-1234-5678 | teléfono oculto",
    })
    void sinContactoOcultaTelefonosYConservaFechasCodigosYPrecios(String entrada, String esperada) {
        assertThat(OfuscadorRastro.sinContacto(entrada)).isEqualTo(esperada);
    }

    @Test
    void limpiarConservaLaFechaYSigueOcultandoElFolio() {
        assertThat(OfuscadorRastro.limpiar("2026-12-10")).isEqualTo("2026-12-10");
        assertThat(OfuscadorRastro.limpiar("vigente del 2026-11-01 al 2026-12-31"))
                .isEqualTo("vigente del 2026-11-01 al 2026-12-31");
        assertThat(OfuscadorRastro.limpiar("WM-0016")).isEqualTo("WM-••16");
        assertThat(OfuscadorRastro.limpiar("llama al 5512345678")).isEqualTo("llama al 5512345678");
    }

    @Test
    void unNumeroDeVeinteDigitosNoSeTrataComoTelefono() {
        assertThat(OfuscadorRastro.sinContacto("12345678901234567890")).isEqualTo("12345678901234567890");
    }

    @Test
    void conservaElCorreoDelEquipoYOcultaElQueSoloLoImita() {
        assertThat(OfuscadorRastro.limpiar("Escalar a soporte@wellmart.example"))
                .isEqualTo("Escalar a soporte@wellmart.example");
        assertThat(OfuscadorRastro.limpiar("ana@wellmart.example.correo.demo"))
                .isEqualTo("correo oculto");
        assertThat(OfuscadorRastro.limpiar("ana.solis@correo.demo"))
                .isEqualTo("correo oculto");
    }

    @Test
    void elFolioYElTelefonoSiguenOcultos() {
        assertThat(OfuscadorRastro.limpiar("Pedido WM-0016"))
                .isEqualTo("Pedido WM-••16");
        assertThat(OfuscadorRastro.limpiar("Llama al +525500010001"))
                .isEqualTo("Llama al teléfono oculto");
    }

    @Test
    void ocultaElTelefonoConEspaciosSinMas() {
        assertThat(OfuscadorRastro.sinContacto("mi teléfono es 55 1234 5678"))
                .isEqualTo("mi teléfono es teléfono oculto");
    }

    @Test
    void ocultaElTelefonoCorridoSinMas() {
        assertThat(OfuscadorRastro.sinContacto("mi teléfono es 5512345678"))
                .isEqualTo("mi teléfono es teléfono oculto");
    }

    @Test
    void ocultaElTelefonoConGuionesSinMas() {
        assertThat(OfuscadorRastro.sinContacto("mi teléfono es 55-1234-5678"))
                .isEqualTo("mi teléfono es teléfono oculto");
    }

    @Test
    void noTocaElFolioWM() {
        assertThat(OfuscadorRastro.sinContacto("WM-0016")).isEqualTo("WM-0016");
    }

    @Test
    void noTocaElPrecioConPunto() {
        assertThat(OfuscadorRastro.sinContacto("602.10 MXN")).isEqualTo("602.10 MXN");
    }

    @Test
    void noTocaElPrecioConComa() {
        assertThat(OfuscadorRastro.sinContacto("1,250.00 MXN")).isEqualTo("1,250.00 MXN");
    }

    @Test
    void noTocaElPlazoEnDias() {
        assertThat(OfuscadorRastro.sinContacto("30 días")).isEqualTo("30 días");
    }

    @Test
    void noTocaLaMarcaDeTiempo() {
        assertThat(OfuscadorRastro.sinContacto("12 dic 2026, 13:16:44"))
                .isEqualTo("12 dic 2026, 13:16:44");
    }

    @Test
    void noTocaElCodigoCE() {
        assertThat(OfuscadorRastro.sinContacto("CE-20261234")).isEqualTo("CE-20261234");
    }

    @Test
    void noTocaLaEtiquetaDePolitica() {
        assertThat(OfuscadorRastro.sinContacto("POL-DEVO-001, sección 2"))
                .isEqualTo("POL-DEVO-001, sección 2");
    }
}
