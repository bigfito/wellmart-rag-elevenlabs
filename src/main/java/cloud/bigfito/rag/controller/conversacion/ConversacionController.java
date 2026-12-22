package cloud.bigfito.rag.controller.conversacion;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.fuentes.FuentesController;
import cloud.bigfito.rag.controller.memoriacliente.PropuestaMemoriaController;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.service.copiloto.MensajeConexion;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.conversacion.FormularioConsulta;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.model.memoria.ExcepcionTurnoEnCurso;
import cloud.bigfito.rag.model.memoriacliente.CierrePendiente;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.VistaCierreConversacion;
import cloud.bigfito.rag.model.memoriacliente.VistaPanelMemorias;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.actividad.ServicioEjecucionAgente.Referencia;
import cloud.bigfito.rag.service.actividad.ServicioEjecucionAgente;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.historial.HistorialService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoriacliente.CierreConversacionService;
import cloud.bigfito.rag.service.memoriacliente.MemoriaClienteService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import com.mongodb.MongoException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.session.Session;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

/**
 * Controlador Spring MVC del área principal de conversación ({@code /home}), integrando la
 * conversación activa en MongoDB ({@code wellmart.conversacionId}), la validación de titularidad
 * del operador (RF-44) y el control de un turno a la vez con HTTP 409 (RF-01, RF-03 y RF-24).
 */
@Controller
public class ConversacionController {

    public static final String CONVERSACION_SESION = ConversacionMemoriaService.CONVERSACION_SESION;
    /** RF-53: conversación recién cerrada, solo para la vista tras desconectar (no activa). */
    public static final String CONVERSACION_FINALIZADA_SESION = "wellmart.conversacionFinalizadaId";
    /** RF-52: reserva de conexión en curso, separada de la conversación activa confirmada. */
    public static final String RESERVA_CONEXION_SESION = "wellmart.conversacionReservadaId";
    /** RF-53: conversación cuyo resumen ya se guardó; al reintentar solo se cierra, sin re-proponer. */
    public static final String RESUMEN_GUARDADO_SESION = "wellmart.resumenGuardadoId";
    private static final String ENVIOS_RECIENTES_SESION = "wellmart.enviosRecientes";
    private static final int MAX_ENVIOS_RECIENTES = 20;

    static final String ERROR_CONEXION = "errorConexion";
    static final String AVISO_DESCONECTADO = Mensajes.es("chat.avisoDesconectado");
    static final String AVISO_CONTEXTO_DESACTUALIZADO =
            Mensajes.es("chat.desactualizada");

    static final String ERROR_CONSULTA_VACIA =
            Mensajes.es("chat.vacia");

    static final String ERROR_BUSQUEDA_NO_DISPONIBLE =
            Mensajes.es("chat.errorBusqueda");

    static final String AVISO_CLIENTE =
            Mensajes.es("cliente.errorConsulta");

    static final String ERROR_CONVERSACION_NO_DISPONIBLE =
            Mensajes.es("chat.errorConsulta");

    static final String ERROR_TERMINAR =
            Mensajes.es("chat.errorTerminar");

    private static final Logger log = LoggerFactory.getLogger(ConversacionController.class);
    static final String ERROR_CIERRE = "cierreError";
    static final String REINTENTAR_CIERRE = "cierreReintentar";

    private final CopilotoService copilotoService;
    private final ClienteService clienteService;
    private final PresentadorEstados presentadorEstados;
    private final ZoneId zonaHoraria;
    private final @Nullable ConversacionMemoriaService memoriaService;
    private final @Nullable ControlConcurrenciaConversacion controlConcurrencia;
    private final @Nullable OperadorAutenticadoService operadorAutenticadoService;
    private final @Nullable MemoriaClienteService memoriaClienteService;
    private final @Nullable CierreConversacionService cierreService;
    private final @Nullable HistorialService historialService;
    private final @Nullable ServicioEjecucionAgente ejecuciones;

    private static final String CLAVE_RESUMEN = "resumen_conversacion";
    private static final String MODO_CLASICO = "clasico";
    private static final String MODO_SSE = "sse";
    private static final String SIN_DATOS = "datos_no_disponibles";
    private static final String CONTEXTO_DESACTUALIZADO = "contexto_desactualizado";
    private static final String TURNO_EN_CURSO = "turno_en_curso";

    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();
    private boolean mostrarAgenteVoz;

    /** Las pruebas {@code @WebMvcTest} no cargan servicios: sin bean se usa una instancia propia. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @Autowired
    void configurarVoz(ObjectProvider<ElevenLabsProperties> proveedor) {
        var voz = proveedor.getIfAvailable();
        mostrarAgenteVoz = voz != null && voz.habilitado()
                && voz.agenteConversacional() != null && voz.agenteConversacional().habilitado();
    }

    @Autowired
    public ConversacionController(
            CopilotoService copilotoService,
            ClienteService clienteService,
            PresentadorEstados presentadorEstados,
            ZoneId zonaHoraria,
            ObjectProvider<ConversacionMemoriaService> memoriaServiceProvider,
            ObjectProvider<ControlConcurrenciaConversacion> controlConcurrenciaProvider,
            ObjectProvider<OperadorAutenticadoService> operadorAutenticadoProvider,
            ObjectProvider<MemoriaClienteService> memoriaClienteProvider,
            ObjectProvider<CierreConversacionService> cierreProvider,
            ObjectProvider<HistorialService> historialProvider,
            ObjectProvider<ServicioEjecucionAgente> ejecucionesProvider
    ) {
        this(copilotoService, clienteService, presentadorEstados, zonaHoraria,
                memoriaServiceProvider.getIfAvailable(), controlConcurrenciaProvider.getIfAvailable(),
                operadorAutenticadoProvider.getIfAvailable(), memoriaClienteProvider.getIfAvailable(),
                cierreProvider.getIfAvailable(), historialProvider.getIfAvailable(),
                ejecucionesProvider.getIfAvailable());
    }

    /** Controlador sin memoria del cliente (pruebas de las olas anteriores). */
    public ConversacionController(
            CopilotoService copilotoService,
            ClienteService clienteService,
            PresentadorEstados presentadorEstados,
            ZoneId zonaHoraria,
            ObjectProvider<ConversacionMemoriaService> memoriaServiceProvider,
            ObjectProvider<ControlConcurrenciaConversacion> controlConcurrenciaProvider,
            ObjectProvider<OperadorAutenticadoService> operadorAutenticadoProvider
    ) {
        this(copilotoService, clienteService, presentadorEstados, zonaHoraria,
                memoriaServiceProvider.getIfAvailable(), controlConcurrenciaProvider.getIfAvailable(),
                operadorAutenticadoProvider.getIfAvailable(), null, null, null, null);
    }

    private ConversacionController(
            CopilotoService copilotoService,
            ClienteService clienteService,
            PresentadorEstados presentadorEstados,
            ZoneId zonaHoraria,
            @Nullable ConversacionMemoriaService memoriaService,
            @Nullable ControlConcurrenciaConversacion controlConcurrencia,
            @Nullable OperadorAutenticadoService operadorAutenticadoService,
            @Nullable MemoriaClienteService memoriaClienteService,
            @Nullable CierreConversacionService cierreService,
            @Nullable HistorialService historialService,
            @Nullable ServicioEjecucionAgente ejecuciones
    ) {
        this.copilotoService = copilotoService;
        this.clienteService = clienteService;
        this.presentadorEstados = presentadorEstados;
        this.zonaHoraria = zonaHoraria;
        this.memoriaService = memoriaService;
        this.controlConcurrencia = controlConcurrencia;
        this.operadorAutenticadoService = operadorAutenticadoService;
        this.memoriaClienteService = memoriaClienteService;
        this.cierreService = cierreService;
        this.historialService = historialService;
        this.ejecuciones = ejecuciones;
    }

    public ConversacionController(
            CopilotoService copilotoService,
            ClienteService clienteService,
            PresentadorEstados presentadorEstados,
            ZoneId zonaHoraria
    ) {
        this.copilotoService = copilotoService;
        this.clienteService = clienteService;
        this.presentadorEstados = presentadorEstados;
        this.zonaHoraria = zonaHoraria;
        this.memoriaService = null;
        this.controlConcurrencia = null;
        this.operadorAutenticadoService = null;
        this.memoriaClienteService = null;
        this.cierreService = null;
        this.historialService = null;
        this.ejecuciones = null;
    }

    public ConversacionController(
            CopilotoService copilotoService,
            ClienteService clienteService,
            PresentadorEstados presentadorEstados,
            ZoneId zonaHoraria,
            @Nullable ConversacionMemoriaService memoriaService,
            @Nullable ControlConcurrenciaConversacion controlConcurrencia,
            @Nullable OperadorAutenticadoService operadorAutenticadoService,
            @Nullable ServicioEjecucionAgente ejecuciones
    ) {
        this(copilotoService, clienteService, presentadorEstados, zonaHoraria,
                memoriaService, controlConcurrencia, operadorAutenticadoService, null, null, null, ejecuciones);
    }

    @GetMapping("/")
    public String raiz() {
        return "redirect:/home";
    }

    @GetMapping("/home")
    public String mostrarPantallaPrincipal(
            @RequestParam(name = "conversacionId", required = false) String conversacionIdParam,
            @RequestParam(name = "cierre", required = false) String cierre,
            @RequestParam(name = "cierreInline", required = false) String cierreInline,
            Model model,
            HttpSession session
    ) {
        prepararCatalogos(model);
        if (Mensajes.texto("chat.errorTerminar").equals(model.getAttribute("errorSistema"))) {
            Long cliente = prepararCliente(model, session);
            String id = cliente == null ? null : conversacionDeSesion(session);
            publicarTurnosEnModelo(model, leerTurnosSiSePuede(id), null, id);
            model.addAttribute("formulario", FormularioConsulta.vacio());
            return "home";
        }
        sincronizarConversacionSolicitada(conversacionIdParam, session);
        Long clienteId = prepararCliente(model, session);
        cargarTurnosConversacionActiva(model, session, clienteId);
        String finalizadaId = session.getAttribute(CONVERSACION_FINALIZADA_SESION) instanceof String f && !f.isBlank() ? f : null;
        if (conversacionDeSesion(session) == null && finalizadaId != null) {
            publicarConversacionFinalizada(model, session, finalizadaId, clienteId);
        }
        model.addAttribute("formulario", FormularioConsulta.vacio());
        prepararDialogoDeCierre(cierre != null, model, session);
        prepararCierreInline(cierre != null || cierreInline != null, model, session);
        return "home";
    }

