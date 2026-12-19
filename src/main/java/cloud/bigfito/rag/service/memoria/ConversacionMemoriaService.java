package cloud.bigfito.rag.service.memoria;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.conversacion.FormateadorMarcaWellmart;
import cloud.bigfito.rag.model.conversacion.VistaAvisoEscalamiento;
import cloud.bigfito.rag.model.conversacion.VistaFrase;
import cloud.bigfito.rag.model.conversacion.VistaFuente;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.copiloto.Escalamiento;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.memoria.ExcepcionConversacionAjena;
import cloud.bigfito.rag.model.memoria.MotivoFalloTurno;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.PropuestaMemoria;
import cloud.bigfito.rag.model.memoriacliente.PropuestaRegistrada;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.model.memoriacliente.VistaPropuestaMemoria;
import cloud.bigfito.rag.repository.memoria.MongoSessionRepository;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.MensajeConexion;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.MessageFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.session.compaction.CompactionResult;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Coordina el ciclo de vida de la memoria conversacional de corto plazo (RF-03, RF-28 y RF-44):
 * creación y verificación de titularidad de la conversación activa, asignación única de título con
 * vector (y degradación limpia sin vector si falla el servicio local), registro de turnos con o sin
 * modelo, registro de {@code TURN_FAILED}, compactación de ventana (20/10) y reconstrucción de los
 * turnos para la pantalla principal.
 */
@Service
public class ConversacionMemoriaService {

    public static final String CONVERSACION_SESION = "wellmart.conversacionId";
    public static final EventType EVENTO_TURN_FAILED = EventType.of("TURN_FAILED");
    public static final EventType EVENTO_TURN_CANCELLED = EventType.of("TURN_CANCELLED");
    /** Marca persistida de una pregunta cancelada. No es el flujo de actividades. */
    public static final String MARCA_PREGUNTA_CANCELADA = "pregunta_cancelada";
    public static final String MENSAJE_PREGUNTA_CANCELADA = "Pregunta cancelada";
    private static final ThreadLocal<Boolean> COMPROBACION_RECHAZADA = new ThreadLocal<>();

    /** La comprobación de RF-08 rechazó la respuesta; no se infiere del texto de los descartes. */
    public static void comprobacionRechazada(boolean rechazada) {
        if (rechazada) {
            COMPROBACION_RECHAZADA.set(Boolean.TRUE);
        } else {
            COMPROBACION_RECHAZADA.remove();
        }
    }

    static boolean comprobacionRechazada() {
        return Boolean.TRUE.equals(COMPROBACION_RECHAZADA.get());
    }
    public static final String METADATA_UI_TURN = "ui_turn";
    public static final String METADATA_MEMORY_IDS = "memory_ids";
    public static final String METADATA_MEMORY_PROPOSAL = "memory_proposal";
    /** Decisión del operador sobre una propuesta de memoria: sin mensaje y nunca va al modelo (RF-04). */
    public static final EventType EVENTO_MEMORY_REVIEWED = EventType.of("MEMORY_REVIEWED");
    /** RF-52/RF-53: saludo y despedida del agente; eventos distintos de una pregunta o turno. */
    public static final EventType EVENTO_AGENT_CONNECTED = EventType.of("AGENT_CONNECTED");
    public static final EventType EVENTO_AGENT_DISCONNECTED = EventType.of("AGENT_DISCONNECTED");
    public static final String METADATA_CONEXION_AGENTE = "agent_connection";

    private static final String AVISO_FALLO_POR_OMISION =
            "No pudimos generar la respuesta del copiloto en este momento. "
            + "Tu consulta se conservó y puedes revisar las fuentes vigentes encontradas o intentarlo de nuevo.";

