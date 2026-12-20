package cloud.bigfito.rag.service.catalogo;

import java.text.Collator;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.catalogo.CriteriosPolitica;
import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.DocumentoPolitica;
import cloud.bigfito.rag.model.catalogo.FilaPolitica;
import cloud.bigfito.rag.model.catalogo.IdentificadorPolitica;
import cloud.bigfito.rag.model.catalogo.LecturaFaq;
import cloud.bigfito.rag.model.catalogo.OrdenPolitica;
import cloud.bigfito.rag.model.catalogo.PaginaPoliticas;
import cloud.bigfito.rag.model.catalogo.TextosFaq;
import cloud.bigfito.rag.model.catalogo.TextosPolitica;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.repository.catalogo.MongoCatalogoPoliticaRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class CatalogoPoliticaService {

    public enum Fallo { DATOS, VECTORES }

    public record Resultado(PaginaPoliticas catalogo, List<Hit> busqueda, Fallo fallo) {
        public static Resultado catalogo(PaginaPoliticas pagina) { return new Resultado(pagina, null, null); }
        public static Resultado busqueda(List<Hit> filas) { return new Resultado(null, filas, null); }
        public static Resultado fallo(Fallo fallo) { return new Resultado(null, null, fallo); }
    }

    public record Hit(FilaPolitica ficha, int lugar, String fragmento, String origen, Integer seccion, String tituloSeccion) {}

    public sealed interface Lectura permits Lectura.Ok, Lectura.Invalido, Lectura.Ausente, Lectura.Fallo {
        record Ok(DocumentoPolitica documento) implements Lectura {}
        record Invalido() implements Lectura {}
        record Ausente() implements Lectura {}
        record Fallo() implements Lectura {}
    }

    private static final Logger log = LoggerFactory.getLogger(CatalogoPoliticaService.class);
    private static final ZoneId MEXICO = ZoneId.of("America/Mexico_City");
    private final MongoCatalogoPoliticaRepository repositorio;
    private final BusquedaConocimientoService busqueda;

    public CatalogoPoliticaService(MongoCatalogoPoliticaRepository repositorio, BusquedaConocimientoService busqueda) {
        this.repositorio = repositorio;
        this.busqueda = busqueda;
    }

    public Resultado consultar(CriteriosPolitica criterios) {
        if (!criterios.buscando()) {
            try {
                OrdenPolitica orden = criterios.orden() == OrdenPolitica.RELEVANCIA ? OrdenPolitica.ID : criterios.orden();
                return Resultado.catalogo(repositorio.listar(orden, criterios.direccion(), criterios.pagina(), criterios.tamano(), LocalDate.now(MEXICO)));
            } catch (DataAccessException ex) {
                log.error("Fallo al listar políticas: {}", ex.getClass().getSimpleName());
                return Resultado.fallo(Fallo.DATOS);
            }
        }
        try {
            List<ResultadoFuente> hits = busqueda.buscarPoliticasCatalogo(criterios.consulta(), criterios.tipo());
            return Resultado.busqueda(ordenar(combinar(hits, criterios), criterios));
        } catch (ExcepcionEmbeddings ex) {
            log.warn("El catálogo de políticas no pudo usar vectores (tipo={}).", criterios.tipo().codigo());
            return Resultado.fallo(Fallo.VECTORES);
        } catch (DataAccessException ex) {
            log.error("Fallo al buscar políticas: {}", ex.getClass().getSimpleName());
            return Resultado.fallo(Fallo.DATOS);
        }
    }

    public Lectura leer(String id) {
        if (!IdentificadorPolitica.esValido(id)) {
            return new Lectura.Invalido();
        }
        try {
            Optional<DocumentoPolitica> documento = repositorio.buscarPorId(id);
            if (documento.isEmpty()) {
                return new Lectura.Ausente();
            }
            DocumentoPolitica doc = documento.get();
            String motivo = TextosPolitica.motivoNoVigente(doc.ficha().estado());
            if (motivo == null && !vigentePorFechas(doc.ficha())) {
                motivo = TextosPolitica.motivoFechas();
            }
            if (motivo == null) {
                return new Lectura.Ok(doc);
            }
            return new Lectura.Ok(new DocumentoPolitica(
                    doc.ficha(), doc.secciones(), doc.politicasRelacionadas(), doc.faqsRelacionadas(),
                    doc.mercado(), doc.idioma(), doc.origenCompra(), doc.tipoCliente(), doc.categoriaProducto(),
                    doc.sustituye(), doc.responsable(), doc.escalamiento(), doc.sensible(), motivo
            ));
        } catch (DataAccessException ex) {
            log.error("Fallo al leer la política: {}", ex.getClass().getSimpleName());
            return new Lectura.Fallo();
        }
    }

    private boolean vigentePorFechas(FilaPolitica ficha) {
        return busqueda.esFuenteVigente(new cloud.bigfito.rag.model.busqueda.ResultadoFuente(
                1, 0, ficha.id(), cloud.bigfito.rag.model.busqueda.ColeccionConocimiento.POLICY, ficha.id(), null,
                ficha.nombre(), null, "", null, "", "policy", ficha.categoria(), ficha.version(), null, null,
                ficha.verificacion(), ficha.desde(), ficha.hasta(), ficha.estado(), 1, false, null
        ), LocalDate.now(MEXICO));
    }

    private List<Hit> combinar(List<ResultadoFuente> hits, CriteriosPolitica criterios) {
        List<String> ids = hits.stream().map(ResultadoFuente::documentoId).distinct().toList();
        Map<String, FilaPolitica> fichas = new LinkedHashMap<>();
        for (FilaPolitica fila : repositorio.porIds(ids)) {
            fichas.putIfAbsent(fila.id(), fila);
        }
        List<Hit> filas = new ArrayList<>();
        for (ResultadoFuente fuente : hits) {
            FilaPolitica ficha = fichas.get(fuente.documentoId());
            String origen = criterios.tipo() == cloud.bigfito.rag.model.busqueda.TipoBusqueda.HIBRIDA
                    ? TextosFaq.origenHibrido(fuente.origen()) : null;
            filas.add(new Hit(ficha, fuente.posicion(), fuente.fragmento(), origen, fuente.numeroSeccion(), fuente.tituloSeccion()));
        }
        return filas;
    }

    List<Hit> ordenar(List<Hit> filas, CriteriosPolitica criterios) {
        if (criterios.orden() == OrdenPolitica.RELEVANCIA) {
            return List.copyOf(filas);
        }
        Collator collator = Collator.getInstance(Mensajes.idioma());
        List<Hit> copia = new ArrayList<>(filas);
        copia.sort(Comparator.comparing((Hit hit) -> clave(hit, criterios), (a, b) -> comparar(a, b, criterios, collator))
                .thenComparing(hit -> hit.ficha() == null ? "" : hit.ficha().id()));
        return List.copyOf(copia);
    }

    private static String clave(Hit hit, CriteriosPolitica criterios) {
        FilaPolitica ficha = hit.ficha();
        if (ficha == null) {
            return "";
        }
        return switch (criterios.orden()) {
            case TITULO -> ficha.nombre() == null ? "" : ficha.nombre();
            case CATEGORIA -> TextosPolitica.categoria(ficha.categoria(), ficha.subcategoria());
            case TIPO -> TextosPolitica.tipo(ficha.tipo());
            case VERSION -> ficha.version() == null ? "" : String.valueOf(ficha.version());
            case DESDE -> ficha.desde() == null ? "" : ficha.desde();
            case HASTA -> ficha.hasta() == null ? "" : ficha.hasta();
            case VERIFICACION -> ficha.verificacion() == null ? "" : ficha.verificacion();
            case SECCIONES -> String.valueOf(ficha.secciones());
            case TAMANO -> String.valueOf(ficha.tamano());
            case ESTADO -> TextosPolitica.etiquetaVigencia(ficha.estado(), ficha.desde(), ficha.hasta(), LocalDate.now(MEXICO));
            case ID, RELEVANCIA -> ficha.id();
        };
    }

    private static int comparar(String a, String b, CriteriosPolitica criterios, Collator collator) {
        boolean vacioA = a == null || a.isBlank();
        boolean vacioB = b == null || b.isBlank();
        if (criterios.orden() == OrdenPolitica.HASTA && (vacioA || vacioB)) {
            if (vacioA && vacioB) {
                return 0;
            }
            return vacioA ? 1 : -1;
        }
        int resultado = criterios.orden() == OrdenPolitica.TAMANO || criterios.orden() == OrdenPolitica.SECCIONES
                || criterios.orden() == OrdenPolitica.VERSION
                ? Integer.compare(numero(a), numero(b)) : collator.compare(a, b);
        return criterios.direccion() == DireccionCatalogo.DESC ? -resultado : resultado;
    }

    private static int numero(String valor) {
        try {
            return Integer.parseInt(valor);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