    /**
     * «Terminar conversación» (RF-04). Con cliente, el copiloto redacta el resumen de los turnos
     * verificados y queda pendiente en la sesión; en una consulta general solo se confirma, sin
     * llamar al modelo. Mientras un turno está en curso responde 409, con el mismo control.
     */
    @PostMapping("/home/terminar")
    public String terminarConversacion(
            Model model,
            HttpSession session,
            HttpServletResponse response,
            RedirectAttributes redireccion
    ) {
        if (memoriaService == null || controlConcurrencia == null || cierreService == null) {
            return "redirect:/home";
        }
        String conversacionId = conversacionDeSesion(session);
        if (conversacionId == null) {
            redireccion.addFlashAttribute(PropuestaMemoriaController.ERROR_MEMORIA,
                    ExcepcionMemoriaCliente.Codigo.SIN_TURNOS.mensajeOperador());
            return "redirect:/home";
        }
        if (!controlConcurrencia.intentarAdquirir(conversacionId)) {
            return responderTurnoEnCurso(conversacionId, model, session, response);
        }
        try {
            Long clienteId = clienteDeSesion(session);
            // Reintento por conversación y versión: si el resumen de esta versión ya se guardó y solo
            // falló el cierre, cerrar sin redactar ni pedir otra decisión. Versión previa al cierre.
            long versionPrevia = memoriaService.versionDeEventos(conversacionId);
            if (resumenYaGuardado(session, conversacionId, versionPrevia)) {
                if (cerrarYAuditar(session, conversacionId, true)) {
                    limpiarResumenGuardado(session, conversacionId);
                    redireccion.addFlashAttribute(PropuestaMemoriaController.AVISO_MEMORIA,
                            Mensajes.texto("cierre.guardado"));
                } else {
                    // Si vuelve a fallar, conservar el marcador y avisar; se podrá reintentar.
                    redireccion.addFlashAttribute(ERROR_CONEXION, Mensajes.texto("cierre.error"));
                }
                return "redirect:/home";
            }
            retirarPropuestaProcesada(session, conversacionId);
            CierrePendiente pendiente = cierreService.preparar(conversacionId, resolverOperadorActual(), clienteId);
            session.setAttribute(CierrePendiente.ATRIBUTO_SESION, pendiente);
        } catch (ExcepcionMemoriaCliente ex) {
            log.warn("No se pudo preparar el cierre de la conversación ({}): {}", ex.codigo(), ex.getMessage());
            if (ex.codigo() == ExcepcionMemoriaCliente.Codigo.SIN_TURNOS
                    || ex.codigo() == ExcepcionMemoriaCliente.Codigo.CONVERSACION_NO_VIGENTE) {
                redireccion.addFlashAttribute(PropuestaMemoriaController.ERROR_MEMORIA, ex.mensajeOperador());
                return "redirect:/home";
            }
            redireccion.addFlashAttribute(ERROR_CIERRE, ex.mensajeOperador());
            redireccion.addFlashAttribute(REINTENTAR_CIERRE, permiteReintentarResumen(ex.codigo()));
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo terminar la conversación: {}", ex.getClass().getSimpleName());
            redireccion.addFlashAttribute("errorSistema", Mensajes.texto("chat.errorTerminar"));
            return "redirect:/home";
        } finally {
            controlConcurrencia.liberar(conversacionId);
        }
        return "redirect:/home?cierre=1";
    }

    /** Guarda el resumen pendiente con la aprobación del operador y termina la conversación. */
    @PostMapping("/home/terminar/guardar")
    public String guardarResumenYTerminar(
            Model model,
            HttpSession session,
            HttpServletResponse response,
            RedirectAttributes redireccion
    ) {
        if (memoriaService == null || controlConcurrencia == null || cierreService == null) {
            return "redirect:/home";
        }
        String conversacionId = conversacionDeSesion(session);
        if (conversacionId != null && !controlConcurrencia.intentarAdquirir(conversacionId)) {
            return responderTurnoEnCurso(conversacionId, model, session, response);
        }
        try {
            CierrePendiente pendiente = session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente p ? p : null;
            String idCerrar = conversacionId != null ? conversacionId : (pendiente != null ? pendiente.conversacionId() : null);
            long version = pendiente != null ? pendiente.versionEventos()
                    : (memoriaService != null && idCerrar != null ? memoriaService.versionDeEventos(idCerrar) : 0L);
            if (!resumenYaGuardado(session, idCerrar, version)) {
                String memoriaId = cierreService.guardarResumen(
                        pendiente, conversacionId, resolverOperadorActual(), clienteDeSesion(session));
                marcarResumenGuardado(session, idCerrar, version);
                auditarResumenGuardado(session, idCerrar, memoriaId);
            }
            retirarPropuestaProcesada(session, idCerrar);
            if (!cerrarYAuditar(session, idCerrar, true)) {
                redireccion.addFlashAttribute(ERROR_CONEXION,
                        Mensajes.texto("cierre.errorTrasGuardar"));
                return "redirect:/home";
            }
            limpiarResumenGuardado(session, idCerrar);
            redireccion.addFlashAttribute(PropuestaMemoriaController.AVISO_MEMORIA,
                    Mensajes.texto("cierre.guardadoNuevo"));
            return "redirect:/home";
        } catch (ExcepcionMemoriaCliente ex) {
            log.warn("No se guardó el resumen de la conversación ({}): {}", ex.codigo(), ex.getMessage());
            auditarResumenRechazado(session, conversacionId, ex);
            redireccion.addFlashAttribute(PropuestaMemoriaController.ERROR_MEMORIA, ex.mensajeOperador());
            if (ex.codigo() == ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE) {
                return "redirect:/home?cierre=1";
            }
            retirarPropuestaProcesada(session, conversacionId);
            return "redirect:/home";
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo guardar el resumen de la conversación: {}", ex.getClass().getSimpleName());
            auditar(EventoAuditoria.MEMORIA_APROBADA, ResultadoAuditoria.ERROR, clienteAuditado(session), conversacionId,
                    "clave", CLAVE_RESUMEN, "motivo", SIN_DATOS);
            redireccion.addFlashAttribute("errorSistema", Mensajes.texto("chat.errorTerminar"));
            return "redirect:/home";
        } finally {
            if (conversacionId != null) {
                controlConcurrencia.liberar(conversacionId);
            }
        }
    }

    /** Termina la conversación sin guardar nada en la memoria del cliente. */
    @PostMapping("/home/terminar/sin-guardar")
    public String terminarSinGuardar(
            Model model,
            HttpSession session,
            HttpServletResponse response,
            RedirectAttributes redireccion
    ) {
        String conversacionId = conversacionDeSesion(session);
        if (conversacionId != null && controlConcurrencia != null && !controlConcurrencia.intentarAdquirir(conversacionId)) {
            return responderTurnoEnCurso(conversacionId, model, session, response);
        }
        try {
            boolean habiaResumen = hayResumenPendiente(session, conversacionId);
            if (!cerrarYAuditar(session, conversacionId, false)) {
                redireccion.addFlashAttribute(ERROR_CONEXION, Mensajes.texto("cierre.error"));
                return "redirect:/home";
            }
            if (habiaResumen) {
                auditarResumenDescartado(session, conversacionId);
            }
            log.info("Conversación terminada por el operador sin guardar resumen.");
            redireccion.addFlashAttribute(PropuestaMemoriaController.AVISO_MEMORIA,
                    Mensajes.texto("cierre.sinResumenNuevo"));
        } finally {
            if (conversacionId != null && controlConcurrencia != null) {
                controlConcurrencia.liberar(conversacionId);
            }
        }
        return "redirect:/home";
    }

    /**
     * RF-52: conecta al agente. Crea una única conversación nueva para el cliente confirmado
     * y genera el saludo con una sola llamada al modelo, incluso ante doble clic. Si el saludo falla,
     * sigue desconectado, sin conversación vacía en sesión y con reintento.
     */
    @PostMapping("/home/conectar")
    public String conectarAgente(
            Model model,
            HttpSession session,
            HttpServletResponse response,
            RedirectAttributes redireccion
    ) {
        if (memoriaService == null || controlConcurrencia == null) {
            return "redirect:/home";
        }
        Object mutex = WebUtils.getSessionMutex(session);
        prepararCatalogos(model);
        Long clienteId = prepararCliente(model, session);
        if (clienteId == null) {
            synchronized (mutex) {
                session.removeAttribute(CONVERSACION_SESION);
            }
            auditar(EventoAuditoria.AGENTE_CONEXION_RECHAZADA_SIN_CLIENTE, ResultadoAuditoria.RECHAZADO, null, null,
                    "motivo", "cliente_requerido");
            return vistaDesconectado(model, Mensajes.texto("chat.requiereCliente"));
        }
        String reservada;
        // Reserva por sesión antes de llamar al modelo: una segunda llamada concurrente ve la reserva
        // y sale sin generar otro saludo ni otra conversación (una sola llamada por conexión).
        synchronized (mutex) {
            if (!clienteId.equals(session.getAttribute(ClienteController.CLIENTE_SESION))
                    || conversacionDeSesion(session) != null || session.getAttribute(RESERVA_CONEXION_SESION) != null) {
                return "redirect:/home";
            }
            reservada = UUID.randomUUID().toString();
            session.setAttribute(RESERVA_CONEXION_SESION, reservada);
        }
        String saludo;
        try {
            saludo = copilotoService.generarSaludo(clienteId, Mensajes.idioma());
        } catch (RuntimeException ex) {
            log.warn("Fallo el saludo del agente al conectar ({}). Se sigue desconectado.", ex.getClass().getSimpleName());
            liberarReserva(session, mutex, reservada);
            auditar(EventoAuditoria.AGENTE_CONECTADO, ResultadoAuditoria.ERROR, clienteId, null,
                    "motivo", "saludo_no_disponible");
            return vistaDesconectado(model, Mensajes.texto("chat.errorConexion"));
        }
        // No revivir el contexto si cambió el cliente o la reserva mientras se esperaba al modelo.
        synchronized (mutex) {
            Long clienteActual = session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long c ? c : null;
            if (!reservada.equals(session.getAttribute(RESERVA_CONEXION_SESION))
                    || !java.util.Objects.equals(clienteId, clienteActual)) {
                liberarReserva(session, mutex, reservada);
                auditar(EventoAuditoria.AGENTE_CONECTADO, ResultadoAuditoria.RECHAZADO, clienteId, null,
                        "motivo", CONTEXTO_DESACTUALIZADO);
                return "redirect:/home";
            }
        }
        Session sesion;
        try {
            sesion = memoriaService.asegurarConversacionConIdReservado(reservada, resolverOperadorActual(), clienteId);
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo crear la conversación al conectar: {}", ex.getClass().getSimpleName());
            liberarReserva(session, mutex, reservada);
            auditar(EventoAuditoria.AGENTE_CONECTADO, ResultadoAuditoria.ERROR, clienteId, null, "motivo", SIN_DATOS);
            return vistaDesconectado(model, Mensajes.texto("chat.errorConsulta"));
        }
        try {
            memoriaService.registrarEventoConexionAgente(
                    sesion.id(), ConversacionMemoriaService.EVENTO_AGENT_CONNECTED, saludo);
        } catch (DataAccessException | MongoException ex) {
            // No confirmar éxito si no se pudo guardar el saludo: se libera la reserva y se permite reintentar.
            log.warn("No se pudo guardar el saludo del agente: {}", ex.getClass().getSimpleName());
            liberarReserva(session, mutex, reservada);
            auditar(EventoAuditoria.AGENTE_CONECTADO, ResultadoAuditoria.ERROR, clienteId, sesion.id(), "motivo", SIN_DATOS);
            return vistaDesconectado(model, Mensajes.texto("chat.errorConexion"));
        }
        synchronized (mutex) {
            Long clienteActual = session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long c ? c : null;
            if (!reservada.equals(session.getAttribute(RESERVA_CONEXION_SESION))
                    || !java.util.Objects.equals(clienteId, clienteActual)) {
                liberarReserva(session, mutex, reservada);
                auditar(EventoAuditoria.AGENTE_CONECTADO, ResultadoAuditoria.RECHAZADO, clienteId, null,
                        "motivo", CONTEXTO_DESACTUALIZADO);
                return "redirect:/home";
            }
            session.setAttribute(CONVERSACION_SESION, sesion.id());
            session.removeAttribute(RESERVA_CONEXION_SESION);
            session.removeAttribute(CONVERSACION_FINALIZADA_SESION);
            session.removeAttribute(CierrePendiente.ATRIBUTO_SESION);
        }
        auditar(EventoAuditoria.AGENTE_CONECTADO, ResultadoAuditoria.OK, clienteId, sesion.id());
        model.addAttribute("saludoAgente", saludo);
        model.addAttribute("conexionEstado", "conectado");
        model.addAttribute("formulario", FormularioConsulta.vacio());
        publicarTurnosEnModelo(model, List.of(), null, sesion.id());
        return "home";
    }

