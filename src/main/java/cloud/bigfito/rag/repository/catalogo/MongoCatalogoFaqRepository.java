package cloud.bigfito.rag.repository.catalogo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.DocumentoFaq;
import cloud.bigfito.rag.model.catalogo.FilaFaq;
import cloud.bigfito.rag.model.catalogo.OrdenCatalogo;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.TextosFaq;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationOptions;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.BasicQuery;
import org.springframework.stereotype.Repository;

/**
 * Catálogo de FAQs sobre la colección {@code faq}.
 * El tamaño es {@code $strLenCP} de {@code content}. La proyección de inclusión deja fuera
 * {@code faq_embedding}. No hace falta otro índice: son 87 documentos por idioma, {@code metadata.faq_id} identifica
 * el identificador y el tamaño se calcula en la agregación.
 */
@Repository
public class MongoCatalogoFaqRepository implements CatalogoFaqRepository {

    static final String COLECCION = "faq";

    private static AggregationOptions opciones() {
        return AggregationOptions.builder()
                .collation(Collation.of(Mensajes.idioma().getLanguage()).numericOrdering(true)).build();
    }

    private static Document porIdioma() {
        return new Document("metadata.locale", Mensajes.idioma().getLanguage());
    }

    private final MongoTemplate mongoTemplate;

    public MongoCatalogoFaqRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public PaginaFaqs listar(OrdenCatalogo orden, DireccionCatalogo direccion, int pagina, int tamano) {
        long total = mongoTemplate.count(new BasicQuery(porIdioma()), COLECCION);
        if (total == 0) {
            return new PaginaFaqs(List.of(), 0, 1, tamano);
        }
        int paginas = (int) Math.ceil(total / (double) tamano);
        int efectiva = Math.min(Math.max(pagina, 1), paginas);
        int salto = (efectiva - 1) * tamano;
        List<FilaFaq> filas = deduplicar(agregar(etapasListado(orden, direccion, salto, tamano)).stream()
                .map(MongoCatalogoFaqRepository::mapearFila)
                .toList());
        return new PaginaFaqs(filas, total, efectiva, tamano);
    }

    @Override
    public Optional<DocumentoFaq> buscarPorId(String id) {
        List<Document> documentos = agregar(etapasDetalle(id));
        if (documentos.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(mapearDocumento(documentos.getFirst()));
    }

    @Override
    public List<FilaFaq> porIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return deduplicar(agregar(etapasPorIds(ids)).stream()
                .map(MongoCatalogoFaqRepository::mapearFila)
                .toList());
    }

    List<Document> etapasListado(OrdenCatalogo orden, DireccionCatalogo direccion, int salto, int limite) {
        return List.of(
                new Document("$match", porIdioma()),
                new Document("$project", proyeccionFila()),
                new Document("$sort", orden(orden, direccion)),
                new Document("$skip", salto),
                new Document("$limit", limite)
        );
    }

    List<Document> etapasDetalle(String id) {
        return List.of(
                new Document("$match", porIdioma().append("metadata.faq_id", id)),
                new Document("$limit", 1),
                new Document("$project", proyeccionDetalle())
        );
    }

    List<Document> etapasPorIds(Collection<String> ids) {
        return List.of(
                new Document("$match", porIdioma().append("metadata.faq_id", new Document("$in", List.copyOf(ids)))),
                new Document("$project", proyeccionFila())
        );
    }

    private List<Document> agregar(List<Document> etapas) {
        List<AggregationOperation> operaciones = etapas.stream()
                .<AggregationOperation>map(etapa -> contexto -> etapa)
                .toList();
        Aggregation agregacion = Aggregation.newAggregation(operaciones).withOptions(opciones());
        return mongoTemplate.aggregate(agregacion, COLECCION, Document.class).getMappedResults();
    }

    private static Document proyeccionFila() {
        return new Document("_id", "$metadata.faq_id")
                .append("pregunta", "$metadata.question")
                .append("ordenTitulo", tituloOrdenable())
                .append("ordenCategoria", claveCategoria())
                .append("ordenEstado", interruptor("$metadata.status", TextosFaq.estadosVisibles()))
                .append("categoria", "$metadata.category")
                .append("subcategoria", "$metadata.subcategory")
                .append("alcance", "$metadata.scope")
                .append("producto", "$metadata.product_name")
                .append("verificacion", "$metadata.last_verified")
                .append("tamano", tamano())
                .append("estado", "$metadata.status")
                .append("sensible", "$metadata.is_time_sensitive");
    }

