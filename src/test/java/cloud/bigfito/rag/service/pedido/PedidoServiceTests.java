package cloud.bigfito.rag.service.pedido;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.pedido.PedidoListado;
import cloud.bigfito.rag.model.pedido.PedidoPantalla;
import cloud.bigfito.rag.model.pedido.PedidoResumen;
import cloud.bigfito.rag.repository.pedido.PantallaPedidoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PedidoServiceTests {

    @Mock
    private PantallaPedidoRepository repository;

    @InjectMocks
    private PedidoService service;

    @Test
    void listaPedidosDelClienteValidado() {
        PedidoListado pedido = new PedidoListado(
                "WM-0010", "enviado", "web", "domicilio", OffsetDateTime.parse("2026-12-10T18:00:00Z"),
                "MXN", new BigDecimal("1250.00"), 0L, 0L
        );
        when(repository.listarDeCliente(1)).thenReturn(List.of(pedido));

        assertThat(service.listarDeCliente(1)).containsExactly(pedido);
        verify(repository).listarDeCliente(1);
    }

    @Test
    void agregaElDetalleSoloDespuesDeConfirmarPropiedad() {
        PedidoResumen resumen = org.mockito.Mockito.mock(PedidoResumen.class);
        when(repository.resumenDeCliente("WM-0010", 1)).thenReturn(Optional.of(resumen));
        when(repository.lineasDeCliente("WM-0010", 1)).thenReturn(List.of());
        when(repository.pagosDeCliente("WM-0010", 1)).thenReturn(List.of());
        when(repository.envioDeCliente("WM-0010", 1)).thenReturn(Optional.empty());
        when(repository.devolucionesDeCliente("WM-0010", 1)).thenReturn(List.of());

        Optional<PedidoPantalla> detalle = service.detalleDeCliente("WM-0010", 1);

        assertThat(detalle).isPresent();
        assertThat(detalle.get().resumen()).isSameAs(resumen);
        verify(repository).lineasDeCliente("WM-0010", 1);
        verify(repository).pagosDeCliente("WM-0010", 1);
        verify(repository).envioDeCliente("WM-0010", 1);
        verify(repository).devolucionesDeCliente("WM-0010", 1);
    }

    @Test
    void pedidoAjenoOInexistenteNoConsultaSusComponentes() {
        when(repository.resumenDeCliente("WM-0004", 1)).thenReturn(Optional.empty());

        assertThat(service.detalleDeCliente("WM-0004", 1)).isEmpty();

        verify(repository).resumenDeCliente("WM-0004", 1);
        verifyNoMoreInteractions(repository);
    }
}