    /** Libera la reserva de conexión solo si sigue siendo la misma (no pisa un contexto nuevo). */
    private void liberarReserva(HttpSession session, Object mutex, String reservada) {
        synchronized (mutex) {
            if (reservada.equals(session.getAttribute(RESERVA_CONEXION_SESION))) {
                session.removeAttribute(RESERVA_CONEXION_SESION);
            }
        }
    }

    private String vistaDesconectado(Model model, String error) {
        model.addAttribute(ERROR_CONEXION, error);
        model.addAttribute("conexionEstado", "desconectado");
        model.addAttribute("formulario", FormularioConsulta.vacio());
        publicarTurnosEnModelo(model, List.of(), null, null);
        return "home";
    }

    /** Resultado del cierre. Uno repetido no vuelve a escribir la despedida ni a contar en la auditoría. */
    private enum Cierre { NUEVO, REPETIDO, FALLIDO }

    /** Cierra con la despedida fija y lo audita. Devuelve {@code false} si no se pudo guardar. */
    private boolean cerrarYAuditar(HttpSession session, @Nullable String conversacionId, boolean conResumen) {
        Cierre cierre = cerrarDefinitivamente(
                session, conversacionId, MensajeConexion.DESPEDIDA.respaldo(Mensajes.idioma()));
        auditarCierre(session, conversacionId, cierre, conResumen);
        return cierre != Cierre.FALLIDO;
    }

    private void auditarCierre(HttpSession session, @Nullable String conversacionId, Cierre cierre, boolean conResumen) {
        if (cierre == Cierre.NUEVO) {
            auditar(EventoAuditoria.AGENTE_DESCONECTADO, ResultadoAuditoria.OK, clienteAuditado(session), conversacionId,
                    "conResumen", String.valueOf(conResumen));
        } else if (cierre == Cierre.FALLIDO && conversacionId != null) {
            auditar(EventoAuditoria.AGENTE_DESCONECTADO, ResultadoAuditoria.ERROR, clienteAuditado(session), conversacionId,
                    "motivo", SIN_DATOS);
        }
    }

    private boolean hayResumenPendiente(HttpSession session, @Nullable String conversacionId) {
        return session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente pendiente
                && pendiente.conversacionId().equals(conversacionId) && !pendiente.esConsultaGeneral();
    }

    private void auditarResumenGuardado(HttpSession session, String conversacionId, @Nullable String memoriaId) {
        auditar(EventoAuditoria.MEMORIA_APROBADA, ResultadoAuditoria.OK, clienteAuditado(session), conversacionId,
                "clave", CLAVE_RESUMEN, "memoriaId", memoriaId);
    }

    private void auditarResumenDescartado(HttpSession session, String conversacionId) {
        auditar(EventoAuditoria.MEMORIA_DESCARTADA, ResultadoAuditoria.OK, clienteAuditado(session), conversacionId,
                "clave", CLAVE_RESUMEN);
    }

    private void auditarResumenRechazado(HttpSession session, @Nullable String conversacionId, ExcepcionMemoriaCliente ex) {
        auditar(EventoAuditoria.MEMORIA_APROBADA, ex.codigo() == ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE
                        ? ResultadoAuditoria.ERROR : ResultadoAuditoria.RECHAZADO,
                clienteAuditado(session), conversacionId,
                "clave", CLAVE_RESUMEN, "motivo", ex.codigo().name().toLowerCase(Locale.ROOT));
    }

    private void auditarTurno(ResultadoAuditoria resultado, @Nullable Long clienteId, @Nullable String conversacionId,
                              TipoBusqueda modalidad, @Nullable String motivo) {
        auditar(EventoAuditoria.TURNO_INICIADO, resultado, clienteId, conversacionId,
                "modalidad", modalidad.codigo(), "modo", MODO_CLASICO, "motivo", motivo);
    }

    /** Traduce la respuesta del canal en vivo: la bitácora dice lo mismo que recibió el navegador. */
    private void auditarCanal(EventoAuditoria evento, ResponseEntity<Map<String, Object>> respuesta,
                              @Nullable Long clienteId, @Nullable String conversacionId, @Nullable String... pares) {
        Object motivo = respuesta.getBody() == null ? null : respuesta.getBody().get("error");
        ResultadoAuditoria resultado = respuesta.getStatusCode().is2xxSuccessful() ? ResultadoAuditoria.OK
                : respuesta.getStatusCode().is5xxServerError() || "cancelacion_no_confirmada".equals(motivo)
                        ? ResultadoAuditoria.ERROR : ResultadoAuditoria.RECHAZADO;
        String[] todos = java.util.Arrays.copyOf(pares, pares.length + 2);
        todos[pares.length] = "motivo";
        todos[pares.length + 1] = motivo == null ? null : motivo.toString();
        auditar(evento, resultado, clienteId, conversacionId, todos);
    }

    /**
     * Registra el evento con parejas clave y valor. Omite las que no tienen valor. Cliente y conversación
     * se indican siempre, también vacíos: la acción puede haberlos cambiado desde que empezó la petición.
     */
    private void auditar(EventoAuditoria evento, ResultadoAuditoria resultado, @Nullable Long clienteId,
                         @Nullable String conversacionId, @Nullable String... pares) {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put("clienteId", clienteId);
        atributos.put("conversacionId", conversacionId);
        for (int i = 0; i < pares.length; i += 2) {
            if (pares[i + 1] != null) {
                atributos.put(pares[i], pares[i + 1]);
            }
        }
        auditoria.registrar(evento, resultado, atributos);
    }

    /** Otra petición puede cerrar la sesión a la vez: la auditoría sigue sin ese dato en vez de fallar. */
    private @Nullable Long clienteAuditado(HttpSession session) {
        try {
            return clienteDeSesion(session);
        } catch (IllegalStateException ex) {
            return null;
        }
    }

    private static @Nullable String conversacionAuditada(HttpSession session) {
        try {
            return conversacionDeSesion(session);
        } catch (IllegalStateException ex) {
            return null;
        }
    }

    /** El identificador llega en la URL: solo se registra si tiene la forma de los que crea el servidor. */
    private static String ejecucionParaAuditoria(String executionId) {
        try {
            return UUID.fromString(executionId).toString();
        } catch (IllegalArgumentException ex) {
            return "no_valido";
        }
    }

    /**
     * RF-53: cierre definitivo idempotente. Registra un único {@code AGENT_DISCONNECTED} (si aún no está
     * cerrada) y deja la conversación de solo lectura, sin reabrirla. Lo usan las rutas nuevas y antiguas.
     */
    private Cierre cerrarDefinitivamente(HttpSession session, @Nullable String conversacionId, String despedida) {
        if (conversacionId == null) {
            return Cierre.FALLIDO;
        }
        boolean nuevo = true;
        if (memoriaService != null) {
            try {
                nuevo = !memoriaService.estaCerrada(conversacionId);
                if (nuevo) {
                    memoriaService.registrarEventoConexionAgente(
                            conversacionId, ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED, despedida);
                }
            } catch (DataAccessException | MongoException ex) {
                // Si falla la escritura no se finge el cierre: se informa y se permite reintentar.
                log.warn("No se pudo guardar la despedida del agente: {}", ex.getClass().getSimpleName());
                return Cierre.FALLIDO;
            }
        }
        synchronized (WebUtils.getSessionMutex(session)) {
            // No quitar otra conversación activa distinta de la que se cierra.
            if (conversacionId.equals(session.getAttribute(CONVERSACION_SESION))) {
                session.removeAttribute(CONVERSACION_SESION);
                session.setAttribute(CONVERSACION_FINALIZADA_SESION, conversacionId);
            }
            // Preservar una propuesta nueva aunque haya cambiado durante el guardado.
            if (session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente cp
                    && cp.conversacionId().equals(conversacionId)) {
                session.removeAttribute(CierrePendiente.ATRIBUTO_SESION);
            }
        }
        return nuevo ? Cierre.NUEVO : Cierre.REPETIDO;
    }

    /**
     * RF-53: desconecta al agente dentro del chat. Bloquea la desconexión durante una respuesta (409).
     * Genera la despedida (fija si el modelo falla), la guarda como {@code AGENT_DISCONNECTED} y cierra
     * la conversación. Solo un cliente identificado con alguna consulta verificada recibe propuesta de
     * resumen; un fallo del resumen no reabre el chat.
     */
    @PostMapping("/home/desconectar")
    public String desconectarAgente(
            @RequestParam(name = "conversacionId", required = false) String conversacionVistaId,
            Model model,
            HttpSession session,
            HttpServletResponse response,
            RedirectAttributes redireccion
    ) {
        String conversacionId = conversacionDeSesion(session);
        String vistaId = conversacionVistaId == null || conversacionVistaId.isBlank()
                ? null : conversacionVistaId.trim();
        if (memoriaService != null) {
            prepararCatalogos(model);
            Long clienteVista = prepararCliente(model, session);
            boolean contextoCambiado = conversacionId == null
                    ? vistaId != null : !conversacionId.equals(vistaId);
            if (contextoCambiado) {
                return responderContextoDesactualizado(
                        "", TipoBusqueda.HIBRIDA, vistaId, clienteVista, model, response);
            }
        }
        if (conversacionId == null) {
            redireccion.addFlashAttribute(ERROR_CONEXION, Mensajes.texto("chat.avisoDesconectado"));
            return "redirect:/home";
        }
        if (controlConcurrencia != null && !controlConcurrencia.intentarAdquirir(conversacionId)) {
            return responderTurnoEnCurso(conversacionId, model, session, response);
        }
        Cierre cierre = Cierre.REPETIDO;
        boolean conResumen = false;
        try {
            Long clienteId = clienteDeSesion(session);
            if (memoriaService != null) {
                boolean propiaYActual = conversacionId.equals(vistaId)
                        && conversacionId.equals(conversacionDeSesion(session))
                        && memoriaService.obtenerConversacionVigentePropia(
                                conversacionId, resolverOperadorActual(), clienteId).isPresent();
                if (!propiaYActual) {
                    return responderContextoDesactualizado(
                            "", TipoBusqueda.HIBRIDA, vistaId, clienteId, model, response);
                }
            }
            // Tras adquirir el bloqueo, comprobar el estado antes del modelo: una conversación ya cerrada
            // no genera otra despedida, evento ni propuesta (cierre único e idempotente).
            boolean yaCerrada = memoriaService != null && memoriaService.estaCerrada(conversacionId);
            // Leer la versión antes del evento de cierre para la regla de reintento por conversación y versión.
            long versionAntes = memoriaService != null ? memoriaService.versionDeEventos(conversacionId) : 0L;
            String despedida = yaCerrada ? MensajeConexion.DESPEDIDA.respaldo(Mensajes.idioma()) : copilotoService.generarDespedida(Mensajes.idioma());
            cierre = cerrarDefinitivamente(session, conversacionId, despedida);
            if (cierre == Cierre.FALLIDO) {
                redireccion.addFlashAttribute(ERROR_CONEXION, Mensajes.texto("cierre.error"));
                return "redirect:/home";
            }
            // Si el resumen de esta versión ya se guardó y solo falló el cierre, reintentar únicamente la despedida.
            boolean yaGuardado = resumenYaGuardado(session, conversacionId, versionAntes);
            if (yaGuardado) {
                limpiarResumenGuardado(session, conversacionId);
            }
            if (!yaCerrada && !yaGuardado && cierreService != null && memoriaService != null && clienteId != null) {
                try {
                    CierrePendiente pendiente = cierreService.preparar(
                            conversacionId, resolverOperadorActual(), clienteId);
                    if (!pendiente.esConsultaGeneral()) {
                        // Bajo mutex, comprobar que siguen correspondiendo conversación y cliente antes de
                        // publicar: si el contexto cambió (otra pestaña conectó o se quitó el cliente) se
                        // conserva lo nuevo y no se deja la propuesta de A ni se redirige a su tarjeta.
                        synchronized (WebUtils.getSessionMutex(session)) {
                            String activaId = conversacionDeSesion(session);
                            String finalizadaId = session.getAttribute(CONVERSACION_FINALIZADA_SESION) instanceof String f ? f : null;
                            Object clienteActual = session.getAttribute(ClienteController.CLIENTE_SESION);
                            if ((conversacionId.equals(activaId) || conversacionId.equals(finalizadaId))
                                    && java.util.Objects.equals(clienteId, clienteActual)) {
                                session.setAttribute(CierrePendiente.ATRIBUTO_SESION, pendiente);
                                conResumen = true;
                            }
                        }
                    }
                } catch (ExcepcionMemoriaCliente ex) {
                    log.info("Sin propuesta de resumen al desconectar ({}).", ex.codigo());
                } catch (DataAccessException | MongoException ex) {
                    log.warn("No se pudo preparar el resumen al desconectar: {}", ex.getClass().getSimpleName());
                }
            }
            redireccion.addFlashAttribute("despedidaAgente", despedida);
            redireccion.addFlashAttribute("conexionEstado", "desconectado");
            return conResumen ? "redirect:/home?cierreInline=1" : "redirect:/home";
        } finally {
            if (controlConcurrencia != null) {
                controlConcurrencia.liberar(conversacionId);
            }
            // Aquí ya se sabe si se propuso un resumen, y el cierre se anota aunque falle esa propuesta.
            auditarCierre(session, conversacionId, cierre, conResumen);
        }
    }