    private static Document proyeccionDetalle() {
        return proyeccionFila()
                .append("respuesta", "$metadata.answer")
                .append("condiciones", "$metadata.conditions")
                .append("alternativas", "$metadata.alt_questions")
                .append("palabras", "$metadata.keywords")
                .append("fuentes", "$metadata.source_refs")
                .append("intencion", "$metadata.intent")
                .append("idioma", "$metadata.locale");
    }

    private static Document tituloOrdenable() {
        return new Document("$ltrim", new Document("input", "$metadata.question").append("chars", "¿¡"));
    }

    private static Document claveCategoria() {
        return new Document("$concat", List.of(
                interruptor("$metadata.category", TextosFaq.categorias()),
                " ",
                new Document("$ifNull", List.of("$metadata.subcategory", ""))
        ));
    }

    private static Document interruptor(String campo, Map<String, String> etiquetas) {
        List<Document> ramas = new ArrayList<>();
        for (Map.Entry<String, String> entrada : etiquetas.entrySet()) {
            ramas.add(new Document("case", new Document("$eq", List.of(campo, entrada.getKey())))
                    .append("then", entrada.getValue()));
        }
        return new Document("$switch", new Document("branches", ramas)
                .append("default", new Document("$ifNull", List.of(campo, ""))));
    }

    private static Document tamano() {
        return new Document("$strLenCP", new Document("$ifNull", List.of("$content", "")));
    }

    static Document orden(OrdenCatalogo criterio, DireccionCatalogo direccion) {
        int sentido = direccion == DireccionCatalogo.DESC ? -1 : 1;
        String campo = switch (criterio == null ? OrdenCatalogo.ID : criterio) {
            case TITULO -> "ordenTitulo";
            case CATEGORIA -> "ordenCategoria";
            case VERIFICACION -> "verificacion";
            case TAMANO -> "tamano";
            case ESTADO -> "ordenEstado";
            case ID, RELEVANCIA -> "_id";
        };
        Document sort = new Document(campo, sentido);
        if (!"_id".equals(campo)) {
            sort.append("_id", 1);
        }
        return sort;
    }

    private static List<FilaFaq> deduplicar(List<FilaFaq> filas) {
        LinkedHashMap<String, FilaFaq> unicos = new LinkedHashMap<>();
        for (FilaFaq fila : filas) {
            if (fila.id() != null) {
                unicos.putIfAbsent(fila.id(), fila);
            }
        }
        return List.copyOf(unicos.values());
    }

    private static FilaFaq mapearFila(Document doc) {
        return new FilaFaq(
                doc.getString("_id"),
                doc.getString("pregunta"),
                doc.getString("categoria"),
                doc.getString("subcategoria"),
                doc.getString("alcance"),
                doc.getString("producto"),
                doc.getString("verificacion"),
                numero(doc, "tamano"),
                doc.getString("estado"),
                doc.getBoolean("sensible")
        );
    }

    private static DocumentoFaq mapearDocumento(Document doc) {
        FilaFaq fila = mapearFila(doc);
        return new DocumentoFaq(
                fila.id(),
                fila.pregunta(),
                doc.getString("respuesta"),
                doc.getString("condiciones"),
                textos(doc, "alternativas"),
                textos(doc, "palabras"),
                textos(doc, "fuentes"),
                fila.categoria(),
                fila.subcategoria(),
                fila.alcance(),
                fila.producto(),
                doc.getString("intencion"),
                doc.getString("idioma"),
                fila.sensibleAlTiempo(),
                fila.verificacion(),
                fila.estado(),
                fila.tamano()
        );
    }

    private static List<String> textos(Document doc, String campo) {
        Object valor = doc.get(campo);
        if (!(valor instanceof List<?> lista)) {
            return List.of();
        }
        List<String> salida = new ArrayList<>();
        for (Object item : lista) {
            if (item != null && !item.toString().isBlank()) {
                salida.add(item.toString());
            }
        }
        return List.copyOf(salida);
    }

    private static int numero(Document doc, String campo) {
        Object valor = doc.get(campo);
        if (valor instanceof Number numero) {
            return numero.intValue();
        }
        return 0;
    }
}
