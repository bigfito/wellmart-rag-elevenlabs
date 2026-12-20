package cloud.bigfito.rag.repository.catalogo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.DocumentoPolitica;
import cloud.bigfito.rag.model.catalogo.FilaPolitica;
import cloud.bigfito.rag.model.catalogo.OrdenPolitica;
import cloud.bigfito.rag.model.catalogo.PaginaPoliticas;
import cloud.bigfito.rag.model.catalogo.SeccionPolitica;
import cloud.bigfito.rag.model.catalogo.TextosPolitica;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationOptions;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.stereotype.Repository;

/** Catálogo de políticas agrupadas por {@code metadata.policy_id}, sin vectores. */
@Repository
public class MongoCatalogoPoliticaRepository {

    static final String COLECCION = "policy";
    private static AggregationOptions opciones() {
        return AggregationOptions.builder()
                .collation(Collation.of(Mensajes.idioma().getLanguage()).numericOrdering(true)).build();
    }

    private static Document porIdioma() {
        return new Document("metadata.locale", Mensajes.idioma().getLanguage());
    }

    private final MongoTemplate mongoTemplate;

    public MongoCatalogoPoliticaRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public PaginaPoliticas listar(OrdenPolitica orden, DireccionCatalogo direccion, int pagina, int tamano, java.time.LocalDate hoy) {
        List<Document> conteo = agregar(List.of(new Document("$match", porIdioma()),
                new Document("$group", new Document("_id", "$metadata.policy_id")),
                new Document("$count", "n")));
        long total = conteo.isEmpty() ? 0 : numero(conteo.getFirst(), "n");
        if (total == 0) {
            return new PaginaPoliticas(List.of(), 0, 1, tamano);
        }
        int paginas = (int) Math.ceil(total / (double) tamano);
        int efectiva = Math.min(Math.max(pagina, 1), paginas);
        List<FilaPolitica> filas = agregar(etapasListado(orden, direccion, (efectiva - 1) * tamano, tamano, hoy)).stream()
                .map(MongoCatalogoPoliticaRepository::mapearFila)
                .toList();
        return new PaginaPoliticas(filas, total, efectiva, tamano);
    }