    /** RF-53: guarda el resumen propuesto tras desconectar, con la aprobación del operador. */
    @PostMapping("/home/desconectar/guardar")
    public String guardarResumenTrasDesconectar(
            @RequestParam(name = "conversacionId", required = false) String conversacionIdParam,
            @RequestParam(name = "version", required = false) Long versionParam,
            Model model,
            HttpSession session,
            HttpServletResponse response,
            RedirectAttributes redireccion
    ) {
        if (cierreService == null
                || !(session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente pendiente)
                || conversacionIdParam == null || versionParam == null
                || !conversacionIdParam.equals(pendiente.conversacionId())
                || versionParam.longValue() != pendiente.versionEventos()) {
            // Propuesta ausente, antigua, ajena o doble envío: no usar la activa por defecto ni borrar otra.
            return "redirect:/home";
        }
        String conversacionId = pendiente.conversacionId();
        if (controlConcurrencia != null && !controlConcurrencia.intentarAdquirir(conversacionId)) {
            return responderTurnoEnCurso(conversacionId, model, session, response);
        }
        try {
            // Revalidar dentro del bloqueo: una sola decisión (sin pendiente, versión antigua o reenvío).
            if (!(session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente actual)
                    || !actual.conversacionId().equals(conversacionId)
                    || actual.versionEventos() != versionParam.longValue()) {
                return "redirect:/home";
            }
            long version = actual.versionEventos();
            if (!resumenYaGuardado(session, conversacionId, version)) {
                String memoriaId = cierreService.guardarResumen(
                        actual, conversacionId, resolverOperadorActual(), clienteDeSesion(session));
                marcarResumenGuardado(session, conversacionId, version);
                auditarResumenGuardado(session, conversacionId, memoriaId);
            }
            retirarPropuestaProcesada(session, conversacionId);
            if (!cerrarYAuditar(session, conversacionId, true)) {
                redireccion.addFlashAttribute(ERROR_CONEXION,
                        Mensajes.texto("cierre.errorTrasGuardar"));
                return "redirect:/home";
            }
            limpiarResumenGuardado(session, conversacionId);
            redireccion.addFlashAttribute(PropuestaMemoriaController.AVISO_MEMORIA,
                    Mensajes.texto("cierre.guardado"));
            return "redirect:/home";
        } catch (ExcepcionMemoriaCliente ex) {
            log.warn("No se guardó el resumen tras desconectar ({}): {}", ex.codigo(), ex.getMessage());
            auditarResumenRechazado(session, conversacionId, ex);
            redireccion.addFlashAttribute(PropuestaMemoriaController.ERROR_MEMORIA, ex.mensajeOperador());
            retirarPropuestaProcesada(session, conversacionId);
            return "redirect:/home";
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo guardar el resumen tras desconectar: {}", ex.getClass().getSimpleName());
            auditar(EventoAuditoria.MEMORIA_APROBADA, ResultadoAuditoria.ERROR, clienteAuditado(session), conversacionId,
                    "clave", CLAVE_RESUMEN, "motivo", SIN_DATOS);
            redireccion.addFlashAttribute("errorSistema", Mensajes.texto("chat.errorTerminar"));
            return "redirect:/home";
        } finally {
            if (controlConcurrencia != null) {
                controlConcurrencia.liberar(conversacionId);
            }
        }
    }

    /** RF-53: descarta la propuesta de resumen tras desconectar sin persistir nada. */
    @PostMapping("/home/desconectar/sin-guardar")
    public String descartarResumenTrasDesconectar(
            @RequestParam(name = "conversacionId", required = false) String conversacionIdParam,
            @RequestParam(name = "version", required = false) Long versionParam,
            Model model, HttpSession session, HttpServletResponse response, RedirectAttributes redireccion) {
        if (conversacionIdParam == null || versionParam == null) {
            return "redirect:/home";
        }
        // Mismo bloqueo que Guardar: una sola decisión por conversación.
        if (controlConcurrencia != null && !controlConcurrencia.intentarAdquirir(conversacionIdParam)) {
            return responderTurnoEnCurso(conversacionIdParam, model, session, response);
        }
        try {
            if (!propuestaDeCierreValida(session, conversacionIdParam, versionParam)) {
                return "redirect:/home";
            }
            // Consumir la propuesta válida aunque la conversación ya esté cerrada; el evento es idempotente.
            if (!cerrarYAuditar(session, conversacionIdParam, false)) {
                redireccion.addFlashAttribute(ERROR_CONEXION, Mensajes.texto("cierre.error"));
                return "redirect:/home";
            }
            auditarResumenDescartado(session, conversacionIdParam);
            redireccion.addFlashAttribute(PropuestaMemoriaController.AVISO_MEMORIA,
                    Mensajes.texto("cierre.finalizado"));
            return "redirect:/home";
        } finally {
            if (controlConcurrencia != null) {
                controlConcurrencia.liberar(conversacionIdParam);
            }
        }
    }

    /** La propuesta vista sigue vigente: exige un pendiente coincidente; sin él no hay decisión ni efecto. */
    private boolean propuestaDeCierreValida(HttpSession session, String conversacionId, Long version) {
        return session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente p
                && conversacionId.equals(p.conversacionId()) && version.longValue() == p.versionEventos();
    }

    /** Retira bajo mutex solo la propuesta procesada, conservando una nueva aunque haya cambiado. */
    private void retirarPropuestaProcesada(HttpSession session, String conversacionId) {
        synchronized (WebUtils.getSessionMutex(session)) {
            if (session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente cp
                    && cp.conversacionId().equals(conversacionId)) {
                session.removeAttribute(CierrePendiente.ATRIBUTO_SESION);
            }
        }
    }

    /** Regla común de reintento: misma conversación y versión ya guardada → solo cerrar, sin re-guardar. */
    private boolean resumenYaGuardado(HttpSession session, String conversacionId, long version) {
        return session.getAttribute(RESUMEN_GUARDADO_SESION) instanceof String s
                && s.equals(conversacionId + ":" + version);
    }

    private void marcarResumenGuardado(HttpSession session, String conversacionId, long version) {
        synchronized (WebUtils.getSessionMutex(session)) {
            session.setAttribute(RESUMEN_GUARDADO_SESION, conversacionId + ":" + version);
        }
    }

    private void limpiarResumenGuardado(HttpSession session, String conversacionId) {
        synchronized (WebUtils.getSessionMutex(session)) {
            if (session.getAttribute(RESUMEN_GUARDADO_SESION) instanceof String s && s.startsWith(conversacionId + ":")) {
                session.removeAttribute(RESUMEN_GUARDADO_SESION);
            }
        }
    }

    /** Conserva la entrada interna existente; el POST web añade la conversación visible. */
    public String procesarConsulta(
            String consulta,
            String modo,
            Model model,
            HttpSession session,
            HttpServletResponse response
    ) {
        return procesarConsulta(consulta, modo, conversacionDeSesion(session), null, model, session, response);
    }

