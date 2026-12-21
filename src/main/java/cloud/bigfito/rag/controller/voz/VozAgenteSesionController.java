package cloud.bigfito.rag.controller.voz;

import java.util.Map;

import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException;
import cloud.bigfito.rag.service.voz.ElevenLabsNoConfiguradoException;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.servlet.http.HttpSession;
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

    public VozAgenteSesionController(OperadorAutenticadoService operadores, ElevenLabsProperties voz,
                                    ElevenLabsApiClient cliente, RegistroSesionVoz sesiones) {
        this.operadores = operadores;
        this.voz = voz;
        this.cliente = cliente;
        this.sesiones = sesiones;
    }

    @PostMapping("/voz/agente-sesion")
    public ResponseEntity<?> iniciar(HttpSession session) {
        var operador = operadores.obtenerUsernameActual();
        if (operador.isEmpty()) {
            return ResponseEntity.status(401).body(Map.of("error", "unauthorized"));
        }
        if (!voz.habilitado() || !StringUtils.hasText(voz.agentId())) {
            return sinConfiguracion();
        }

        Long clienteId = session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long c ? c : null;
        String conversacionId = session.getAttribute(ConversacionController.CONVERSACION_SESION)
                instanceof String id ? id : null;
        var locale = Mensajes.idioma();
        try {
            String signedUrl = cliente.obtenerSignedUrl(voz.agentId()).signedUrl();
            var sesion = sesiones.emitir(operador.get(), clienteId, conversacionId, locale);
            var variables = new Variables(sesion.sessionToken(), locale.getLanguage(), Boolean.toString(clienteId != null));
            return ResponseEntity.ok(new Inicio(signedUrl, locale.getLanguage(), variables));
        } catch (ElevenLabsNoConfiguradoException ex) {
            return sinConfiguracion();
        } catch (ElevenLabsApiException ex) {
            return ResponseEntity.status(502).body(Map.of("error", "voz_no_disponible"));
        }
    }

    private static ResponseEntity<?> sinConfiguracion() {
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
