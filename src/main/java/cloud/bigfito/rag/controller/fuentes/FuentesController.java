package cloud.bigfito.rag.controller.fuentes;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * La ruta histórica {@code /fuentes} queda en el catálogo de FAQs (RF-58). No busca.
 */
@Controller
public class FuentesController {

    public static final String AVISO_VECTORES =
            Mensajes.es("fuentes.errorVectores");
    public static final String ERROR_BUSQUEDA =
            Mensajes.es("fuentes.error");
    public static final String ERROR_TIPO = Mensajes.es("buscar.tipoInvalido");
    public static final String ERROR_ORDEN = Mensajes.es("buscar.ordenInvalido");

    public FuentesController(BusquedaConocimientoService busqueda, BusquedaProperties propiedades) {
        // Se conservan para no cambiar el contexto de prueba. Esta ruta ya no consulta.
    }

    @GetMapping("/fuentes")
    public String mostrar() {
        return "redirect:/faqs";
    }
}
