package cloud.bigfito.rag.controller.catalogo;

import cloud.bigfito.rag.model.catalogo.CriteriosCatalogo;
import cloud.bigfito.rag.model.catalogo.PresentadorCatalogo;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** Páginas de solo lectura del catálogo de FAQs (RF-59 y RF-60). No llama al modelo de lenguaje. */
@Controller
public class FaqsController {

    private final CatalogoFaqService catalogo;

    public FaqsController(CatalogoFaqService catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping("/faqs")
    public String listar(
            @RequestParam(name = "consulta", required = false) String consulta,
            @RequestParam(name = "tipo", required = false) String tipo,
            @RequestParam(name = "orden", required = false) String orden,
            @RequestParam(name = "direccion", required = false) String direccion,
            @RequestParam(name = "tamano", required = false) String tamano,
            @RequestParam(name = "pagina", required = false) String pagina,
            Model model
    ) {
        CriteriosCatalogo criterios = criterios(consulta, tipo, orden, direccion, tamano, pagina);
        model.addAttribute("vista", PresentadorCatalogo.listado(criterios, catalogo.consultar(criterios)));
        return "faqs";
    }

    @GetMapping("/faqs/{id}")
    public String detalle(
            @PathVariable String id,
            @RequestParam(name = "consulta", required = false) String consulta,
            @RequestParam(name = "tipo", required = false) String tipo,
            @RequestParam(name = "orden", required = false) String orden,
            @RequestParam(name = "direccion", required = false) String direccion,
            @RequestParam(name = "tamano", required = false) String tamano,
            @RequestParam(name = "pagina", required = false) String pagina,
            Model model
    ) {
        CriteriosCatalogo criterios = criterios(consulta, tipo, orden, direccion, tamano, pagina);
        model.addAttribute("vista", PresentadorCatalogo.detalle(criterios, catalogo.leer(id), id));
        return "faq-detalle";
    }

    private static CriteriosCatalogo criterios(
            String consulta, String tipo, String orden, String direccion, String tamano, String pagina
    ) {
        return CriteriosCatalogo.interpretar(consulta, tipo, orden, direccion, tamano, pagina);
    }
}
