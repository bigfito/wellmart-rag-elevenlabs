package cloud.bigfito.rag.controller.historial;

import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.historial.OrdenHistorial;
import cloud.bigfito.rag.model.historial.PaginaConversaciones;
import cloud.bigfito.rag.model.historial.PaginasHistorial;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.historial.HistorialService;
import com.mongodb.MongoException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Historial de conversaciones del cliente identificado (RF-30). Solo lectura.
 * El número de cliente de la dirección se ignora: manda la sesión (RF-44).
 */
@Controller
public class HistorialController {

    public static final String SIN_CLIENTE = Mensajes.es("historial.identificar");
    public static final String SIN_CONVERSACIONES = Mensajes.es("historial.vacio");
    public static final String SIN_RESULTADOS = Mensajes.es("historial.sinResultados");
    public static final String NO_ENCONTRADA = Mensajes.es("historial.ausente");
    public static final String ERROR_TIPO = Mensajes.es("buscar.tipoInvalido");
    public static final String ERROR_HISTORIAL =
            Mensajes.es("historial.error");

    private static final Logger log = LoggerFactory.getLogger(HistorialController.class);

    private final HistorialService historial;
    private final ClienteService clientes;
    private final ZoneId zonaHoraria;
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public HistorialController(HistorialService historial, ClienteService clientes, ZoneId zonaHoraria) {
        this.historial = historial;
        this.clientes = clientes;
        this.zonaHoraria = zonaHoraria;
    }

