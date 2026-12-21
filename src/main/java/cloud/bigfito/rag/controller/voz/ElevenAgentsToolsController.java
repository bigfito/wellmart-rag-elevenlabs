package cloud.bigfito.rag.controller.voz;

import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.voz.IdiomaVoz;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import cloud.bigfito.rag.service.voz.SesionVozActiva;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mongodb.MongoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    ElevenAgentsToolsController(BusquedaConocimientoService conocimiento, CopilotoPedidoRepository pedidos,
                                RegistroSesionVoz sesiones) {
        this.conocimiento = conocimiento;
        this.pedidos = pedidos;
        this.sesiones = sesiones;
    }

    @PostMapping("/politicas")
    ResponseEntity<?> politicas(@RequestBody(required = false) ConsultaPoliticas entrada) {
        if (entrada == null || entrada.consulta() == null || entrada.consulta().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "consulta_requerida"));
        }
        Locale idioma = IdiomaVoz.normalizar(entrada.locale());
        int limite = entrada.limite() == null ? 5 : Math.clamp(entrada.limite(), 1, 10);
        var fuentes = Mensajes.conIdioma(idioma, () ->
                conocimiento.buscar(entrada.consulta().trim(), TipoBusqueda.HIBRIDA, limite));
        var resultados = Stream.concat(fuentes.politicas().stream(), fuentes.faqs().stream())
                .map(Fuente::de).toList();
        return ResponseEntity.ok(Map.of("estado", resultados.isEmpty() ? "SIN_RESULTADOS" : "ENCONTRADO",
                "locale", idioma.getLanguage(), "resultados", resultados));
    }

    @PostMapping("/pedido")
    ResponseEntity<?> pedido(@RequestBody(required = false) ConsultaPedido entrada) {
        if (entrada == null || entrada.folio() == null || entrada.folio().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "folio_requerido"));
        }
        Locale idioma = IdiomaVoz.normalizar(entrada.locale());
        String folio = entrada.folio().trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "-");
        return Mensajes.conIdioma(idioma, () -> {
            var cliente = sesiones.resolver(entrada.sessionToken()).map(SesionVozActiva::clienteId);
            if (cliente.isEmpty()) {
                return ResponseEntity.ok(Map.of("estado", "REQUIERE_CLIENTE", "locale", idioma.getLanguage(),
                        "mensaje", Mensajes.texto("aviso.identificar")));
            }
            long clienteId = cliente.orElseThrow();
            var pedido = pedidos.pedidoPorFolio(folio, clienteId);
            if (pedido.isEmpty()) {
                return ResponseEntity.ok(Map.of("estado", "NO_ENCONTRADO", "locale", idioma.getLanguage(),
                        "folio", folio));
            }
            var detalle = pedido.orElseThrow();
            return ResponseEntity.ok(Map.of("estado", "ENCONTRADO", "locale", idioma.getLanguage(),
                    "referencia", "pedido:" + detalle.numeroOrden(), "pedido", detalle,
                    "lineas", pedidos.lineasPorFolio(folio, clienteId),
                    "devoluciones", pedidos.devolucionesPorFolio(folio, clienteId),
                    "pagos", pedidos.pagosPorFolio(folio, clienteId)));
        });
    }

    @PostMapping("/precio")
    ResponseEntity<?> precio(@RequestBody(required = false) ConsultaPrecio entrada) {
        if (entrada == null || entrada.sku() == null || entrada.sku().isBlank()
                || entrada.pais() == null || entrada.pais().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "parametros_requeridos"));
        }
        Locale idioma = IdiomaVoz.normalizar(entrada.locale());
        String sku = entrada.sku().trim().toUpperCase(Locale.ROOT);
        String pais = entrada.pais().trim().toUpperCase(Locale.ROOT);
        var precio = Mensajes.conIdioma(idioma, () -> pedidos.precioPorSkuYPais(sku, pais));
        if (precio.isEmpty()) {
            return ResponseEntity.ok(Map.of("estado", "NO_ENCONTRADO", "locale", idioma.getLanguage(),
                    "sku", sku, "pais", pais));
        }
        var producto = precio.orElseThrow();
        return ResponseEntity.ok(Map.of("estado", "ENCONTRADO", "locale", idioma.getLanguage(),
                "referencia", "producto:" + producto.sku(), "producto", producto));
    }

    @ExceptionHandler({DataAccessException.class, MongoException.class, ExcepcionEmbeddings.class})
    ResponseEntity<?> servicioNoDisponible() {
        log.warn("Servicio de datos no disponible para una herramienta de voz.");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("estado", "ERROR", "codigo", "SERVICIO_NO_DISPONIBLE"));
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
