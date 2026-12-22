package cloud.bigfito.rag.controller.catalogo;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.catalogo.CriteriosPolitica;
import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.DocumentoPolitica;
import cloud.bigfito.rag.model.catalogo.FilaPolitica;
import cloud.bigfito.rag.model.catalogo.IdentificadorPolitica;
import cloud.bigfito.rag.model.catalogo.OrdenPolitica;
import cloud.bigfito.rag.model.catalogo.SeccionPolitica;
import cloud.bigfito.rag.model.catalogo.TextosFaq;
import cloud.bigfito.rag.model.catalogo.TextosPolitica;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService.Hit;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService.Lectura;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService.Resultado;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
public class PoliticasController {

    public record Fila(String id, String nombre, String href, String seccionHref, String categoria, String subcategoria,
                       String tipo, String autoridad, String canal, String desde, String hasta, String lugar,
                       String fragmento, String origen, String secciones, String tamano, String estado, String estadoClase,
                       String version, String seccionEtiqueta) {}
    public record Vista(CriteriosPolitica criterios, String resumen, String avisoTitulo, String avisoTexto, String avisoClase,
                        String avisoEnlace, String avisoEnlaceTexto, boolean tabla, boolean lugar, List<Fila> filas,
                        String paginacion, Integer anterior, Integer siguiente, List<Numero> numeros, String hrefVolver) {}
    public record Numero(int numero, String href) {}
    public record Dato(String etiqueta, String valor, String href) {}
    public record Detalle(CriteriosPolitica criterios, String hrefVolver, boolean encontrado, String titulo, String aviso,
                          String id, String estado, String estadoClase, List<SeccionPolitica> secciones,
                          List<Dato> relacionadas, List<Dato> faqs, List<Dato> ficha, boolean reintentar) {}

    private final CatalogoPoliticaService catalogo;
    private final Clock reloj;
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public PoliticasController(CatalogoPoliticaService catalogo, Clock reloj) {
        this.catalogo = catalogo;
        this.reloj = reloj;
    }

