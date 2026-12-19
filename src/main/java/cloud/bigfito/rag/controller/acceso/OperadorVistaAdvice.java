package cloud.bigfito.rag.controller.acceso;

import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Inyecta en el modelo de las vistas autenticadas los datos de presentación del operador
 * ({@code operadorNombre}, {@code operadorUsuario} y {@code operadorIniciales}) para la barra
 * superior {@code fragments/header.html} (RF-24 y RF-29).
 */
@ControllerAdvice
public class OperadorVistaAdvice {

    @ModelAttribute
    public void agregarOperadorAlModelo(Authentication authentication, Model model) {
        OperadorAutenticadoService.extraerVistaDeAutenticacion(authentication)
                .ifPresent(vista -> {
                    model.addAttribute("operadorNombre", vista.displayName());
                    model.addAttribute("operadorUsuario", vista.username());
                    model.addAttribute("operadorIniciales", vista.iniciales());
                });
    }
}