    @PostMapping("/home")
    public String procesarConsulta(
            @RequestParam(name = "consulta", required = false) String consulta,
            @RequestParam(name = "modo", required = false) String modo,
            @RequestParam(name = "conversacionId", required = false) String conversacionVistaId,
            @RequestParam(name = "envioId", required = false) String envioIdParam,
            Model model,
            HttpSession session,
            HttpServletResponse response
    ) {
        prepararCatalogos(model);
        UUID envioId = normalizarEnvio(envioIdParam);
        model.addAttribute("envioId", envioId.toString());
        Long clienteId = prepararCliente(model, session);

        TipoBusqueda modalidad = resolverModalidadSegura(modo);
        // RF-52: desconectado impide enviar turnos, también en servidor. Sin conversación activa no se
        // procesa la consulta; el operador debe conectar al agente primero.
        // RF-53: una conversación cerrada tampoco admite turnos; se comprueba el estado al enviar.
        String activaId = conversacionDeSesion(session);
        String vistaId = conversacionVistaId == null || conversacionVistaId.isBlank()
                ? null : conversacionVistaId.trim();
        if (memoriaService != null && controlConcurrencia != null) {
            if (clienteId == null) {
                session.removeAttribute(CONVERSACION_SESION);
                auditarTurno(ResultadoAuditoria.RECHAZADO, null, activaId, modalidad, "cliente_requerido");
                return vistaDesconectado(model, Mensajes.texto("chat.requiereCliente"));
            }
            boolean contextoCambiado = activaId == null ? vistaId != null : !activaId.equals(vistaId);
            if (contextoCambiado) {
                auditarTurno(ResultadoAuditoria.RECHAZADO, clienteId, activaId, modalidad, CONTEXTO_DESACTUALIZADO);
                return responderContextoDesactualizado(consulta, modalidad, vistaId, clienteId, model, response);
            }
            boolean abierta;
            boolean cerrada = false;
            try {
                String operadorGuard = resolverOperadorActual();
                boolean propia = activaId != null && memoriaService.obtenerConversacionVigentePropia(
                        activaId, operadorGuard, clienteId).isPresent();
                cerrada = propia && memoriaService.estaCerrada(activaId);
                abierta = propia && !cerrada;
            } catch (DataAccessException | MongoException ex) {
                auditarTurno(ResultadoAuditoria.ERROR, clienteId, activaId, modalidad, SIN_DATOS);
                publicarFalloDeConocimiento(model, consulta, modalidad, activaId, ex);
                return "home";
            }
            synchronized (WebUtils.getSessionMutex(session)) {
                if (!contextoDeSesionCoincide(session, vistaId, clienteId)) {
                    auditarTurno(ResultadoAuditoria.RECHAZADO, clienteId, activaId, modalidad, CONTEXTO_DESACTUALIZADO);
                    return responderContextoDesactualizado(consulta, modalidad, vistaId, clienteId, model, response);
                }
                if (!abierta) {
                    session.removeAttribute(CONVERSACION_SESION);
                    if (cerrada) {
                        session.setAttribute(CONVERSACION_FINALIZADA_SESION, activaId);
                    }
                }
            }
            if (!abierta) {
                auditarTurno(ResultadoAuditoria.RECHAZADO, clienteId, activaId, modalidad, "desconectado");
                cargarTurnosConversacionActiva(model, session, clienteId);
                model.addAttribute("formulario", new FormularioConsulta(consulta == null ? "" : consulta, modalidad.codigo()));
                model.addAttribute(ERROR_CONEXION, Mensajes.texto("chat.avisoDesconectado"));
                model.addAttribute("conexionEstado", "desconectado");
                return "home";
            }
        }
        if (consulta == null || consulta.isBlank()) {
            auditarTurno(ResultadoAuditoria.RECHAZADO, clienteId, activaId, modalidad, "consulta_vacia");
            cargarTurnosConversacionActiva(model, session, clienteId);
            model.addAttribute("formulario", new FormularioConsulta(consulta == null ? "" : consulta, modalidad.codigo()));
            model.addAttribute("errorValidacion", Mensajes.texto("chat.vacia"));
            return "home";
        }

        String consultaLimpia = consulta.trim();
        if (memoriaService == null || controlConcurrencia == null) {
            auditarTurno(ResultadoAuditoria.OK, clienteId, null, modalidad, null);
            ejecutarTurnoSinMemoria(consulta, consultaLimpia, modalidad, clienteId, model);
            return "home";
        }

        String operador = resolverOperadorActual();
        // RF-52: la conversación activa ya se validó (existente, vigente, propia, abierta y del cliente
        // actual). No se crea otra conversación al enviar.
        String conversacionId = activaId;

        if (!controlConcurrencia.intentarAdquirir(conversacionId)) {
            log.info("Turno concurrente rechazado con 409 sobre la conversación activa {}", conversacionId);
            auditarTurno(ResultadoAuditoria.RECHAZADO, clienteId, conversacionId, modalidad, TURNO_EN_CURSO);
            response.setStatus(HttpStatus.CONFLICT.value());
            List<VistaTurno> turnosPrevios = memoriaService.listarTurnosDeConversacion(conversacionId, zonaHoraria);
            publicarTurnosEnModelo(model, turnosPrevios, null, conversacionId);
            publicarRastroGuardado(model, conversacionId, turnosPrevios.size());
            publicarConexionAgente(model, conversacionId);
            model.addAttribute("avisoConcurrencia", Mensajes.texto("chat.concurrente"));
            model.addAttribute("formulario", new FormularioConsulta(consulta, modalidad.codigo()));
            return "home";
        }

        boolean iniciado = false;
        try {
            boolean propia;
            boolean cerrada;
            try {
                propia = vistaId != null && memoriaService.obtenerConversacionVigentePropia(
                        vistaId, operador, clienteId).isPresent();
                cerrada = propia && memoriaService.estaCerrada(vistaId);
            } catch (DataAccessException | MongoException ex) {
                auditarTurno(ResultadoAuditoria.ERROR, clienteId, conversacionId, modalidad, SIN_DATOS);
                publicarFalloDeConocimiento(model, consulta, modalidad, vistaId, ex);
                return "home";
            }

            String clave = claveEnvio(conversacionId, envioId, consultaLimpia, modalidad);
            EnvioReciente reciente;
            synchronized (WebUtils.getSessionMutex(session)) {
                if (!propia || cerrada || !contextoDeSesionCoincide(session, vistaId, clienteId)) {
                    auditarTurno(ResultadoAuditoria.RECHAZADO, clienteId, activaId, modalidad, CONTEXTO_DESACTUALIZADO);
                    return responderContextoDesactualizado(consulta, modalidad, vistaId, clienteId, model, response);
                }
                reciente = recuperarEnvio(session, clave);
                if (reciente == null) {
                    // Nunca retirar una propuesta creada para otra conversación durante las lecturas.
                    retirarPropuestaProcesada(session, conversacionId);
                }
            }
            VistaTurno envioPrevio = reciente == null ? null : reciente.vista();
            ServicioEjecucionAgente.Ejecucion previa = ejecucionPrevia(clave, reciente);
            if (previa != null) {
                if (!operador.equals(previa.operador()) || !Objects.equals(clienteId, previa.clienteId())) {
                    auditarTurno(ResultadoAuditoria.RECHAZADO, clienteId, activaId, modalidad, CONTEXTO_DESACTUALIZADO);
                    return responderContextoDesactualizado(consulta, modalidad, vistaId, clienteId, model, response);
                }
                if (envioPrevio == null && previa.terminal()) {
                    VistaTurno resultadoPrevio = previa.resultado();
                    envioPrevio = resultadoPrevio != null ? resultadoPrevio : turnoGuardado(previa);
                }
                if (envioPrevio == null) {
                    auditarTurno(ResultadoAuditoria.RECHAZADO, clienteId, conversacionId, modalidad, TURNO_EN_CURSO);
                    response.setStatus(HttpStatus.CONFLICT.value());
                    model.addAttribute("avisoConcurrencia", Mensajes.texto("chat.concurrente"));
                    model.addAttribute("formulario", new FormularioConsulta(consulta, modalidad.codigo()));
                    return "home";
                }
            }
            if (envioPrevio != null) {
                VistaTurno vistaActual = envioPrevio;
                List<VistaTurno> turnos = memoriaService.listarTurnosDeConversacion(conversacionId, zonaHoraria);
                publicarTurnosEnModelo(model, turnos.isEmpty() ? List.of(vistaActual) : turnos, vistaActual, conversacionId);
                if (!turnos.isEmpty()) {
                    publicarRastroGuardado(model, conversacionId, turnos.size());
                }
                publicarConexionAgente(model, conversacionId);
                String textoEnCaja = vistaActual.esFalloModelo() ? consulta : "";
                model.addAttribute("formulario", new FormularioConsulta(textoEnCaja, modalidad.codigo()));
                model.addAttribute("envioId", UUID.randomUUID().toString());
                return "home";
            }

            var sesionActiva = memoriaService.asegurarConversacionConIdReservado(conversacionId, operador, clienteId);
            memoriaService.asignarTituloSiFalta(sesionActiva.id(), consultaLimpia);

            auditarTurno(ResultadoAuditoria.OK, clienteId, conversacionId, modalidad, null);
            iniciado = true;
            String turnId = UUID.randomUUID().toString();
            java.util.concurrent.atomic.AtomicReference<RespuestaCopiloto> respuestaRef = new java.util.concurrent.atomic.AtomicReference<>();
            cloud.bigfito.rag.service.actividad.ActividadTurno.ejecutar(
                    cloud.bigfito.rag.service.actividad.NotificadorActividad.NULO, turnId,
                    () -> respuestaRef.set(copilotoService.responder(
                            consultaLimpia, modalidad, clienteId, sesionActiva.id())));
            RespuestaCopiloto respuesta = respuestaRef.get();
            VistaTurno vistaActual = VistaTurno.desde(respuesta, zonaHoraria);
            // Registrar antes de repintar: un fallo al listar no debe repetir modelo ni escritura al reintentar.
            Referencia referencia = ejecuciones == null ? null : ejecuciones.registrarResultado(
                    clave, vistaActual, conversacionId, operador, clienteId, turnId, modalidad);
            guardarEnvio(session, clave, new EnvioReciente(vistaActual, referencia, turnId));
            List<VistaTurno> turnos = memoriaService.listarTurnosDeConversacion(sesionActiva.id(), zonaHoraria);
            publicarTurnosEnModelo(model, turnos.isEmpty() ? List.of(vistaActual) : turnos, vistaActual, sesionActiva.id());
            if (!turnos.isEmpty()) {
                publicarRastroGuardado(model, sesionActiva.id(), turnos.size());
            }
            publicarConexionAgente(model, sesionActiva.id());

            String textoEnCaja = respuesta.estado() == EstadoRespuestaCopiloto.FALLO_MODELO
                    ? consulta
                    : "";
            model.addAttribute("formulario", new FormularioConsulta(textoEnCaja, modalidad.codigo()));
            model.addAttribute("envioId", UUID.randomUUID().toString());
        } catch (RuntimeException ex) {
            if (!iniciado) {
                auditarTurno(ResultadoAuditoria.ERROR, clienteId, conversacionId, modalidad, SIN_DATOS);
            }
            publicarFalloDeConocimiento(model, consulta, modalidad, conversacionId, ex);
        } finally {
            controlConcurrencia.liberar(conversacionId);
        }

        return "home";
    }

    /**
     * Inicio del turno en vivo. Comparte con POST /home la titularidad, el contexto, el envioId
     * y la reserva. Responde antes de que termine el hilo del turno.
     */
    @PostMapping("/home/ejecuciones")
    public ResponseEntity<Map<String, Object>> iniciarEjecucion(
            @RequestParam(name = "consulta", required = false) String consulta,
            @RequestParam(name = "modo", required = false) String modo,
            @RequestParam(name = "conversacionId", required = false) String conversacionVistaId,
            @RequestParam(name = "envioId", required = false) String envioIdParam,
            HttpSession session
    ) {
        // Antes de procesar: un rechazo puede retirar la conversación de la sesión.
        Long clienteId = clienteAuditado(session);
        String conversacionId = conversacionAuditada(session);
        ResponseEntity<Map<String, Object>> respuesta =
                iniciarTurnoEnVivo(consulta, modo, conversacionVistaId, envioIdParam, session);
        Map<String, Object> cuerpo = respuesta.getBody();
        // Un reenvío devuelve la ejecución existente: no inicia otro turno.
        if (cuerpo == null || !Boolean.TRUE.equals(cuerpo.get("repetido"))) {
            Object executionId = cuerpo == null ? null : cuerpo.get("executionId");
            auditarCanal(EventoAuditoria.TURNO_INICIADO, respuesta, clienteId, conversacionId,
                    "modalidad", resolverModalidadSegura(modo).codigo(), "modo", MODO_SSE,
                    "executionId", executionId == null ? null : executionId.toString());
        }
        return respuesta;
    }

