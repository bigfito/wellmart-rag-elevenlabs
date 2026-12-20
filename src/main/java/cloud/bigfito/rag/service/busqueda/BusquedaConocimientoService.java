package cloud.bigfito.rag.service.busqueda;

import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.config.busqueda.BusquedaProperties.ModoVector;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.catalogo.CriteriosCatalogo;
import cloud.bigfito.rag.model.busqueda.FiltrosBusqueda;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.repository.busqueda.ConocimientoBusquedaRepository;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Servicio de búsqueda de conocimiento sobre {@code faq} y {@code policy} (RF-05, RF-23 y RF-43).
 * <p>
 * Garantiza que:
 * <ul>
 *   <li>la búsqueda de texto nunca calcula vectores;</li>
 *   <li>solo se devuelven documentos con estado vigente;</li>
 *   <li>las secciones de política con {@code effective_date} o {@code expiration_date} fuera
 *       del día actual en la Ciudad de México quedan descartadas antes de llegar al modelo o a la pantalla.</li>
 * </ul>
 */
@Service
public class BusquedaConocimientoService {

    private static final int MARGEN_FILTRO_FECHAS = 5;
    public static final int CANDIDATOS_POLITICA = 300;
    public static final int POLITICAS_CATALOGO = 50;
    private static final Logger log = LoggerFactory.getLogger(BusquedaConocimientoService.class);

    private final ConocimientoBusquedaRepository repository;
    private final EmbeddingsService embeddingsService;
    private final BusquedaProperties properties;
    private final Clock clock;

    public BusquedaConocimientoService(
            ConocimientoBusquedaRepository repository,
            EmbeddingsService embeddingsService,
            BusquedaProperties properties,
            Clock clock
    ) {
        this.repository = repository;
        this.embeddingsService = embeddingsService;
        this.properties = properties;
        this.clock = clock;
    }

    public ResultadosBusqueda buscar(String consulta, TipoBusqueda tipo) {
        return buscar(consulta, tipo, FiltrosBusqueda.VACIO, properties.limitePorOmision());
    }

    public ResultadosBusqueda buscar(String consulta, TipoBusqueda tipo, int limite) {
        return buscar(consulta, tipo, FiltrosBusqueda.VACIO, limite);
    }

    public ResultadosBusqueda buscar(
            String consulta,
            TipoBusqueda tipo,
            FiltrosBusqueda filtros,
            int limite
    ) {
        if (consulta == null || consulta.isBlank()) {
            throw new IllegalArgumentException("La consulta de búsqueda no puede estar vacía.");
        }

        TipoBusqueda modalidad = tipo != null ? tipo : TipoBusqueda.porOmision();
        FiltrosBusqueda filtrosSeguros = filtros != null ? filtros : FiltrosBusqueda.VACIO;
        int limiteEfectivo = normalizarLimite(limite);
        int limitePoliticasMongo = calcularLimitePoliticasConMargen(modalidad, limiteEfectivo);

        ConsultaPreparada preparada = prepararConsulta(consulta, modalidad, filtrosSeguros, properties.porBusquedaHibrida());
        List<ResultadoFuente> faqsCrudas = preparada.ejecutar(ColeccionConocimiento.FAQ, limiteEfectivo);
        List<ResultadoFuente> politicasCrudas = preparada.ejecutar(ColeccionConocimiento.POLICY, limitePoliticasMongo);

        LocalDate hoyCiudadDeMexico = LocalDate.now(clock);
        List<ResultadoFuente> faqsVigentes = filtrarYRenumerar(faqsCrudas, hoyCiudadDeMexico, limiteEfectivo);
        List<ResultadoFuente> politicasVigentes = filtrarYRenumerar(politicasCrudas, hoyCiudadDeMexico, limiteEfectivo);

        log.info("Búsqueda {} completada: {} FAQs y {} secciones de política vigentes.",
                modalidad.codigo(), faqsVigentes.size(), politicasVigentes.size());

        return new ResultadosBusqueda(consulta, modalidad, faqsVigentes, politicasVigentes);
    }

