package cloud.bigfito.rag.controller.acceso;

import java.time.Year;
import java.time.ZoneId;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Controlador MVC de la pantalla de inicio de sesión de operadores ({@code GET /login}, RF-29).
 * <p>
 * Resuelve en el servidor los estados de acceso ({@code error}, {@code locked}, {@code logout},
 * {@code expired} e {@code incomplete}) para que la plantilla Thymeleaf no dependa de evaluar
 * parámetros HTTP crudos en atributos restringidos.
 */
@Controller
public class LoginController {

    private static final ZoneId ZONA_RESPALDO = ZoneId.of("America/Mexico_City");

    private final ZoneId zonaHoraria;

    public LoginController(ObjectProvider<ZoneId> wellmartZoneIdProvider) {
        this.zonaHoraria = wellmartZoneIdProvider.getIfAvailable(() -> ZONA_RESPALDO);
    }

    @GetMapping("/login")
    public String mostrarLogin(HttpServletRequest request, Model model) {
        boolean bloqueado = request.getParameter("locked") != null;
        boolean error = !bloqueado && request.getParameter("error") != null;
        boolean cerrada = request.getParameter("logout") != null;
        boolean expirada = request.getParameter("expired") != null;
        boolean incompleto = request.getParameter("incomplete") != null;

        model.addAttribute("anioActual", Year.now(zonaHoraria).getValue());
        model.addAttribute("estadoBloqueado", bloqueado);
        model.addAttribute("estadoError", error);
        model.addAttribute("estadoCerrada", cerrada);
        model.addAttribute("estadoExpirada", expirada);
        model.addAttribute("estadoIncompleto", incompleto);
        return "login";
    }
}