    private ResponseEntity<Map<String, Object>> iniciarTurnoEnVivo(
            @Nullable String consulta, @Nullable String modo, @Nullable String conversacionVistaId,
            @Nullable String envioIdParam, HttpSession session
    ) {
        if (consulta == null || consulta.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "consulta_vacia"));
        }
        String consultaLimpia = consulta.trim();
        TipoBusqueda modalidad = resolverModalidadSegura(modo);
        UUID envioId = normalizarEnvio(envioIdParam);
        String capturada;
        Long clienteId;
        synchronized (WebUtils.getSessionMutex(session)) {
            capturada = conversacionDeSesion(session);
            clienteId = clienteDeSesion(session);
            if (clienteId == null) {
                session.removeAttribute(CONVERSACION_SESION);
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                        "error", "cliente_requerido", "mensaje", Mensajes.texto("chat.requiereCliente")));
            }
            String vistaId = conversacionVistaId == null || conversacionVistaId.isBlank()
                    ? capturada : conversacionVistaId.trim();
            if (capturada == null || !capturada.equals(vistaId) || !contextoDeSesionCoincide(session, capturada, clienteId)) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "contexto_desactualizado"));
            }
        }
        ResponseEntity<Map<String, Object>> rechazo = validarCanal(session, capturada, null);
        if (rechazo != null) {
            return rechazo;
        }
        String operador = resolverOperadorActual();
        String clave = claveEnvio(capturada, envioId, consultaLimpia, modalidad);
        ServicioEjecucionAgente.Ejecucion existente = ejecucionPrevia(clave, recuperarEnvio(session, clave));
        if (existente != null) {
            if (!operador.equals(existente.operador()) || !Objects.equals(clienteId, existente.clienteId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "ajeno"));
            }
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                    "executionId", existente.executionId(),
                    "conversationId", capturada,
                    "envioId", envioId.toString(),
                    "estado", existente.estado(),
                    "repetido", true));
        }
        if (!controlConcurrencia.intentarAdquirir(capturada)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "error", "turno_en_curso",
                    "mensaje", Mensajes.texto("chat.concurrente")));
        }
        synchronized (WebUtils.getSessionMutex(session)) {
            if (!capturada.equals(conversacionDeSesion(session))
                    || !Objects.equals(clienteId, session.getAttribute(ClienteController.CLIENTE_SESION))) {
                controlConcurrencia.liberar(capturada);
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "contexto_desactualizado"));
            }
        }
        ServicioEjecucionAgente.Arranque arranque;
        try {
            arranque = ejecuciones.iniciar(
                    operador, clienteId, capturada, envioId.toString(), consultaLimpia, modalidad, true);
        } catch (RuntimeException ex) {
            controlConcurrencia.liberar(capturada);
            log.warn("No se pudo iniciar el turno ({})", ex.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "arranque"));
        }
        // Tras delegar, solo el trabajador puede liberar la reserva, incluso si caduca la sesión.
        if (arranque.repetido() || arranque.error() != null) {
            controlConcurrencia.liberar(capturada);
        }
        if ("turno_en_curso".equals(arranque.error())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "error", "turno_en_curso",
                    "mensaje", Mensajes.texto("chat.concurrente")));
        }
        guardarEnvio(session, clave, new EnvioReciente(null, arranque.referencia(), null));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                "executionId", arranque.executionId(),
                "conversationId", capturada,
                "envioId", envioId.toString(),
                "estado", arranque.estado(),
                "repetido", arranque.repetido()));
    }

    @GetMapping(value = "/home/ejecuciones/{executionId}/eventos", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> eventos(
            @PathVariable String executionId,
            @RequestHeader(name = "Last-Event-ID", required = false) String ultimoEvento,
            @RequestParam(name = "conversacionId", required = false) String conversacionVistaId,
            HttpSession session
    ) {
        ServicioEjecucionAgente.Ejecucion ejecucion = ejecucionPropia(executionId, session);
        if (ejecucion == null) {
            return ResponseEntity.notFound().build();
        }
        ResponseEntity<Map<String, Object>> rechazo = validarCanal(session, conversacionVistaId, ejecucion);
        if (rechazo != null) {
            return ResponseEntity.status(rechazo.getStatusCode()).build();
        }
        if (!ejecucion.eventosVigentes() || ejecucion.hayRecorte(ultimo(ultimoEvento))) {
            return ResponseEntity.status(HttpStatus.GONE).build();
        }
        SseEmitter canal = new SseEmitter(0L);
        ejecucion.reproducir(canal, ultimo(ultimoEvento));
        return ResponseEntity.ok(canal);
    }

    @PostMapping("/home/ejecuciones/{executionId}/cancelacion")
    public ResponseEntity<Map<String, Object>> cancelarEjecucion(
            @PathVariable String executionId,
            @RequestParam(name = "conversacionId", required = false) String conversacionVistaId,
            HttpSession session
    ) {
        ResponseEntity<Map<String, Object>> respuesta = cancelarTurnoEnVivo(executionId, conversacionVistaId, session);
        auditarCanal(EventoAuditoria.TURNO_CANCELADO, respuesta, clienteAuditado(session), conversacionAuditada(session),
                "executionId", ejecucionParaAuditoria(executionId));
        return respuesta;
    }

    private ResponseEntity<Map<String, Object>> cancelarTurnoEnVivo(
            String executionId, @Nullable String conversacionVistaId, HttpSession session
    ) {
        ServicioEjecucionAgente.Ejecucion ejecucion = ejecucionPropia(executionId, session);
        if (ejecucion == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "no_encontrada"));
        }
        ResponseEntity<Map<String, Object>> rechazo = validarCanal(session, conversacionVistaId, ejecucion);
        if (rechazo != null) {
            return rechazo;
        }
        if (ejecucion.cancelacionPendiente()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "error", "pendiente",
                    "executionId", executionId,
                    "estado", ejecucion.estado()));
        }
        boolean aceptada = ejecuciones.cancelar(ejecucion);
        if (ejecucion.cancelacionPendiente()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "error", "pendiente",
                    "executionId", executionId,
                    "estado", ejecucion.estado()));
        }
        if (!aceptada && !"CANCELADA".equals(ejecucion.estado())) {
            if (!ejecucion.terminal()) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                        "error", "cancelacion_no_confirmada", "executionId", executionId, "estado", ejecucion.estado()));
            }
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "error", "ya_terminada",
                    "executionId", executionId,
                    "estado", ejecucion.estado()));
        }
        return ResponseEntity.accepted().body(Map.of(
                "executionId", executionId,
                "estado", "CANCELADA",
                "marca", ServicioEjecucionAgente.MARCA));
    }

    @GetMapping("/home/ejecuciones/{executionId}")
    public ResponseEntity<Map<String, Object>> recuperarEjecucion(
            @PathVariable String executionId,
            @RequestParam(name = "conversacionId", required = false) String conversacionVistaId,
            HttpSession session
    ) {
        ResponseEntity<Map<String, Object>> respuesta = recuperarTurnoEnVivo(executionId, conversacionVistaId, session);
        Object estado = respuesta.getBody() == null ? null : respuesta.getBody().get("estado");
        auditarCanal(EventoAuditoria.TURNO_RECUPERADO, respuesta, clienteAuditado(session), conversacionAuditada(session),
                "executionId", ejecucionParaAuditoria(executionId), "estado", estado == null ? null : estado.toString());
        return respuesta;
    }

    private ResponseEntity<Map<String, Object>> recuperarTurnoEnVivo(
            String executionId, @Nullable String conversacionVistaId, HttpSession session
    ) {
        ServicioEjecucionAgente.Ejecucion ejecucion = ejecucionPropia(executionId, session);
        if (ejecucion == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "no_encontrada"));
        }
        ResponseEntity<Map<String, Object>> rechazo = validarCanal(session, conversacionVistaId, ejecucion);
        if (rechazo != null) {
            return rechazo;
        }
        if (!ejecucion.terminal()) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                    "executionId", executionId, "estado", "RUNNING"));
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("executionId", executionId);
        cuerpo.put("conversationId", ejecucion.conversationId());
        cuerpo.put("estado", ejecucion.estado());
        if (ejecucion.falloDeVectores()) {
            cuerpo.put("motivo", "VECTORES_NO_DISPONIBLES");
            cuerpo.put("mensaje", Mensajes.texto("fuentes.errorVectores"));
            return ResponseEntity.ok(cuerpo);
        }
        VistaTurno guardada = turnoGuardado(ejecucion);
        if ("CANCELADA".equals(ejecucion.estado())) {
            cuerpo.put("marca", ServicioEjecucionAgente.MARCA);
            if (guardada != null) {
                cuerpo.put("consulta", guardada.consulta());
                cuerpo.put("mensaje", guardada.mensajeVisible());
            }
            return ResponseEntity.ok(cuerpo);
        }
        VistaTurno resultadoEjecucion = ejecucion.resultado();
        if (resultadoEjecucion != null) {
            cuerpo.put("turno", resultadoEjecucion.paraInterfaz(zonaHoraria));
        } else if (guardada != null) {
            cuerpo.put("turno", guardada.paraInterfaz(zonaHoraria));
        }
        return ResponseEntity.ok(cuerpo);
    }

    private @Nullable ServicioEjecucionAgente.Ejecucion ejecucionPrevia(String clave, @Nullable EnvioReciente reciente) {
        if (ejecuciones == null) {
            return null;
        }
        if (reciente != null && reciente.referencia() != null) {
            return ejecuciones.recuperar(reciente.referencia());
        }
        return ejecuciones.buscarPorClave(clave);
    }

    private @Nullable ServicioEjecucionAgente.Ejecucion ejecucionPropia(String executionId, HttpSession session) {
        if (ejecuciones == null) {
            return null;
        }
        var existente = ejecuciones.buscar(executionId);
        if (existente != null) {
            return existente;
        }
        synchronized (WebUtils.getSessionMutex(session)) {
            if (session.getAttribute(ENVIOS_RECIENTES_SESION) instanceof Map<?, ?> envios) {
                for (Object valor : envios.values()) {
                    if (valor instanceof EnvioReciente envio && envio.referencia() != null
                            && executionId.equals(envio.referencia().executionId())) {
                        return ejecuciones.recuperar(envio.referencia());
                    }
                }
            }
        }
        return null;
    }

    private @Nullable VistaTurno turnoGuardado(ServicioEjecucionAgente.Ejecucion ejecucion) {
        if (memoriaService == null) {
            return null;
        }
        return memoriaService.vistaDelTurno(ejecucion.conversationId(), ejecucion.turnId(), zonaHoraria).orElse(null);
    }

    private static long ultimo(@Nullable String ultimoEvento) {
        if (ultimoEvento == null || ultimoEvento.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(ultimoEvento.trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * Titularidad, cliente y conversación capturados. {@code ejecucion} nulo solo valida el inicio.
     */
    private @Nullable ResponseEntity<Map<String, Object>> validarCanal(
            HttpSession session,
            @Nullable String conversacionVistaId,
            @Nullable ServicioEjecucionAgente.Ejecucion ejecucion
    ) {
        if (memoriaService == null || controlConcurrencia == null || ejecuciones == null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "desconectado"));
        }
        Long clienteId = clienteDeSesion(session);
        String activaId = conversacionDeSesion(session);
        String vistaId = conversacionVistaId == null || conversacionVistaId.isBlank() ? activaId : conversacionVistaId.trim();
        if (ejecucion == null && (activaId == null || !activaId.equals(vistaId)
                || !contextoDeSesionCoincide(session, vistaId, clienteId))) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "contexto_desactualizado"));
        }
        if (ejecucion != null) {
            if (!ejecucion.operador().equals(resolverOperadorActual())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "ajeno"));
            }
            if (!Objects.equals(ejecucion.clienteId(), clienteId) || !Objects.equals(ejecucion.conversationId(), activaId)) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "contexto_desactualizado"));
            }
        }
        String conversacionId = ejecucion == null ? activaId : ejecucion.conversationId();
        try {
            String operador = resolverOperadorActual();
            boolean propia = memoriaService.obtenerConversacionVigentePropia(conversacionId, operador, clienteId).isPresent();
            if (!propia || memoriaService.estaCerrada(conversacionId)) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "desconectado"));
            }
        } catch (DataAccessException | MongoException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "conocimiento"));
        }
        return null;
    }

    private void ejecutarTurnoSinMemoria(
            String consultaOriginal,
            String consultaLimpia,
            TipoBusqueda modalidad,
            @Nullable Long clienteId,
            Model model
    ) {
        try {
            RespuestaCopiloto respuesta = clienteId == null
                    ? copilotoService.responder(consultaLimpia, modalidad)
                    : copilotoService.responder(consultaLimpia, modalidad, clienteId);
            VistaTurno vista = VistaTurno.desde(respuesta, zonaHoraria);
            publicarTurnosEnModelo(model, List.of(vista), vista, null);

            String textoEnCaja = respuesta.estado() == EstadoRespuestaCopiloto.FALLO_MODELO
                    ? consultaOriginal
                    : "";
            model.addAttribute("formulario", new FormularioConsulta(textoEnCaja, modalidad.codigo()));
        } catch (RuntimeException ex) {
            publicarFalloDeConocimiento(model, consultaOriginal, modalidad, null, ex);
        }
    }

    private void sincronizarConversacionSolicitada(@Nullable String conversacionIdParam, HttpSession session) {
        if (memoriaService == null || conversacionIdParam == null || conversacionIdParam.isBlank()) {
            return;
        }
        String operador = resolverOperadorActual();
        try {
            memoriaService.obtenerConversacionPropiaPorId(conversacionIdParam, operador).ifPresent(sesion -> {
                // RF-53: una conversación cerrada solo se lee; no se reabre ni sustituye a otra activa.
                if (memoriaService.estaCerrada(sesion.id())) {
                    session.setAttribute(CONVERSACION_FINALIZADA_SESION, sesion.id());
                    return;
                }
                Long clienteConversacion = ConversacionMemoriaService.extraerClienteId(sesion);
                if (clienteConversacion == null) {
                    session.removeAttribute(CONVERSACION_SESION);
                    session.setAttribute(CONVERSACION_FINALIZADA_SESION, sesion.id());
                } else if (clienteConfirmado(clienteConversacion)) {
                    session.setAttribute(ClienteController.CLIENTE_SESION, clienteConversacion);
                    session.setAttribute(CONVERSACION_SESION, sesion.id());
                }
            });
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo sincronizar la conversación solicitada: {}", ex.getClass().getSimpleName());
        }
    }

    /** Verdadero si el cliente existe. Si la base no responde, no cambia la sesión. */
    private boolean clienteConfirmado(long clienteId) {
        try {
            return clienteService.revalidar(clienteId).isPresent();
        } catch (ExcepcionDatosCliente ex) {
            return false;
        }
    }

    /** Una sola lectura. Si MongoDB no responde, la lista queda vacía y la pantalla sigue. */
    private List<VistaTurno> leerTurnosSiSePuede(@Nullable String conversacionId) {
        if (memoriaService == null || conversacionId == null || conversacionId.isBlank()) {
            return List.of();
        }
        try {
            return memoriaService.listarTurnosDeConversacion(conversacionId, zonaHoraria);
        } catch (DataAccessException | MongoException ex) {
            log.warn("No se pudieron leer los turnos tras fallar el cierre: {}", ex.getClass().getSimpleName());
            return List.of();
        }
    }

    private void cargarTurnosConversacionActiva(Model model, HttpSession session, @Nullable Long clienteId) {
        if (clienteId == null) {
            session.removeAttribute(CONVERSACION_SESION);
        }
        if (memoriaService == null || clienteId == null) {
            publicarTurnosEnModelo(model, List.of(), null, null);
            return;
        }
        String conversacionId = session.getAttribute(CONVERSACION_SESION) instanceof String id ? id : null;
        if (conversacionId == null || conversacionId.isBlank()) {
            publicarTurnosEnModelo(model, List.of(), null, null);
            return;
        }
        String operador = resolverOperadorActual();
        try {
            Optional<?> sesionVigente = memoriaService.obtenerConversacionVigentePropia(
                    conversacionId, operador, clienteId);
            if (sesionVigente.isEmpty()) {
                session.removeAttribute(CONVERSACION_SESION);
                publicarTurnosEnModelo(model, List.of(), null, null);
                return;
            }
            if (memoriaService.estaCerrada(conversacionId)) {
                session.removeAttribute(CONVERSACION_SESION);
                session.setAttribute(CONVERSACION_FINALIZADA_SESION, conversacionId);
                List<VistaTurno> turnosCerrada = memoriaService.listarTurnosDeConversacion(conversacionId, zonaHoraria);
                publicarTurnosEnModelo(model, turnosCerrada, null, null);
                publicarConexionAgente(model, conversacionId);
                return;
            }
            List<VistaTurno> turnos;
            if (session.getAttribute(ENVIOS_RECIENTES_SESION) instanceof Map<?, ?> envios) {
                var vistas = memoriaService.vistasPorTurno(conversacionId, zonaHoraria);
                turnos = List.copyOf(vistas.values());
                if (!vistas.isEmpty()) {
                    publicarFuentesRecientes(model, envios, conversacionId, operador, clienteId, vistas.lastEntry().getKey());
                }
            } else {
                turnos = memoriaService.listarTurnosDeConversacion(conversacionId, zonaHoraria);
            }
            publicarTurnosEnModelo(model, turnos, null, conversacionId);
            publicarRastroGuardado(model, conversacionId, turnos.size());
            publicarConexionAgente(model, conversacionId);
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudieron leer los turnos de la conversación activa: {}", ex.getClass().getSimpleName());
            publicarTurnosEnModelo(model, List.of(), null, conversacionId);
            model.addAttribute("errorSistema", Mensajes.texto("chat.errorConsulta"));
        }
    }

    /**
     * RF-52/RF-53: repinta el saludo y la despedida del agente desde los eventos {@code AGENT_CONNECTED}
     * y {@code AGENT_DISCONNECTED} al recargar o navegar, conservando la conexión y sus mensajes.
     */
    private void publicarConexionAgente(Model model, @Nullable String conversacionId) {
        if (memoriaService == null || conversacionId == null || conversacionId.isBlank()) {
            return;
        }
        try {
            String saludo = null;
            String despedida = null;
            for (ConversacionMemoriaService.EventoConexionAgente ev
                    : memoriaService.listarEventosConexionAgente(conversacionId)) {
                if (ConversacionMemoriaService.EVENTO_AGENT_CONNECTED.equals(ev.tipo())) {
                    saludo = ev.texto();
                } else if (ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED.equals(ev.tipo())) {
                    despedida = ev.texto();
                }
            }
            if (saludo != null) {
                model.addAttribute("saludoAgente", saludo);
            }
            if (despedida != null) {
                model.addAttribute("despedidaAgente", despedida);
            }
        } catch (DataAccessException | MongoException ex) {
            log.warn("No se pudieron leer los eventos de conexión del agente: {}", ex.getClass().getSimpleName());
        }
    }

    /**
     * RF-53: vista de solo lectura de la conversación recién cerrada (tras desconectar), con sus turnos
     * y su despedida. No reabre la conversación: la escritura sigue bloqueada hasta reconectar.
     */
    private void publicarConversacionFinalizada(Model model, HttpSession session, String finalizadaId, @Nullable Long clienteId) {
        if (memoriaService == null) {
            return;
        }
        try {
            if (memoriaService.obtenerConversacionPropiaPorId(finalizadaId, resolverOperadorActual()).isEmpty()) {
                session.removeAttribute(CONVERSACION_FINALIZADA_SESION);
                return;
            }
            List<VistaTurno> turnos = memoriaService.listarTurnosDeConversacion(finalizadaId, zonaHoraria);
            publicarTurnosEnModelo(model, turnos, null, null);
            publicarConexionAgente(model, finalizadaId);
        } catch (DataAccessException | MongoException ex) {
            log.warn("No se pudo leer la conversación finalizada: {}", ex.getClass().getSimpleName());
        }
    }

    private void publicarFalloDeConocimiento(
            Model model,
            String consulta,
            TipoBusqueda modalidad,
            @Nullable String conversacionId,
            RuntimeException ex
    ) {
        List<VistaTurno> turnos = List.of();
        ExcepcionEmbeddings vectores = embeddingsDe(ex);
        if (vectores != null && conversacionId != null && !conversacionId.isBlank() && memoriaService != null) {
            try {
                turnos = memoriaService.listarTurnosDeConversacion(conversacionId, zonaHoraria);
            } catch (RuntimeException lectura) {
                log.warn("No se pudieron leer los turnos tras el fallo de vectores: {}",
                        lectura.getClass().getSimpleName());
            }
        }
        publicarTurnosEnModelo(model, turnos, null, conversacionId);
        publicarConexionAgente(model, conversacionId);
        model.addAttribute("formulario", new FormularioConsulta(consulta, modalidad.codigo()));
        if (vectores != null) {
            publicarRastroGuardado(model, conversacionId, turnos.size());
            log.warn("No se pudieron usar vectores (tipo={}, codigo={}).", modalidad.codigo(), vectores.codigo());
            model.addAttribute("avisoVectores", Mensajes.texto("fuentes.errorVectores"));
            return;
        }
        log.error("Fallo al ejecutar la búsqueda de conocimiento (modalidad={}): {}",
                modalidad.codigo(), ex.getClass().getSimpleName());
        model.addAttribute("errorSistema", Mensajes.texto("chat.errorBusqueda"));
    }

    private static @Nullable ExcepcionEmbeddings embeddingsDe(Throwable ex) {
        for (Throwable actual = ex; actual != null; actual = actual.getCause()) {
            if (actual instanceof ExcepcionEmbeddings vectores) {
                return vectores;
            }
        }
        return null;
    }

    private void publicarRastroGuardado(Model model, @Nullable String conversacionId, int cantidadTurnos) {
        if (historialService == null || conversacionId == null || conversacionId.isBlank() || cantidadTurnos <= 0) {
            return;
        }
        try {
            model.addAttribute("rastros", historialService.rastros(conversacionId, cantidadTurnos));
            model.addAttribute("zonaHoraria", zonaHoraria);
        } catch (RuntimeException ex) {
            log.warn("No se pudo leer el rastro de la conversación activa ({}).", ex.getClass().getSimpleName());
        }
    }

    private String resolverOReservarConversacion(HttpSession session, String operador, @Nullable Long clienteId) {
        assert memoriaService != null && controlConcurrencia != null;
        Object mutex = WebUtils.getSessionMutex(session);
        synchronized (mutex) {
            String actual = session.getAttribute(CONVERSACION_SESION) instanceof String id ? id : null;
            if (actual != null && !actual.isBlank()) {
                if (controlConcurrencia.estaEnCurso(actual)
                        || memoriaService.obtenerConversacionVigentePropia(actual, operador, clienteId).isPresent()) {
                    return actual;
                }
            }
            String nueva = UUID.randomUUID().toString();
            session.setAttribute(CONVERSACION_SESION, nueva);
            return nueva;
        }
    }

    private static void publicarTurnosEnModelo(
            Model model,
            List<VistaTurno> turnos,
            @Nullable VistaTurno vistaActual,
            @Nullable String conversacionActivaId
    ) {
        model.addAttribute("turnos", turnos);
        model.addAttribute("vista", vistaActual);
        model.addAttribute("ultimoTurno", turnos.isEmpty() ? vistaActual : turnos.getLast());
        model.addAttribute("conversacionActivaId", conversacionActivaId);
    }

    private String resolverOperadorActual() {
        if (operadorAutenticadoService != null) {
            Optional<String> username = operadorAutenticadoService.obtenerUsernameActual();
            if (username.isPresent()) {
                return username.get();
            }
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return OperadorAutenticadoService.extraerVistaDeAutenticacion(auth)
                .map(v -> v.username())
                .orElseThrow(() -> new IllegalStateException("No existe un operador autenticado en la sesión."));
    }

    private @Nullable Long prepararCliente(Model model, HttpSession session) {
        Object atributo = session.getAttribute(ClienteController.CLIENTE_SESION);
        if (!(atributo instanceof Long clienteId) || clienteId <= 0) {
            model.addAttribute("clienteSeleccionado", null);
            model.addAttribute("memoriasCliente", VistaPanelMemorias.sinCliente());
            return null;
        }
        try {
            Optional<ClientePerfil> revalidado = clienteService.revalidar(clienteId);
            if (revalidado.isEmpty()) {
                session.removeAttribute(ClienteController.CLIENTE_SESION);
                session.removeAttribute(CONVERSACION_SESION);
                model.addAttribute("clienteSeleccionado", null);
                model.addAttribute("memoriasCliente", VistaPanelMemorias.sinCliente());
                return null;
            }
            model.addAttribute("clienteSeleccionado", revalidado.get());
            model.addAttribute("memoriasCliente", panelDeMemorias(revalidado.get().clienteId()));
            return revalidado.get().clienteId();
        } catch (ExcepcionDatosCliente ex) {
            model.addAttribute("avisoCliente", Mensajes.texto("cliente.errorConsulta"));
            model.addAttribute("clienteSeleccionado", null);
            model.addAttribute("memoriasCliente", VistaPanelMemorias.sinCliente());
            return null;
        }
    }

    /** Memorias vigentes del cliente para el fragmento «memorias-cliente», solo lectura (RF-04). */
    private VistaPanelMemorias panelDeMemorias(@Nullable Long clienteId) {
        if (clienteId == null || memoriaClienteService == null) {
            return VistaPanelMemorias.sinCliente();
        }
        try {
            return VistaPanelMemorias.de(memoriaClienteService.listarParaPantalla(clienteId, zonaHoraria));
        } catch (RuntimeException ex) {
            log.warn("No se pudieron listar las memorias del cliente: {}", ex.getMessage());
            return VistaPanelMemorias.fallido();
        }
    }

    /**
     * Solo se ofrece reintentar cuando falló la redacción del modelo; si el filtro descartó el
     * resumen por privacidad o no hay turnos verificados, el operador termina sin guardar o sigue
     * conversando.
     */
    static boolean permiteReintentarResumen(ExcepcionMemoriaCliente.Codigo codigo) {
        return codigo == ExcepcionMemoriaCliente.Codigo.RESUMEN_NO_DISPONIBLE;
    }

    /** RF-53: decisión de cierre dentro del chat, desde el resumen pendiente en sesión o el error de cierre. */
    private void prepararCierreInline(boolean solicitado, Model model, HttpSession session) {
        Object error = model.getAttribute(ERROR_CIERRE);
        if (error instanceof String mensaje) {
            boolean reintentar = Boolean.TRUE.equals(model.getAttribute(REINTENTAR_CIERRE));
            model.addAttribute("cierreInline", VistaCierreConversacion.conError(mensaje, reintentar));
            publicarIdentidadCierreInline(model, session,
                    session.getAttribute(CONVERSACION_FINALIZADA_SESION) instanceof String f ? f : conversacionDeSesion(session));
            return;
        }
        if (!solicitado || memoriaService == null) {
            return;
        }
        if (!(session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente pendiente)) {
            return;
        }
        String activaId = conversacionDeSesion(session);
        String finalizadaId = session.getAttribute(CONVERSACION_FINALIZADA_SESION) instanceof String f ? f : null;
        // La propuesta debe corresponder a la conversación vista (activa o finalizada), no a la de otra pestaña.
        if (!pendiente.conversacionId().equals(activaId) && !pendiente.conversacionId().equals(finalizadaId)) {
            return;
        }
        try {
            if (pendiente.versionEventos() == memoriaService.versionDeEventos(pendiente.conversacionId())) {
                model.addAttribute("cierreInline", VistaCierreConversacion.desde(pendiente));
                model.addAttribute("cierreConversacionId", pendiente.conversacionId());
                model.addAttribute("cierreVersion", pendiente.versionEventos());
            }
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo abrir el cierre inline de la conversación: {}", ex.getClass().getSimpleName());
        }
    }

    /** Identidad (conversación y versión) de la tarjeta de cierre inline, para vincular sus formularios. */
    private void publicarIdentidadCierreInline(Model model, HttpSession session, @Nullable String conversacionId) {
        if (conversacionId == null || memoriaService == null) {
            return;
        }
        try {
            model.addAttribute("cierreConversacionId", conversacionId);
            model.addAttribute("cierreVersion", memoriaService.versionDeEventos(conversacionId));
        } catch (DataAccessException | MongoException ex) {
            log.warn("No se pudo leer la versión del cierre inline: {}", ex.getClass().getSimpleName());
        }
    }

    private void prepararDialogoDeCierre(boolean solicitado, Model model, HttpSession session) {
        Object error = model.getAttribute(ERROR_CIERRE);
        if (error instanceof String mensaje) {
            boolean reintentar = Boolean.TRUE.equals(model.getAttribute(REINTENTAR_CIERRE));
            model.addAttribute("cierre", VistaCierreConversacion.conError(mensaje, reintentar));
            return;
        }
        if (!solicitado || memoriaService == null) {
            return;
        }
        String conversacionId = conversacionDeSesion(session);
        if (!(session.getAttribute(CierrePendiente.ATRIBUTO_SESION) instanceof CierrePendiente pendiente)
                || !pendiente.conversacionId().equals(conversacionId)) {
            return;
        }
        try {
            if (pendiente.versionEventos() == memoriaService.versionDeEventos(conversacionId)) {
                model.addAttribute("cierre", VistaCierreConversacion.desde(pendiente));
            }
        } catch (DataAccessException | MongoException ex) {
            log.error("No se pudo abrir el cierre de la conversación: {}", ex.getClass().getSimpleName());
            model.addAttribute("errorSistema", Mensajes.texto("chat.errorBusqueda"));
        }
    }

    private static UUID normalizarEnvio(@Nullable String envioId) {
        if (envioId != null) {
            try {
                return UUID.fromString(envioId.trim());
            } catch (IllegalArgumentException ex) {
                // Un identificador inválido nunca reutiliza el resultado de otro envío.
            }
        }
        return UUID.randomUUID();
    }

    private static boolean contextoDeSesionCoincide(
            HttpSession session, @Nullable String conversacionId, @Nullable Long clienteId) {
        return Objects.equals(conversacionId, conversacionDeSesion(session))
                && Objects.equals(clienteId, session.getAttribute(ClienteController.CLIENTE_SESION));
    }

    private static String claveEnvio(
            String conversacionId, UUID envioId, String consulta, TipoBusqueda modalidad) {
        return ServicioEjecucionAgente.claveEnvio(conversacionId, envioId.toString(), consulta, modalidad);
    }

    // RF-66. Las listas quedan fuera de la bitácora compacta. Solo reutilizar la vista de
    // esta sesión si su turno sigue siendo el último de la conversación propia y activa.
    private void publicarFuentesRecientes(Model model, Map<?, ?> envios, String conversacionId,
            String operador, @Nullable Long clienteId, String turnId) {
        for (var entrada : envios.entrySet()) {
            if (!(entrada.getKey() instanceof String clave) || !clave.startsWith(conversacionId + ":")
                    || !(entrada.getValue() instanceof EnvioReciente envio)) {
                continue;
            }
            if (turnId.equals(envio.turnId()) && envio.vista() != null) {
                model.addAttribute("fuentesRecarga", envio.vista().paraInterfaz(zonaHoraria));
                return;
            }
            if (envio.referencia() != null && ejecuciones != null && envio.vista() == null) {
                var ejecucion = ejecuciones.buscar(envio.referencia().executionId());
                VistaTurno resultado = ejecucion == null ? null : ejecucion.resultado();
                if (resultado != null && turnId.equals(ejecucion.turnId())
                        && conversacionId.equals(ejecucion.conversationId()) && operador.equals(ejecucion.operador())
                        && Objects.equals(clienteId, ejecucion.clienteId())) {
                    model.addAttribute("fuentesRecarga", resultado.paraInterfaz(zonaHoraria));
                    return;
                }
            }
        }
    }

    private record EnvioReciente(@Nullable VistaTurno vista, @Nullable Referencia referencia, @Nullable String turnId) { }

    private static @Nullable EnvioReciente recuperarEnvio(HttpSession session, String clave) {
        synchronized (WebUtils.getSessionMutex(session)) {
            if (session.getAttribute(ENVIOS_RECIENTES_SESION) instanceof Map<?, ?> envios
                    && envios.get(clave) instanceof EnvioReciente envio) {
                return envio;
            }
            return null;
        }
    }

    private static void guardarEnvio(HttpSession session, String clave, EnvioReciente envio) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<String, EnvioReciente> copia = new LinkedHashMap<>();
            if (session.getAttribute(ENVIOS_RECIENTES_SESION) instanceof Map<?, ?> anteriores) {
                anteriores.forEach((anterior, valor) -> {
                    if (anterior instanceof String id && valor instanceof EnvioReciente turno) {
                        copia.put(id, turno);
                    }
                });
            }
            copia.remove(clave);
            copia.put(clave, envio);
            while (copia.size() > MAX_ENVIOS_RECIENTES) {
                String primera = copia.keySet().iterator().next();
                copia.remove(primera);
            }
            session.setAttribute(ENVIOS_RECIENTES_SESION, copia);
        }
    }

    private String responderContextoDesactualizado(
            String consulta,
            TipoBusqueda modalidad,
            @Nullable String vistaId,
            @Nullable Long clienteId,
            Model model,
            HttpServletResponse response
    ) {
        response.setStatus(HttpStatus.CONFLICT.value());
        List<VistaTurno> turnos = List.of();
        String conversacionVisible = null;
        try {
            if (memoriaService.obtenerConversacionVigentePropia(
                    vistaId, resolverOperadorActual(), clienteId).isPresent()) {
                conversacionVisible = vistaId;
                turnos = memoriaService.listarTurnosDeConversacion(vistaId, zonaHoraria);
            }
        } catch (DataAccessException | MongoException ex) {
            log.warn("No se pudo repintar la conversación desactualizada: {}", ex.getClass().getSimpleName());
        }
        publicarTurnosEnModelo(model, turnos, null, conversacionVisible);
        if (conversacionVisible != null) {
            publicarRastroGuardado(model, conversacionVisible, turnos.size());
            publicarConexionAgente(model, conversacionVisible);
        }
        model.addAttribute("formulario", new FormularioConsulta(consulta == null ? "" : consulta, modalidad.codigo()));
        model.addAttribute(ERROR_CONEXION, Mensajes.texto("chat.desactualizada"));
        model.addAttribute("conexionEstado", "desactualizado");
        return "home";
    }

    private String responderTurnoEnCurso(String conversacionId, Model model, HttpSession session, HttpServletResponse response) {
        log.info("Terminar conversación rechazado con 409: hay un turno en curso en {}", conversacionId);
        response.setStatus(HttpStatus.CONFLICT.value());
        prepararCatalogos(model);
        Long clienteId = prepararCliente(model, session);
        cargarTurnosConversacionActiva(model, session, clienteId);
        model.addAttribute("avisoConcurrencia", Mensajes.texto("chat.concurrente"));
        model.addAttribute("formulario", FormularioConsulta.vacio());
        return "home";
    }

    /** La conversación termina: la siguiente consulta crea otra. El cliente sigue identificado. */
    private static void terminarEnSesion(HttpSession session) {
        session.removeAttribute(CierrePendiente.ATRIBUTO_SESION);
        session.removeAttribute(CONVERSACION_SESION);
    }

    private static @Nullable String conversacionDeSesion(HttpSession session) {
        return session.getAttribute(CONVERSACION_SESION) instanceof String id && !id.isBlank() ? id : null;
    }

    private @Nullable Long clienteDeSesion(HttpSession session) {
        if (!(session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long clienteId) || clienteId <= 0) {
            return null;
        }
        try {
            return clienteService.revalidar(clienteId).map(c -> c.clienteId()).orElse(null);
        } catch (ExcepcionDatosCliente ex) {
            return null;
        }
    }

    private void prepararCatalogos(Model model) {
        model.addAttribute("mostrarAgenteVoz", mostrarAgenteVoz);
        model.addAttribute("presentador", presentadorEstados);
        model.addAttribute("modalidades", List.of(
                TipoBusqueda.TEXTO,
                TipoBusqueda.SEMANTICA,
                TipoBusqueda.HIBRIDA
        ));
    }

    private static TipoBusqueda resolverModalidadSegura(String modo) {
        return "texto".equals(modo) ? TipoBusqueda.TEXTO : TipoBusqueda.HIBRIDA;
    }
}