    /**
     * Recupera solo FAQs vigentes para el catálogo (RF-59).
     * Reutiliza la misma recuperación y no consulta políticas ni el modelo de lenguaje.
     */
    public List<ResultadoFuente> buscarFaqs(String consulta, TipoBusqueda tipo, int limite) {
        String texto = CriteriosCatalogo.normalizarConsulta(consulta);
        if (texto.isEmpty()) {
            throw new IllegalArgumentException("La consulta de búsqueda no puede estar vacía.");
        }
        TipoBusqueda modalidad = tipo != null ? tipo : TipoBusqueda.porOmision();
        int limiteEfectivo = normalizarLimite(limite);
        List<ResultadoFuente> faqsCrudas = prepararConsulta(
                texto, modalidad, FiltrosBusqueda.VACIO, properties.porBusquedaHibrida()
        ).ejecutar(ColeccionConocimiento.FAQ, limiteEfectivo);
        List<ResultadoFuente> faqsVigentes = filtrarYRenumerar(faqsCrudas, LocalDate.now(clock), limiteEfectivo);
        log.info("Búsqueda de FAQs {} completada: {} vigentes.", modalidad.codigo(), faqsVigentes.size());
        return faqsVigentes;
    }

    /**
     * Secciones de política para el catálogo (RF-61). Pide bastantes secciones, filtra vigencia
     * y se queda con la mejor de cada política, hasta 50. No altera los límites del chat ni de FAQs.
     */
    public List<ResultadoFuente> buscarPoliticasCatalogo(String consulta, TipoBusqueda tipo) {
        String texto = CriteriosCatalogo.normalizarConsulta(consulta);
        if (texto.isEmpty()) {
            throw new IllegalArgumentException("La consulta de búsqueda no puede estar vacía.");
        }
        TipoBusqueda modalidad = tipo != null ? tipo : TipoBusqueda.porOmision();
        List<ResultadoFuente> crudas = prepararConsulta(
                texto, modalidad, FiltrosBusqueda.VACIO, CANDIDATOS_POLITICA
        ).ejecutar(ColeccionConocimiento.POLICY, CANDIDATOS_POLITICA);
        LocalDate hoy = LocalDate.now(clock);
        java.util.LinkedHashMap<String, ResultadoFuente> mejores = new java.util.LinkedHashMap<>();
        for (ResultadoFuente item : crudas) {
            if (mismoIdioma(item) && esFuenteVigente(item, hoy)) {
                mejores.putIfAbsent(item.documentoId(), item);
            }
        }
        List<ResultadoFuente> politicas = new ArrayList<>();
        int posicion = 1;
        for (ResultadoFuente item : mejores.values()) {
            if (politicas.size() >= POLITICAS_CATALOGO) {
                break;
            }
            politicas.add(item.conPosicion(posicion++));
        }
        log.info("Búsqueda de políticas {} completada: {} distintas.", modalidad.codigo(), politicas.size());
        return List.copyOf(politicas);
    }

    /** Lee una sección de política por su {@code _id} y la devuelve solo si está vigente hoy (RF-21). */
    public Optional<ResultadoFuente> politicaVigente(String id) {
        return repository.buscarPoliticaPorId(id)
                .filter(BusquedaConocimientoService::mismoIdioma)
                .filter(fuente -> esFuenteVigente(fuente, LocalDate.now(clock)));
    }

    /**
     * Comprueba si una fuente está vigente tanto por su estado documental como por sus fechas
     * opcionales {@code effective_date} y {@code expiration_date} frente al día en Ciudad de México (RF-43).
     */
    public boolean esFuenteVigente(ResultadoFuente fuente, LocalDate fechaReferencia) {
        if (fuente == null || fechaReferencia == null) {
            return false;
        }
        String estadoEsperado = fuente.coleccion().estadoVigente();
        if (!estadoEsperado.equals(fuente.estado())) {
            return false;
        }
        if (fuente.coleccion() == ColeccionConocimiento.POLICY) {
            return estaDentroDeVigenciaPorFechas(fuente.id(), fuente.vigenteDesde(), fuente.vigenteHasta(), fechaReferencia);
        }
        return true;
    }

