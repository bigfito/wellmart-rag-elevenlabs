package cloud.bigfito.rag.service.historial;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import cloud.bigfito.rag.config.historial.HistorialProperties;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.conversacion.rastro.ConstructorRastro;
import cloud.bigfito.rag.model.conversacion.rastro.EventoRastro;
import cloud.bigfito.rag.model.conversacion.rastro.VistaRastro;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.model.historial.FilaHistorial;
import cloud.bigfito.rag.model.historial.OrdenHistorial;
import cloud.bigfito.rag.model.historial.PaginaConversaciones;
import cloud.bigfito.rag.model.historial.PaginaCruda;
import cloud.bigfito.rag.model.historial.ResumenConversacion;
import cloud.bigfito.rag.repository.historial.HistorialRepository;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Lista, busca y abre las conversaciones vigentes de un solo cliente (RF-30 y RF-44).
 * No llama al modelo de lenguaje y no escribe la consulta en el log.
 */
@Service
public class HistorialService {

    public static final String SIN_TITULO = Mensajes.es("historial.sinTitulo");
    public static final String AVISO_VECTORES =
            Mensajes.es("fuentes.errorVectores");

    private static final Logger log = LoggerFactory.getLogger(HistorialService.class);
    private static final int[] TAMANOS = {50, 75, 100};

    private final HistorialRepository repositorio;
    private final EmbeddingsService embeddings;
    private final ConversacionMemoriaService memoria;
    private final HistorialProperties propiedades;
    private final Clock reloj;
    private final ZoneId zonaHoraria;
    /** En el modo {@code atlas-auto-embed} Atlas vectoriza la consulta y no se llama al servicio local. */
    private final boolean vectoresDeAtlas;

    /** Mantiene el modo local de RF-34: la consulta se vectoriza con el servicio local. */
    public HistorialService(
            HistorialRepository repositorio,
            EmbeddingsService embeddings,
            ConversacionMemoriaService memoria,
            HistorialProperties propiedades,
            Clock reloj,
            ZoneId zonaHoraria
    ) {
        this(repositorio, embeddings, memoria, propiedades, MemoriaProperties.porOmision(), reloj, zonaHoraria);
    }

    /** Toma el origen del vector de {@code wellmart.memoria.modo-vector} (RF-64). */
    @Autowired
    public HistorialService(
            HistorialRepository repositorio,
            EmbeddingsService embeddings,
            ConversacionMemoriaService memoria,
            HistorialProperties propiedades,
            MemoriaProperties memoriaProperties,
            Clock reloj,
            ZoneId zonaHoraria
    ) {
        this.repositorio = repositorio;
        this.embeddings = embeddings;
        this.memoria = memoria;
        this.propiedades = propiedades;
        this.reloj = reloj;
        this.zonaHoraria = zonaHoraria;
        this.vectoresDeAtlas = memoriaProperties.vectoresDeAtlas();
    }

    public PaginaConversaciones listar(long clienteId, OrdenHistorial orden, int pagina, int tamano) {
        if (clienteId <= 0) {
            return vacia(tamanoValido(tamano), false);
        }
        int tamanoSeguro = tamanoValido(tamano);
        OrdenHistorial ordenSeguro = orden == null ? OrdenHistorial.FECHA_DESC : orden;
        Instant ahora = Instant.now(reloj);
        PaginaCruda cruda = repositorio.listar(clienteId, ordenSeguro.ascendente(), Math.max(1, pagina), tamanoSeguro, ahora);
        int destino = paginaCorregida(pagina, cruda.total(), tamanoSeguro);
        if (destino != Math.max(1, pagina)) {
            cruda = repositorio.listar(clienteId, ordenSeguro.ascendente(), destino, tamanoSeguro, ahora);
        }
        return armar(cruda.filas(), destino, tamanoSeguro, cruda.total(), false);
    }