    public Optional<DocumentoPolitica> buscarPorId(String id) {
        List<Document> secciones = agregar(List.of(
                new Document("$match", porIdioma().append("metadata.policy_id", id)),
                new Document("$sort", new Document("metadata.section_number", 1).append("_id", 1)),
                new Document("$project", proyeccionSeccion())
        ));
        if (secciones.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(mapearDocumento(secciones));
    }

    public List<FilaPolitica> porIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        String hoy = java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).toString();
        Document filtro = porIdioma().append("metadata.policy_id", new Document("$in", List.copyOf(ids)));
        return agregar(etapasGrupo(hoy, filtro)).stream().map(MongoCatalogoPoliticaRepository::mapearFila).toList();
    }

    List<Document> etapasListado(OrdenPolitica orden, DireccionCatalogo direccion, int salto, int limite, java.time.LocalDate hoy) {
        List<Document> etapas = new ArrayList<>(etapasGrupo(hoy.toString(), porIdioma()));
        etapas.add(new Document("$sort", orden(orden, direccion)));
        etapas.add(new Document("$skip", salto));
        etapas.add(new Document("$limit", limite));
        return etapas;
    }

    private List<Document> etapasGrupo(String hoy, Document filtro) {
        return List.of(new Document("$match", filtro),
                new Document("$group", grupo()), new Document("$set", etiquetas(hoy)));
    }

    private static Document grupo() {
        return new Document("_id", "$metadata.policy_id")
                .append("nombre", new Document("$first", "$metadata.policy_name"))
                .append("categoria", new Document("$first", "$metadata.category"))
                .append("subcategoria", new Document("$first", "$metadata.subcategory"))
                .append("tipo", new Document("$first", "$metadata.policy_type"))
                .append("autoridad", new Document("$max", "$metadata.authority_level"))
                .append("canal", new Document("$first", "$metadata.channel"))
                .append("desde", new Document("$min", "$metadata.effective_date"))
                .append("hasta", new Document("$max", "$metadata.expiration_date"))
                .append("verificacion", new Document("$max", "$metadata.last_verified"))
                .append("estado", new Document("$first", "$metadata.status"))
                .append("version", new Document("$max", "$metadata.version"))
                .append("secciones", new Document("$sum", 1))
                .append("tamano", new Document("$sum", new Document("$strLenCP", new Document("$ifNull", List.of("$content", "")))));
    }

    private static Document etiquetas(String hoy) {
        Document sinDesde = new Document("$in", List.of(new Document("$ifNull", List.of("$desde", "")), List.of("")));
        Document sinHasta = new Document("$in", List.of(new Document("$ifNull", List.of("$hasta", "")), List.of("")));
        Document vigente = new Document("$and", List.of(
                new Document("$eq", List.of("$estado", "active")),
                new Document("$or", List.of(sinDesde, new Document("$lte", List.of("$desde", hoy)))),
                new Document("$or", List.of(sinHasta, new Document("$gte", List.of("$hasta", hoy))))));
        Document ordenEstado = new Document("$cond", List.of(vigente, Mensajes.texto("vigencia.activo"),
                new Document("$cond", List.of(new Document("$eq", List.of("$estado", "active")), Mensajes.texto("vigencia.noVigente"),
                        interruptor("$estado", TextosPolitica.estados())))));
        return new Document("ordenCategoria", new Document("$concat", List.of(
                        interruptor("$categoria", TextosPolitica.categorias()), " ",
                        new Document("$ifNull", List.of("$subcategoria", "")))))
                .append("ordenTipo", interruptor("$tipo", TextosPolitica.tipos()))
                .append("ordenEstado", ordenEstado)
                .append("finAusente", new Document("$cond", List.of(sinHasta, 1, 0)));
    }

    static Document orden(OrdenPolitica criterio, DireccionCatalogo direccion) {
        int sentido = direccion == DireccionCatalogo.DESC ? -1 : 1;
        OrdenPolitica orden = criterio == null ? OrdenPolitica.ID : criterio;
        if (orden == OrdenPolitica.HASTA) {
            return new Document("finAusente", 1).append("hasta", sentido).append("_id", 1);
        }
        String campo = switch (orden) {
            case TITULO -> "nombre";
            case CATEGORIA -> "ordenCategoria";
            case TIPO -> "ordenTipo";
            case VERSION -> "version";
            case DESDE -> "desde";
            case VERIFICACION -> "verificacion";
            case SECCIONES -> "secciones";
            case TAMANO -> "tamano";
            case ESTADO -> "ordenEstado";
            case ID, RELEVANCIA, HASTA -> "_id";
        };
        Document sort = new Document(campo, sentido);
        if (!"_id".equals(campo)) {
            sort.append("_id", 1);
        }
        return sort;
    }

    private static Document interruptor(String campo, Map<String, String> etiquetas) {
        List<Document> ramas = new ArrayList<>();
        for (Map.Entry<String, String> entrada : etiquetas.entrySet()) {
            ramas.add(new Document("case", new Document("$eq", List.of(campo, entrada.getKey()))).append("then", entrada.getValue()));
        }
        return new Document("$switch", new Document("branches", ramas).append("default", new Document("$ifNull", List.of(campo, ""))));
    }

    private static Document proyeccionSeccion() {
        return new Document("content", 1)
                .append("tamano", new Document("$strLenCP", new Document("$ifNull", List.of("$content", ""))))
                .append("metadata", 1);
    }

    private List<Document> agregar(List<Document> etapas) {
        List<AggregationOperation> operaciones = etapas.stream().<AggregationOperation>map(etapa -> contexto -> etapa).toList();
        return mongoTemplate.aggregate(Aggregation.newAggregation(operaciones).withOptions(opciones()), COLECCION, Document.class)
                .getMappedResults();
    }

    private static FilaPolitica mapearFila(Document doc) {
        return new FilaPolitica(
                doc.getString("_id"), doc.getString("nombre"), doc.getString("categoria"), doc.getString("subcategoria"),
                doc.getString("tipo"), entero(doc, "autoridad"), doc.getString("canal"), doc.getString("desde"),
                doc.getString("hasta"), doc.getString("verificacion"), numero(doc, "secciones"), numero(doc, "tamano"),
                doc.getString("estado"), entero(doc, "version")
        );
    }

    private static DocumentoPolitica mapearDocumento(List<Document> secciones) {
        Document primero = secciones.getFirst();
        Document meta = primero.get("metadata", Document.class);
        if (meta == null) {
            meta = new Document();
        }
        int tamano = 0;
        List<SeccionPolitica> lista = new ArrayList<>();
        List<String> politicas = new ArrayList<>();
        List<String> faqs = new ArrayList<>();
        for (Document seccion : secciones) {
            tamano += numero(seccion, "tamano");
            Document datos = seccion.get("metadata", Document.class);
            int numero = datos == null ? lista.size() + 1 : numero(datos, "section_number");
            String titulo = datos == null ? "" : datos.getString("section_title");
            lista.add(new SeccionPolitica(numero, titulo == null ? "" : titulo, seccion.getString("content")));
            politicas.addAll(textos(datos, "related_policy_ids"));
            faqs.addAll(textos(datos, "related_faq_ids"));
        }
        FilaPolitica ficha = new FilaPolitica(
                meta.getString("policy_id"), meta.getString("policy_name"), meta.getString("category"),
                meta.getString("subcategory"), meta.getString("policy_type"), entero(meta, "authority_level"),
                meta.getString("channel"), meta.getString("effective_date"), meta.getString("expiration_date"),
                meta.getString("last_verified"), lista.size(), tamano, meta.getString("status"), entero(meta, "version")
        );
        return new DocumentoPolitica(
                ficha, List.copyOf(lista), unir(politicas), unir(faqs),
                meta.getString("market"), meta.getString("locale"), meta.getString("purchase_origin"),
                meta.getString("customer_type"), meta.getString("product_category"), meta.getString("supersedes"),
                meta.getString("source"), meta.getBoolean("requires_human_escalation"), meta.getBoolean("is_time_sensitive"),
                null
        );
    }

    private static List<String> unir(List<String> valores) {
        LinkedHashMap<String, String> unicos = new LinkedHashMap<>();
        for (String valor : valores) {
            unicos.putIfAbsent(valor, valor);
        }
        return List.copyOf(unicos.values());
    }

    private static List<String> textos(Document doc, String campo) {
        if (doc == null) {
            return List.of();
        }
        Object valor = doc.get(campo);
        if (!(valor instanceof List<?> lista)) {
            return List.of();
        }
        LinkedHashMap<String, String> unicos = new LinkedHashMap<>();
        for (Object item : lista) {
            if (item != null && !item.toString().isBlank()) {
                unicos.putIfAbsent(item.toString(), item.toString());
            }
        }
        return List.copyOf(unicos.values());
    }

    private static int numero(Document doc, String campo) {
        Object valor = doc.get(campo);
        return valor instanceof Number numero ? numero.intValue() : 0;
    }

    private static Integer entero(Document doc, String campo) {
        Object valor = doc.get(campo);
        return valor instanceof Number numero ? numero.intValue() : null;
    }
}