    private static final Pattern FECHA_ISO = Pattern.compile("^[0-9]{4}-[0-9]{2}-[0-9]{2}$");
    private static final Pattern REFERENCIA_PEDIDO = Pattern.compile("pedido:WM-[0-9]{4,}");
    private static final Pattern CODIGO_DOCUMENTAL =
            Pattern.compile("^(POL-[A-Z]{3,4}-[0-9]{3}(?:#[0-9]+)?|FAQ-[A-Z]{3,4}-[0-9]{3})$",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern APERTURA_CONSULTA =
            Pattern.compile("^[\\s¿¡\"'«»(\\-\u2013\u2014]+");
    private static final Pattern CONECTOR_INICIAL_SEGUIMIENTO = Pattern.compile(
            "^(?:y|e|pero|entonces|además|ademas|también|tambien|tampoco|o|ni|si|aunque|sino|"
            + "qué\\s+pasa\\s+si|que\\s+pasa\\s+si|qué\\s+tal\\s+si|que\\s+tal\\s+si|"
            + "en\\s+caso\\s+de|en\\s+ese\\s+caso)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS
    );
    private static final Pattern REFERENCIA_DEMOSTRATIVA_SEGUIMIENTO = Pattern.compile(
            "\\b(?:eso|ese|esa|esos|esas|esto|este|esta|estos|estas|"
            + "lo\\s+mismo|el\\s+mismo|la\\s+misma|los\\s+mismos|las\\s+mismas|"
            + "igual|también|tambien|tampoco|ahí|ahi|allí|alli)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS
    );
    private static final Pattern PRONOMBRE_ANAFORICO_SEGUIMIENTO = Pattern.compile(
            "\\b(?:\\p{L}{2,}(?:arlo|arla|arlos|arlas|erlo|erla|erlos|erlas|irlo|irla|irlos|irlas|"
            + "ándolo|ándola|iéndolo|iéndola)|(?:ya|si|no|me|te|se|nos)\\s+(?:lo|la|los|las))\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS
    );
    /** Una pregunta de hasta cuatro palabras («¿Cuál es la guía?») casi siempre depende del turno anterior. */
    private static final int PALABRAS_MAXIMAS_SEGUIMIENTO_CORTO = 4;
    private static final Pattern FOLIO_PEDIDO = Pattern.compile("\\bWM-([0-9]{2,})([0-9]{2})\\b");
    private static final int MAX_INTENTOS_ESCRITURA = 3;

    private static final Logger log = LoggerFactory.getLogger(ConversacionMemoriaService.class);

    private final TurnoMemoriaSessionService sessionService;
    private final SessionRepository sessionRepository;
    private final EmbeddingsService embeddingsService;
    private final MemoriaProperties properties;
    private final Clock clock;
    private final CompactionTrigger compactionTrigger;
    private final CompactionStrategy compactionStrategy;
    private final SessionMemoryAdvisor sessionMemoryAdvisor;
    private final JsonMapper jsonMapper = JsonMapper.builder()
            .changeDefaultPropertyInclusion(incl -> incl
                    .withValueInclusion(JsonInclude.Include.NON_EMPTY)
                    .withContentInclusion(JsonInclude.Include.NON_EMPTY))
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            // Un ui_turn guardado antes de RF-04 no trae esMemoria: se lee como false.
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    @Autowired
    public ConversacionMemoriaService(
            TurnoMemoriaSessionService sessionService,
            SessionRepository sessionRepository,
            EmbeddingsService embeddingsService,
            MemoriaProperties properties,
            Clock clock
    ) {
        this.sessionService = sessionService;
        this.sessionRepository = sessionRepository;
        this.embeddingsService = embeddingsService;
        this.properties = properties;
        this.clock = clock;
        this.compactionTrigger = new TurnCountTrigger(properties.compactarDesdeTurnos());
        // RF-55: ventana 20/10 con resumen local de lo cubierto, sin llamadas al modelo.
        this.compactionStrategy = WindowCompactionStrategy.builder()
                .lastTurns(properties.conservarTurnos())
                .summarizer(new ResumenLocalConversacion(this::nombresParaResumenLocal))
                .build();
        this.sessionMemoryAdvisor = SessionMemoryAdvisor.builder(sessionService)
                .messageFilter(MessageFilter.byMessageType(MessageType.USER))
                .build();
    }

    /** Advisor conectado al {@link TurnoMemoriaSessionService} para los turnos con modelo. */
    public SessionMemoryAdvisor advisor() {
        return sessionMemoryAdvisor;
    }

    private volatile @Nullable ClienteService clienteServiceParaResumen;

    /**
     * Inyección opcional del servicio de clientes: el resumen local (RF-55) necesita los nombres
     * del cliente para rechazar preguntas o respuestas que los lleven. Sin él, el filtro trabaja
     * sin nombres, como antes.
     */
    @Autowired(required = false)
    public void configurarClienteParaResumenLocal(@Nullable ClienteService clienteService) {
        this.clienteServiceParaResumen = clienteService;
    }

    /** Nombres del cliente para el filtro de privacidad del resumen; vacío si no se pudieron leer. */
    private Optional<List<String>> nombresParaResumenLocal(Long clienteId) {
        ClienteService clienteService = this.clienteServiceParaResumen;
        if (clienteService == null) {
            return Optional.of(List.of());
        }
        try {
            Optional<ClientePerfil> perfil = clienteService.revalidar(clienteId);
            if (perfil.isEmpty()) {
                return Optional.empty();
            }
            ClientePerfil c = perfil.get();
            return Optional.of(List.of(
                    c.nombre() == null ? "" : c.nombre(),
                    c.apellido() == null ? "" : c.apellido()));
        } catch (RuntimeException ex) {
            log.warn("No se pudo leer el nombre del cliente para el resumen local: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Resuelve la conversación vigente si pertenece al operador y coincide con el cliente actual,
     * o crea una nueva en MongoDB cuando aún no existe o ya venció.
     *
     * @throws ExcepcionConversacionAjena si {@code conversacionIdExistente} pertenece a otro operador (RF-44)
     */
    public Session asegurarConversacionActiva(
            @Nullable String conversacionIdExistente,
            String operador,
            @Nullable Long clienteId
    ) {
        String operadorNormalizado = exigirOperador(operador);
        if (conversacionIdExistente != null && !conversacionIdExistente.isBlank()) {
            Session existente = sessionService.findById(conversacionIdExistente);
            if (existente != null) {
                verificarTitularidad(existente, operadorNormalizado);
                if (coincideCliente(existente, clienteId)) {
                    return existente;
                }
            }
        }
        return crearNuevaConversacion(null, operadorNormalizado, clienteId);
    }

    /**
     * Crea o confirma una conversación usando un identificador reservado previamente para la sesión
     * HTTP, garantizando la titularidad del operador (RF-44).
     */
    public Session asegurarConversacionConIdReservado(
            String conversacionIdReservado,
            String operador,
            @Nullable Long clienteId
    ) {
        String operadorNormalizado = exigirOperador(operador);
        Session existente = sessionService.findById(conversacionIdReservado);
        if (existente != null) {
            verificarTitularidad(existente, operadorNormalizado);
            if (coincideCliente(existente, clienteId)) {
                return existente;
            }
            return crearNuevaConversacion(null, operadorNormalizado, clienteId);
        }
        return crearNuevaConversacion(conversacionIdReservado, operadorNormalizado, clienteId);
    }

    /**
     * Obtiene la conversación activa solo si existe, está vigente, pertenece al operador actual y
     * corresponde al mismo contexto de cliente. No crea documentos nuevos en MongoDB.
     */
    public Optional<Session> obtenerConversacionVigentePropia(
            @Nullable String conversacionId,
            String operador,
            @Nullable Long clienteId
    ) {
        return obtenerConversacionPropiaPorId(conversacionId, operador)
                .filter(existente -> coincideCliente(existente, clienteId));
    }

    /**
     * Obtiene una conversación vigente verificando únicamente que pertenezca al operador actual
     * (RF-44), permitiendo reanudarla junto con su cliente asociado tras un reinicio de aplicación.
     */
    public Optional<Session> obtenerConversacionPropiaPorId(
            @Nullable String conversacionId,
            String operador
    ) {
        if (conversacionId == null || conversacionId.isBlank() || operador == null || operador.isBlank()) {
            return Optional.empty();
        }
        Session existente = sessionService.findById(conversacionId.trim());
        if (existente == null) {
            return Optional.empty();
        }
        String operadorNormalizado = operador.trim().toLowerCase(Locale.ROOT);
        Object titular = existente.metadata().get(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART);
        if (!operadorNormalizado.equals(titular)) {
            log.warn("Intento de lectura de conversación ajena bloqueado (RF-44): conversacionId={}", conversacionId);
            return Optional.empty();
        }
        return Optional.of(existente);
    }

    /** Extrae el {@code customer_id} tipado como {@link Long} desde los metadatos de la sesión. */
    public static @Nullable Long extraerClienteId(Session sesion) {
        Object actual = sesion.metadata().get(MongoSessionRepository.METADATA_CUSTOMER_ID);
        return actual instanceof Number n ? Long.valueOf(n.longValue()) : null;
    }

    /**
     * Asigna el título y su vector de documento (RF-34) en la primera pregunta de la conversación.
     * Si el servicio de vectores falla, la conversación continúa y guarda el título sin vector.
     * En el modo {@code atlas-auto-embed} (RF-64) no se vectoriza: Atlas calcula el vector del título.
     */
    public void asignarTituloSiFalta(String conversacionId, String primeraPregunta) {
        Session sesion = sessionService.findById(conversacionId);
        if (sesion == null || sesion.metadata().containsKey(MongoSessionRepository.METADATA_TITLE)) {
            return;
        }
        String titulo = recortarTitulo(primeraPregunta, properties.longitudMaximaTitulo());
        if (titulo.isEmpty()) {
            return;
        }

        List<Double> vector = null;
        if (!properties.vectoresDeAtlas()) {
            try {
                vector = embeddingsService.vectorizarDocumento(titulo);
            } catch (RuntimeException ex) {
                log.warn("No se pudo vectorizar el título de la conversación {}; se guarda el título sin vector: {}",
                        conversacionId, ex.getMessage());
            }
        }

        if (sessionRepository instanceof MongoSessionRepository mongoRepo) {
            mongoRepo.ponerTitulo(conversacionId, titulo, vector);
            return;
        }

        Map<String, Object> nuevaMeta = new LinkedHashMap<>(sesion.metadata());
        nuevaMeta.put(MongoSessionRepository.METADATA_TITLE, titulo);
        sessionRepository.save(Session.builder()
                .id(sesion.id())
                .createdAt(sesion.createdAt())
                .expiresAt(sesion.expiresAt())
                .metadata(nuevaMeta)
                .build());
    }

    /**
     * Abre un ámbito de turno para que {@code SessionMemoryAdvisor} etiquete con {@code turn_id} y
     * {@code search_type} la pregunta inicial y cualquier llamada/resultado de herramientas.
     */
    public TurnoMemoriaSessionService.AmbitoTurno abrirAmbitoTurno(
            String conversacionId,
            String turnId,
            TipoBusqueda modalidad
    ) {
        return sessionService.abrirAmbitoTurno(conversacionId, turnId, codigoSearchType(modalidad));
    }

    /**
     * Construye la consulta contextualizada con la pregunta previa del operador únicamente cuando
     * existe al menos un turno previo en la vista activa y la consulta actual no es un código de
     * documento escrito tal cual (RF-02 y RF-03).
     *
     * @return {@link Optional#empty()} en el primer turno o ante un código documental exacto
     */
    public Optional<String> obtenerConsultaContextualizada(@Nullable String conversacionId, String consultaActual) {
        if (conversacionId == null || conversacionId.isBlank() || consultaActual == null) {
            return Optional.empty();
        }
        String limpia = consultaActual.trim();
        if (limpia.isEmpty() || CODIGO_DOCUMENTAL.matcher(limpia).matches()) {
            return Optional.empty();
        }
        List<SessionEvent> vista = sessionService.getEvents(conversacionId, EventFilter.active());
        String ultimaPregunta = null;
        int indiceUltima = -1;
        for (int i = vista.size() - 1; i >= 0; i--) {
            SessionEvent ev = vista.get(i);
            if (!ev.isSynthetic() && ev.hasMessage() && ev.getMessageType() == MessageType.USER) {
                String texto = ev.getMessage().getText();
                if (texto != null && !texto.isBlank()) {
                    ultimaPregunta = texto.trim();
                    indiceUltima = i;
                    break;
                }
            }
        }
        if (ultimaPregunta == null) {
            return Optional.empty();
        }
        String basePrevia = ultimaPregunta;
        if (esPreguntaDeSeguimiento(ultimaPregunta)) {
            for (int i = indiceUltima - 1; i >= 0; i--) {
                SessionEvent ev = vista.get(i);
                if (!ev.isSynthetic() && ev.hasMessage() && ev.getMessageType() == MessageType.USER) {
                    String anterior = ev.getMessage().getText();
                    if (anterior != null && !anterior.isBlank() && !esPreguntaDeSeguimiento(anterior)) {
                        basePrevia = anterior.trim() + " " + ultimaPregunta;
                        break;
                    }
                }
            }
        }
        String combinada = basePrevia + " " + limpia;
        return combinada.equalsIgnoreCase(limpia) ? Optional.empty() : Optional.of(combinada);
    }

    /**
     * Construye la consulta de recuperación documental incorporando la pregunta previa cuando
     * existe contexto activo, o devuelve la consulta limpia en el primer turno.
     */
    public String contextualizarConsultaParaBusqueda(@Nullable String conversacionId, String consultaActual) {
        if (consultaActual == null) {
            return "";
        }
        return obtenerConsultaContextualizada(conversacionId, consultaActual).orElse(consultaActual.trim());
    }

    /**
     * Determina con una regla léxica sencilla si una consulta del operador parece una pregunta de
     * seguimiento ligada al turno anterior (RF-02, RF-03 y RF-08):
     * <ol>
     *   <li>Empieza con un conector de continuación o condición ({@code y}, {@code pero},
     *       {@code entonces}, {@code además}, {@code también}, {@code o}, {@code si},
     *       {@code qué pasa si}, {@code en ese caso}).</li>
     *   <li>Contiene una referencia demostrativa o adverbial a algo previo ({@code eso},
     *       {@code ese/esa}, {@code esto/este/esta}, {@code lo mismo}, {@code también},
     *       {@code tampoco}, {@code ahí/allí}).</li>
     *   <li>Usa un pronombre anafórico de objeto directo sin nombrarlo: enclítico verbal
     *       ({@code -arlo/-erlo/-irlo}, p. ej. «resolverlo», «aplicarla») o clítico ante verbo
     *       ({@code ya/si/no/me/te/se/nos + lo/la/los/las}, p. ej. «ya lo abrí»).</li>
     *   <li>Tiene como máximo cuatro palabras, p. ej. «¿Cuál es la guía?».</li>
     * </ol>
     */
    public static boolean esPreguntaDeSeguimiento(@Nullable String consulta) {
        if (consulta == null || consulta.isBlank()) {
            return false;
        }
        String limpia = consulta.trim();
        if (CODIGO_DOCUMENTAL.matcher(limpia).matches()) {
            return false;
        }
        String sinApertura = APERTURA_CONSULTA.matcher(limpia).replaceFirst("");
        if (sinApertura.isEmpty()) {
            return false;
        }
        return sinApertura.trim().split("\\s+").length <= PALABRAS_MAXIMAS_SEGUIMIENTO_CORTO
                || CONECTOR_INICIAL_SEGUIMIENTO.matcher(sinApertura).find()
                || REFERENCIA_DEMOSTRATIVA_SEGUIMIENTO.matcher(sinApertura).find()
                || PRONOMBRE_ANAFORICO_SEGUIMIENTO.matcher(sinApertura).find();
    }

    /** Cantidad de mensajes presentes actualmente en la vista activa antes de iniciar el turno. */
    public int contarMensajesVistaActiva(String conversacionId) {
        return sessionService.getEvents(conversacionId, EventFilter.active()).size();
    }

    /**
     * Eventos originales de la conversación activa del operador (RF-56): preguntas y respuestas
     * tal como se guardaron, desde la bitácora completa. Excluye los resúmenes sintéticos de la
     * compactación, las herramientas y los eventos sin mensaje: solo lo dicho por el operador y
     * el copiloto prueba un recuerdo.
     */
    public List<SessionEvent> eventosOriginalesDeConversacion(String conversacionId) {
        return eventosOriginalesDeConversacion(conversacionId, null);
    }

    /**
     * Igual que {@link #eventosOriginalesDeConversacion(String)}, pero excluye los eventos del
     * turno en curso ({@code turnIdActual}): la pregunta de este turno no puede acreditarse a sí
     * misma como recuerdo (RF-56).
     */
    public List<SessionEvent> eventosOriginalesDeConversacion(String conversacionId, @Nullable String turnIdActual) {
        if (conversacionId == null || conversacionId.isBlank()) {
            return List.of();
        }
        List<SessionEvent> originales = new ArrayList<>();
        for (SessionEvent ev : sessionService.getEvents(conversacionId, EventFilter.all())) {
            if (ev.isSynthetic() || !ev.hasMessage() || ev.hasToolCalls()) {
                continue;
            }
            if (turnIdActual != null && turnIdActual.equals(ev.getMetadata().get("turn_id"))) {
                continue;
            }
            if (ev.getMessageType() == MessageType.USER || ev.getMessageType() == MessageType.ASSISTANT) {
                originales.add(ev);
            }
        }
        return List.copyOf(originales);
    }

    /** Una búsqueda ejecutada puede devolver cero coincidencias. */
    public enum BusquedaConocimiento { REALIZADA, OMITIDA }

    /**
     * Registra un turno completo que no invocó al modelo de lenguaje (sin fuentes, bajo el umbral o
     * sin clave configurada): guarda la pregunta y el mensaje mostrado al operador con el mismo
     * {@code turn_id} y ejecuta la evaluación de ventana.
     */
    public void registrarTurnoSinModelo(
            String conversacionId,
            String turnId,
            RespuestaCopiloto respuesta,
            Instant inicioTurno,
            int mensajesPreviosVista,
            ZoneId zonaHoraria
    ) {
        registrarTurnoSinModelo(conversacionId, turnId, respuesta, inicioTurno, mensajesPreviosVista,
                zonaHoraria, BusquedaConocimiento.REALIZADA);
    }

    /** Registra si el turno llegó a consultar conocimiento antes de responder localmente. */
    public void registrarTurnoSinModelo(
            String conversacionId,
            String turnId,
            RespuestaCopiloto respuesta,
            Instant inicioTurno,
            int mensajesPreviosVista,
            ZoneId zonaHoraria,
            BusquedaConocimiento busqueda
    ) {
        if (!cloud.bigfito.rag.service.actividad.ActividadTurno.actual().aceptarResultado()) {
            return;
        }
        String searchType = codigoSearchType(respuesta.tipoBusqueda());
        Instant fin = respuesta.instante();

        SessionEvent eventoPregunta = SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(conversacionId)
                .timestamp(inicioTurno)
                .message(new UserMessage(respuesta.consulta()))
                .metadata("turn_id", turnId)
                .metadata("search_type", searchType)
                .build();

        String textoMostrado = textoVerificadoParaHistorial(respuesta);
        Map<String, Object> metaRespuesta = construirMetadataRespuesta(
                turnId,
                respuesta,
                inicioTurno,
                fin,
                mensajesPreviosVista,
                List.of(),
                zonaHoraria,
                busqueda
        );
        SessionEvent eventoRespuesta = SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(conversacionId)
                .timestamp(fin)
                .message(new AssistantMessage(textoMostrado))
                .metadata(metaRespuesta)
                .build();

        escribirEventosConReintento(conversacionId, List.of(eventoPregunta, eventoRespuesta));
        lineaTurno(turnId, respuesta.estado().name(), inicioTurno, fin, searchType, 0,
                respuesta.citasVerificadas().size(), respuesta.descartes().size(),
                respuesta.escalamiento() != null, null);
        compactarSiSuperaUmbral(conversacionId);
    }

    /**
     * Deja la pregunta del operador con la marca de cancelación y sin respuesta del modelo.
     * Si el advisor ya guardó la pregunta, solo añade el evento de marca.
     */
    public void marcarPreguntaCancelada(
            String conversacionId,
            String turnId,
            boolean preguntaYaGuardada,
            String consulta,
            TipoBusqueda modalidad,
            Instant inicioTurno
    ) {
        String searchType = codigoSearchType(modalidad);
        List<SessionEvent> lote = new ArrayList<>(2);
        if (!preguntaYaGuardada) {
            lote.add(SessionEvent.builder()
                    .id(UUID.randomUUID().toString())
                    .sessionId(conversacionId)
                    .timestamp(inicioTurno)
                    .message(new UserMessage(consulta))
                    .metadata("turn_id", turnId)
                    .metadata("search_type", searchType)
                    .metadata("cancelled", true)
                    .metadata("mark", MARCA_PREGUNTA_CANCELADA)
                    .build());
        }
        lote.add(SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(conversacionId)
                .timestamp(Instant.now(clock))
                .type(EVENTO_TURN_CANCELLED)
                .metadata("turn_id", turnId)
                .metadata("search_type", searchType)
                .metadata("cancelled", true)
                .metadata("mark", MARCA_PREGUNTA_CANCELADA)
                .build());
        escribirEventosConReintento(conversacionId, lote);
    }

    /**
     * Registra la respuesta final ya verificada por {@code VerificadorRespuesta} (sin las frases
     * descartadas) cuando {@code SessionMemoryAdvisor} ya guardó la pregunta y las herramientas,
     * y ejecuta la compactación de ventana si corresponde.
     */
    public void registrarRespuestaVerificada(
            String conversacionId,
            String turnId,
            boolean preguntaYaGuardada,
            RespuestaCopiloto respuesta,
            Instant inicioTurno,
            int mensajesPreviosVista,
            List<String> llamadasHerramientas,
            ZoneId zonaHoraria
    ) {
        if (!cloud.bigfito.rag.service.actividad.ActividadTurno.actual().aceptarResultado()) {
            return;
        }
        List<SessionEvent> lote = new ArrayList<>(2);
        String searchType = codigoSearchType(respuesta.tipoBusqueda());
        if (!preguntaYaGuardada) {
            lote.add(SessionEvent.builder()
                    .id(UUID.randomUUID().toString())
                    .sessionId(conversacionId)
                    .timestamp(inicioTurno)
                    .message(new UserMessage(respuesta.consulta()))
                    .metadata("turn_id", turnId)
                    .metadata("search_type", searchType)
                    .build());
        }

        String textoVerificado = textoVerificadoParaHistorial(respuesta);
        Map<String, Object> metaRespuesta = construirMetadataRespuesta(
                turnId,
                respuesta,
                inicioTurno,
                respuesta.instante(),
                mensajesPreviosVista,
                llamadasHerramientas,
                zonaHoraria,
                BusquedaConocimiento.REALIZADA
        );
        lote.add(SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(conversacionId)
                .timestamp(respuesta.instante())
                .message(new AssistantMessage(textoVerificado))
                .metadata(metaRespuesta)
                .build());

        escribirEventosConReintento(conversacionId, lote);
        lineaTurno(turnId, respuesta.estado().name(), inicioTurno, respuesta.instante(), searchType,
                llamadasHerramientas == null ? 0 : llamadasHerramientas.size(),
                respuesta.citasVerificadas().size(), respuesta.descartes().size(),
                respuesta.escalamiento() != null, null);
        compactarSiSuperaUmbral(conversacionId);
    }

    /**
     * Registra un evento {@code TURN_FAILED} (sin guardar respuesta del asistente) cuando el modelo
     * falla por error, rechazo, respuesta cortada o tiempo agotado.
     */
    public void registrarTurnoFallido(
            String conversacionId,
            String turnId,
            boolean preguntaYaGuardada,
            String consulta,
            TipoBusqueda modalidad,
            MotivoFalloTurno motivo,
            List<ResultadoFuente> fuentesConsultadas,
            Instant inicioTurno,
            int mensajesPreviosVista,
            List<String> llamadasHerramientas
    ) {
        registrarTurnoFallido(conversacionId, turnId, preguntaYaGuardada, consulta, modalidad, motivo,
                fuentesConsultadas, inicioTurno, mensajesPreviosVista, llamadasHerramientas,
                RecuperacionMemorias.consultaGeneral());
    }

    /**
     * Igual que el anterior, con el paso {@code long_term_memory} del turno (RF-04).
     */
    public void registrarTurnoFallido(
            String conversacionId,
            String turnId,
            boolean preguntaYaGuardada,
            String consulta,
            TipoBusqueda modalidad,
            MotivoFalloTurno motivo,
            List<ResultadoFuente> fuentesConsultadas,
            Instant inicioTurno,
            int mensajesPreviosVista,
            List<String> llamadasHerramientas,
            RecuperacionMemorias memorias
    ) {
        if (!cloud.bigfito.rag.service.actividad.ActividadTurno.actual().aceptarResultado()) {
            return;
        }
        Instant fin = Instant.now(clock);
        String searchType = codigoSearchType(modalidad);
        List<SessionEvent> lote = new ArrayList<>(2);

        if (!preguntaYaGuardada) {
            lote.add(SessionEvent.builder()
                    .id(UUID.randomUUID().toString())
                    .sessionId(conversacionId)
                    .timestamp(inicioTurno)
                    .message(new UserMessage(consulta))
                    .metadata("turn_id", turnId)
                    .metadata("search_type", searchType)
                    .build());
        }

        Map<String, Object> metaFallo = new LinkedHashMap<>();
        metaFallo.put("turn_id", turnId);
        metaFallo.put("search_type", searchType);
        List<Map<String, Object>> retrieved = mapearRetrieved(fuentesConsultadas, modalidad);
        if (!retrieved.isEmpty()) {
            metaFallo.put("retrieved", retrieved);
        }
        metaFallo.put("steps", construirPasosFallo(
                inicioTurno, fin, mensajesPreviosVista, fuentesConsultadas.size(), llamadasHerramientas, motivo,
                memorias));

        lote.add(SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(conversacionId)
                .timestamp(fin)
                .type(EVENTO_TURN_FAILED)
                .payload("reason", motivo.codigo())
                .metadata(metaFallo)
                .build());

        escribirEventosConReintento(conversacionId, lote);
        lineaTurno(turnId, "FALLO_MODELO", inicioTurno, fin, searchType,
                llamadasHerramientas == null ? 0 : llamadasHerramientas.size(),
                0, 0, false, motivo.codigo());
    }

    /** Una sola línea INFO por turno (RF-10): nunca incluye la consulta, la respuesta, el cliente ni el folio. */
    private void lineaTurno(
            String turnId,
            String estado,
            Instant inicio,
            Instant fin,
            String tipoBusqueda,
            int herramientas,
            int citas,
            int descartes,
            boolean escalado,
            @Nullable String motivoFallo
    ) {
        log.info("Turno: turn_id={} estado={} duracion_ms={} busqueda={} herramientas={} citas={} descartes={} "
                + "escalado={} motivo_fallo={}",
                turnId, estado, Duration.between(inicio, fin).toMillis(), tipoBusqueda,
                herramientas, citas, descartes, escalado, motivoFallo == null ? "-" : motivoFallo);
    }

    /**
     * Reconstruye en orden cronológico todos los turnos de la conversación activa desde la bitácora
     * completa de MongoDB ({@link EventFilter#all()}), incluyendo los turnos exitosos, los turnos
     * sin información suficiente y los turnos fallidos ({@code TURN_FAILED}).
     */
    public List<VistaTurno> listarTurnosDeConversacion(String conversacionId, ZoneId zonaHoraria) {
        return List.copyOf(vistasPorTurno(conversacionId, zonaHoraria).values());
    }

    /** El turno exacto, no el último de la conversación. */
    public Optional<VistaTurno> vistaDelTurno(String conversacionId, String turnId, ZoneId zonaHoraria) {
        if (turnId == null || turnId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(vistasPorTurno(conversacionId, zonaHoraria).get(turnId));
    }

    /** RF-66. Conserva el ID exacto de cada turno al reconstruir una conversación ya autorizada. */
    public SequencedMap<String, VistaTurno> vistasPorTurno(String conversacionId, ZoneId zonaHoraria) {
        if (conversacionId == null || conversacionId.isBlank()) {
            return new LinkedHashMap<>();
        }
        List<SessionEvent> bitacora = sessionService.getEvents(conversacionId, EventFilter.all());
        if (bitacora.isEmpty()) {
            return new LinkedHashMap<>();
        }
        Map<String, AcumuladorTurno> porTurnId = agruparTurnos(bitacora);
        Map<String, DecisionMemoria> decisionesPorTurno = decisionesDeMemoria(bitacora);
        SequencedMap<String, VistaTurno> vistas = new LinkedHashMap<>();
        for (AcumuladorTurno acum : porTurnId.values()) {
            VistaTurno vista = construirVistaTurnoDesdeEventos(acum, zonaHoraria);
            if (vista != null) {
                vistas.put(acum.turnId, agregarAvisoGuardado(agregarPropuestaGuardada(vista, acum, decisionesPorTurno), acum));
            }
        }
        return vistas;
    }

    /**
     * Para una pregunta de seguimiento solo se admite un folio ya verificado en la última
     * respuesta activa del mismo cliente. No se heredan valores ni se infieren folios del texto.
     */
    public Optional<String> pedidoDelUltimoTurno(String conversacionId, long clienteId) {
        Session sesion = sessionService.findById(conversacionId);
        if (sesion == null || !coincideCliente(sesion, clienteId) || estaCerrada(conversacionId)) {
            return Optional.empty();
        }
        var turnos = agruparTurnos(sessionService.getEvents(conversacionId, EventFilter.active()));
        if (turnos.isEmpty()) {
            return Optional.empty();
        }
        AcumuladorTurno ultimo = turnos.lastEntry().getValue();
        if (ultimo.pregunta == null || ultimo.respuesta == null || ultimo.fallo != null || ultimo.cancelacion != null
                || !ultimo.turnId.equals(ultimo.pregunta.getMetadata().get("turn_id"))
                || !ultimo.turnId.equals(ultimo.respuesta.getMetadata().get("turn_id"))) {
            return Optional.empty();
        }
        Object guardada = ultimo.respuesta.getMetadata().get(METADATA_UI_TURN);
        if (!(guardada instanceof String json)) {
            return Optional.empty();
        }
        VistaTurno vista;
        try {
            vista = jsonMapper.readValue(json, VistaTurno.class);
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
        if (vista == null || vista.estado() != EstadoRespuestaCopiloto.CON_FUENTES) {
            return Optional.empty();
        }
        List<String> pedidos = frasesDe(vista).stream()
                .filter(Objects::nonNull)
                .filter(VistaFrase::esDato)
                .map(VistaFrase::etiquetaCita)
                .filter(Objects::nonNull)
                .filter(REFERENCIA_PEDIDO.asMatchPredicate())
                .distinct().limit(2).toList();
        return pedidos.size() == 1 ? Optional.of(pedidos.getFirst().substring("pedido:".length())) : Optional.empty();
    }

    private static SequencedMap<String, AcumuladorTurno> agruparTurnos(List<SessionEvent> bitacora) {
        SequencedMap<String, AcumuladorTurno> porTurnId = new LinkedHashMap<>();
        int indiceSinTurnId = 0;
        String ultimoTurnIdAbierto = null;
        for (SessionEvent ev : bitacora) {
            if (EventType.COMPACTION.equals(ev.getType()) || ev.isSynthetic()) {
                continue;
            }
            Object rawTurnId = ev.getMetadata().get("turn_id");
            String turnId = rawTurnId != null ? String.valueOf(rawTurnId) : null;
            if (ev.hasMessage() && ev.getMessageType() == MessageType.USER) {
                String clave = (turnId != null && !turnId.isBlank()) ? turnId : ("sin-turno-" + (++indiceSinTurnId));
                AcumuladorTurno acum = porTurnId.computeIfAbsent(clave, AcumuladorTurno::new);
                acum.pregunta = ev;
                ultimoTurnIdAbierto = clave;
            } else if (ev.hasMessage() && ev.getMessageType() == MessageType.ASSISTANT && !ev.hasToolCalls()) {
                String clave = (turnId != null && !turnId.isBlank())
                        ? turnId
                        : (ultimoTurnIdAbierto != null ? ultimoTurnIdAbierto : ("sin-turno-" + (++indiceSinTurnId)));
                porTurnId.computeIfAbsent(clave, AcumuladorTurno::new).respuesta = ev;
            } else if (EVENTO_TURN_CANCELLED.equals(ev.getType())) {
                String clave = (turnId != null && !turnId.isBlank())
                        ? turnId
                        : (ultimoTurnIdAbierto != null ? ultimoTurnIdAbierto : ("sin-turno-" + (++indiceSinTurnId)));
                porTurnId.computeIfAbsent(clave, AcumuladorTurno::new).cancelacion = ev;
            } else if (EVENTO_TURN_FAILED.equals(ev.getType())) {
                String clave = (turnId != null && !turnId.isBlank())
                        ? turnId
                        : (ultimoTurnIdAbierto != null ? ultimoTurnIdAbierto : ("sin-turno-" + (++indiceSinTurnId)));
                porTurnId.computeIfAbsent(clave, AcumuladorTurno::new).fallo = ev;
            }
        }
        return porTurnId;
    }

    /**
     * Busca la propuesta de memoria de un turno de la conversación, con la decisión del operador
     * si ya la hubo (RF-04). Solo mira los eventos de esa conversación.
     */
    public Optional<PropuestaRegistrada> buscarPropuesta(String conversacionId, String turnId) {
        if (conversacionId == null || conversacionId.isBlank() || turnId == null || turnId.isBlank()) {
            return Optional.empty();
        }
        List<SessionEvent> bitacora = sessionService.getEvents(conversacionId, EventFilter.all());
        Map<String, DecisionMemoria> decisiones = decisionesDeMemoria(bitacora);
        for (SessionEvent ev : bitacora) {
            if (esRespuestaDelTurno(ev, turnId)) {
                Optional<PropuestaRegistrada> propuesta = leerPropuesta(ev, turnId, decisiones.get(turnId));
                if (propuesta.isPresent()) {
                    return propuesta;
                }
            }
        }
        return Optional.empty();
    }

    /** Versión actual de la bitácora de la conversación ({@code event_version}). */
    public long versionDeEventos(String conversacionId) {
        return sessionService.getEventVersion(conversacionId);
    }

    /**
     * Agrega el evento {@code MEMORY_REVIEWED} con la decisión del operador, sin mensaje y con el
     * mismo {@code turn_id} de la propuesta. La escritura está condicionada a {@code event_version}:
     * si otra escritura llegó antes, no escribe y devuelve {@code false} para que se vuelva a revisar.
     */
    public boolean registrarDecisionMemoria(
            String conversacionId,
            String turnId,
            DecisionMemoria decision,
            long versionEsperada
    ) {
        SessionEvent evento = SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(conversacionId)
                .timestamp(Instant.now(clock))
                .type(EVENTO_MEMORY_REVIEWED)
                .payload("decision", decision.codigo())
                .metadata("turn_id", turnId)
                .build();
        return sessionService.appendEvents(conversacionId, List.of(evento), versionEsperada);
    }

    /**
     * RF-52/RF-53: guarda el saludo ({@code AGENT_CONNECTED}) o la despedida ({@code AGENT_DISCONNECTED})
     * como un evento sin mensaje, distinto de una pregunta o turno: no reconstruye turno ni entra al
     * contexto del modelo. La escritura usa el mismo reintento por {@code event_version} que los turnos.
     */
    public void registrarEventoConexionAgente(String conversacionId, EventType tipo, String texto) {
        if (!EVENTO_AGENT_CONNECTED.equals(tipo) && !EVENTO_AGENT_DISCONNECTED.equals(tipo)) {
            throw new IllegalArgumentException("Tipo de evento de conexión no permitido: " + tipo);
        }
        if (conversacionId == null || conversacionId.isBlank()) {
            throw new IllegalArgumentException("La conversación es obligatoria para el evento de conexión.");
        }
        SessionEvent evento = SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(conversacionId)
                .timestamp(Instant.now(clock))
                .type(tipo)
                .payload("texto", mensajeConexion(tipo).validar(texto))
                .metadata(METADATA_CONEXION_AGENTE, true)
                .build();
        escribirEventosConReintento(conversacionId, List.of(evento));
    }

    /** RF-52/RF-53: saludo y despedida guardados, en orden, para repintar la conexión al recargar o navegar. */
    public List<EventoConexionAgente> listarEventosConexionAgente(String conversacionId) {
        if (conversacionId == null || conversacionId.isBlank()) {
            return List.of();
        }
        List<EventoConexionAgente> eventos = new ArrayList<>();
        for (SessionEvent ev : sessionService.getEvents(conversacionId, EventFilter.all())) {
            if (!EVENTO_AGENT_CONNECTED.equals(ev.getType()) && !EVENTO_AGENT_DISCONNECTED.equals(ev.getType())) {
                continue;
            }
            Object texto = ev.getPayload() != null ? ev.getPayload().get("texto") : null;
            String legible = mensajeConexion(ev.getType()).leer(texto instanceof String valor ? valor : null);
            eventos.add(new EventoConexionAgente(ev.getType(), legible, ev.getTimestamp()));
        }
        return List.copyOf(eventos);
    }

    private static MensajeConexion mensajeConexion(EventType tipo) {
        return EVENTO_AGENT_CONNECTED.equals(tipo) ? MensajeConexion.SALUDO : MensajeConexion.DESPEDIDA;
    }

    /** Un evento de conexión del agente: tipo, texto y marca de tiempo. */
    public record EventoConexionAgente(EventType tipo, String texto, Instant instante) {
    }

    /**
     * RF-53: una conversación con despedida registrada ({@code AGENT_DISCONNECTED}) está cerrada y no
     * se reabre ni se reinstala como activa; solo puede leerse su historial.
     */
    public boolean estaCerrada(String conversacionId) {
        if (conversacionId == null || conversacionId.isBlank()) {
            return false;
        }
        for (EventoConexionAgente ev : listarEventosConexionAgente(conversacionId)) {
            if (EVENTO_AGENT_DISCONNECTED.equals(ev.tipo())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Preguntas y respuestas ya verificadas de la conversación, en orden, para redactar su
     * resumen (RF-04). Omite los turnos fallidos y los que no tuvieron información suficiente.
     */
    public List<TurnoVerificado> turnosVerificados(String conversacionId) {
        List<TurnoVerificado> turnos = new ArrayList<>();
        for (VistaTurno vista : listarTurnosDeConversacion(conversacionId, clock.getZone())) {
            if (vista.esConFuentes() && vista.consulta() != null && !vista.consulta().isBlank()) {
                String respuesta = vista.textoParaCopiar() != null && !vista.textoParaCopiar().isBlank()
                        ? vista.textoParaCopiar()
                        : unirVistaFrases(vista);
                turnos.add(new TurnoVerificado(vista.consulta().trim(), respuesta.trim()));
            }
        }
        return List.copyOf(turnos);
    }

    /** Una pregunta del operador y la respuesta verificada que recibió. */
    public record TurnoVerificado(String pregunta, String respuesta) {
    }

    private static List<VistaFrase> frasesDe(VistaTurno vista) {
        List<VistaFrase> todas = new ArrayList<>(listaSegura(vista.respuestaDirecta()));
        todas.addAll(listaSegura(vista.detalles()));
        todas.addAll(listaSegura(vista.condiciones()));
        return todas;
    }

    private static String unirVistaFrases(VistaTurno vista) {
        return frasesDe(vista).stream().map(VistaFrase::texto).filter(Objects::nonNull).collect(Collectors.joining(" "));
    }

    private static Map<String, DecisionMemoria> decisionesDeMemoria(List<SessionEvent> bitacora) {
        Map<String, DecisionMemoria> decisiones = new LinkedHashMap<>();
        for (SessionEvent ev : bitacora) {
            if (!EVENTO_MEMORY_REVIEWED.equals(ev.getType())) {
                continue;
            }
            Object turnId = ev.getMetadata().get("turn_id");
            Object decision = ev.getPayload() != null ? ev.getPayload().get("decision") : null;
            if (turnId != null && decision != null) {
                // La primera decisión registrada es la que vale: repetir la petición no la cambia.
                DecisionMemoria.desdeCodigo(String.valueOf(decision))
                        .ifPresent(d -> decisiones.putIfAbsent(String.valueOf(turnId), d));
            }
        }
        return decisiones;
    }

    private static boolean esRespuestaDelTurno(SessionEvent ev, String turnId) {
        return ev.hasMessage()
                && ev.getMessageType() == MessageType.ASSISTANT
                && !ev.hasToolCalls()
                && turnId.equals(String.valueOf(ev.getMetadata().get("turn_id")));
    }

    private static Optional<PropuestaRegistrada> leerPropuesta(
            SessionEvent respuesta,
            String turnId,
            @Nullable DecisionMemoria decision
    ) {
        if (!(respuesta.getMetadata().get(METADATA_MEMORY_PROPOSAL) instanceof Map<?, ?> mapa)) {
            return Optional.empty();
        }
        Object clave = mapa.get("key");
        Object contenido = mapa.get("content");
        if (clave == null || contenido == null) {
            return Optional.empty();
        }
        return Optional.of(new PropuestaRegistrada(turnId, String.valueOf(clave), String.valueOf(contenido), decision));
    }

    private static VistaTurno agregarPropuestaGuardada(
            VistaTurno vista,
            AcumuladorTurno acum,
            Map<String, DecisionMemoria> decisiones
    ) {
        if (acum.respuesta == null || acum.turnId == null || acum.turnId.startsWith("sin-turno-")) {
            return vista;
        }
        return leerPropuesta(acum.respuesta, acum.turnId, decisiones.get(acum.turnId))
                .map(VistaPropuestaMemoria::desde)
                .map(vista::conPropuestaMemoria)
                .orElse(vista);
    }

    /** Aviso de escalamiento del turno guardado (RF-21); un turno sin {@code escalation} no lleva aviso. */
    private static VistaTurno agregarAvisoGuardado(VistaTurno vista, AcumuladorTurno acum) {
        if (acum.respuesta == null
                || !(acum.respuesta.getMetadata().get("escalation") instanceof Map<?, ?> mapa)
                || !Boolean.TRUE.equals(mapa.get("required"))
                || mapa.get("reason") == null) {
            return vista;
        }
        Object canal = mapa.get("channel");
        return vista.conAvisoEscalamiento(VistaAvisoEscalamiento.desde(
                vista, String.valueOf(mapa.get("reason")), canal != null ? String.valueOf(canal) : null));
    }

    /**
     * Texto limpio de una respuesta verificada que se persiste en {@code message_content} y que el
     * modelo recibe en la vista activa de los siguientes turnos (sin frases descartadas ni JSON).
     */
    public static String textoVerificadoParaHistorial(RespuestaCopiloto respuesta) {
        return switch (respuesta.estado()) {
            case CON_FUENTES -> {
                StringBuilder sb = new StringBuilder();
                anexarParrafo(sb, null, unirFrases(respuesta.respuestaDirecta()));
                anexarParrafo(sb, "Detalles: ", unirFrases(respuesta.detalles()));
                anexarParrafo(sb, "Condiciones: ", unirFrases(respuesta.condiciones()));
                yield sb.toString();
            }
            case SIN_INFORMACION -> respuesta.mensaje() != null ? respuesta.mensaje() : "";
            case FALLO_MODELO -> respuesta.avisoFalloModelo() != null
                    ? respuesta.avisoFalloModelo()
                    : AVISO_FALLO_POR_OMISION;
        };
    }

    /** Convierte {@link TipoBusqueda} al valor exacto exigido por el validador de MongoDB. */
    public static String codigoSearchType(TipoBusqueda tipo) {
        return switch (tipo == null ? TipoBusqueda.porOmision() : tipo) {
            case TEXTO -> "text";
            case SEMANTICA -> "semantic";
            case HIBRIDA -> "hybrid";
        };
    }

    /** Ofusca folios {@code WM-XXXX} dejando visibles solo los últimos dos dígitos ({@code WM-••10}). */
    public static String ofuscarFolios(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        Matcher matcher = FOLIO_PEDIDO.matcher(texto);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String ocultos = "•".repeat(matcher.group(1).length());
            matcher.appendReplacement(sb, "WM-" + ocultos + matcher.group(2));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    static String recortarTitulo(String pregunta, int maximoCaracteres) {
        if (pregunta == null) {
            return "";
        }
        String normalizado = pregunta.trim().replaceAll("\\s+", " ");
        if (normalizado.isEmpty()) {
            return "";
        }
        int totalCodePoints = normalizado.codePointCount(0, normalizado.length());
        if (totalCodePoints <= maximoCaracteres) {
            return normalizado;
        }
        int finOffset = normalizado.offsetByCodePoints(0, maximoCaracteres);
        return normalizado.substring(0, finOffset).trim();
    }

    private void compactarSiSuperaUmbral(String conversacionId) {
        CompactionResult resultado = sessionService.compact(conversacionId, compactionTrigger, compactionStrategy);
        if (!resultado.isUnchanged()) {
            log.info("Conversación {} compactada: {} eventos cubiertos, {} conservados en la vista activa.",
                    conversacionId, resultado.coveredEvents().size(), resultado.preservedEvents().size());
        }
    }

    private void escribirEventosConReintento(String conversacionId, List<SessionEvent> eventos) {
        for (int intento = 0; intento < MAX_INTENTOS_ESCRITURA; intento++) {
            long version = sessionService.getEventVersion(conversacionId);
            if (sessionService.appendEvents(conversacionId, eventos, version)) {
                return;
            }
        }
        throw new IllegalStateException(
                "No se pudo escribir el lote de eventos en la conversación " + conversacionId + " tras reintentos.");
    }

    private Session crearNuevaConversacion(
            @Nullable String idSolicitado,
            String operadorNormalizado,
            @Nullable Long clienteId
    ) {
        CreateSessionRequest.Builder req = CreateSessionRequest.builder()
                .timeToLive(properties.duracionCaducidad())
                .metadata(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART, operadorNormalizado);
        if (idSolicitado != null && !idSolicitado.isBlank()) {
            req.id(idSolicitado);
        }
        if (clienteId != null) {
            req.metadata(MongoSessionRepository.METADATA_CUSTOMER_ID, Long.valueOf(clienteId));
        }
        return sessionService.create(req.build());
    }

    private static void verificarTitularidad(Session sesion, String operadorActual) {
        Object titular = sesion.metadata().get(MongoSessionRepository.METADATA_PRINCIPAL_WELLMART);
        if (!operadorActual.equals(titular)) {
            throw new ExcepcionConversacionAjena(sesion.id());
        }
    }

    private static boolean coincideCliente(Session sesion, @Nullable Long clienteIdEsperado) {
        Object actual = sesion.metadata().get(MongoSessionRepository.METADATA_CUSTOMER_ID);
        Long idEnSesion = actual instanceof Number n ? n.longValue() : null;
        return Objects.equals(clienteIdEsperado, idEnSesion);
    }

    private static String exigirOperador(String operador) {
        if (operador == null || operador.isBlank()) {
            throw new IllegalArgumentException("Se requiere el username del operador autenticado.");
        }
        return operador.trim().toLowerCase(Locale.ROOT);
    }

    private Map<String, Object> construirMetadataRespuesta(
            String turnId,
            RespuestaCopiloto respuesta,
            Instant inicioTurno,
            Instant finTurno,
            int mensajesPreviosVista,
            List<String> llamadasHerramientas,
            ZoneId zonaHoraria,
            BusquedaConocimiento busqueda
    ) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("turn_id", turnId);
        meta.put("search_type", codigoSearchType(respuesta.tipoBusqueda()));

        List<String> sources = respuesta.citasVerificadas().stream()
                .map(ResultadoFuente::id)
                .filter(Objects::nonNull)
                .filter(id -> !id.isBlank())
                .distinct()
                .toList();
        if (!sources.isEmpty()) {
            meta.put("sources", sources);
        }

        List<ResultadoFuente> baseConsultadas = !respuesta.fuentesEnviadas().isEmpty()
                ? respuesta.fuentesEnviadas()
                : combinarResultadosRecuperados(respuesta);
        List<Map<String, Object>> retrieved = mapearRetrieved(baseConsultadas, respuesta.tipoBusqueda());
        if (!retrieved.isEmpty()) {
            meta.put("retrieved", retrieved);
        }

        meta.put("steps", construirPasosRespuesta(
                inicioTurno, finTurno, mensajesPreviosVista, baseConsultadas.size(), llamadasHerramientas,
                respuesta, busqueda));

        List<String> memoriasUsadas = respuesta.memoriasUsadas();
        if (!memoriasUsadas.isEmpty()) {
            meta.put(METADATA_MEMORY_IDS, memoriasUsadas);
        }
        PropuestaMemoria propuesta = respuesta.propuestaMemoria();
        if (propuesta != null && respuesta.estado() == EstadoRespuestaCopiloto.CON_FUENTES) {
            Map<String, Object> mapaPropuesta = new LinkedHashMap<>();
            mapaPropuesta.put("key", propuesta.clave().codigo());
            mapaPropuesta.put("content", propuesta.contenido());
            meta.put(METADATA_MEMORY_PROPOSAL, mapaPropuesta);
        }

        Escalamiento escalamiento = respuesta.escalamiento();
        if (escalamiento != null) {
            Map<String, Object> mapaEscalamiento = new LinkedHashMap<>();
            mapaEscalamiento.put("required", true);
            mapaEscalamiento.put("reason", escalamiento.motivo());
            String canal = escalamiento.canal();
            if (canal != null) {
                mapaEscalamiento.put("channel", canal);
            }
            meta.put("escalation", mapaEscalamiento);
        }

        VistaTurno vista = VistaTurno.desde(respuesta, zonaHoraria);
        String uiJson = serializarVistaTurno(vista);
        if (uiJson != null) {
            meta.put(METADATA_UI_TURN, uiJson);
        }
        return meta;
    }

    private static List<ResultadoFuente> combinarResultadosRecuperados(RespuestaCopiloto respuesta) {
        if (respuesta.resultadosBusqueda() == null) {
            return List.of();
        }
        List<ResultadoFuente> todas = new ArrayList<>();
        todas.addAll(respuesta.resultadosBusqueda().politicas());
        todas.addAll(respuesta.resultadosBusqueda().faqs());
        return todas;
    }

    private static List<Map<String, Object>> mapearRetrieved(List<ResultadoFuente> fuentes, TipoBusqueda modalidad) {
        if (fuentes == null || fuentes.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> salida = new ArrayList<>(fuentes.size());
        SetIds vistos = new SetIds();
        for (ResultadoFuente f : fuentes) {
            if (f == null || f.id() == null || f.id().isBlank() || !vistos.agregar(f.id())) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", f.id());
            item.put("collection", f.coleccion() == ColeccionConocimiento.FAQ ? "faq" : "policy");

            int rankText = calcularRankTexto(f, modalidad);
            int rankSemantic = calcularRankSemantico(f, modalidad);
            item.put("rank_text", Integer.valueOf(Math.max(0, rankText)));
            item.put("rank_semantic", Integer.valueOf(Math.max(0, rankSemantic)));

            if (f.estado() != null && !f.estado().isBlank()) {
                item.put("status", f.estado().trim());
            }
            if (f.ultimaVerificacion() != null && FECHA_ISO.matcher(f.ultimaVerificacion().trim()).matches()) {
                item.put("last_verified", f.ultimaVerificacion().trim());
            }
            salida.add(item);
        }
        return salida;
    }

    private static int calcularRankTexto(ResultadoFuente fuente, TipoBusqueda modalidad) {
        if (modalidad == TipoBusqueda.TEXTO) {
            return fuente.posicion();
        }
        if (modalidad == TipoBusqueda.HIBRIDA) {
            OrigenHibrido origen = fuente.origen();
            return origen != null ? origen.posicionTexto() : 0;
        }
        return 0;
    }

    private static int calcularRankSemantico(ResultadoFuente fuente, TipoBusqueda modalidad) {
        if (modalidad == TipoBusqueda.SEMANTICA) {
            return fuente.posicion();
        }
        if (modalidad == TipoBusqueda.HIBRIDA) {
            OrigenHibrido origen = fuente.origen();
            return origen != null ? origen.posicionSemantica() : 0;
        }
        return 0;
    }

    private static List<Map<String, Object>> construirPasosRespuesta(
            Instant inicio,
            Instant fin,
            int mensajesPreviosVista,
            int totalFuentes,
            List<String> llamadasHerramientas,
            RespuestaCopiloto respuesta,
            BusquedaConocimiento busqueda
    ) {
        List<Map<String, Object>> pasos = new ArrayList<>(6);
        pasos.add(paso("short_term_memory", inicio, mensajesPreviosVista > 0 ? "ok" : "empty",
                mensajesPreviosVista, null));
        agregarPasoMemoriaCliente(pasos, inicio, respuesta.memoriasDelTurno());
        if (busqueda == BusquedaConocimiento.REALIZADA) {
            pasos.add(paso("knowledge_search", inicio, totalFuentes > 0 ? "ok" : "empty",
                    totalFuentes, null));
        }
        if (llamadasHerramientas != null && !llamadasHerramientas.isEmpty()) {
            boolean herramientaFallo = llamadasHerramientas.stream().anyMatch(nombre -> nombre.startsWith("fallo:"));
            String nombres = llamadasHerramientas.stream().map(nombre -> nombre.startsWith("fallo:") ? nombre.substring(6) : nombre)
                    .collect(java.util.stream.Collectors.joining(", "));
            pasos.add(paso("order_tool", fin, herramientaFallo ? "error" : "ok", llamadasHerramientas.size(),
                    ofuscarFolios("Herramientas consultadas: " + nombres)));
        }
        if (totalFuentes > 0) {
            boolean comprobacionFallo = comprobacionRechazada();
            pasos.add(paso("validity_check", fin, comprobacionFallo ? "error" : "ok", totalFuentes,
                    comprobacionFallo ? "La comprobación rechazó la respuesta" : "Fuentes vigentes comprobadas"));
        }
        String estadoRespuesta = switch (respuesta.estado()) {
            case CON_FUENTES -> "ok";
            case SIN_INFORMACION -> "empty";
            case FALLO_MODELO -> "error";
        };
        pasos.add(paso("answer", fin, estadoRespuesta, respuesta.citasVerificadas().size(),
                detalleDescartes(respuesta.descartes())));
        return pasos;
    }

    /** Detalle del paso {@code answer} con los motivos de las frases descartadas (RF-08), sin el texto de la frase. */
    private static @Nullable String detalleDescartes(List<String> descartes) {
        if (descartes.isEmpty()) {
            return null;
        }
        long frases = descartes.stream()
                .filter(motivo -> motivo.startsWith("respuesta #") || motivo.startsWith("detalles #")
                        || motivo.startsWith("condiciones #"))
                .count();
        String motivos = String.join("; ", descartes.stream().distinct().limit(3).toList());
        String detalle = frases == 0
                ? "Respuesta descartada por la comprobación: " + motivos
                : (frases == 1 ? "1 frase descartada" : frases + " frases descartadas")
                        + " por la comprobación: " + motivos;
        return detalle.length() <= 300 ? detalle : detalle.substring(0, 300);
    }

    private static List<Map<String, Object>> construirPasosFallo(
            Instant inicio,
            Instant fin,
            int mensajesPreviosVista,
            int totalFuentes,
            List<String> llamadasHerramientas,
            MotivoFalloTurno motivo,
            RecuperacionMemorias memorias
    ) {
        List<Map<String, Object>> pasos = new ArrayList<>(5);
        pasos.add(paso("short_term_memory", inicio, mensajesPreviosVista > 0 ? "ok" : "empty",
                mensajesPreviosVista, null));
        agregarPasoMemoriaCliente(pasos, inicio, memorias);
        pasos.add(paso("knowledge_search", inicio, totalFuentes > 0 ? "ok" : "empty",
                totalFuentes, null));
        if (llamadasHerramientas != null && !llamadasHerramientas.isEmpty()) {
            boolean herramientaFallo = llamadasHerramientas.stream().anyMatch(nombre -> nombre.startsWith("fallo:"));
            String nombres = llamadasHerramientas.stream().map(nombre -> nombre.startsWith("fallo:") ? nombre.substring(6) : nombre)
                    .collect(java.util.stream.Collectors.joining(", "));
            pasos.add(paso("order_tool", fin, herramientaFallo ? "error" : "ok", llamadasHerramientas.size(),
                    ofuscarFolios("Herramientas consultadas: " + nombres)));
        }
        pasos.add(paso("answer", fin, "error", null, motivo.detalleOperador()));
        return pasos;
    }

    /**
     * Paso {@code long_term_memory} (RF-04 y RF-10): solo con cliente identificado. Cuenta las
     * memorias que pasaron el puntaje mínimo y se entregaron al modelo.
     */
    private static void agregarPasoMemoriaCliente(
            List<Map<String, Object>> pasos,
            Instant inicio,
            @Nullable RecuperacionMemorias memorias
    ) {
        if (memorias == null || !memorias.aplica()) {
            return;
        }
        String detalle = switch (memorias.estado()) {
            case ERROR -> "No se pudo consultar la memoria del cliente; el turno siguió sin ella";
            case VACIO -> memorias.encontradas() > 0
                    ? "Ninguna memoria del cliente pasó el puntaje mínimo"
                    : "El cliente no tiene memorias vigentes relacionadas";
            default -> null;
        };
        pasos.add(paso("long_term_memory", inicio, memorias.estado().codigo(), memorias.memorias().size(), detalle));
    }

    private static Map<String, Object> paso(
            String step,
            Instant at,
            String status,
            @Nullable Integer count,
            @Nullable String detail
    ) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put("step", step);
        mapa.put("at", at);
        mapa.put("status", status);
        if (count != null && count >= 0) {
            mapa.put("count", Integer.valueOf(count));
        }
        if (detail != null && !detail.isBlank()) {
            mapa.put("detail", ofuscarFolios(detail.trim()));
        }
        return mapa;
    }

    private @Nullable String serializarVistaTurno(VistaTurno vista) {
        List<VistaFuente> citasCompactas = vista.estado() == EstadoRespuestaCopiloto.CON_FUENTES
                ? listaSegura(vista.citas()).stream().map(ConversacionMemoriaService::compactarFuenteCitada).toList()
                : List.of();
        List<VistaFuente> consultadasSinFragmento = vista.estado() == EstadoRespuestaCopiloto.SIN_INFORMACION
                ? listaSegura(vista.fuentesConsultadas()).stream()
                        .map(ConversacionMemoriaService::compactarFuenteConsultadaSinFragmento)
                        .toList()
                : List.of();

        String textoCopiable = vista.estado() == EstadoRespuestaCopiloto.CON_FUENTES
                ? vista.textoParaCopiar()
                : null;

        VistaTurno compacta = new VistaTurno(
                vista.estado(),
                null,
                vista.modalidadEtiqueta(),
                Instant.parse(vista.instanteIso()).truncatedTo(ChronoUnit.SECONDS).toString(),
                null,
                vista.respuestaDirecta(),
                vista.detalles(),
                vista.condiciones(),
                vista.mensaje(),
                vista.avisoFalloModelo(),
                textoCopiable,
                citasCompactas,
                consultadasSinFragmento,
                List.of(),
                List.of()
        );
        try {
            return jsonMapper.writeValueAsString(compacta);
        } catch (JacksonException ex) {
            log.warn("No se pudo serializar la proyección visual del turno: {}", ex.getMessage());
            return null;
        }
    }

    private static VistaFuente compactarFuenteCitada(VistaFuente f) {
        return new VistaFuente(
                f.posicion(),
                f.id(),
                f.claveDom(),
                f.etiquetaCita(),
                f.titulo(),
                f.subtituloSeccion(),
                f.fragmento(),
                f.condiciones(),
                f.tipoLegible(),
                f.categoria(),
                f.version(),
                f.mercado(),
                f.idioma(),
                f.ultimaVerificacion(),
                f.vigenciaTexto(),
                null,
                null
        );
    }

    private static VistaFuente compactarFuenteConsultadaSinFragmento(VistaFuente f) {
        return new VistaFuente(
                f.posicion(),
                null,
                f.claveDom(),
                f.etiquetaCita(),
                f.titulo(),
                null,
                null,
                null,
                f.tipoLegible(),
                null,
                f.version(),
                f.mercado(),
                f.idioma(),
                f.ultimaVerificacion(),
                f.vigenciaTexto(),
                null,
                null
        );
    }

    private static <T> List<T> listaSegura(@Nullable List<T> lista) {
        return lista != null ? lista : List.of();
    }

    private @Nullable VistaTurno construirVistaTurnoDesdeEventos(AcumuladorTurno acum, ZoneId zonaHoraria) {
        String consulta = acum.pregunta != null && acum.pregunta.hasMessage() && acum.pregunta.getMessage().getText() != null
                ? acum.pregunta.getMessage().getText()
                : "";
        if (consulta.isBlank() && acum.respuesta == null && acum.fallo == null && acum.cancelacion == null) {
            return null;
        }
        boolean cancelada = acum.cancelacion != null
                || (acum.pregunta != null && Boolean.TRUE.equals(acum.pregunta.getMetadata().get("cancelled")));
        if (cancelada && acum.respuesta == null) {
            Instant instante = acum.pregunta != null ? acum.pregunta.getTimestamp() : acum.cancelacion.getTimestamp();
            return new VistaTurno(
                    EstadoRespuestaCopiloto.SIN_INFORMACION,
                    consulta,
                    etiquetaModalidadDesdeMetadata(acum.pregunta != null ? acum.pregunta.getMetadata() : acum.cancelacion.getMetadata()),
                    instante.toString(),
                    FormateadorMarcaWellmart.formatearInstante(instante, zonaHoraria),
                    List.of(), List.of(), List.of(),
                    MENSAJE_PREGUNTA_CANCELADA,
                    null, "", List.of(), List.of(), List.of(), List.of());
        }

        if (acum.respuesta != null) {
            Object uiRaw = acum.respuesta.getMetadata().get(METADATA_UI_TURN);
            if (uiRaw instanceof String uiJson && !uiJson.isBlank()) {
                try {
                    VistaTurno deserializada = jsonMapper.readValue(uiJson, VistaTurno.class);
                    Instant inst = Instant.parse(deserializada.instanteIso());
                    String consultaResuelta = !consulta.isBlank()
                            ? consulta
                            : (deserializada.consulta() != null ? deserializada.consulta() : "");
                    return new VistaTurno(
                            deserializada.estado(),
                            consultaResuelta,
                            deserializada.modalidadEtiqueta(),
                            deserializada.instanteIso(),
                            FormateadorMarcaWellmart.formatearInstante(inst, zonaHoraria),
                            listaSegura(deserializada.respuestaDirecta()),
                            listaSegura(deserializada.detalles()),
                            listaSegura(deserializada.condiciones()),
                            deserializada.mensaje(),
                            deserializada.avisoFalloModelo(),
                            deserializada.textoParaCopiar() != null ? deserializada.textoParaCopiar() : "",
                            listaSegura(deserializada.citas()),
                            listaSegura(deserializada.fuentesConsultadas()),
                            List.of(),
                            List.of()
                    );
                } catch (RuntimeException ex) {
                    log.debug("Reconstruyendo VistaTurno desde texto plano por ausencia de JSON de vista: {}", ex.getMessage());
                }
            }
            Instant instante = acum.respuesta.getTimestamp();
            String texto = acum.respuesta.getMessage().getText() != null ? acum.respuesta.getMessage().getText() : "";
            String etiquetaModo = etiquetaModalidadDesdeMetadata(acum.respuesta.getMetadata());
            List<VistaFuente> citasSimples = reconstruirCitasBasicas(acum.respuesta.getMetadata());
            return new VistaTurno(
                    EstadoRespuestaCopiloto.CON_FUENTES,
                    consulta,
                    etiquetaModo,
                    instante.toString(),
                    FormateadorMarcaWellmart.formatearInstante(instante, zonaHoraria),
                    List.of(new VistaFrase(texto, false, null, null, null, false, null)),
                    List.of(),
                    List.of(),
                    null,
                    null,
                    texto,
                    citasSimples,
                    List.of(),
                    List.of(),
                    List.of()
            );
        }

        if (acum.fallo != null) {
            Instant instante = acum.fallo.getTimestamp().truncatedTo(ChronoUnit.SECONDS);
            String etiquetaModo = etiquetaModalidadDesdeMetadata(acum.fallo.getMetadata());
            return new VistaTurno(
                    EstadoRespuestaCopiloto.FALLO_MODELO,
                    consulta,
                    etiquetaModo,
                    instante.toString(),
                    FormateadorMarcaWellmart.formatearInstante(instante, zonaHoraria),
                    List.of(),
                    List.of(),
                    List.of(),
                    null,
                    AVISO_FALLO_POR_OMISION,
                    "",
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of()
            );
        }

        return null;
    }

    private static String etiquetaModalidadDesdeMetadata(Map<String, Object> meta) {
        String codigo = meta.get("search_type") != null ? String.valueOf(meta.get("search_type")) : "hybrid";
        return switch (codigo) {
            case "text" -> TipoBusqueda.TEXTO.etiqueta();
            case "semantic" -> TipoBusqueda.SEMANTICA.etiqueta();
            default -> TipoBusqueda.HIBRIDA.etiqueta();
        };
    }

    private static List<VistaFuente> reconstruirCitasBasicas(Map<String, Object> meta) {
        if (!(meta.get("sources") instanceof List<?> lista)) {
            return List.of();
        }
        List<VistaFuente> citas = new ArrayList<>();
        int pos = 1;
        for (Object elem : lista) {
            if (elem == null) {
                continue;
            }
            String id = String.valueOf(elem);
            String claveDom = id.replaceAll("[^A-Za-z0-9_-]", "-");
            citas.add(new VistaFuente(
                    pos++, id, claveDom, id, id, null, "", null,
                    "Fuente verificada", "No registrado", "No registrado",
                    "No registrado", "es", "No registrado", "Vigente", "", null
            ));
        }
        return citas;
    }

    private static String unirFrases(List<FraseRespuesta> frases) {
        return frases.stream().map(FraseRespuesta::texto).map(String::trim).collect(Collectors.joining(" "));
    }

    private static void anexarParrafo(StringBuilder sb, @Nullable String prefijo, String texto) {
        if (texto == null || texto.isBlank()) {
            return;
        }
        if (!sb.isEmpty()) {
            sb.append("\n\n");
        }
        if (prefijo != null) {
            sb.append(prefijo);
        }
        sb.append(texto.trim());
    }

    private static final class AcumuladorTurno {
        final String turnId;
        @Nullable SessionEvent pregunta;
        @Nullable SessionEvent respuesta;
        @Nullable SessionEvent fallo;
        @Nullable SessionEvent cancelacion;

        AcumuladorTurno(String turnId) {
            this.turnId = turnId;
        }
    }

    private static final class SetIds {
        private final java.util.HashSet<String> set = new java.util.HashSet<>();

        boolean agregar(String id) {
            return set.add(id);
        }
    }
}
