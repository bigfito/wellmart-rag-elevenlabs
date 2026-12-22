package cloud.bigfito.rag.controller.catalogo;

import java.util.Map;

import cloud.bigfito.rag.model.catalogo.CriteriosCatalogo;
import cloud.bigfito.rag.model.catalogo.LecturaFaq;
import cloud.bigfito.rag.model.catalogo.PresentadorCatalogo;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** Páginas de solo lectura del catálogo de FAQs (RF-59 y RF-60). No llama al modelo de lenguaje. */
@Controller
public class FaqsController {

    private final CatalogoFaqService catalogo;
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public FaqsController(CatalogoFaqService catalogo) {
        this.catalogo = catalogo;
    }

    /** Mantiene los constructores existentes y las pruebas de rebanada sin un bean de auditoría. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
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
        ResultadoCatalogo resultado = catalogo.consultar(criterios);
        int cantidad = resultado.catalogo() != null ? resultado.catalogo().filas().size()
                : resultado.busqueda() != null ? resultado.busqueda().size() : 0;
        auditoria.registrar(EventoAuditoria.CATALOGO_FAQ_CONSULTADO,
                resultado.fallo() == null ? ResultadoAuditoria.OK : ResultadoAuditoria.ERROR, Map.of(
                        "accion", criterios.buscando() ? "buscar" : "listar",
                        "pagina", criterios.pagina(), "cantidad", cantidad));
        model.addAttribute("vista", PresentadorCatalogo.listado(criterios, resultado));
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
        LecturaFaq lectura = catalogo.leer(id);
        ResultadoAuditoria resultado = lectura instanceof LecturaFaq.Ok ? ResultadoAuditoria.OK
                : lectura instanceof LecturaFaq.Fallo ? ResultadoAuditoria.ERROR : ResultadoAuditoria.RECHAZADO;
        auditoria.registrar(EventoAuditoria.CATALOGO_FAQ_CONSULTADO, resultado,
                Map.of("accion", "detalle", "faqId", id));
        model.addAttribute("vista", PresentadorCatalogo.detalle(criterios, lectura, id));
        return "faq-detalle";
    }

    private static CriteriosCatalogo criterios(
            String consulta, String tipo, String orden, String direccion, String tamano, String pagina
    ) {
        return CriteriosCatalogo.interpretar(consulta, tipo, orden, direccion, tamano, pagina);
    }
}
