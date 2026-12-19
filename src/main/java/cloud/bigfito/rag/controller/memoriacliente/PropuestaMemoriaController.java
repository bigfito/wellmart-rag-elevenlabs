package cloud.bigfito.rag.controller.memoriacliente;

import java.util.Optional;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.ResultadoDecisionMemoria;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoriacliente.DecisionMemoriaService;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Recibe la decisión del operador sobre una propuesta de memoria (RF-04 y RF-44).
 * <p>
 * El navegador envía solo el turno y la decisión, por POST con CSRF. La conversación y el
 * cliente salen de la sesión del servidor y el contenido de la propuesta se lee de MongoDB.
 * Después de decidir, vuelve a la conversación (POST, redirección y GET).
 */
@Controller
public class PropuestaMemoriaController {

    public static final String AVISO_MEMORIA = "avisoMemoria";
    public static final String ERROR_MEMORIA = "errorMemoria";

    private static final Logger log = LoggerFactory.getLogger(PropuestaMemoriaController.class);

    private final DecisionMemoriaService decisionService;
    private final OperadorAutenticadoService operadorService;
    private final ControlConcurrenciaConversacion controlConcurrencia;

    public PropuestaMemoriaController(
            DecisionMemoriaService decisionService,
            OperadorAutenticadoService operadorService,
            ControlConcurrenciaConversacion controlConcurrencia
    ) {
        this.decisionService = decisionService;
        this.operadorService = operadorService;
        this.controlConcurrencia = controlConcurrencia;
    }

    @PostMapping("/memoria-cliente/decision")
    public String decidir(
            @RequestParam(name = "turnId", required = false) String turnId,
            @RequestParam(name = "decision", required = false) String decisionTexto,
            HttpSession session,
            RedirectAttributes redireccion
    ) {
        Optional<DecisionMemoria> decision = DecisionMemoria.desdeCodigo(decisionTexto);
        if (decision.isEmpty()) {
            redireccion.addFlashAttribute(ERROR_MEMORIA, "Elige aprobar o descartar la propuesta.");
            return "redirect:/home";
        }
        String operador = operadorService.obtenerUsernameActual()
                .orElseThrow(() -> new IllegalStateException("No existe un operador autenticado en la sesión."));
        String conversacionId = session.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION) instanceof String id ? id : null;
        Long clienteId = session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long c ? c : null;

        if (conversacionId != null && !controlConcurrencia.intentarAdquirir(conversacionId)) {
            redireccion.addFlashAttribute(ERROR_MEMORIA, ExcepcionMemoriaCliente.Codigo.TURNO_EN_CURSO.mensajeOperador());
            return "redirect:/home";
        }
        try {
            ResultadoDecisionMemoria resultado = decisionService.decidir(
                    conversacionId, operador, clienteId, turnId, decision.get());
            redireccion.addFlashAttribute(AVISO_MEMORIA, resultado.mensajeOperador());
        } catch (ExcepcionMemoriaCliente ex) {
            log.warn("Decisión de memoria rechazada ({}): {}", ex.codigo(), ex.getMessage());
            redireccion.addFlashAttribute(ERROR_MEMORIA, ex.mensajeOperador());
        } catch (org.springframework.dao.DataAccessException | com.mongodb.MongoException ex) {
            log.error("No se pudo decidir la memoria: {}", ex.getClass().getSimpleName());
            redireccion.addFlashAttribute(ERROR_MEMORIA,
                    "No pudimos consultar la base de conocimiento en este momento. Tu consulta se conservó; inténtalo de nuevo.");
        } finally {
            if (conversacionId != null) {
                controlConcurrencia.liberar(conversacionId);
            }
        }
        redireccion.addFlashAttribute("enfocarUltimoTurno", Boolean.TRUE);
        return "redirect:/home";
    }
}
