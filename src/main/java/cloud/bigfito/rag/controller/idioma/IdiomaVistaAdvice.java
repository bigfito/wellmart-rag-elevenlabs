package cloud.bigfito.rag.controller.idioma;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Publica la ruta actual para que el selector de idioma regrese a la misma vista tras el PRG. */
@ControllerAdvice
public class IdiomaVistaAdvice {

    @ModelAttribute("rutaRetornoIdioma")
    public String rutaRetornoIdioma(HttpServletRequest request) {
        String consulta = request.getQueryString();
        return request.getRequestURI() + (consulta == null || consulta.isBlank() ? "" : "?" + consulta);
    }
}
