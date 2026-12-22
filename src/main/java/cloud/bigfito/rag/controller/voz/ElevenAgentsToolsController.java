package cloud.bigfito.rag.controller.voz;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.voz.IdiomaVoz;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import cloud.bigfito.rag.service.voz.SesionVozActiva;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mongodb.MongoException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Herramientas de consulta de ElevenAgents. Solo la sesión de voz identifica al cliente. */
@RestController
@RequestMapping(path = "/api/elevenlabs/tools", produces = MediaType.APPLICATION_JSON_VALUE)
public class ElevenAgentsToolsController {

    private static final Logger log = LoggerFactory.getLogger(ElevenAgentsToolsController.class);

    private final BusquedaConocimientoService conocimiento;
    private final CopilotoPedidoRepository pedidos;
    private final RegistroSesionVoz sesiones;
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    ElevenAgentsToolsController(BusquedaConocimientoService conocimiento, CopilotoPedidoRepository pedidos,
                                RegistroSesionVoz sesiones) {
        this.conocimiento = conocimiento;
        this.pedidos = pedidos;
        this.sesiones = sesiones;
    }

    /** Mantiene los constructores existentes y las pruebas de rebanada sin un bean de auditoría. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @PostMapping("/politicas")
    ResponseEntity<?> politicas(@RequestBody(required = false) ConsultaPoliticas entrada) {
        if (entrada == null || entrada.consulta() == null || entrada.consulta().isBlank()) {
            auditar("politicas", ResultadoAuditoria.RECHAZADO, "consulta_requerida", null, null);
            return ResponseEntity.badRequest().body(Map.of("error", "consulta_requerida"));
        }
        Locale idioma = IdiomaVoz.normalizar(entrada.locale());
        int limite = entrada.limite() == null ? 5 : Math.clamp(entrada.limite(), 1, 10);
        var fuentes = Mensajes.conIdioma(idioma, () ->
                conocimiento.buscar(entrada.consulta().trim(), TipoBusqueda.HIBRIDA, limite));
        var resultados = Stream.concat(fuentes.politicas().stream(), fuentes.faqs().stream())
                .map(Fuente::de).toList();
        String estado = resultados.isEmpty() ? "SIN_RESULTADOS" : "ENCONTRADO";
        auditar("politicas", ResultadoAuditoria.OK, estado, null, null);
        return ResponseEntity.ok(Map.of("estado", estado,
                "locale", idioma.getLanguage(), "resultados", resultados));
    }

    @PostMapping("/pedido")
    ResponseEntity<?> pedido(@RequestBody(required = false) ConsultaPedido entrada, HttpServletRequest solicitud) {
        if (entrada == null || entrada.folio() == null || entrada.folio().isBlank()) {
            auditar("pedido", ResultadoAuditoria.RECHAZADO, "folio_requerido", null, null);
            return ResponseEntity.badRequest().body(Map.of("error", "folio_requerido"));
        }
        Locale idioma = IdiomaVoz.normalizar(entrada.locale());
        String folio = entrada.folio().trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "-");
        solicitud.setAttribute("folioAuditoria", folio);
        return Mensajes.conIdioma(idioma, () -> {
            var cliente = sesiones.resolver(entrada.sessionToken()).map(SesionVozActiva::clienteId);
            if (cliente.isEmpty()) {
                auditar("pedido", ResultadoAuditoria.RECHAZADO, "REQUIERE_CLIENTE", folio, null);
                return ResponseEntity.ok(Map.of("estado", "REQUIERE_CLIENTE", "locale", idioma.getLanguage(),
                        "mensaje", Mensajes.texto("aviso.identificar")));
            }
            long clienteId = cliente.orElseThrow();
            var pedido = pedidos.pedidoPorFolio(folio, clienteId);
            if (pedido.isEmpty()) {
                auditar("pedido", ResultadoAuditoria.OK, "NO_ENCONTRADO", folio, null);
                return ResponseEntity.ok(Map.of("estado", "NO_ENCONTRADO", "locale", idioma.getLanguage(),
                        "folio", folio));
            }
            var detalle = pedido.orElseThrow();
            var lineas = pedidos.lineasPorFolio(folio, clienteId);
            var devoluciones = pedidos.devolucionesPorFolio(folio, clienteId);
            var pagos = pedidos.pagosPorFolio(folio, clienteId);
            auditar("pedido", ResultadoAuditoria.OK, "ENCONTRADO", folio, null);
            return ResponseEntity.ok(Map.of("estado", "ENCONTRADO", "locale", idioma.getLanguage(),
                    "referencia", "pedido:" + detalle.numeroOrden(), "pedido", detalle,
                    "lineas", lineas, "devoluciones", devoluciones, "pagos", pagos));
        });
    }

    @PostMapping("/precio")
    ResponseEntity<?> precio(@RequestBody(required = false) ConsultaPrecio entrada, HttpServletRequest solicitud) {
        if (entrada == null || entrada.sku() == null || entrada.sku().isBlank()
                || entrada.pais() == null || entrada.pais().isBlank()) {
            auditar("precio", ResultadoAuditoria.RECHAZADO, "parametros_requeridos", null, null);
            return ResponseEntity.badRequest().body(Map.of("error", "parametros_requeridos"));
        }
        Locale idioma = IdiomaVoz.normalizar(entrada.locale());
        String sku = entrada.sku().trim().toUpperCase(Locale.ROOT);
        String pais = entrada.pais().trim().toUpperCase(Locale.ROOT);
        solicitud.setAttribute("skuAuditoria", sku);
        var precio = Mensajes.conIdioma(idioma, () -> pedidos.precioPorSkuYPais(sku, pais));
        if (precio.isEmpty()) {
            auditar("precio", ResultadoAuditoria.OK, "NO_ENCONTRADO", null, sku);
            return ResponseEntity.ok(Map.of("estado", "NO_ENCONTRADO", "locale", idioma.getLanguage(),
                    "sku", sku, "pais", pais));
        }
        var producto = precio.orElseThrow();
        auditar("precio", ResultadoAuditoria.OK, "ENCONTRADO", null, sku);
        return ResponseEntity.ok(Map.of("estado", "ENCONTRADO", "locale", idioma.getLanguage(),
                "referencia", "producto:" + producto.sku(), "producto", producto));
    }

    @ExceptionHandler({DataAccessException.class, MongoException.class, ExcepcionEmbeddings.class})
    ResponseEntity<?> servicioNoDisponible(HttpServletRequest solicitud) {
        String herramienta = solicitud.getRequestURI().endsWith("/pedido") ? "pedido"
                : solicitud.getRequestURI().endsWith("/precio") ? "precio" : "politicas";
        String folio = solicitud.getAttribute("folioAuditoria") instanceof String valor ? valor : null;
        String sku = solicitud.getAttribute("skuAuditoria") instanceof String valor ? valor : null;
        auditar(herramienta, ResultadoAuditoria.ERROR, "SERVICIO_NO_DISPONIBLE", folio, sku);
        log.warn("Servicio de datos no disponible para una herramienta de voz.");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("estado", "ERROR", "codigo", "SERVICIO_NO_DISPONIBLE"));
    }

    private void auditar(String herramienta, ResultadoAuditoria resultado, String estado,
                         String folio, String sku) {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put("herramienta", herramienta);
        atributos.put("estado", estado);
        if (folio != null) {
            atributos.put("folio", folio);
        }
        if (sku != null) {
            atributos.put("sku", sku);
        }
        auditoria.registrar(EventoAuditoria.VOZ_TOOL_EJECUTADA, resultado, atributos);
    }

    record ConsultaPoliticas(String consulta, String locale, Integer limite) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ConsultaPedido(String folio, String sessionToken, String locale) {
        @Override
        public String toString() {
            return "ConsultaPedido[sessionToken=***]";
        }
    }

    record ConsultaPrecio(String sku, String pais, String locale) {}

    private record Fuente(String id, String coleccion, String titulo, String seccion, String extracto,
                          String cita, String vigenteHasta, boolean requiereEscalamiento) {
        static Fuente de(ResultadoFuente fuente) {
            return new Fuente(fuente.id(), fuente.coleccion().nombreColeccion(), fuente.titulo(),
                    fuente.tituloSeccion(), fuente.fragmento(), fuente.etiquetaCita(), fuente.vigenteHasta(),
                    fuente.requiereEscalamiento());
        }
    }
}