    static boolean estaDentroDeVigenciaPorFechas(
            String idDocumento,
            String vigenteDesde,
            String vigenteHasta,
            LocalDate hoy
    ) {
        if (vigenteDesde != null && !vigenteDesde.isBlank()) {
            try {
                LocalDate desde = LocalDate.parse(vigenteDesde.trim());
                if (hoy.isBefore(desde)) {
                    return false;
                }
            } catch (DateTimeParseException ex) {
                log.warn("Fecha effective_date inválida ('{}') en {}: se descarta por seguridad.", vigenteDesde, idDocumento);
                return false;
            }
        }
        if (vigenteHasta != null && !vigenteHasta.isBlank()) {
            try {
                LocalDate hasta = LocalDate.parse(vigenteHasta.trim());
                if (hoy.isAfter(hasta)) {
                    return false;
                }
            } catch (DateTimeParseException ex) {
                log.warn("Fecha expiration_date inválida ('{}') en {}: se descarta por seguridad.", vigenteHasta, idDocumento);
                return false;
            }
        }
        return true;
    }

    @FunctionalInterface
    private interface ConsultaPreparada {
        List<ResultadoFuente> ejecutar(ColeccionConocimiento coleccion, int limite);
    }

    /** Reutiliza la misma consulta en ambas colecciones. Solo RF-34 calcula un vector local. */
    private ConsultaPreparada prepararConsulta(
            String consulta, TipoBusqueda modalidad, FiltrosBusqueda filtros, int porRama
    ) {
        if (modalidad == TipoBusqueda.TEXTO) {
            return (coleccion, limite) -> repository.buscarPorTexto(coleccion, consulta, filtros, limite);
        }
        if (properties.modoVector() == ModoVector.ATLAS_AUTO_EMBED) {
            String texto = Normalizer.normalize(consulta, Normalizer.Form.NFC);
            if (modalidad == TipoBusqueda.SEMANTICA) {
                return (coleccion, limite) -> repository.buscarSemanticaTexto(coleccion, texto, filtros, limite);
            }
            return (coleccion, limite) -> repository.buscarHibridaTexto(coleccion, texto, filtros, limite, porRama);
        }
        List<Double> vector = embeddingsService.vectorizarPregunta(consulta);
        if (modalidad == TipoBusqueda.SEMANTICA) {
            return (coleccion, limite) -> repository.buscarSemantica(coleccion, vector, filtros, limite);
        }
        if (porRama == properties.porBusquedaHibrida()) {
            return (coleccion, limite) -> repository.buscarHibrida(coleccion, consulta, vector, filtros, limite);
        }
        return (coleccion, limite) -> repository.buscarHibrida(coleccion, consulta, vector, filtros, limite, porRama);
    }

    private static boolean mismoIdioma(ResultadoFuente fuente) {
        return fuente != null && Mensajes.idioma().getLanguage().equals(fuente.idioma());
    }

    private List<ResultadoFuente> filtrarYRenumerar(
            List<ResultadoFuente> crudos,
            LocalDate hoy,
            int limiteEfectivo
    ) {
        List<ResultadoFuente> vigentes = new ArrayList<>(Math.min(crudos.size(), limiteEfectivo));
        int posicion = 1;
        for (ResultadoFuente item : crudos) {
            if (mismoIdioma(item) && esFuenteVigente(item, hoy)) {
                vigentes.add(item.conPosicion(posicion++));
                if (vigentes.size() >= limiteEfectivo) {
                    break;
                }
            } else {
                log.debug("Fuente {} descartada en comprobación de vigencia (estado={}, desde={}, hasta={}, hoy={}).",
                        item.id(), item.estado(), item.vigenteDesde(), item.vigenteHasta(), hoy);
            }
        }
        return List.copyOf(vigentes);
    }

    private int normalizarLimite(int limiteSolicitado) {
        int base = limiteSolicitado <= 0 ? properties.limitePorOmision() : limiteSolicitado;
        return Math.min(base, properties.limiteMaximo());
    }

    private int calcularLimitePoliticasConMargen(TipoBusqueda modalidad, int limiteEfectivo) {
        int conMargen = Math.min(properties.limiteMaximo(), limiteEfectivo + MARGEN_FILTRO_FECHAS);
        if (modalidad == TipoBusqueda.HIBRIDA) {
            return Math.max(limiteEfectivo, Math.min(conMargen, properties.porBusquedaHibrida()));
        }
        if (modalidad == TipoBusqueda.SEMANTICA) {
            return Math.max(limiteEfectivo, Math.min(conMargen, properties.candidatosVector()));
        }
        return conMargen;
    }
}
