package cloud.bigfito.rag.service.copiloto.herramientas;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.pedido.PedidoClienteLista;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PedidoHerramientasTests {

    @Mock
    private CopilotoPedidoRepository repository;

    private PedidoHerramientas herramientas;
    private EjecutorHerramientas ejecutor;
    private RegistroHerramientas registro;

    @BeforeEach
    void preparar() {
        ejecutor = new EjecutorHerramientas(3);
        herramientas = new PedidoHerramientas(repository, ejecutor, ZoneId.of("America/Mexico_City"));
        registro = new RegistroHerramientas();
    }

    @Test
    void pedidoPropioUsaClienteDelContextoYRegistraReferencia() {
        PedidoDetalle pedido = pedido("WM-0010");
        when(repository.pedidoPorFolio("WM-0010", 1)).thenReturn(Optional.of(pedido));
        ToolContext contexto = ejecutor.nuevoContexto(1L, registro);

        ResultadoHerramienta resultado = herramientas.detallePedido("wm-0010", contexto);

        assertThat(resultado.estado()).isEqualTo("ENCONTRADO");
        assertThat(resultado.datos()).isInstanceOf(Map.class);
        assertThat(((Map<?, ?>) resultado.datos()).get("fechaOrden"))
                .isEqualTo("10 dic 2026, 12:00:00 CST (UTC−06:00)");
        assertThat(registro.resultados()).containsKey("pedido:WM-0010");
        verify(repository).pedidoPorFolio("WM-0010", 1);
    }

    @Test
    void consultaGeneralRechazaPedidosSinTocarPostgresql() {
        ToolContext contexto = ejecutor.nuevoContexto(null, registro);

        ResultadoHerramienta detalle = herramientas.detallePedido("WM-0010", contexto);
        ResultadoHerramienta lista = herramientas.pedidosCliente(contexto);

        assertThat(detalle.estado()).isEqualTo("SIN_CLIENTE");
        assertThat(lista.estado()).isEqualTo("SIN_CLIENTE");
        assertThat(detalle.mensaje()).contains("identifica al cliente");
        verifyNoInteractions(repository);
    }

    @Test
    void pedidoAjenoEInexistenteSonNoEncontradosYNoGeneranCita() {
        when(repository.pedidoPorFolio("WM-0004", 1)).thenReturn(Optional.empty());
        ToolContext contexto = ejecutor.nuevoContexto(1L, registro);

        ResultadoHerramienta resultado = herramientas.detallePedido("WM-0004", contexto);

        assertThat(resultado.estado()).isEqualTo("NO_ENCONTRADO");
        assertThat(resultado.datos()).isNull();
        assertThat(registro.resultados()).isEmpty();
    }

    @Test
    void listaRegistraCadaPedidoPeroNuncaExponeElClienteComoArgumento() {
        PedidoClienteLista pedido = new PedidoClienteLista(
                "WM-0010", "enviado", "web", "domicilio", OffsetDateTime.parse("2026-12-10T18:00:00Z"),
                "MXN", new BigDecimal("1250.00")
        );
        when(repository.pedidosDeCliente(1)).thenReturn(List.of(pedido));
        ToolContext contexto = ejecutor.nuevoContexto(1L, registro);

        ResultadoHerramienta resultado = herramientas.pedidosCliente(contexto);

        assertThat(resultado.estado()).isEqualTo("ENCONTRADO");
        assertThat(registro.resultados()).containsOnlyKeys("pedido:WM-0010");
        assertThat(registro.llamadas()).containsExactly("pedidos_cliente");
    }

    private static PedidoDetalle pedido(String folio) {
        return new PedidoDetalle(
                folio, 1L, "enviado", "web", "MX", "MXN", "domicilio",
                OffsetDateTime.parse("2026-12-10T18:00:00Z"), "STORE-1", "Wellmart Centro", "CDMX",
                new BigDecimal("1200.00"), new BigDecimal("0.00"), new BigDecimal("50.00"),
                new BigDecimal("1250.00"), null, "pagado", "Paquetería Demo", "CE-00042",
                null, null, null, 0L, 0L, new BigDecimal("0.00")
        );
    }
}
