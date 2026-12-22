package cloud.bigfito.rag.controller.cliente;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.TipoCriterioCliente;
import cloud.bigfito.rag.model.memoriacliente.CierrePendiente;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import jakarta.servlet.http.HttpSession;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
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
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public ClienteController(ClienteService clienteService) {
        this.clienteService = clienteService;
    }

    /** Las pruebas {@code @WebMvcTest} no cargan servicios: sin bean se usa una instancia propia. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @PostMapping("/clientes/identificar")
    public String identificar(
            @RequestParam(name = "campo", required = false) String campo,
            @RequestParam(name = "criterio", required = false) String criterio,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        ResultadoIdentificacionCliente resultado = clienteService.identificar(campo, criterio);
        String campoAuditado = campoParaAuditoria(campo);
        auditoria.registrar(EventoAuditoria.CLIENTE_BUSCADO,
                resultado.estado() == EstadoIdentificacionCliente.ERROR ? ResultadoAuditoria.ERROR : ResultadoAuditoria.OK,
                Map.of("campo", campoAuditado, "estado", resultado.estado(), "resultados", resultado.coincidencias().size()));
        if (resultado.estado() == EstadoIdentificacionCliente.ERROR) {
            conservarBusqueda(redirectAttributes, campo, criterio);
            redirectAttributes.addFlashAttribute("resultadoIdentificacion", resultado);
            return "redirect:/home";
        }
        reiniciarContextoClienteYConversacion(session);
        if (resultado.esUnico()) {
            Long clienteId = resultado.unico().clienteId();
            session.setAttribute(CLIENTE_SESION, clienteId);
            auditar(EventoAuditoria.CLIENTE_IDENTIFICADO, ResultadoAuditoria.OK, clienteId, null, "campo", campoAuditado);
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
            auditar(EventoAuditoria.CLIENTE_SELECCIONADO, ResultadoAuditoria.RECHAZADO, null, null, "motivo", "cliente_no_valido");
            redirectAttributes.addFlashAttribute("errorIdentificacion", Mensajes.texto("cliente.errorSeleccion"));
            return "redirect:/home";
        }
        try {
            Optional<ClientePerfil> cliente = clienteService.revalidar(numero);
            reiniciarContextoClienteYConversacion(session);
            if (cliente.isPresent()) {
                session.setAttribute(CLIENTE_SESION, cliente.get().clienteId());
                auditar(EventoAuditoria.CLIENTE_SELECCIONADO, ResultadoAuditoria.OK, cliente.get().clienteId(), null, null, null);
            } else {
                auditar(EventoAuditoria.CLIENTE_SELECCIONADO, ResultadoAuditoria.RECHAZADO, numero, null,
                        "motivo", "cliente_no_encontrado");
                redirectAttributes.addFlashAttribute("errorIdentificacion", Mensajes.texto("cliente.errorSeleccion"));
            }
        } catch (ExcepcionDatosCliente ex) {
            auditar(EventoAuditoria.CLIENTE_SELECCIONADO, ResultadoAuditoria.ERROR, numero, conversacionDeSesion(session),
                    "motivo", "datos_no_disponibles");
            redirectAttributes.addFlashAttribute("errorIdentificacion", Mensajes.texto("cliente.errorSeleccion"));
        }
        return "redirect:/home";
    }

    @PostMapping("/clientes/cambiar")
    public String cambiar(HttpSession session) {
        soltarCliente(session, EventoAuditoria.CLIENTE_CAMBIADO);
        return "redirect:/home";
    }

    @PostMapping("/clientes/quitar")
    public String quitar(HttpSession session) {
        soltarCliente(session, EventoAuditoria.CLIENTE_QUITADO);
        return "redirect:/home";
    }

    /** El evento conserva el cliente y la conversación que se dejan, que ya no estarán en la sesión. */
    private void soltarCliente(HttpSession session, EventoAuditoria evento) {
        Long clientePrevio = session.getAttribute(CLIENTE_SESION) instanceof Long id ? id : null;
        String conversacionPrevia = conversacionDeSesion(session);
        reiniciarContextoClienteYConversacion(session);
        auditar(evento, ResultadoAuditoria.OK, clientePrevio, conversacionPrevia, null, null);
    }

    /** Cliente y conversación se indican siempre, también vacíos: la acción acaba de cambiarlos. */
    private void auditar(EventoAuditoria evento, ResultadoAuditoria resultado, @Nullable Long clienteId,
                         @Nullable String conversacionId, @Nullable String clave, @Nullable String valor) {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put("clienteId", clienteId);
        atributos.put("conversacionId", conversacionId);
        if (clave != null) {
            atributos.put(clave, valor);
        }
        auditoria.registrar(evento, resultado, atributos);
    }

    private static @Nullable String conversacionDeSesion(HttpSession session) {
        try {
            return session.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION) instanceof String id ? id : null;
        } catch (IllegalStateException ex) {
            // Otra petición cerró la sesión a la vez: el evento se registra sin este dato.
            return null;
        }
    }

    /** El campo llega del navegador: solo se registra si es uno de los conocidos. */
    private static String campoParaAuditoria(@Nullable String campo) {
        try {
            return TipoCriterioCliente.desde(campo).campo();
        } catch (IllegalArgumentException ex) {
            return "no_valido";
        }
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
