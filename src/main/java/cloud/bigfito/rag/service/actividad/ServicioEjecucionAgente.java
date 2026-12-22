package cloud.bigfito.rag.service.actividad;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.service.auditoria.MdcAuditoria;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Cola acotada en memoria de una ejecución. No escribe el flujo en la sesión ni en la memoria.
 * El mismo hilo recorre el turno. La reserva se suelta al terminar, fallar o cancelar.
 */
@Service
public class ServicioEjecucionAgente {

    private static final Logger log = LoggerFactory.getLogger(ServicioEjecucionAgente.class);

    public static final int TOPE_EVENTOS = 128;
    public static final int TOPE_INDICE = 48;
    public static final Duration RETENCION = Duration.ofMinutes(3);
    public static final String MARCA = ConversacionMemoriaService.MARCA_PREGUNTA_CANCELADA;

    private final CopilotoService copilotoService;
    private final ControlConcurrenciaConversacion control;
    private final @Nullable ConversacionMemoriaService memoria;
    private final Clock clock;
    private final ZoneId zona;
    private final Executor executor;
    // Los dos índices se actualizan bajo el mismo monitor, nunca durante la llamada al modelo.
    private final Map<String, Ejecucion> porId = new LinkedHashMap<>();
    private final Map<String, String> porEnvio = new LinkedHashMap<>();

