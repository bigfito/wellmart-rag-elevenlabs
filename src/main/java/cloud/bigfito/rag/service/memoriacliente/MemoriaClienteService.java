package cloud.bigfito.rag.service.memoriacliente;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteProperties;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.conversacion.FormateadorMarcaWellmart;
import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.IdentificadorCliente;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.PropuestaMemoria;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.model.memoriacliente.VistaMemoriaCliente;
import cloud.bigfito.rag.repository.memoriacliente.MemoriaClienteRepository;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Reglas de la memoria de largo plazo del cliente (RF-04, RF-28, RF-34 y RF-44): recuperar
 * las memorias de un turno con su puntaje mínimo, renovar solo las usadas, validar una
 * propuesta del modelo, guardar lo que el operador aprueba y preparar la lista de la pantalla.
 * <p>
 * Una consulta general nunca llega al repositorio. Los nombres del cliente se leen solo para
 * rechazar propuestas que los incluyan: no se envían al modelo ni se guardan.
 * <p>
 * Con {@code wellmart.memoria.modo-vector=atlas-auto-embed} (RF-64) Atlas calcula los vectores:
 * la búsqueda envía la pregunta en NFC y la memoria se guarda sin vector local.
 */
@Service
public class MemoriaClienteService {

    /** Más de una oración: un signo de cierre seguido de más texto. */
    private static final Pattern VARIAS_ORACIONES = Pattern.compile("[.!?…]\\s+\\S");

    private static final Logger log = LoggerFactory.getLogger(MemoriaClienteService.class);

    private final MemoriaClienteRepository repositorio;
    private final EmbeddingsService embeddingsService;
    private final @Nullable ClienteService clienteService;
    private final MemoriaClienteProperties properties;
    private final Clock clock;
    private final boolean vectoresDeAtlas;

    /** Mantiene el modo local de RF-34: las preguntas y las memorias se vectorizan con el servicio local. */
    public MemoriaClienteService(
            MemoriaClienteRepository repositorio,
            EmbeddingsService embeddingsService,
            @Nullable ClienteService clienteService,
            MemoriaClienteProperties properties,
            Clock clock
    ) {
        this(repositorio, embeddingsService, clienteService, properties, MemoriaProperties.porOmision(), clock);
    }

    /** Toma el origen del vector de {@code wellmart.memoria.modo-vector} (RF-64). */
    @Autowired
    public MemoriaClienteService(
            MemoriaClienteRepository repositorio,
            EmbeddingsService embeddingsService,
            @Nullable ClienteService clienteService,
            MemoriaClienteProperties properties,
            MemoriaProperties memoriaProperties,
            Clock clock
    ) {
        this.repositorio = repositorio;
        this.embeddingsService = embeddingsService;
        this.clienteService = clienteService;
        this.properties = properties;
        this.clock = clock;
        this.vectoresDeAtlas = memoriaProperties.vectoresDeAtlas();
    }

    /**
     * Busca las memorias vigentes del cliente más cercanas a la pregunta y se queda con las que
     * pasan el puntaje mínimo. Si falla, el turno sigue sin memorias y el paso queda en error.
     */
    public RecuperacionMemorias recuperarParaTurno(@Nullable Long clienteId, String pregunta) {
        if (clienteId == null) {
            return RecuperacionMemorias.consultaGeneral();
        }
        try {
            Long id = IdentificadorCliente.validar(clienteId);
            List<MemoriaCliente> encontradas = vectoresDeAtlas
                    ? repositorio.buscarRelevantesTexto(id, Normalizer.normalize(pregunta, Normalizer.Form.NFC),
                            properties.maximoResultados(), Instant.now(clock))
                    : repositorio.buscarRelevantes(id, embeddingsService.vectorizarPregunta(pregunta),
                            properties.maximoResultados(), Instant.now(clock));
            List<MemoriaCliente> utiles = encontradas.stream()
                    .filter(m -> m.puntaje() >= properties.puntajeMinimo())
                    .toList();
            log.info("Memorias del cliente en el turno: {} encontradas, {} sobre el puntaje mínimo {}.",
                    encontradas.size(), utiles.size(), properties.puntajeMinimo());
            return RecuperacionMemorias.de(encontradas.size(), utiles);
        } catch (RuntimeException ex) {
            log.warn("No se pudieron recuperar las memorias del cliente; el turno sigue sin ellas: {}", ex.getMessage());
            return RecuperacionMemorias.conError();
        }
    }

