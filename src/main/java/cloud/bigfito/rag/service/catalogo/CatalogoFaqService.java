package cloud.bigfito.rag.service.catalogo;

import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.catalogo.CriteriosCatalogo;
import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.FilaBusqueda;
import cloud.bigfito.rag.model.catalogo.FilaFaq;
import cloud.bigfito.rag.model.catalogo.IdentificadorFaq;
import cloud.bigfito.rag.model.catalogo.LecturaFaq;
import cloud.bigfito.rag.model.catalogo.OrdenCatalogo;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.model.catalogo.TextosFaq;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.repository.catalogo.CatalogoFaqRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/** Catálogo de FAQs (RF-59 y RF-60). La búsqueda reutiliza la recuperación real y no llama a Claude. */
@Service
public class CatalogoFaqService {

    public static final int LIMITE_BUSQUEDA = 50;

    private static final Logger log = LoggerFactory.getLogger(CatalogoFaqService.class);

    private final CatalogoFaqRepository repositorio;
    private final BusquedaConocimientoService busqueda;

    public CatalogoFaqService(CatalogoFaqRepository repositorio, BusquedaConocimientoService busqueda) {
        this.repositorio = repositorio;
        this.busqueda = busqueda;
    }

    public ResultadoCatalogo consultar(CriteriosCatalogo criterios) {
        if (!criterios.buscando()) {
            return listar(criterios);
        }
        try {
            List<ResultadoFuente> hits = busqueda.buscarFaqs(criterios.consulta(), criterios.tipo(), LIMITE_BUSQUEDA);
            List<FilaBusqueda> filas = ordenar(combinar(hits, criterios.tipo()), criterios);
            log.info("Catálogo de FAQs en búsqueda {}: {} resultados.", criterios.tipo().codigo(), filas.size());
            return ResultadoCatalogo.busqueda(filas);
        } catch (ExcepcionEmbeddings ex) {
            log.warn("El catálogo de FAQs no pudo usar vectores (tipo={}, codigo={}).",
                    criterios.tipo().codigo(), ex.codigo());
            return ResultadoCatalogo.fallo(ResultadoCatalogo.Fallo.VECTORES);
        } catch (DataAccessException ex) {
            log.error("Fallo al buscar FAQs: {}", ex.getClass().getSimpleName());
            return ResultadoCatalogo.fallo(ResultadoCatalogo.Fallo.DATOS);
        }
    }

    public LecturaFaq leer(String id) {
        if (!IdentificadorFaq.esValido(id)) {
            return new LecturaFaq.Invalido();
        }
        try {
            return repositorio.buscarPorId(id)
                    .<LecturaFaq>map(LecturaFaq.Ok::new)
                    .orElseGet(LecturaFaq.Ausente::new);
        } catch (DataAccessException ex) {
            log.error("Fallo al leer la FAQ: {}", ex.getClass().getSimpleName());
            return new LecturaFaq.Fallo();
        }
    }

    private ResultadoCatalogo listar(CriteriosCatalogo criterios) {
        try {
            OrdenCatalogo orden = criterios.orden() == OrdenCatalogo.RELEVANCIA
                    ? OrdenCatalogo.ID
                    : criterios.orden();
            PaginaFaqs pagina = repositorio.listar(orden, criterios.direccion(), criterios.pagina(), criterios.tamano());
            log.info("Catálogo de FAQs listado: página {}, {} de {}.",
                    pagina.pagina(), pagina.filas().size(), pagina.total());
            return ResultadoCatalogo.catalogo(pagina);
        } catch (DataAccessException ex) {
            log.error("Fallo al listar FAQs: {}", ex.getClass().getSimpleName());
            return ResultadoCatalogo.fallo(ResultadoCatalogo.Fallo.DATOS);
        }
    }

    private List<FilaBusqueda> combinar(List<ResultadoFuente> hits, TipoBusqueda tipo) {
        LinkedHashMap<String, ResultadoFuente> unicos = new LinkedHashMap<>();
        for (ResultadoFuente fuente : hits) {
            if (fuente.id() != null) {
                unicos.putIfAbsent(fuente.id(), fuente);
            }
        }
        Map<String, FilaFaq> fichas = new LinkedHashMap<>();
        for (FilaFaq fila : repositorio.porIds(unicos.keySet())) {
            fichas.putIfAbsent(fila.id(), fila);
        }
        List<FilaBusqueda> filas = new ArrayList<>(unicos.size());
        for (ResultadoFuente fuente : unicos.values()) {
            FilaFaq ficha = fichas.getOrDefault(fuente.id(), sintetizar(fuente));
            String origen = tipo == TipoBusqueda.HIBRIDA ? TextosFaq.origenHibrido(fuente.origen()) : null;
            filas.add(new FilaBusqueda(ficha, fuente.posicion(), TextosFaq.texto(fuente.fragmento()), origen));
        }
        return filas;
    }

    private static FilaFaq sintetizar(ResultadoFuente fuente) {
        String contenido = fuente.contenidoCompleto() == null ? "" : fuente.contenidoCompleto();
        return new FilaFaq(
                fuente.id(),
                fuente.titulo(),
                fuente.categoria(),
                null,
                null,
                null,
                fuente.ultimaVerificacion(),
                contenido.codePointCount(0, contenido.length()),
                fuente.estado(),
                null
        );
    }

    List<FilaBusqueda> ordenar(List<FilaBusqueda> filas, CriteriosCatalogo criterios) {
        if (criterios.orden() == OrdenCatalogo.RELEVANCIA) {
            return List.copyOf(filas);
        }
        Collator collator = Collator.getInstance(Mensajes.idioma());
        List<FilaBusqueda> ordenadas = new ArrayList<>(filas);
        ordenadas.sort((a, b) -> comparar(a, b, criterios, collator));
        return List.copyOf(ordenadas);
    }

    private static int comparar(FilaBusqueda a, FilaBusqueda b, CriteriosCatalogo criterios, Collator collator) {
        int primario = criterios.orden() == OrdenCatalogo.TAMANO
                ? compararNumero(a.ficha().tamano(), b.ficha().tamano(), criterios.direccion())
                : compararTexto(valor(a, criterios.orden()), valor(b, criterios.orden()), criterios.direccion(), collator);
        if (primario != 0) {
            return primario;
        }
        return a.ficha().id().compareTo(b.ficha().id());
    }

    private static int compararNumero(int a, int b, DireccionCatalogo direccion) {
        int resultado = Integer.compare(a, b);
        return direccion == DireccionCatalogo.DESC ? -resultado : resultado;
    }

    private static int compararTexto(String a, String b, DireccionCatalogo direccion, Collator collator) {
        boolean vacioA = a == null || a.isBlank();
        boolean vacioB = b == null || b.isBlank();
        if (vacioA || vacioB) {
            if (vacioA && vacioB) {
                return 0;
            }
            return vacioA ? 1 : -1;
        }
        int resultado = collator.compare(a, b);
        return direccion == DireccionCatalogo.DESC ? -resultado : resultado;
    }

    private static String valor(FilaBusqueda fila, OrdenCatalogo orden) {
        FilaFaq ficha = fila.ficha();
        return switch (orden) {
            case TITULO -> TextosFaq.claveTitulo(ficha.pregunta());
            case CATEGORIA -> TextosFaq.claveCategoria(ficha.categoria(), ficha.subcategoria());
            case VERIFICACION -> ficha.verificacion();
            case ESTADO -> TextosFaq.estado(ficha.estado()).texto();
            case ID, RELEVANCIA, TAMANO -> ficha.id();
        };
    }
}
