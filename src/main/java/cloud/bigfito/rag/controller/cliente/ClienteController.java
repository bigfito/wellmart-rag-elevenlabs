package cloud.bigfito.rag.controller.cliente;

import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.TipoCriterioCliente;
import cloud.bigfito.rag.model.memoriacliente.CierrePendiente;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Acciones POST de identificación y cambio del cliente activo (RF-25). */
@Controller
public class ClienteController {

    public static final String CLIENTE_SESION = "wellmart.clienteId";
    public static final String CONVERSACION_FINALIZADA_SESION = "wellmart.conversacionFinalizadaId";
    public static final String ERROR_SELECCION =
            Mensajes.es("cliente.errorSeleccion");

    private final ClienteService clienteService;

    public ClienteController(ClienteService clienteService) {
        this.clienteService = clienteService;
    }

    @PostMapping("/clientes/identificar")
    public String identificar(
            @RequestParam(name = "campo", required = false) String campo,
            @RequestParam(name = "criterio", required = false) String criterio,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        ResultadoIdentificacionCliente resultado = clienteService.identificar(campo, criterio);
        if (resultado.estado() == EstadoIdentificacionCliente.ERROR) {
            conservarBusqueda(redirectAttributes, campo, criterio);
            redirectAttributes.addFlashAttribute("resultadoIdentificacion", resultado);
            return "redirect:/home";
        }
        reiniciarContextoClienteYConversacion(session);
        if (resultado.esUnico()) {
            session.setAttribute(CLIENTE_SESION, resultado.unico().clienteId());
        } else {
            redirectAttributes.addFlashAttribute("resultadoIdentificacion", resultado);
            conservarBusqueda(redirectAttributes, campo, criterio);
        }
        return "redirect:/home";
    }

    @PostMapping("/clientes/seleccionar")
    public String seleccionar(
            @RequestParam(name = "clienteId", required = false) String clienteId,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Long numero = numeroValido(clienteId);
        if (numero == null) {
            reiniciarContextoClienteYConversacion(session);
            redirectAttributes.addFlashAttribute("errorIdentificacion", Mensajes.texto("cliente.errorSeleccion"));
            return "redirect:/home";
        }
        try {
            Optional<ClientePerfil> cliente = clienteService.revalidar(numero);
            reiniciarContextoClienteYConversacion(session);
            if (cliente.isPresent()) {
                session.setAttribute(CLIENTE_SESION, cliente.get().clienteId());
            } else {
                redirectAttributes.addFlashAttribute("errorIdentificacion", Mensajes.texto("cliente.errorSeleccion"));
            }
        } catch (ExcepcionDatosCliente ex) {
            redirectAttributes.addFlashAttribute("errorIdentificacion", Mensajes.texto("cliente.errorSeleccion"));
        }
        return "redirect:/home";
    }

    @PostMapping("/clientes/cambiar")
    public String cambiar(HttpSession session) {
        reiniciarContextoClienteYConversacion(session);
        return "redirect:/home";
    }

    @PostMapping("/clientes/quitar")
    public String quitar(HttpSession session) {
        reiniciarContextoClienteYConversacion(session);
        return "redirect:/home";
    }

    private static void reiniciarContextoClienteYConversacion(HttpSession session) {
        session.removeAttribute(CLIENTE_SESION);
        session.removeAttribute(ConversacionMemoriaService.CONVERSACION_SESION);
        session.removeAttribute(CONVERSACION_FINALIZADA_SESION);
        session.removeAttribute(CierrePendiente.ATRIBUTO_SESION);
    }

    private static void conservarBusqueda(
            RedirectAttributes redirectAttributes, String campo, String criterio) {
        redirectAttributes.addFlashAttribute("campoCliente", campoParaVista(campo));
        redirectAttributes.addFlashAttribute("criterioCliente", criterio == null ? "" : criterio.trim());
    }

    private static String campoParaVista(String campo) {
        try {
            return TipoCriterioCliente.desde(campo).campo();
        } catch (IllegalArgumentException ex) {
            return TipoCriterioCliente.NOMBRE.campo();
        }
    }

    private static Long numeroValido(String valor) {
        try {
            long numero = Long.parseLong(valor == null ? "" : valor);
            return numero > 0 ? numero : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