    /** Mantiene los constructores existentes y las pruebas de rebanada sin un bean de auditoría. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @GetMapping("/historial")
    public String lista(
            @RequestParam(name = "consulta", required = false) String consulta,
            @RequestParam(name = "tipo", required = false) String tipo,
            @RequestParam(name = "orden", required = false) String orden,
            @RequestParam(name = "tamano", required = false) String tamano,
            @RequestParam(name = "pagina", required = false) String pagina,
            @RequestParam(name = "cliente", required = false) String clienteIgnorado,
            HttpSession session,
            Model model
    ) {
        return listaConVista(consulta, tipo, orden, tamano, pagina, clienteIgnorado, session, model, "pagina");
    }

    private String listaConVista(
            String consulta,
            String tipo,
            String orden,
            String tamano,
            String pagina,
            String clienteIgnorado,
            HttpSession session,
            Model model,
            String vista
    ) {
        preparar(model, consulta, tipo, orden, tamano);
        int paginaNumero = PaginasHistorial.desdeParametro(pagina);
        Long clienteId = clienteDeLaSesion(session);
        if (clienteId == null) {
            model.addAttribute("sinCliente", Mensajes.texto("historial.identificar"));
            auditarBusqueda(ResultadoAuditoria.RECHAZADO, vista, model, 0, "cliente_requerido");
            return "historial";
        }
        if (model.containsAttribute("errorTipo")) {
            auditarBusqueda(ResultadoAuditoria.RECHAZADO, vista, model, 0, "tipo_invalido");
            return "historial";
        }
        String texto = consulta == null ? "" : consulta.trim();
        int tamanoNumero = (Integer) model.getAttribute("tamano");
        try {
            PaginaConversaciones resultadoPagina;
            if (texto.isEmpty()) {
                resultadoPagina = historial.listar(
                        clienteId, OrdenHistorial.desdeCodigo(orden), paginaNumero, tamanoNumero);
                model.addAttribute("pagina", resultadoPagina);
            } else {
                HistorialService.ResultadoBusqueda resultado = historial.buscar(
                        clienteId, texto, (TipoBusqueda) model.getAttribute("tipo"), paginaNumero, tamanoNumero);
                resultadoPagina = resultado.pagina();
                model.addAttribute("pagina", resultadoPagina);
                model.addAttribute("avisoVectores", resultado.avisoVectores());
            }
            auditarBusqueda(ResultadoAuditoria.OK, vista, model,
                    resultadoPagina == null ? 0 : resultadoPagina.elementos().size(), null);
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo consultar el historial: {}", ex.getClass().getSimpleName());
            auditarBusqueda(ResultadoAuditoria.ERROR, vista, model, 0, "historial_no_disponible");
            model.addAttribute("errorHistorial", Mensajes.texto("historial.error"));
        }
        return "historial";
    }

    @GetMapping("/historial/panel")
    public String panel(
            @RequestParam(name = "consulta", required = false) String consulta,
            @RequestParam(name = "tipo", required = false) String tipo,
            @RequestParam(name = "orden", required = false) String orden,
            @RequestParam(name = "tamano", required = false) String tamano,
            @RequestParam(name = "pagina", required = false) String pagina,
            @RequestParam(name = "cliente", required = false) String clienteIgnorado,
            HttpSession session,
            Model model
    ) {
        listaConVista(consulta, tipo, orden, tamano, pagina, clienteIgnorado, session, model, "panel");
        model.addAttribute("enPanel", true);
        return "fragments/conversation-history :: panel";
    }

    @GetMapping("/historial/{conversacionId}")
    public String detalle(
            @PathVariable String conversacionId,
            @RequestParam(name = "cliente", required = false) String clienteIgnorado,
            HttpSession session,
            HttpServletResponse response,
            Model model
    ) {
        model.addAttribute("zonaHoraria", zonaHoraria);
        Long clienteId = clienteDeLaSesion(session);
        if (clienteId == null) {
            model.addAttribute("sinCliente", Mensajes.texto("historial.identificar"));
            auditarConversacion(ResultadoAuditoria.RECHAZADO, conversacionId, "cliente_requerido");
            return "historial-detalle";
        }
        model.addAttribute("conversacionId", conversacionId);
        try {
            var lectura = historial.abrir(conversacionId, clienteId);
            if (lectura.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                model.addAttribute("noEncontrada", Mensajes.texto("historial.ausente"));
                auditarConversacion(ResultadoAuditoria.RECHAZADO, conversacionId, "conversacion_no_encontrada");
                return "historial-detalle";
            }
            model.addAttribute("resumen", lectura.get().resumen());
            model.addAttribute("turnos", lectura.get().turnos());
            model.addAttribute("rastros", lectura.get().rastros());
            auditarConversacion(ResultadoAuditoria.OK, conversacionId, null);
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo abrir la conversación del historial: {}", ex.getClass().getSimpleName());
            auditarConversacion(ResultadoAuditoria.ERROR, conversacionId, "historial_no_disponible");
            model.addAttribute("errorHistorial", Mensajes.texto("historial.error"));
        }
        return "historial-detalle";
    }

    private void preparar(Model model, String consulta, String tipo, String orden, String tamano) {
        model.addAttribute("enPanel", false);
        model.addAttribute("zonaHoraria", zonaHoraria);
        model.addAttribute("modalidades", TipoBusqueda.values());
        model.addAttribute("ordenes", OrdenHistorial.values());
        model.addAttribute("tamanos", new int[] {50, 75, 100});
        model.addAttribute("consulta", consulta == null ? "" : consulta);
        OrdenHistorial criterio = OrdenHistorial.desdeCodigo(orden);
        model.addAttribute("orden", criterio);
        model.addAttribute("tamano", historial.tamanoValido(numero(tamano, 0)));
        try {
            model.addAttribute("tipo", TipoBusqueda.desdeCodigo(tipo));
        } catch (IllegalArgumentException ex) {
            model.addAttribute("tipo", TipoBusqueda.porOmision());
            model.addAttribute("errorTipo", Mensajes.texto("buscar.tipoInvalido"));
        }
    }

    private Long clienteDeLaSesion(HttpSession session) {
        if (!(session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long clienteId)) {
            return null;
        }
        try {
            return clientes.revalidar(clienteId).map(cliente -> cliente.clienteId()).orElse(null);
        } catch (ExcepcionDatosCliente ex) {
            return clienteId;
        }
    }

    private void auditarBusqueda(ResultadoAuditoria resultado, String vista, Model model,
                                 int cantidad, String motivo) {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put("vista", vista);
        atributos.put("modalidad", ((TipoBusqueda) model.getAttribute("tipo")).codigo());
        atributos.put("cantidad", cantidad);
        if (motivo != null) {
            atributos.put("motivo", motivo);
        }
        auditoria.registrar(EventoAuditoria.HISTORIAL_BUSCADO, resultado, atributos);
    }

    private void auditarConversacion(ResultadoAuditoria resultado, String conversacionId, String motivo) {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put("conversacionId", conversacionId);
        if (motivo != null) {
            atributos.put("motivo", motivo);
        }
        auditoria.registrar(EventoAuditoria.HISTORIAL_CONVERSACION_ABIERTA, resultado, atributos);
    }

    private static int numero(String texto, int porOmision) {
        if (texto == null || texto.isBlank()) {
            return porOmision;
        }
        try {
            return Integer.parseInt(texto.trim());
        } catch (NumberFormatException ex) {
            return porOmision;
        }
    }
}