    /**
     * Renueva a 12 meses las memorias citadas por frases que pasaron el verificador. Un fallo
     * no cambia la respuesta ya entregada: solo se registra.
     */
    public long renovarUsadas(@Nullable Long clienteId, List<String> idsUsados) {
        if (clienteId == null || idsUsados == null || idsUsados.isEmpty()) {
            return 0L;
        }
        try {
            long renovadas = repositorio.renovarUso(clienteId, List.copyOf(idsUsados), Instant.now(clock));
            log.info("Memorias del cliente renovadas por uso: {} de {}.", renovadas, idsUsados.size());
            return renovadas;
        } catch (RuntimeException ex) {
            log.warn("No se pudo renovar la caducidad de las memorias usadas: {}", ex.getMessage());
            return 0L;
        }
    }

    /**
     * Valida, sin confiar en el modelo, una propuesta de memoria: cliente identificado, clave y
     * opción dentro de la lista cerrada cuya política salió vigente en este turno, resolviendo la
     * frase fija definida por la aplicación.
     *
     * @param politicasDelTurno secciones de política vigentes recuperadas en el turno
     * @return la propuesta aceptada con su frase fija, o vacío si se rechaza
     */
    public Optional<PropuestaMemoria> validarPropuesta(
            @Nullable Long clienteId,
            @Nullable String clave,
            @Nullable String opcion,
            List<ResultadoFuente> politicasDelTurno
    ) {
        if (clienteId == null || clienteId < 1L) {
            if (clave != null || opcion != null) {
                log.info("Propuesta de memoria descartada: consulta general sin cliente.");
            }
            return Optional.empty();
        }
        if (clave == null && (opcion == null || opcion.isBlank())) {
            return Optional.empty();
        }
        Optional<ClaveMemoria> claveValida = ClaveMemoria.desdeCodigo(clave);
        if (claveValida.isEmpty()) {
            log.info("Propuesta de memoria descartada: la clave no está en la lista permitida.");
            return Optional.empty();
        }
        Optional<PropuestaMemoria> propuestaFija = PropuestaMemoria.desdeOpcion(claveValida.get(), opcion);
        if (propuestaFija.isEmpty()) {
            log.info("Propuesta de memoria descartada: la opción no está en la lista permitida de {}.",
                    claveValida.get().codigo());
            return Optional.empty();
        }
        boolean politicaVigente = politicasDelTurno != null && politicasDelTurno.stream()
                .anyMatch(p -> p.id() != null && p.id().startsWith(claveValida.get().idPolitica() + "#"));
        if (!politicaVigente) {
            log.info("Propuesta de memoria descartada: la política {} no salió vigente en este turno.",
                    claveValida.get().idPolitica());
            return Optional.empty();
        }
        return propuestaFija;
    }

    /**
     * Motivo por el que un texto no se puede recordar para este cliente, o vacío si se permite.
     * Revisa la longitud, una sola frase y los datos personales o sensibles.
     */
    public Optional<String> motivoDeRechazoDelContenido(Long clienteId, @Nullable String contenido) {
        return motivoDeRechazo(clienteId, contenido, properties.longitudMaximaPropuesta(), true);
    }

    /** Igual que {@link #motivoDeRechazoDelContenido} para un resumen, que puede tener varias frases. */
    public Optional<String> motivoDeRechazoDelResumen(Long clienteId, @Nullable String resumen) {
        return motivoDeRechazo(clienteId, resumen, properties.longitudMaximaResumen(), false);
    }

