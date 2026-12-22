package cloud.bigfito.rag.controller.memoriacliente;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.ResultadoDecisionMemoria;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoriacliente.DecisionMemoriaService;
import jakarta.servlet.http.HttpSession;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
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
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public PropuestaMemoriaController(
            DecisionMemoriaService decisionService,
            OperadorAutenticadoService operadorService,
            ControlConcurrenciaConversacion controlConcurrencia
    ) {
        this.decisionService = decisionService;
        this.operadorService = operadorService;
        this.controlConcurrencia = controlConcurrencia;
    }

    /** Las pruebas {@code @WebMvcTest} no cargan servicios: sin bean se usa una instancia propia. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @PostMapping("/memoria-cliente/decision")
    public String decidir(
            @RequestParam(name = "turnId", required = false) String turnId,
            @RequestParam(name = "decision", required = false) String decisionTexto,
            HttpSession session,
            RedirectAttributes redireccion
    ) {
        String conversacionId = session.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION) instanceof String id ? id : null;
        Long clienteId = session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long c ? c : null;
        Optional<DecisionMemoria> decision = DecisionMemoria.desdeCodigo(decisionTexto);
        if (decision.isEmpty()) {
            // Sin una decisión reconocible no se guarda nada: se anota como descarte rechazado.
            auditar(DecisionMemoria.DESCARTADA, ResultadoAuditoria.RECHAZADO, clienteId, conversacionId, null, "decision_no_valida");
            redireccion.addFlashAttribute(ERROR_MEMORIA, Mensajes.texto("memoria.elegir"));
            return "redirect:/home";
        }
        String operador = operadorService.obtenerUsernameActual()
                .orElseThrow(() -> new IllegalStateException("No existe un operador autenticado en la sesión."));

        if (conversacionId != null && !controlConcurrencia.intentarAdquirir(conversacionId)) {
            auditar(decision.get(), ResultadoAuditoria.RECHAZADO, clienteId, conversacionId, null, "turno_en_curso");
            redireccion.addFlashAttribute(ERROR_MEMORIA, ExcepcionMemoriaCliente.Codigo.TURNO_EN_CURSO.mensajeOperador());
            return "redirect:/home";
        }
        try {
            ResultadoDecisionMemoria resultado = decisionService.decidir(
                    conversacionId, operador, clienteId, turnId, decision.get());
            // Repetir la petición no cambia la memoria, así que no cuenta como otra decisión.
            auditar(decision.get(), resultado.yaEstabaDecidida() ? ResultadoAuditoria.RECHAZADO : ResultadoAuditoria.OK,
                    clienteId, conversacionId, claveDe(resultado), resultado.yaEstabaDecidida() ? "propuesta_ya_decidida" : null);
            redireccion.addFlashAttribute(AVISO_MEMORIA, resultado.mensajeOperador());
        } catch (ExcepcionMemoriaCliente ex) {
            log.warn("Decisión de memoria rechazada ({}): {}", ex.codigo(), ex.getMessage());
            auditar(decision.get(), ex.codigo() == ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE
                            ? ResultadoAuditoria.ERROR : ResultadoAuditoria.RECHAZADO,
                    clienteId, conversacionId, null, ex.codigo().name().toLowerCase(Locale.ROOT));
            redireccion.addFlashAttribute(ERROR_MEMORIA, ex.mensajeOperador());
        } catch (org.springframework.dao.DataAccessException | com.mongodb.MongoException ex) {
            log.error("No se pudo decidir la memoria: {}", ex.getClass().getSimpleName());
            auditar(decision.get(), ResultadoAuditoria.ERROR, clienteId, conversacionId, null, "datos_no_disponibles");
            redireccion.addFlashAttribute(ERROR_MEMORIA,
                    Mensajes.texto("chat.errorBusqueda"));
        } finally {
            if (conversacionId != null) {
                controlConcurrencia.liberar(conversacionId);
            }
        }
        redireccion.addFlashAttribute("enfocarUltimoTurno", Boolean.TRUE);
        return "redirect:/home";
    }

    private void auditar(DecisionMemoria decision, ResultadoAuditoria resultado, @Nullable Long clienteId,
                         @Nullable String conversacionId, @Nullable String clave, @Nullable String motivo) {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put("clienteId", clienteId);
        atributos.put("conversacionId", conversacionId);
        atributos.put("clave", clave);
        if (motivo != null) {
            atributos.put("motivo", motivo);
        }
        auditoria.registrar(decision == DecisionMemoria.APROBADA
                ? EventoAuditoria.MEMORIA_APROBADA : EventoAuditoria.MEMORIA_DESCARTADA, resultado, atributos);
    }

    /** El resultado trae la frase, que no se registra. Como es una frase fija, basta para saber su clave. */
    private static @Nullable String claveDe(ResultadoDecisionMemoria resultado) {
        return Arrays.stream(ClaveMemoria.values())
                .filter(clave -> clave.admiteFrase(resultado.contenido()))
                .map(ClaveMemoria::codigo)
                .findFirst().orElse(null);
    }
}