    public static String claveEnvio(String conversacionId, String envioId, String consulta, TipoBusqueda modalidad) {
        try {
            byte[] huella = MessageDigest.getInstance("SHA-256").digest(
                    (modalidad.codigo() + "\n" + consulta).getBytes(StandardCharsets.UTF_8));
            return conversacionId + ":" + envioId + ":" + HexFormat.of().formatHex(huella);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 no está disponible", ex);
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ServicioEjecucionAgente(
            CopilotoService copilotoService,
            ControlConcurrenciaConversacion control,
            Clock clock,
            ZoneId zona,
            ConversacionMemoriaService memoria
    ) {
        this(copilotoService, control, clock, zona, Executors.newCachedThreadPool(tarea -> {
            Thread hilo = new Thread(tarea, "turno-agente");
            hilo.setDaemon(true);
            return hilo;
        }), memoria);
    }

    ServicioEjecucionAgente(
            CopilotoService copilotoService,
            ControlConcurrenciaConversacion control,
            Clock clock,
            ZoneId zona,
            Executor executor
    ) {
        this(copilotoService, control, clock, zona, executor, null);
    }

    ServicioEjecucionAgente(
            CopilotoService copilotoService,
            ControlConcurrenciaConversacion control,
            Clock clock,
            ZoneId zona,
            Executor executor,
            @Nullable ConversacionMemoriaService memoria
    ) {
        this.copilotoService = copilotoService;
        this.control = control;
        this.memoria = memoria;
        this.clock = clock;
        this.zona = zona;
        this.executor = executor;
    }

    public Arranque iniciar(
            String operador,
            @Nullable Long clienteId,
            String conversacionId,
            String envioId,
            String consulta,
            TipoBusqueda modalidad
    ) {
        return iniciar(operador, clienteId, conversacionId, envioId, consulta, modalidad, false);
    }

    /** {@code yaReservado} evita una segunda reserva cuando el controlador ya adquirió el mismo contexto. */
    public Arranque iniciar(
            String operador,
            @Nullable Long clienteId,
            String conversacionId,
            String envioId,
            String consulta,
            TipoBusqueda modalidad,
            boolean yaReservado
    ) {
        String clave = claveEnvio(conversacionId, envioId, consulta, modalidad);
        Arranque previa = arranqueDeClave(clave);
        if (previa != null) {
            return previa;
        }
        if (!yaReservado && !control.intentarAdquirir(conversacionId)) {
            Arranque repetida = arranqueDeClave(clave);
            return repetida != null ? repetida : new Arranque(null, "EN_CURSO", false, "turno_en_curso", null);
        }
        String executionId = UUID.randomUUID().toString();
        Ejecucion ejecucion = new Ejecucion(executionId, conversacionId, operador, clienteId, consulta, modalidad, clave, null, clock);
        Ejecucion registrada = indexar(ejecucion);
        if (registrada != ejecucion) {
            if (!yaReservado) {
                control.liberar(conversacionId);
            }
            return registrada.arranqueRepetido();
        }
        try {
            // Transferir idioma y MDC, nunca la petición ni la sesión al hilo reutilizable.
            var idioma = Mensajes.idioma();
            executor.execute(MdcAuditoria.envolver(() -> {
                var anterior = LocaleContextHolder.getLocaleContext();
                try {
                    LocaleContextHolder.setLocale(idioma);
                    correr(ejecucion);
                } finally {
                    LocaleContextHolder.setLocaleContext(anterior);
                }
            }));
        } catch (RuntimeException ex) {
            retirar(ejecucion);
            if (!yaReservado) {
                liberarPropia(ejecucion);
            }
            throw ex;
        }
        return new Arranque(executionId, "RUNNING", false, null, ejecucion.referencia());
    }

    /** Localiza el turno de un envío mientras permanece en el índice. */
    public synchronized @Nullable Ejecucion buscarPorClave(String clave) {
        return buscar(porEnvio.get(clave));
    }

    public @Nullable Arranque arranqueDeClave(String clave) {
        Ejecucion existente = buscarPorClave(clave);
        return existente == null ? null : existente.arranqueRepetido();
    }

    private synchronized Ejecucion indexar(Ejecucion ejecucion) {
        Ejecucion previa = porId.get(porEnvio.get(ejecucion.claveEnvio));
        if (previa != null) {
            return previa;
        }
        porId.put(ejecucion.executionId, ejecucion);
        porEnvio.put(ejecucion.claveEnvio, ejecucion.executionId);
        depurarVencidas();
        return ejecucion;
    }

    private synchronized void retirar(Ejecucion ejecucion) {
        porId.remove(ejecucion.executionId, ejecucion);
        porEnvio.remove(ejecucion.claveEnvio, ejecucion.executionId);
    }

    /** Un envío clásico ya tiene resultado, pero carece de flujo SSE reproducible. */
    public Referencia registrarResultado(
            String clave, VistaTurno vista, String conversacionId, String operador, @Nullable Long clienteId,
            String turnId, TipoBusqueda modalidad
    ) {
        Ejecucion ejecucion = new Ejecucion(UUID.randomUUID().toString(), conversacionId, operador, clienteId,
                vista.consulta(), modalidad, clave, turnId, clock);
        ejecucion.resultado = vista;
        ejecucion.reclamar(vista.esFalloModelo() ? Estado.FALLIDA : Estado.COMPLETADA);
        ejecucion.marcarSinCanal();
        return indexar(ejecucion).referencia();
    }

    /** Recupera los identificadores originales de la sesión. El contenido se lee por turnId. */
    public synchronized Ejecucion recuperar(Referencia referencia) {
        Ejecucion vigente = buscar(referencia.executionId);
        if (vigente != null) {
            return vigente;
        }
        Ejecucion anterior = new Ejecucion(referencia.executionId, referencia.conversationId,
                referencia.operador, referencia.clienteId, null, referencia.modalidad, referencia.claveEnvio,
                referencia.turnId, clock);
        anterior.estado.set(referencia.estado.get());
        anterior.cancelada.set(anterior.estado.get() == Estado.CANCELADA);
        anterior.marcarSinCanal();
        // La misma clave pudo reutilizarse desde otra sesión. El GET siempre conserva su id original.
        indexar(anterior);
        return anterior;
    }

    public synchronized @Nullable Ejecucion buscar(@Nullable String executionId) {
        Ejecucion ejecucion = porId.get(executionId);
        if (ejecucion != null) {
            ejecucion.depurarEventos();
        }
        return ejecucion;
    }

    /** Descarta primero las vistas vencidas. El límite nunca expulsa un turno aún activo. */
    public synchronized void depurarVencidas() {
        for (Ejecucion ejecucion : porId.values()) {
            ejecucion.depurarEventos();
        }
        while (porId.size() > TOPE_INDICE) {
            Ejecucion antigua = porId.values().stream()
                    .filter(e -> e.terminadaEn != null)
                    .min(java.util.Comparator.comparing(e -> e.terminadaEn))
                    .orElse(null);
            if (antigua == null) {
                return;
            }
            retirar(antigua);
        }
    }

    public boolean cancelar(Ejecucion ejecucion) {
        if (ejecucion.terminal() || !ejecucion.aceptarCancelacion()) {
            return false;
        }
        try {
            persistirMarca(ejecucion);
        } catch (RuntimeException ex) {
            ejecucion.resolverCancelacion(false);
            log.warn("No se pudo guardar la cancelación del turno {} ({})",
                    ejecucion.turnId(), ex.getClass().getSimpleName());
            return false;
        }
        ejecucion.resolverCancelacion(true);
        if (despuesDeReclamar != null) {
            despuesDeReclamar.run();
        }
        ejecucion.cancelarAbiertas();
        ejecucion.emitirTerminal("AGENT_CANCELLED");
        ejecucion.marcarFinales();
        ejecucion.cerrarCanales();
        ejecucion.terminadaEn = clock.instant();
        liberarPropia(ejecucion);
        return true;
    }

    private void persistirMarca(Ejecucion ejecucion) {
        if (memoria == null) {
            return;
        }
        ejecucion.persistirMarca(() -> memoria.marcarPreguntaCancelada(
                ejecucion.conversationId, ejecucion.turnId(), ejecucion.preguntaYaGuardada(),
                ejecucion.consulta, ejecucion.modalidad, clock.instant()));
    }

    public void simularCorte(Ejecucion ejecucion) {
        ejecucion.alCerrarCanal();
    }

    private void correr(Ejecucion ejecucion) {
        try {
            if (ejecucion.cancelado()) {
                return;
            }
            ejecucion.emitirTerminal("AGENT_STARTED");
            if (ejecucion.cancelado()) {
                return;
            }
            if (memoria != null) {
                memoria.asignarTituloSiFalta(ejecucion.conversationId, ejecucion.consulta);
            }
            ejecucion.pendiente("short_term_memory", "Leyendo la conversación");
            if (ejecucion.clienteId != null) {
                ejecucion.pendiente("long_term_memory", "Buscando memorias del cliente");
            }
            // El copiloto anuncia la búsqueda solo si la intención del turno la requiere.
            ActividadTurno.ejecutar(ejecucion, ejecucion.turnId(), () -> {
                if (ejecucion.cancelado()) {
                    return;
                }
                RespuestaCopiloto respuesta = copilotoService.responder(
                        ejecucion.consulta, ejecucion.modalidad, ejecucion.clienteId, ejecucion.conversationId);
                if (ejecucion.aceptarResultado()) {
                    publicarDesenlace(ejecucion, respuesta);
                }
            });
        } catch (RuntimeException ex) {
            if (ejecucion.aceptarResultado()) {
                log.warn("Falló la ejecución del turno {} ({})", ejecucion.turnId(), ex.getClass().getSimpleName());
                publicarFallo(ejecucion, falloDeVectores(ejecucion.modalidad, ex));
            }
        } finally {
            if (!ejecucion.cancelado()) {
                liberarPropia(ejecucion);
            }
        }
    }

    private void publicarDesenlace(Ejecucion ejecucion, RespuestaCopiloto respuesta) {
        if (respuesta.estado() == EstadoRespuestaCopiloto.FALLO_MODELO) {
            publicarFallo(ejecucion, false);
            return;
        }
        ejecucion.resultado = VistaTurno.desde(respuesta, zona);
        if (!ejecucion.reclamar(Estado.COMPLETADA)) {
            return;
        }
        if (despuesDeReclamar != null) {
            despuesDeReclamar.run();
        }
        ejecucion.emitirTerminal("RESPONSE_COMPLETED");
        ejecucion.emitirTerminal("AGENT_COMPLETED");
        ejecucion.marcarFinales();
        ejecucion.cerrarCanales();
        ejecucion.terminadaEn = clock.instant();
    }

    private static boolean falloDeVectores(TipoBusqueda modalidad, RuntimeException fallo) {
        if (modalidad == TipoBusqueda.TEXTO) {
            return false;
        }
        for (Throwable causa = fallo; causa != null; causa = causa.getCause()) {
            if (causa instanceof ExcepcionEmbeddings vectores) {
                return vectores.codigo() != ExcepcionEmbeddings.Codigo.TEXTO_VACIO;
            }
        }
        return false;
    }

    private void publicarFallo(Ejecucion ejecucion, boolean sinVectores) {
        if (!ejecucion.reclamar(sinVectores ? Estado.FALLIDA_VECTORES : Estado.FALLIDA)) {
            return;
        }
        if (despuesDeReclamar != null) {
            despuesDeReclamar.run();
        }
        ejecucion.emitir(null, null, null, "AGENT_FAILED", "No se pudo completar el turno");
        ejecucion.marcarFinales();
        ejecucion.cerrarCanales();
        ejecucion.terminadaEn = clock.instant();
    }

    private void liberarPropia(Ejecucion ejecucion) {
        if (ejecucion.liberada.compareAndSet(false, true)) {
            control.liberar(ejecucion.conversationId);
            depurarVencidas();
        }
    }

    public enum Estado { EN_CURSO, COMPLETADA, FALLIDA, FALLIDA_VECTORES, CANCELADA }

    public record Arranque(String executionId, String estado, boolean repetido, String error,
                           @Nullable Referencia referencia) { }

    /** Solo metadatos en los envíos recientes. El estado se actualiza al terminar el trabajador. */
    public static final class Referencia {
        private final String executionId;
        private final String conversationId;
        private final String operador;
        private final @Nullable Long clienteId;
        private final TipoBusqueda modalidad;
        private final String claveEnvio;
        private final String turnId;
        private final AtomicReference<Estado> estado;

        private Referencia(Ejecucion ejecucion) {
            executionId = ejecucion.executionId;
            conversationId = ejecucion.conversationId;
            operador = ejecucion.operador;
            clienteId = ejecucion.clienteId;
            modalidad = ejecucion.modalidad;
            claveEnvio = ejecucion.claveEnvio;
            turnId = ejecucion.turnId;
            estado = ejecucion.estado;
        }

        public String executionId() { return executionId; }
    }

    public final class Ejecucion implements NotificadorActividad {
        final String executionId;
        final String conversationId;
        final String operador;
        final @Nullable Long clienteId;
        private volatile String consulta;
        final TipoBusqueda modalidad;
        final String claveEnvio;
        final String turnId;
        private final Clock reloj;
        private final Object candado = new Object();
        private final Object decisionAviso = new Object();
        private final AtomicReference<Estado> estado = new AtomicReference<>(Estado.EN_CURSO);
        private @Nullable Thread autorCancelacion;
        private boolean guardando;
        private final AtomicBoolean cancelada = new AtomicBoolean(false);
        private final AtomicBoolean marcaEscrita = new AtomicBoolean(false);
        private final AtomicBoolean liberada = new AtomicBoolean(false);
        private final AtomicInteger secuencia = new AtomicInteger();
        private final AtomicInteger orden = new AtomicInteger();
        private final List<EventoAgente> eventos = new CopyOnWriteArrayList<>();
        private final List<Suscripcion> suscripciones = new CopyOnWriteArrayList<>();
        private final Map<String, String> abiertas = new ConcurrentHashMap<>();
        private final Map<String, String> pendientes = new ConcurrentHashMap<>();
        private final Map<String, Boolean> emitidos = new ConcurrentHashMap<>();
        private volatile Instant terminadaEn;
        private volatile VistaTurno resultado;
        private volatile boolean recorte;
        private volatile boolean eventosDepurados;
        private volatile boolean finalesPublicados;
        private volatile boolean preguntaYaGuardada;

        Ejecucion(
                String executionId,
                String conversationId,
                String operador,
                @Nullable Long clienteId,
                @Nullable String consulta,
                TipoBusqueda modalidad,
                String claveEnvio,
                @Nullable String turnId,
                Clock reloj
        ) {
            this.executionId = executionId;
            this.conversationId = conversationId;
            this.operador = operador;
            this.clienteId = clienteId;
            this.consulta = consulta;
            this.modalidad = modalidad;
            this.claveEnvio = claveEnvio;
            this.turnId = turnId == null ? UUID.randomUUID().toString() : turnId;
            this.reloj = reloj;
        }

        private Referencia referencia() { return new Referencia(this); }

        private Arranque arranqueRepetido() {
            return new Arranque(executionId, estado(), true, null, referencia());
        }

        public String executionId() { return executionId; }
        public String conversationId() { return conversationId; }
        public String operador() { return operador; }
        public String turnId() { return turnId; }
        public @Nullable Long clienteId() { return clienteId; }
        /** El motivo viaja con el estado atómico, incluso al recuperar un envío reciente. */
        public boolean falloDeVectores() { return estado.get() == Estado.FALLIDA_VECTORES; }
        public String estado() {
            Estado actual = estado.get();
            return actual == Estado.FALLIDA_VECTORES ? Estado.FALLIDA.name() : actual.name();
        }
        public @Nullable VistaTurno resultado() { return resultado; }
        public boolean cancelado() { return cancelada.get(); }
        public boolean terminal() { return estado.get() != Estado.EN_CURSO; }

        public boolean eventosVigentes() {
            depurarEventos();
            return !eventosDepurados;
        }

        boolean preguntaYaGuardada() {
            return preguntaYaGuardada;
        }

        @Override
        public void preguntaGuardada(boolean guardada) {
            if (guardada) {
                preguntaYaGuardada = true;
            }
        }

        @Override
        public boolean marcaTomada() {
            return marcaEscrita.get();
        }

        public boolean cancelacionPendiente() {
            synchronized (decisionAviso) {
                return autorCancelacion != null;
            }
        }

        private void resolverCancelacion(boolean guardada) {
            synchronized (decisionAviso) {
                if (guardada) {
                    cancelada.set(true);
                    estado.set(Estado.CANCELADA);
                }
                autorCancelacion = null;
                decisionAviso.notifyAll();
            }
        }

        void marcarFinales() {
            finalesPublicados = true;
        }

        private void marcarSinCanal() {
            eventosDepurados = true;
            marcarFinales();
            terminadaEn = reloj.instant();
            liberada.set(true);
        }

        /** Borra solo la cola de eventos. La clave, el id y el turnId siguen sirviendo para reintentar. */
        void depurarEventos() {
            if (terminadaEn == null || reloj.instant().isBefore(terminadaEn.plus(RETENCION))) {
                return;
            }
            synchronized (candado) {
                eventos.clear();
                suscripciones.clear();
                abiertas.clear();
                pendientes.clear();
                emitidos.clear();
                resultado = null;
                consulta = null;
                eventosDepurados = true;
            }
        }

        public boolean hayRecorte(long ultimo) {
            return recorte && !eventos.isEmpty() && Long.parseLong(eventos.getFirst().eventId()) > ultimo + 1;
        }

        public List<EventoAgente> desde(long ultimo) {
            List<EventoAgente> faltantes = new ArrayList<>();
            for (EventoAgente evento : eventos) {
                if (Long.parseLong(evento.eventId()) > ultimo) {
                    faltantes.add(evento);
                }
            }
            return List.copyOf(faltantes);
        }

        public void reproducir(SseEmitter canal, long ultimo) {
            if (antesDeRegistrar != null) {
                antesDeRegistrar.run();
            }
            Suscripcion suscripcion = new Suscripcion(canal, ultimo);
            boolean cerrar;
            synchronized (candado) {
                suscripcion.encolar(desde(ultimo));
                suscripciones.add(suscripcion);
                canal.onCompletion(() -> suscripciones.remove(suscripcion));
                canal.onTimeout(() -> suscripciones.remove(suscripcion));
                canal.onError(error -> suscripciones.remove(suscripcion));
                cerrar = finalesPublicados;
            }
            suscripcion.ofrecer(List.of(), cerrar);
        }

        void cerrarCanales() {
            List<Suscripcion> copia;
            synchronized (candado) {
                copia = new ArrayList<>(suscripciones);
            }
            for (Suscripcion suscripcion : copia) {
                suscripcion.ofrecer(List.of(), true);
            }
        }

        void alCerrarCanal() {
            suscripciones.clear();
        }

        @Override
        public void pendiente(String tipo, String mensaje) {
            pendientes.put(tipo, tipo);
            publicar(tipo, tipo, "PENDING", mensaje);
        }

        @Override
        public void iniciar(String tipo, String mensaje) {
            String id = "order_tool".equals(tipo) ? tipo + "-" + orden.incrementAndGet() : tipo;
            pendientes.remove(tipo);
            abiertas.put(tipo, id);
            publicar(id, tipo, "RUNNING", mensaje);
        }

        @Override
        public void completar(String tipo, String mensaje) {
            publicar(abiertas.getOrDefault(tipo, tipo), tipo, "COMPLETED", mensaje);
            abiertas.remove(tipo);
        }

        @Override
        public void fallar(String tipo, String mensaje) {
            publicar(abiertas.getOrDefault(tipo, tipo), tipo, "FAILED", mensaje);
            abiertas.remove(tipo);
        }

        @Override
        public void omitir(String tipo, String mensaje) {
            publicar(tipo, tipo, "SKIPPED", mensaje);
            pendientes.remove(tipo);
            abiertas.remove(tipo);
        }

        /** Una marca en curso solo gana si se persiste. También el camino de fallo espera la decisión. */
        @Override
        public boolean aceptarResultado() {
            synchronized (decisionAviso) {
                if (autorCancelacion == Thread.currentThread()) {
                    return false;
                }
                boolean interrumpido = false;
                while (autorCancelacion != null) {
                    try {
                        decisionAviso.wait();
                    } catch (InterruptedException ex) {
                        interrumpido = true;
                    }
                }
                if (interrumpido) {
                    Thread.currentThread().interrupt();
                }
                if (terminal()) {
                    return false;
                }
                guardando = true;
                return true;
            }
        }

        boolean aceptarCancelacion() {
            synchronized (decisionAviso) {
                if (terminal() || guardando || autorCancelacion != null) {
                    return false;
                }
                autorCancelacion = Thread.currentThread();
                return true;
            }
        }

        @Override
        public void persistirMarca(Runnable accion) {
            enExclusiva(() -> {
                if (!marcaEscrita.compareAndSet(false, true)) {
                    return;
                }
                try {
                    accion.run();
                } catch (RuntimeException ex) {
                    marcaEscrita.set(false);
                    throw ex;
                }
            });
        }

        void cancelarAbiertas() {
            pendientes.forEach((tipo, id) -> publicar(id, tipo, "CANCELLED", "Paso cancelado"));
            abiertas.forEach((tipo, id) -> publicar(id, tipo, "CANCELLED", "Paso cancelado"));
            pendientes.clear();
            abiertas.clear();
        }

        boolean reclamar(Estado destino) {
            synchronized (decisionAviso) {
                return autorCancelacion == null && destino != Estado.CANCELADA
                        && estado.compareAndSet(Estado.EN_CURSO, destino);
            }
        }

        void emitirTerminal(String tipo) {
            emitir(null, null, null, tipo, null);
        }

        private void publicar(String activityId, String tipo, String status, String mensaje) {
            if (cancelada.get() && !"CANCELLED".equals(status)) {
                return;
            }
            emitir(activityId, tipo, status, "AGENT_ACTIVITY", mensaje);
        }

        private void emitir(String activityId, String tipo, String status, String eventType, String mensaje) {
            synchronized (candado) {
            if ("AGENT_ACTIVITY".equals(eventType)
                    && emitidos.putIfAbsent(activityId + "|" + status, Boolean.TRUE) != null) {
                return;
            }
            EventoAgente evento = new EventoAgente(
                    Integer.toString(secuencia.incrementAndGet()),
                    executionId,
                    conversationId,
                    eventType,
                    activityId,
                    tipo,
                    status,
                    mensaje,
                    reloj.instant());
            eventos.add(evento);
            while (eventos.size() > TOPE_EVENTOS) {
                eventos.removeFirst();
                recorte = true;
            }
            List<Suscripcion> copia = new ArrayList<>(suscripciones);
            boolean cerrar = "AGENT_CANCELLED".equals(eventType) || "AGENT_FAILED".equals(eventType)
                    || "AGENT_COMPLETED".equals(eventType);
            for (Suscripcion suscripcion : copia) {
                suscripcion.ofrecer(List.of(evento), cerrar);
            }
            }
        }
    }

    /** Un canal: la reproducción y los eventos en vivo salen por el mismo hilo, en orden. */
    private static final class Suscripcion {
        private static final java.util.concurrent.ExecutorService ENVIOS = java.util.concurrent.Executors.newCachedThreadPool(tarea -> {
            Thread hilo = new Thread(tarea, "eventos-sse");
            hilo.setDaemon(true);
            return hilo;
        });

        private final SseEmitter emisor;
        // Cada reconexión puede tener un idioma de interfaz distinto al del turno original.
        private final java.util.Locale idioma = Mensajes.idioma();
        private final java.util.ArrayDeque<EventoAgente> cola = new java.util.ArrayDeque<>();
        private final Object envio = new Object();
        private long ultimoEncolado;
        private boolean drenando;
        private boolean cerrarAlVaciar;
        private boolean cerrado;

        private Suscripcion(SseEmitter emisor, long ultimo) {
            this.emisor = emisor;
            this.ultimoEncolado = ultimo;
        }

        private void encolar(List<EventoAgente> nuevos) {
            synchronized (envio) {
                for (EventoAgente evento : nuevos) {
                    long id = Long.parseLong(evento.eventId());
                    if (id > ultimoEncolado) {
                        cola.add(evento);
                        ultimoEncolado = id;
                    }
                }
            }
        }

        private void ofrecer(List<EventoAgente> nuevos, boolean cerrar) {
            synchronized (envio) {
                for (EventoAgente evento : nuevos) {
                    long id = Long.parseLong(evento.eventId());
                    if (id > ultimoEncolado) {
                        cola.add(evento);
                        ultimoEncolado = id;
                    }
                }
                if (cerrar) {
                    cerrarAlVaciar = true;
                }
                if (!drenando) {
                    drenando = true;
                    ENVIOS.execute(() -> Mensajes.conIdioma(idioma, () -> {
                        drenar();
                        return null;
                    }));
                }
            }
        }

        private void drenar() {
            while (true) {
                EventoAgente evento;
                synchronized (envio) {
                    evento = cola.poll();
                    if (evento == null) {
                        drenando = false;
                        if (!cola.isEmpty()) {
                            drenando = true;
                            continue;
                        }
                        if (cerrarAlVaciar && !cerrado) {
                            cerrado = true;
                            try {
                                emisor.complete();
                            } catch (Exception ex) {
                                // El cliente ya se fue.
                            }
                        }
                        return;
                    }
                }
                if (pausaEnvio != null) {
                    pausaEnvio.accept(emisor, evento);
                }
                try {
                    emisor.send(SseEmitter.event().id(evento.eventId()).name(evento.eventType()).data(evento.json()));
                } catch (IllegalStateException ex) {
                    // Sin despacho HTTP: se sigue el orden para no abrir un hueco.
                } catch (Exception ex) {
                    synchronized (envio) {
                        cola.clear();
                        drenando = false;
                    }
                    return;
                }
            }
        }
    }

    /** Pruebas: frena el envío de un canal sin frenar el otro. */
    static volatile java.util.function.BiConsumer<SseEmitter, EventoAgente> pausaEnvio;

    /** Pruebas: pausa antes de registrar el canal, mientras el turno sigue emitiendo. */
    static volatile Runnable antesDeRegistrar;

    /** Pruebas: pausa justo después de reclamar el estado y antes de publicar el cierre. */
    static volatile Runnable despuesDeReclamar;
}
