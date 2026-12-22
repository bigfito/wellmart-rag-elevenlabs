package cloud.bigfito.rag.controller.voz;

import java.util.Map;

import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException;
import cloud.bigfito.rag.service.voz.ElevenLabsNoConfiguradoException;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Autoriza la llamada desde la sesión web del operador, con el CSRF de la aplicación. */
@RestController
public class VozAgenteSesionController {
    private final OperadorAutenticadoService operadores;
    private final ElevenLabsProperties voz;
    private final ElevenLabsApiClient cliente;
    private final RegistroSesionVoz sesiones;
    private final ObjectProvider<ClienteService> clientes;
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public VozAgenteSesionController(OperadorAutenticadoService operadores, ElevenLabsProperties voz,
                                    ElevenLabsApiClient cliente, RegistroSesionVoz sesiones,
                                    ObjectProvider<ClienteService> clientes) {
        this.operadores = operadores;
        this.voz = voz;
        this.cliente = cliente;
        this.sesiones = sesiones;
        this.clientes = clientes;
    }

    /** Mantiene los constructores existentes y las pruebas de rebanada sin un bean de auditoría. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @PostMapping("/voz/agente-sesion")
    public ResponseEntity<?> iniciar(HttpSession session) {
        var operador = operadores.obtenerUsernameActual();
        if (operador.isEmpty()) {
            auditoria.registrar(EventoAuditoria.VOZ_AGENTE_SESION_RECHAZADA, ResultadoAuditoria.RECHAZADO,
                    Map.of("motivo", "unauthorized"));
            return ResponseEntity.status(401).body(Map.of("error", "unauthorized"));
        }
        if (!(session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long clienteId) || clienteId <= 0) {
            return clienteRequerido();
        }
        var servicio = clientes.getIfAvailable();
        try {
            if (servicio != null && servicio.revalidar(clienteId).isEmpty()) {
                if (clienteId.equals(session.getAttribute(ClienteController.CLIENTE_SESION))) {
                    session.removeAttribute(ClienteController.CLIENTE_SESION);
                    session.removeAttribute(ConversacionController.CONVERSACION_SESION);
                }
                return clienteRequerido();
            }
        } catch (ExcepcionDatosCliente ex) {
            return clienteRequerido();
        }
        if (!clienteId.equals(session.getAttribute(ClienteController.CLIENTE_SESION))) {
            return clienteRequerido();
        }
        if (!voz.habilitado() || !StringUtils.hasText(voz.agentId())) {
            return sinConfiguracion();
        }

        String conversacionId = session.getAttribute(ConversacionController.CONVERSACION_SESION)
                instanceof String id ? id : null;
        var locale = Mensajes.idioma();
        try {
            String signedUrl = cliente.obtenerSignedUrl(voz.agentId()).signedUrl();
            if (!clienteId.equals(session.getAttribute(ClienteController.CLIENTE_SESION))) {
                return clienteRequerido();
            }
            var sesion = sesiones.emitir(operador.get(), clienteId, conversacionId, locale);
            var variables = new Variables(sesion.sessionToken(), locale.getLanguage(), "true");
            auditoria.registrar(EventoAuditoria.VOZ_AGENTE_SESION_INICIADA, ResultadoAuditoria.OK, Map.of(
                    "idioma", locale.getLanguage(), "clienteId", clienteId,
                    "conversacionId", conversacionId == null ? "-" : conversacionId));
            return ResponseEntity.ok(new Inicio(signedUrl, locale.getLanguage(), variables));
        } catch (ElevenLabsNoConfiguradoException ex) {
            return sinConfiguracion();
        } catch (ElevenLabsApiException ex) {
            auditoria.registrar(EventoAuditoria.VOZ_AGENTE_SESION_RECHAZADA, ResultadoAuditoria.ERROR,
                    Map.of("motivo", "voz_no_disponible"));
            return ResponseEntity.status(502).body(Map.of("error", "voz_no_disponible"));
        }
    }

    private ResponseEntity<?> clienteRequerido() {
        auditoria.registrar(EventoAuditoria.VOZ_AGENTE_SESION_RECHAZADA, ResultadoAuditoria.RECHAZADO,
                Map.of("motivo", "cliente_requerido"));
        return ResponseEntity.status(409).body(Map.of("error", "cliente_requerido"));
    }

    private ResponseEntity<?> sinConfiguracion() {
        auditoria.registrar(EventoAuditoria.VOZ_AGENTE_SESION_RECHAZADA, ResultadoAuditoria.ERROR,
                Map.of("motivo", "voz_no_configurada"));
        return ResponseEntity.status(503).body(Map.of("error", "voz_no_configurada"));
    }

    record Variables(@JsonProperty("session_token") String sessionToken, String locale,
                     @JsonProperty("has_customer") String hasCustomer) {
        @Override
        public String toString() {
            return "Variables[sessionToken=***, locale=" + locale + ", hasCustomer=" + hasCustomer + "]";
        }
    }

    record Inicio(String signedUrl, String locale, Variables dynamicVariables) {
        @Override
        public String toString() {
            return "Inicio[signedUrl=***, locale=" + locale + ", dynamicVariables=" + dynamicVariables + "]";
        }
    }
}
