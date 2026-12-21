package cloud.bigfito.rag.service.copiloto.herramientas;

import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.model.pedido.PedidoClienteLista;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Herramientas de pedidos: el cliente se inyecta desde la sesión, nunca desde el modelo. */
@Component
public class PedidoHerramientas {

    static final String DETALLE_PEDIDO = "detalle_pedido";

    private final CopilotoPedidoRepository repository;
    private final EjecutorHerramientas ejecutor;
    private final ZoneId zonaHoraria;

    public PedidoHerramientas(
            CopilotoPedidoRepository repository,
            EjecutorHerramientas ejecutor,
            ZoneId zonaHoraria
    ) {
        this.repository = repository;
        this.ejecutor = ejecutor;
        this.zonaHoraria = zonaHoraria;
    }

    @Tool(name = DETALLE_PEDIDO, description = "Consulta estado, importes, envío y devoluciones de un pedido propio por folio WM-número.")
    public ResultadoHerramienta detallePedido(
            @ToolParam(description = "Folio del pedido, por ejemplo WM-0010") String folio,
            ToolContext contexto
    ) {
        Long clienteId = ejecutor.clienteId(contexto);
        if (clienteId == null) {
            return ejecutor.pedidoSinCliente(contexto);
        }
        String folioNormalizado = normalizar(folio);
        return ejecutor.ejecutar(contexto, DETALLE_PEDIDO, () -> {
            Optional<PedidoDetalle> pedido = repository.pedidoPorFolio(folioNormalizado, clienteId);
            if (pedido.isEmpty()) {
                return ResultadoHerramienta.noEncontrado();
            }
            String referencia = "pedido:" + pedido.get().numeroOrden();
            ejecutor.registrar(contexto, referencia, pedido.get());
            return ResultadoHerramienta.encontrado(referencia, pedido.get(), zonaHoraria);
        });
    }

    @Tool(name = "pedidos_cliente", description = "Lista todos los pedidos del cliente identificado del más reciente al más antiguo. No acepta un número de cliente como argumento.")
    public ResultadoHerramienta pedidosCliente(ToolContext contexto) {
        Long clienteId = ejecutor.clienteId(contexto);
        if (clienteId == null) {
            return ejecutor.pedidoSinCliente(contexto);
        }
        return ejecutor.ejecutar(contexto, "pedidos_cliente", () -> {
            List<PedidoClienteLista> pedidos = repository.pedidosDeCliente(clienteId);
            pedidos.forEach(pedido -> ejecutor.registrar(
                    contexto, "pedido:" + pedido.numeroOrden(), pedido
            ));
            return ResultadoHerramienta.encontrado(null, pedidos, zonaHoraria);
        });
    }

    private static String normalizar(String folio) {
        return folio == null ? "" : folio.trim().toUpperCase(Locale.ROOT);
    }
}
