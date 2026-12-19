package cloud.bigfito.rag.service.pedido;

import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.pedido.PedidoListado;
import cloud.bigfito.rag.model.pedido.PedidoPantalla;
import cloud.bigfito.rag.model.pedido.PedidoResumen;
import cloud.bigfito.rag.repository.pedido.PantallaPedidoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultas transaccionales de pedidos para la pantalla, sin intervención del modelo (RF-32). */
@Service
public class PedidoService {

    private final PantallaPedidoRepository pedidoRepository;

    public PedidoService(PantallaPedidoRepository pedidoRepository) {
        this.pedidoRepository = pedidoRepository;
    }

    @Transactional(readOnly = true)
    public List<PedidoListado> listarDeCliente(long clienteId) {
        return pedidoRepository.listarDeCliente(clienteId);
    }

    @Transactional(readOnly = true)
    public Optional<PedidoPantalla> detalleDeCliente(String folio, long clienteId) {
        Optional<PedidoResumen> resumen = pedidoRepository.resumenDeCliente(folio, clienteId);
        if (resumen.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new PedidoPantalla(
                resumen.get(),
                pedidoRepository.lineasDeCliente(folio, clienteId),
                pedidoRepository.pagosDeCliente(folio, clienteId),
                pedidoRepository.envioDeCliente(folio, clienteId).orElse(null),
                pedidoRepository.devolucionesDeCliente(folio, clienteId)
        ));
    }
}
