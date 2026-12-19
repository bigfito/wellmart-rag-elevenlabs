package cloud.bigfito.rag.model.memoriacliente;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pruebas de la validación del número de cliente antes de consultar {@code customer_memory}
 * (RF-44 y auditoría MDB-06).
 */
class IdentificadorClienteTests {

    @Test
    void devuelveElMismoNumeroParaUnoYElMaximoLong() {
        assertThat(IdentificadorCliente.validar(1L)).isEqualTo(1L);
        assertThat(IdentificadorCliente.validar(Long.MAX_VALUE)).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void nuloCeroYNegativosLanzanClienteInvalido() {
        for (Long invalido : new Long[] {null, 0L, -1L, Long.MIN_VALUE}) {
            assertThatThrownBy(() -> IdentificadorCliente.validar(invalido))
                    .isInstanceOf(ExcepcionMemoriaCliente.class)
                    .extracting(ex -> ((ExcepcionMemoriaCliente) ex).codigo())
                    .isEqualTo(ExcepcionMemoriaCliente.Codigo.CLIENTE_INVALIDO);
        }
    }

    @Test
    void elMensajeDistingueNuloDeNoPositivo() {
        assertThatThrownBy(() -> IdentificadorCliente.validar(null))
                .isInstanceOf(ExcepcionMemoriaCliente.class)
                .hasMessageContaining("vacío");
        assertThatThrownBy(() -> IdentificadorCliente.validar(0L))
                .isInstanceOf(ExcepcionMemoriaCliente.class)
                .hasMessageContaining("mayor que cero");
    }
}