    /**
     * Busca por título. Si los vectores fallan, no cambia el tipo: deja el aviso y una página vacía.
     * En el modo {@code atlas-auto-embed} envía la consulta en NFC y Atlas calcula su vector.
     */
    public ResultadoBusqueda buscar(long clienteId, String consulta, TipoBusqueda tipo, int pagina, int tamano) {
        int tamanoSeguro = tamanoValido(tamano);
        if (clienteId <= 0 || consulta == null || consulta.isBlank()) {
            return new ResultadoBusqueda(listar(clienteId, OrdenHistorial.FECHA_DESC, pagina, tamanoSeguro), null);
        }
        TipoBusqueda modalidad = tipo == null ? TipoBusqueda.porOmision() : tipo;
        Instant ahora = Instant.now(reloj);
        String texto = consulta.trim();
        try {
            List<FilaHistorial> encontradas = vectoresDeAtlas && modalidad != TipoBusqueda.TEXTO
                    ? buscarConAtlas(clienteId, Normalizer.normalize(texto, Normalizer.Form.NFC), modalidad, ahora)
                    : buscarConVectorLocal(clienteId, texto, modalidad, ahora);
            List<FilaHistorial> admitidas = admitir(encontradas, modalidad);
            log.info("Búsqueda de historial: tipo={}, resultados={}.", modalidad.codigo(), admitidas.size());
            return new ResultadoBusqueda(paginar(admitidas, pagina, tamanoSeguro, true), null);
        } catch (ExcepcionEmbeddings ex) {
            log.warn("El historial no pudo usar vectores (tipo={}, codigo={}).", modalidad.codigo(), ex.codigo());
            return new ResultadoBusqueda(vacia(tamanoSeguro, true), Mensajes.texto("fuentes.errorVectores"));
        }
    }

    /** Texto, o semántica e híbrida con el vector local de la consulta (RF-34). */
    private List<FilaHistorial> buscarConVectorLocal(long clienteId, String texto, TipoBusqueda modalidad, Instant ahora) {
        return switch (modalidad) {
            case TEXTO -> repositorio.buscarTexto(clienteId, texto, propiedades.limiteBusqueda(), ahora);
            case SEMANTICA -> repositorio.buscarSemantica(
                    clienteId, embeddings.vectorizarPregunta(texto), propiedades.limiteBusqueda(), ahora);
            case HIBRIDA -> repositorio.buscarHibrida(
                    clienteId,
                    texto,
                    embeddings.vectorizarPregunta(texto),
                    propiedades.limiteBusqueda(),
                    propiedades.porBusquedaHibrida(),
                    propiedades.puntajeMinimo(),
                    ahora);
        };
    }

    /** Semántica e híbrida sobre {@code session_autoembed_index}: no se llama al servicio local de vectores. */
    private List<FilaHistorial> buscarConAtlas(long clienteId, String texto, TipoBusqueda modalidad, Instant ahora) {
        if (modalidad == TipoBusqueda.SEMANTICA) {
            return repositorio.buscarSemanticaTexto(clienteId, texto, propiedades.limiteBusqueda(), ahora);
        }
        return repositorio.buscarHibridaTexto(
                clienteId,
                texto,
                propiedades.limiteBusqueda(),
                propiedades.porBusquedaHibrida(),
                propiedades.puntajeMinimo(),
                ahora);
    }

    public java.util.Optional<LecturaConversacion> abrir(String conversacionId, long clienteId) {
        if (clienteId <= 0 || conversacionId == null || conversacionId.isBlank()) {
            return java.util.Optional.empty();
        }
        java.util.Optional<FilaHistorial> fila = repositorio.buscarVigente(conversacionId, clienteId, Instant.now(reloj));
        if (fila.isEmpty()) {
            return java.util.Optional.empty();
        }
        List<VistaTurno> turnos = memoria.listarTurnosDeConversacion(conversacionId, zonaHoraria);
        return java.util.Optional.of(new LecturaConversacion(
                resumir(fila.get()),
                turnos,
                rastros(conversacionId, turnos.size())
        ));
    }