    /** Mantiene los constructores existentes y las pruebas de rebanada sin un bean de auditoría. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @GetMapping("/politicas")
    public String listar(
            @RequestParam(name = "consulta", required = false) String consulta,
            @RequestParam(name = "tipo", required = false) String tipo,
            @RequestParam(name = "orden", required = false) String orden,
            @RequestParam(name = "direccion", required = false) String direccion,
            @RequestParam(name = "tamano", required = false) String tamano,
            @RequestParam(name = "pagina", required = false) String pagina,
            Model model
    ) {
        CriteriosPolitica criterios = CriteriosPolitica.interpretar(consulta, tipo, orden, direccion, tamano, pagina);
        Resultado resultado = catalogo.consultar(criterios);
        int cantidad = resultado.catalogo() != null ? resultado.catalogo().filas().size()
                : resultado.busqueda() != null ? resultado.busqueda().size() : 0;
        auditoria.registrar(EventoAuditoria.CATALOGO_POLITICA_CONSULTADA,
                resultado.fallo() == null ? ResultadoAuditoria.OK : ResultadoAuditoria.ERROR, Map.of(
                        "accion", criterios.buscando() ? "buscar" : "listar",
                        "pagina", criterios.pagina(), "cantidad", cantidad));
        model.addAttribute("vista", vista(criterios, resultado));
        return "politicas";
    }

    @GetMapping("/politicas/{id}")
    public String detalle(@PathVariable String id,
                          @RequestParam(name = "consulta", required = false) String consulta,
                          @RequestParam(name = "tipo", required = false) String tipo,
                          @RequestParam(name = "orden", required = false) String orden,
                          @RequestParam(name = "direccion", required = false) String direccion,
                          @RequestParam(name = "tamano", required = false) String tamano,
                          @RequestParam(name = "pagina", required = false) String pagina,
                          Model model) {
        CriteriosPolitica criterios = CriteriosPolitica.interpretar(consulta, tipo, orden, direccion, tamano, pagina);
        Lectura lectura = catalogo.leer(id);
        ResultadoAuditoria resultado = lectura instanceof Lectura.Ok ? ResultadoAuditoria.OK
                : lectura instanceof Lectura.Fallo ? ResultadoAuditoria.ERROR : ResultadoAuditoria.RECHAZADO;
        auditoria.registrar(EventoAuditoria.CATALOGO_POLITICA_CONSULTADA, resultado,
                Map.of("accion", "detalle", "politicaId", id));
        model.addAttribute("vista", detalle(criterios, lectura, id));
        return "politica-detalle";
    }

    private Vista vista(CriteriosPolitica criterios, Resultado resultado) {
        if (resultado.fallo() == CatalogoPoliticaService.Fallo.VECTORES) {
            return new Vista(criterios, Mensajes.texto("buscar.noDisponible"), Mensajes.texto("buscar.sinVectores"),
                    Mensajes.texto("buscar.alternativa"),
                    "alert alert-warning", url(criterios, TipoBusqueda.TEXTO, null), Mensajes.texto("buscar.usarTexto"),
                    false, false, List.of(), null, null, null, List.of(), url(criterios, criterios.tipo(), criterios.pagina()));
        }
        if (resultado.fallo() == CatalogoPoliticaService.Fallo.DATOS) {
            return new Vista(criterios, Mensajes.texto("catalogo.sinDatos"), Mensajes.texto("catalogo.error"),
                    criterios.buscando() ? Mensajes.texto("catalogo.reintentar") : Mensajes.texto("accion.repetir"),
                    "alert alert-error", url(criterios, criterios.tipo(), criterios.pagina()), Mensajes.texto("accion.reintentar"),
                    false, false, List.of(), null, null, null, List.of(), url(criterios, criterios.tipo(), criterios.pagina()));
        }
        if (resultado.busqueda() != null) {
            return deBusqueda(criterios, resultado.busqueda());
        }
        return deCatalogo(criterios, resultado.catalogo());
    }

    private Vista deCatalogo(CriteriosPolitica criterios, cloud.bigfito.rag.model.catalogo.PaginaPoliticas pagina) {
        List<Fila> filas = pagina.filas().stream().map(fila -> fila(criterios, pagina.pagina(), fila, null, null, null, null, null)).toList();
        return armar(criterios, pagina.pagina(), pagina.total(), pagina.tamano(), filas, false,
                Mensajes.texto(pagina.total() == 1 ? "politica.una" : "politica.varias", pagina.total()), null, null, null, null);
    }

    private Vista deBusqueda(CriteriosPolitica criterios, List<Hit> todas) {
        if (todas.isEmpty()) {
            return new Vista(criterios, Mensajes.texto("buscar.cero"),
                    Mensajes.texto("politica.sinResultados", criterios.consulta()),
                    Mensajes.texto("buscar.sugerencia"), "alert alert-info", "/politicas",
                    Mensajes.texto("politica.todas"), false, false, List.of(), null, null, null, List.of(),
                    url(criterios, criterios.tipo(), 1));
        }
        int paginas = (int) Math.ceil(todas.size() / (double) criterios.tamano());
        int actual = Math.min(Math.max(criterios.pagina(), 1), paginas);
        int desde = (actual - 1) * criterios.tamano();
        List<Fila> filas = todas.subList(desde, Math.min(todas.size(), desde + criterios.tamano())).stream()
                .map(hit -> fila(criterios, actual, hit.ficha(), Mensajes.texto("pagina.lugar", hit.lugar()), hit.fragmento(), hit.origen(), hit.seccion(), hit.tituloSeccion()))
                .toList();
        return armar(criterios, actual, todas.size(), criterios.tamano(), filas, true,
                Mensajes.texto(todas.size() == 1 ? "buscar.uno" : "buscar.varios", todas.size(),
                TextosFaq.nombreBusqueda(criterios.tipo())), null, null, null, null);
    }

    private Vista armar(CriteriosPolitica criterios, int actual, long total, int tamano, List<Fila> filas, boolean lugar,
                        String resumen, String avisoTitulo, String avisoTexto, String avisoClase, String avisoEnlace) {
        int paginas = total == 0 ? 1 : (int) Math.ceil(total / (double) tamano);
        List<Numero> numeros = new ArrayList<>();
        if (paginas > 1) {
            for (int n = 1; n <= paginas; n++) {
                numeros.add(new Numero(n, url(criterios, criterios.tipo(), n)));
            }
        }
        String paginacion = total == 0 ? null : Mensajes.texto("pagina.resumen", (actual - 1) * tamano + 1,
                Math.min(total, (long) actual * tamano), total);
        return new Vista(criterios, resumen, avisoTitulo, avisoTexto, avisoClase, avisoEnlace, null, true, lugar, filas,
                paginacion, actual > 1 ? actual - 1 : null, actual < paginas ? actual + 1 : null, numeros,
                url(criterios, criterios.tipo(), actual));
    }

    private Fila fila(CriteriosPolitica criterios, int pagina, FilaPolitica ficha, String lugar, String fragmento,
                      String origen, Integer seccion, String tituloSeccion) {
        String id = ficha == null ? "" : ficha.id();
        String href = url("/politicas/" + id, criterios, criterios.tipo(), pagina);
        String seccionHref = seccion == null ? null : href + "#seccion-" + seccion;
        String estado = ficha == null ? "" : TextosPolitica.etiquetaVigencia(
                ficha.estado(), ficha.desde(), ficha.hasta(), LocalDate.now(reloj));
        String clase = TextosPolitica.claseEtiqueta(estado);
        return new Fila(id, ficha == null ? "" : ficha.nombre(), href, seccionHref,
                ficha == null ? "" : TextosPolitica.categoria(ficha.categoria()),
                ficha == null ? null : ficha.subcategoria(),
                TextosPolitica.tipo(ficha == null ? null : ficha.tipo()),
                ficha == null || ficha.autoridad() == null ? null : Mensajes.texto("politica.autoridad", ficha.autoridad()),
                TextosPolitica.canal(ficha == null ? null : ficha.canal()),
                ficha == null ? null : TextosFaq.fecha(ficha.desde()),
                ficha == null || ficha.hasta() == null || ficha.hasta().isBlank() ? Mensajes.texto("politica.sinFin") : Mensajes.texto("politica.hasta", TextosFaq.fecha(ficha.hasta())),
                lugar, fragmento, origen, ficha == null ? "" : String.valueOf(ficha.secciones()),
                ficha == null ? "" : TextosFaq.caracteres(ficha.tamano()), estado, clase,
                ficha == null || ficha.version() == null ? null : Mensajes.texto("politica.version", ficha.version()),
                seccion == null ? null : Mensajes.texto("politica.seccion", seccion) + (tituloSeccion == null || tituloSeccion.isBlank() ? "" : ". " + tituloSeccion));
    }

    private Detalle detalle(CriteriosPolitica criterios, Lectura lectura, String id) {
        String volver = url(criterios, criterios.tipo(), criterios.pagina());
        if (lectura instanceof Lectura.Ok(DocumentoPolitica doc)) {
            FilaPolitica ficha = doc.ficha();
            List<Dato> datos = new ArrayList<>();
            agregar(datos, Mensajes.texto("campo.tipo"), TextosPolitica.tipo(ficha.tipo()), null);
            agregar(datos, Mensajes.texto("campo.autoridad"), ficha.autoridad() == null ? null : String.valueOf(ficha.autoridad()), null);
            agregar(datos, Mensajes.texto("campo.categoria"), TextosPolitica.categoria(ficha.categoria()), null);
            agregar(datos, Mensajes.texto("campo.subcategoria"), ficha.subcategoria(), null);
            agregar(datos, Mensajes.texto("campo.version"), ficha.version() == null ? null : String.valueOf(ficha.version()), null);
            agregar(datos, Mensajes.texto("campo.desde"), TextosFaq.fecha(ficha.desde()), null);
            agregar(datos, Mensajes.texto("memoria.hasta"), ficha.hasta() == null || ficha.hasta().isBlank() ? Mensajes.texto("politica.sinFin") : TextosFaq.fecha(ficha.hasta()), null);
            agregar(datos, Mensajes.texto("campo.ultimaVerificacion"), TextosFaq.fecha(ficha.verificacion()), null);
            agregar(datos, Mensajes.texto("politica.sustituye"), doc.sustituye(), doc.sustituye() == null ? null : "/politicas/" + doc.sustituye());
            agregar(datos, Mensajes.texto("pedido.canal"), TextosPolitica.canal(ficha.canal()), null);
            agregar(datos, Mensajes.texto("campo.mercado"), "global".equals(doc.mercado()) ? Mensajes.texto("campo.paises") : doc.mercado(), null);
            agregar(datos, Mensajes.texto("campo.origen"), TextosPolitica.origen(doc.origenCompra()), null);
            agregar(datos, Mensajes.texto("campo.tipoCliente"), doc.tipoCliente(), null);
            agregar(datos, Mensajes.texto("campo.categoriaProducto"), doc.categoriaProducto(), null);
            agregar(datos, Mensajes.texto("campo.idioma"), TextosPolitica.locale(doc.idioma()), null);
            agregar(datos, Mensajes.texto("campo.responsable"), doc.responsable(), null);
            agregar(datos, Mensajes.texto("campo.escalamiento"), doc.escalamiento() == null ? null : (doc.escalamiento() ? Mensajes.texto("campo.si") : Mensajes.texto("campo.no")), null);
            agregar(datos, Mensajes.texto("campo.cambia"), doc.sensible() == null ? null : (doc.sensible() ? Mensajes.texto("campo.si") : Mensajes.texto("campo.no")), null);
            agregar(datos, Mensajes.texto("campo.estadoBase"), ficha.estado(), null);
            agregar(datos, Mensajes.texto("campo.secciones"), String.valueOf(doc.secciones().size()), null);
            agregar(datos, Mensajes.texto("campo.tamano"), TextosFaq.caracteres(ficha.tamano()) + " " + Mensajes.texto("campo.caracteres"), null);
            String etiqueta = TextosPolitica.etiquetaVigencia(ficha.estado(), ficha.desde(), ficha.hasta(),
                    LocalDate.now(reloj));
            return new Detalle(criterios, volver, true, ficha.nombre(), doc.motivoNoVigente(), ficha.id(),
                    etiqueta, TextosPolitica.claseEtiqueta(etiqueta),
                    doc.secciones(), enlaces(doc.politicasRelacionadas(), "/politicas/"),
                    enlaces(doc.faqsRelacionadas(), "/faqs/"), datos, false);
        }
        String titulo = lectura instanceof Lectura.Invalido ? Mensajes.texto("catalogo.idInvalido")
                : lectura instanceof Lectura.Ausente ? Mensajes.texto("catalogo.ausente") : Mensajes.texto("catalogo.detalle");
        String aviso = lectura instanceof Lectura.Invalido ? Mensajes.texto("catalogo.errorId")
                : lectura instanceof Lectura.Ausente ? Mensajes.texto("catalogo.errorAusente")
                : Mensajes.texto("catalogo.errorDetalle");
        return new Detalle(criterios, volver, false, titulo, aviso, IdentificadorPolitica.esValido(id) ? id : null,
                null, null, List.of(), List.of(), List.of(), List.of(), lectura instanceof Lectura.Fallo);
    }

    private static List<Dato> enlaces(List<String> ids, String prefijo) {
        return ids.stream().map(id -> new Dato(id, id, prefijo + id)).toList();
    }

    private static void agregar(List<Dato> datos, String etiqueta, String valor, String href) {
        if (valor != null && !valor.isBlank()) {
            datos.add(new Dato(etiqueta, valor, href));
        }
    }

    private static String url(CriteriosPolitica criterios, TipoBusqueda tipo, Integer pagina) {
        return url("/politicas", criterios, tipo, pagina);
    }

    private static String url(String ruta, CriteriosPolitica criterios, TipoBusqueda tipo, Integer pagina) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(ruta);
        if (criterios.buscando()) {
            builder.queryParam("consulta", criterios.consulta());
        }
        builder.queryParam("tipo", tipo.codigo());
        builder.queryParam("orden", criterios.orden().codigo());
        builder.queryParam("direccion", criterios.direccion().codigo());
        builder.queryParam("tamano", criterios.tamano());
        if (pagina != null) {
            builder.queryParam("pagina", pagina);
        }
        return builder.build().encode(StandardCharsets.UTF_8).toUriString().replace("+", "%2B");
    }
}