    /**
     * Guarda una memoria que el operador aprobó. Primero calcula el vector: si el servicio
     * falla, no se guarda nada. En el modo {@code atlas-auto-embed} se guarda sin vector local,
     * porque Atlas vectoriza el contenido.
     *
     * @throws ExcepcionMemoriaCliente con {@code VECTOR_NO_DISPONIBLE} si no hay vector en el modo local
     */
    public String guardarAprobada(
            Long clienteId,
            TipoMemoria tipo,
            @Nullable ClaveMemoria clave,
            String contenido,
            String sesionId,
            String operador
    ) {
        Long id = IdentificadorCliente.validar(clienteId);
        List<Double> vector = vectoresDeAtlas ? List.of() : vectorizarMemoria(contenido);
        NuevaMemoria nueva = new NuevaMemoria(
                properties.prefijoIdentificador() + UUID.randomUUID(),
                id, tipo, clave, contenido.trim(), vector, sesionId, operador);
        return repositorio.guardar(nueva, Instant.now(clock));
    }

    private List<Double> vectorizarMemoria(String contenido) {
        try {
            return embeddingsService.vectorizarDocumento(contenido);
        } catch (RuntimeException ex) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE,
                    "No se pudo vectorizar la memoria aprobada: " + ex.getMessage(), ex);
        }
    }

    /** Las memorias vigentes del cliente para la pantalla, solo lectura. */
    public List<VistaMemoriaCliente> listarParaPantalla(Long clienteId, ZoneId zonaHoraria) {
        List<MemoriaCliente> memorias = repositorio.listarVigentes(clienteId, Instant.now(clock));
        List<VistaMemoriaCliente> vistas = new ArrayList<>(memorias.size());
        for (MemoriaCliente m : memorias) {
            vistas.add(new VistaMemoriaCliente(
                    m.tipo(),
                    Mensajes.texto(m.tipo() == TipoMemoria.RESUMEN ? "memoria.tipoResumen" : "memoria.tipoDato"),
                    m.contenido(),
                    m.aprobadaEn().toString(),
                    FormateadorMarcaWellmart.formatearInstante(m.aprobadaEn(), zonaHoraria),
                    m.aprobadaPor(),
                    m.caducaEn().toString(),
                    FormateadorMarcaWellmart.formatearFecha(m.caducaEn().atZone(zonaHoraria).toLocalDate())
            ));
        }
        return List.copyOf(vistas);
    }

    public MemoriaClienteProperties properties() {
        return properties;
    }

    private Optional<String> motivoDeRechazo(Long clienteId, @Nullable String texto, int longitudMaxima, boolean unaFrase) {
        if (texto == null || texto.isBlank()) {
            return Optional.of("el contenido está vacío");
        }
        String limpio = texto.trim();
        if (limpio.codePointCount(0, limpio.length()) > longitudMaxima) {
            return Optional.of("el contenido pasa de " + longitudMaxima + " caracteres");
        }
        if (unaFrase && (limpio.contains("\n") || VARIAS_ORACIONES.matcher(limpio).find())) {
            return Optional.of("el contenido tiene más de una frase");
        }
        Optional<List<String>> nombres = nombresDelCliente(clienteId);
        if (nombres.isEmpty()) {
            return Optional.of("no se pudo comprobar que no lleva el nombre del cliente");
        }
        return FiltroPrivacidadMemoria.motivoDeRechazo(limpio, nombres.get())
                .map(motivo -> "el contenido " + motivo);
    }

    /** Nombre y apellido del cliente, solo para el filtro de privacidad; vacío si no se pudieron leer. */
    private Optional<List<String>> nombresDelCliente(Long clienteId) {
        if (clienteService == null) {
            return Optional.of(List.of());
        }
        try {
            return clienteService.revalidar(clienteId)
                    .map(c -> List.of(sinNulo(c.nombre()), sinNulo(c.apellido())));
        } catch (RuntimeException ex) {
            log.warn("No se pudo leer el nombre del cliente para el filtro de privacidad: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private static String sinNulo(@Nullable String valor) {
        return valor == null ? "" : Normalizer.normalize(valor, Normalizer.Form.NFC).trim().toLowerCase(Locale.ROOT);
    }
}