    /**
     * Rastro de cada turno, en el mismo orden que los turnos guardados.
     * No exige cliente: una consulta general también deja rastro.
     */
    public List<VistaRastro> rastros(String conversacionId, int cantidadTurnos) {
        if (conversacionId == null || conversacionId.isBlank() || cantidadTurnos <= 0) {
            return List.of();
        }
        List<EventoRastro> eventos = repositorio.eventos(conversacionId, Instant.now(reloj));
        List<String> turnosDistintos = ConstructorRastro.turnosEnOrden(eventos);
        java.util.Map<String, List<EventoRastro>> porTurno = new java.util.LinkedHashMap<>();
        for (EventoRastro evento : eventos) {
            if (evento.turnId() == null || evento.turnId().isBlank()) {
                continue;
            }
            porTurno.computeIfAbsent(evento.turnId(), clave -> new ArrayList<>()).add(evento);
        }
        java.util.Map<String, VistaRastro> porId = new java.util.LinkedHashMap<>();
        for (String turnId : turnosDistintos) {
            porId.put(turnId, ConstructorRastro.desde(turnId, porTurno.getOrDefault(turnId, List.of())));
        }
        return ConstructorRastro.emparejar(cantidadTurnos, turnosDistintos, porId);
    }

    public int tamanoValido(int tamano) {
        for (int admitido : TAMANOS) {
            if (tamano == admitido) {
                return tamano;
            }
        }
        return propiedades.tamanoPorOmision();
    }

    List<FilaHistorial> admitir(List<FilaHistorial> filas, TipoBusqueda tipo) {
        double minimo = propiedades.puntajeMinimo();
        List<FilaHistorial> admitidas = new ArrayList<>();
        for (FilaHistorial fila : filas) {
            if (entra(fila, tipo, minimo)) {
                admitidas.add(fila);
            }
        }
        admitidas.sort(Comparator.comparingDouble((FilaHistorial fila) -> fila.puntaje() == null ? 0.0d : fila.puntaje()).reversed());
        int tope = propiedades.limiteBusqueda();
        if (admitidas.size() > tope) {
            return List.copyOf(admitidas.subList(0, tope));
        }
        return List.copyOf(admitidas);
    }

    private static boolean entra(FilaHistorial fila, TipoBusqueda tipo, double minimo) {
        return switch (tipo) {
            case TEXTO -> true;
            case SEMANTICA -> fila.puntajeSemantico() >= minimo;
            case HIBRIDA -> fila.coincidioPorTexto() || fila.puntajeSemantico() >= minimo;
        };
    }

    private PaginaConversaciones paginar(List<FilaHistorial> filas, int pagina, int tamano, boolean busqueda) {
        int destino = paginaCorregida(pagina, filas.size(), tamano);
        int desde = filas.isEmpty() ? 0 : (destino - 1) * tamano;
        int hasta = Math.min(filas.size(), desde + tamano);
        List<FilaHistorial> trozo = filas.isEmpty() ? List.of() : filas.subList(desde, hasta);
        return armar(trozo, destino, tamano, filas.size(), busqueda);
    }

    private PaginaConversaciones armar(List<FilaHistorial> filas, int pagina, int tamano, long total, boolean busqueda) {
        List<ResumenConversacion> resumenes = filas.stream().map(this::resumir).toList();
        int paginas = total == 0 ? 0 : (int) ((total + tamano - 1) / tamano);
        return new PaginaConversaciones(resumenes, Math.max(1, pagina), tamano, total, paginas, busqueda);
    }

    private ResumenConversacion resumir(FilaHistorial fila) {
        String titulo = fila.titulo() == null || fila.titulo().isBlank() ? Mensajes.texto("historial.sinTitulo") : fila.titulo().trim();
        String operador = fila.operador() == null || fila.operador().isBlank() ? "—" : fila.operador();
        return new ResumenConversacion(fila.id(), titulo, fila.creada(), operador);
    }

    private static int paginaCorregida(int pagina, long total, int tamano) {
        int pedida = Math.max(1, pagina);
        if (total <= 0) {
            return 1;
        }
        int ultima = (int) ((total + tamano - 1) / tamano);
        return Math.min(pedida, ultima);
    }

    private static PaginaConversaciones vacia(int tamano, boolean busqueda) {
        return new PaginaConversaciones(List.of(), 1, tamano, 0, 0, busqueda);
    }

    public record ResultadoBusqueda(PaginaConversaciones pagina, String avisoVectores) {
    }

    public record LecturaConversacion(
            ResumenConversacion resumen,
            List<VistaTurno> turnos,
            List<VistaRastro> rastros
    ) {
    }
}
