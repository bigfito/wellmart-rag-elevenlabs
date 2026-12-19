package cloud.bigfito.rag.controller.fuentes;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * La ruta histórica {@code /fuentes} queda en el catálogo de FAQs (RF-58). No busca.
 */
@Controller
public class FuentesController {

    public static final String AVISO_VECTORES =
            "No pude usar la búsqueda de vectores. La búsqueda de texto sigue disponible. No cambié el tipo que elegiste.";
    public static final String ERROR_BUSQUEDA =
            "No pudimos consultar las fuentes en este momento. Inténtalo de nuevo.";
    public static final String ERROR_TIPO = "Ese tipo de búsqueda no existe.";
    public static final String ERROR_ORDEN = "Ese orden no existe.";

    public FuentesController(BusquedaConocimientoService busqueda, BusquedaProperties propiedades) {
        // Se conservan para no cambiar el contexto de prueba. Esta ruta ya no consulta.
    }

    @GetMapping("/fuentes")
    public String mostrar() {
        return "redirect:/faqs";
    }
}
