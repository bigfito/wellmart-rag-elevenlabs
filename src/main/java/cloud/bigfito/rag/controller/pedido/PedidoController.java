package cloud.bigfito.rag.controller.pedido;

import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Lista y detalle de pedidos del cliente validado en sesión (RF-32). */
@Controller
public class PedidoController {

    public static final String SIN_CLIENTE =
            Mensajes.es("pedidos.identificar");
    public static final String PEDIDO_NO_ENCONTRADO =
            Mensajes.es("pedidos.ausente");
    public static final String ERROR_PEDIDOS =
            Mensajes.es("pedidos.error");

    private static final Logger log = LoggerFactory.getLogger(PedidoController.class);

    private final ClienteService clienteService;
    private final PedidoService pedidoService;
    private final PresentadorEstados presentadorEstados;
    private final ZoneId zonaHoraria;
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public PedidoController(
            ClienteService clienteService,
            PedidoService pedidoService,
            PresentadorEstados presentadorEstados,
            ZoneId zonaHoraria
    ) {
        this.clienteService = clienteService;
        this.pedidoService = pedidoService;
        this.presentadorEstados = presentadorEstados;
        this.zonaHoraria = zonaHoraria;
    }

    /** Mantiene los constructores existentes y las pruebas de rebanada sin un bean de auditoría. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @GetMapping("/pedidos")
    public String listar(Model model, HttpSession session) {
        prepararZona(model);
        Optional<ClientePerfil> cliente = clienteDeSesion(session, model);
        if (cliente.isEmpty()) {
            if (!model.containsAttribute("errorPedidos")) {
                model.addAttribute("avisoSinCliente", Mensajes.texto("pedidos.identificar"));
            }
            auditarSinCliente(EventoAuditoria.PEDIDOS_LISTADOS, model);
            return "pedidos";
        }

        model.addAttribute("clienteSeleccionado", cliente.get());
        long clienteId = cliente.get().clienteId();
        try {
            var pedidos = pedidoService.listarDeCliente(clienteId);
            model.addAttribute("pedidos", pedidos);
            auditoria.registrar(EventoAuditoria.PEDIDOS_LISTADOS, ResultadoAuditoria.OK,
                    Map.of("clienteId", clienteId, "cantidad", pedidos.size()));
        } catch (DataAccessException ex) {
            registrarFallo("lista", ex);
            auditoria.registrar(EventoAuditoria.PEDIDOS_LISTADOS, ResultadoAuditoria.ERROR,
                    Map.of("clienteId", clienteId, "motivo", "pedidos_no_disponibles"));
            model.addAttribute("errorPedidos", Mensajes.texto("pedidos.error"));
        }
        return "pedidos";
    }

    @GetMapping("/pedidos/{folio}")
    public String detalle(@PathVariable String folio, Model model, HttpSession session) {
        prepararZona(model);
        Optional<ClientePerfil> cliente = clienteDeSesion(session, model);
        if (cliente.isEmpty()) {
            if (!model.containsAttribute("errorPedidos")) {
                model.addAttribute("avisoSinCliente", Mensajes.texto("pedidos.identificar"));
            }
            auditarSinCliente(EventoAuditoria.PEDIDO_DETALLE_CONSULTADO, model);
            return "pedidos";
        }

        model.addAttribute("clienteSeleccionado", cliente.get());
        long clienteId = cliente.get().clienteId();
        String folioNormalizado = folio.toUpperCase(Locale.ROOT);
        model.addAttribute("folioSolicitado", folioNormalizado);
        try {
            var detalle = pedidoService.detalleDeCliente(folioNormalizado, clienteId);
            if (detalle.isPresent()) {
                model.addAttribute("pedidoDetalle", detalle.get());
                auditoria.registrar(EventoAuditoria.PEDIDO_DETALLE_CONSULTADO, ResultadoAuditoria.OK,
                        Map.of("folio", folioNormalizado, "clienteId", clienteId));
            } else {
                model.addAttribute("pedidoNoEncontrado", Mensajes.texto("pedidos.ausente"));
                auditoria.registrar(EventoAuditoria.PEDIDO_DETALLE_CONSULTADO, ResultadoAuditoria.RECHAZADO,
                        Map.of("folio", folioNormalizado, "clienteId", clienteId,
                                "motivo", "pedido_no_encontrado"));
            }
        } catch (DataAccessException ex) {
            registrarFallo("detalle", ex);
            auditoria.registrar(EventoAuditoria.PEDIDO_DETALLE_CONSULTADO, ResultadoAuditoria.ERROR,
                    Map.of("folio", folioNormalizado, "clienteId", clienteId,
                            "motivo", "pedidos_no_disponibles"));
            model.addAttribute("errorPedidos", Mensajes.texto("pedidos.error"));
        }
        return "pedidos";
    }

    private Optional<ClientePerfil> clienteDeSesion(HttpSession session, Model model) {
        if (!(session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long clienteId)) {
            return Optional.empty();
        }
        try {
            Optional<ClientePerfil> cliente = clienteService.revalidar(clienteId);
            if (cliente.isEmpty()) {
                session.removeAttribute(ClienteController.CLIENTE_SESION);
            }
            return cliente;
        } catch (ExcepcionDatosCliente ex) {
            model.addAttribute("errorPedidos", Mensajes.texto("pedidos.error"));
            return Optional.empty();
        }
    }

    private void prepararZona(Model model) {
        model.addAttribute("presentador", presentadorEstados);
        model.addAttribute("zonaHoraria", zonaHoraria);
    }

    private void auditarSinCliente(EventoAuditoria evento, Model model) {
        boolean fallo = model.containsAttribute("errorPedidos");
        auditoria.registrar(evento, fallo ? ResultadoAuditoria.ERROR : ResultadoAuditoria.RECHAZADO,
                Map.of("motivo", fallo ? "cliente_no_disponible" : "cliente_requerido"));
    }

    private static void registrarFallo(String consulta, DataAccessException ex) {
        log.error("Fallo controlado al consultar {} de pedidos: {}", consulta, ex.getMessage());
    }
}
