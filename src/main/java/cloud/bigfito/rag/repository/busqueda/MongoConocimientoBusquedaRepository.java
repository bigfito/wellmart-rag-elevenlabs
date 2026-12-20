package cloud.bigfito.rag.repository.busqueda;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.FiltrosBusqueda;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.catalogo.IdentificadorFaq;
import cloud.bigfito.rag.model.catalogo.IdentificadorPolitica;
import cloud.bigfito.rag.repository.ConsultaAutoEmbed;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

/**
 * Consultas de conocimiento mediante {@link MongoTemplate}. Para un identificador explícito,
 * la búsqueda híbrida da prioridad a su coincidencia entre los candidatos de la fusión.
 */
@Repository
public class MongoConocimientoBusquedaRepository implements ConocimientoBusquedaRepository {

    private static final Pattern PATRON_SECCION_POLITICA =
            Pattern.compile("^(POL-[A-Z]{3,4}-[0-9]{3})#0*([1-9][0-9]{0,9})$");

    // Por ejemplo, «entrega de mostrador y entrega exprés».
    private static final Pattern ESPACIOS = Pattern.compile("\\h+");
    private static final String PALABRA = "\\p{L}{3,32}";
    private static final String MODIFICADOR = "(?:de )?" + PALABRA;
    private static final Pattern VARIANTES = Pattern.compile(
            "(?U)\\b(" + PALABRA + ") (" + MODIFICADOR + ") [yeou] \\1 (" + MODIFICADOR + ")\\b");
    private static final Pattern PAR_DE_PALABRAS = Pattern.compile(
            "(?U)\\b(?=(\\p{L}{4,32}) (\\p{L}{4,32})\\b)");
    // Evita que al analizar un par quede un único término genérico con el refuerzo de frase.
    private static final Set<String> PALABRAS_FUNCIONALES = Set.of(
            "algunos", "algunas", "ante", "antes", "bajo", "cada", "como", "cómo", "contra",
            "cual", "cuál", "cuando", "cuándo", "desde", "donde", "dónde", "durante", "entre",
            "esta", "estas", "este", "estos", "esto", "hacer", "hacia", "hasta", "otra", "otro",
            "para", "pero", "porque", "puedo", "puede", "quien", "quién", "según", "sobre",
            "también", "tiene", "todo", "todos", "todas", "unas", "unos");
    private static final int LONGITUD_MAXIMA_REFUERZO = 512;
    private static final int MAXIMO_PARES = 6;
    private static final int REFUERZO_FRASE = 2;

    private static final int NIVEL_AUTORIDAD_FAQ = 5;
    private static final String CAMPO_AUTO_EMBED = "content";

    private final MongoTemplate mongoTemplate;
    private final BusquedaProperties properties;

    public MongoConocimientoBusquedaRepository(MongoTemplate mongoTemplate, BusquedaProperties properties) {
        this.mongoTemplate = mongoTemplate;
        this.properties = properties;
    }

    @Override
    public List<ResultadoFuente> buscarPorTexto(
            ColeccionConocimiento coleccion,
            String consulta,
            FiltrosBusqueda filtros,
            int limite
    ) {
        List<Document> etapas = construirPipelineTexto(coleccion, consulta, filtros, limite);
        return ejecutarYMapea(coleccion, etapas, false);
    }

    @Override
    public List<ResultadoFuente> buscarSemantica(
            ColeccionConocimiento coleccion,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite
    ) {
        List<Document> etapas = construirPipelineSemantica(coleccion, vectorConsulta, filtros, limite);
        return ejecutarYMapea(coleccion, etapas, false);
    }

    @Override
    public List<ResultadoFuente> buscarHibrida(
            ColeccionConocimiento coleccion,
            String consulta,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite
    ) {
        return buscarHibrida(coleccion, consulta, vectorConsulta, filtros, limite, properties.porBusquedaHibrida());
    }

    @Override
    public List<ResultadoFuente> buscarHibrida(
            ColeccionConocimiento coleccion,
            String consulta,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite,
            int porRama
    ) {
        List<Document> etapas = construirPipelineHibrida(coleccion, consulta, vectorConsulta, filtros, limite, porRama);
        return ejecutarYMapea(coleccion, etapas, true);
    }

    @Override
    public List<ResultadoFuente> buscarSemanticaTexto(
            ColeccionConocimiento coleccion, String consulta, FiltrosBusqueda filtros, int limite
    ) {
        Document vectorial = etapaAutoEmbed(coleccion, consulta, filtros, limite);
        return ejecutarAutoEmbed(coleccion, pipelineSemantica(coleccion, vectorial), false);
    }

    @Override
    public List<ResultadoFuente> buscarHibridaTexto(
            ColeccionConocimiento coleccion, String consulta, FiltrosBusqueda filtros, int limite, int porRama
    ) {
        int porBusqueda = porRama > 0 ? porRama : properties.porBusquedaHibrida();
        Document vectorial = etapaAutoEmbed(coleccion, consulta, filtros, porBusqueda);
        List<Document> etapas = pipelineHibrida(coleccion, consulta, vectorial, filtros, limite, porBusqueda);
        return ejecutarAutoEmbed(coleccion, etapas, true);
    }

    @Override
    public Optional<ResultadoFuente> buscarPoliticaPorId(String id) {
        if (id == null || !PATRON_SECCION_POLITICA.matcher(id).matches()) {
            return Optional.empty();
        }
        Query consulta = Query.query(Criteria.where("_id").is(idFisico(id)).and("metadata.locale").is(idioma()));
        consulta.fields().exclude(ColeccionConocimiento.POLICY.rutaVector());
        Document doc = mongoTemplate.findOne(consulta, Document.class, ColeccionConocimiento.POLICY.nombreColeccion());
        if (doc == null) {
            return Optional.empty();
        }
        return Optional.of(mapearDocumento(ColeccionConocimiento.POLICY, doc, 1, false));
    }

    List<Document> construirPipelineTexto(
            ColeccionConocimiento coleccion,
            String consulta,
            FiltrosBusqueda filtros,
            int limite
    ) {
        return List.of(
                etapaTexto(coleccion, consulta, filtros),
                new Document("$limit", limite),
                new Document("$set", new Document("score", new Document("$meta", "searchScore"))),
                new Document("$project", sinVector(coleccion))
        );
    }

    List<Document> construirPipelineSemantica(
            ColeccionConocimiento coleccion,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite
    ) {
        return pipelineSemantica(coleccion, etapaVectorial(coleccion, vectorConsulta, filtros, limite));
    }

    private List<Document> pipelineSemantica(ColeccionConocimiento coleccion, Document vectorial) {
        return List.of(
                vectorial,
                new Document("$set", new Document("score", new Document("$meta", "vectorSearchScore"))),
                new Document("$project", sinVector(coleccion))
        );
    }

    List<Document> construirPipelineHibrida(
            ColeccionConocimiento coleccion,
            String consulta,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite
    ) {
        return construirPipelineHibrida(coleccion, consulta, vectorConsulta, filtros, limite, properties.porBusquedaHibrida());
    }

    List<Document> construirPipelineHibrida(
            ColeccionConocimiento coleccion,
            String consulta,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite,
            int porRama
    ) {
        int porBusqueda = porRama > 0 ? porRama : properties.porBusquedaHibrida();
        Document vectorial = etapaVectorial(coleccion, vectorConsulta, filtros, porBusqueda);
        return pipelineHibrida(coleccion, consulta, vectorial, filtros, limite, porBusqueda);
    }

    private List<Document> pipelineHibrida(
            ColeccionConocimiento coleccion, String consulta, Document vectorial,
            FiltrosBusqueda filtros, int limite, int porBusqueda
    ) {
        Document pipelines = new Document()
                .append("semantica", List.of(vectorial))
                .append("texto", List.of(
                        etapaTexto(coleccion, consulta, filtros),
                        new Document("$limit", porBusqueda)
                ));

        Document rankFusion = new Document("$rankFusion", new Document()
                .append("input", new Document("pipelines", pipelines))
                .append("combination", new Document("weights", new Document("semantica", 1).append("texto", 1)))
                .append("scoreDetails", true));

        Document setScoreYDetalle = new Document("$set", new Document()
                .append("score", new Document("$meta", "score"))
                .append("detalle", new Document("$meta", "scoreDetails")));

        Document mapOrigen = new Document("$map", new Document()
                .append("input", "$detalle.details")
                .append("as", "d")
                .append("in", new Document()
                        .append("k", "$$d.inputPipelineName")
                        .append("v", new Document("$cond", List.of(
                                new Document("$isNumber", "$$d.rank"),
                                "$$d.rank",
                                0
                        )))));

        // Puntaje de la subconsulta semántica (vectorSearchScore), que scoreDetails trae en
        // details[].value. Con él se compara el umbral de relevancia de la híbrida (RF-08).
        Document detalleSemantico = new Document("$first", new Document("$filter", new Document()
                .append("input", "$detalle.details")
                .append("as", "d")
                .append("cond", new Document("$eq", List.of("$$d.inputPipelineName", "semantica")))));
        Document puntajeSemantico = new Document("$let", new Document()
                .append("vars", new Document("s", detalleSemantico))
                .append("in", new Document("$ifNull", List.of("$$s.value", 0))));

        Document setOrigen = new Document("$set", new Document()
                .append("origen", new Document("$arrayToObject", mapOrigen))
                .append("puntajeSemantico", puntajeSemantico));

        Document proyeccion = new Document("detalle", 0).append(coleccion.rutaVector(), 0);

        // RRF combina posiciones y pierde la magnitud del refuerzo textual. Ordenar antes
        // del límite para no descartar el código solicitado, sin cambiar el puntaje ni los rangos.
        Optional<Document> coincidencia = coincidenciaExacta(coleccion, consulta);
        if (coincidencia.isPresent()) {
            setScoreYDetalle.get("$set", Document.class).append("codigoExacto", coincidencia.get());
            return List.of(
                    rankFusion,
                    setScoreYDetalle,
                    new Document("$sort", new Document("codigoExacto", -1).append("score", -1).append("_id", 1)),
                    new Document("$limit", limite),
                    setOrigen,
                    new Document("$project", proyeccion.append("codigoExacto", 0))
            );
        }

        return List.of(
                rankFusion,
                new Document("$limit", limite),
                setScoreYDetalle,
                setOrigen,
                new Document("$project", proyeccion)
        );
    }

    private static String idioma() {
        return Mensajes.idioma().getLanguage();
    }

    private static String idFisico(String id) {
        return "en".equals(idioma()) ? id + "@en" : id;
    }

    private static Optional<Document> coincidenciaExacta(ColeccionConocimiento coleccion, String consulta) {
        String codigo = consulta.strip().toUpperCase(Locale.ROOT);
        if (coleccion == ColeccionConocimiento.POLICY) {
            Matcher seccion = PATRON_SECCION_POLITICA.matcher(codigo);
            if (esSeccionValida(seccion)) {
                String id = seccion.group(1) + "#" + seccion.group(2);
                return Optional.of(new Document("$eq", List.of("$_id", idFisico(id))));
            }
            if (!IdentificadorPolitica.esValido(codigo)) {
                return Optional.empty();
            }
        } else if (!IdentificadorFaq.esValido(codigo)) {
            return Optional.empty();
        }
        return Optional.of(new Document("$eq", List.of("$" + coleccion.campoIdentificador(), codigo)));
    }

    // El validador de policy exige un entero BSON de 32 bits positivo.
    private static boolean esSeccionValida(Matcher seccion) {
        return seccion.matches() && Long.parseLong(seccion.group(2)) <= Integer.MAX_VALUE;
    }

    Document filtroVectorial(ColeccionConocimiento coleccion, FiltrosBusqueda filtros) {
        FiltrosBusqueda f = filtros == null ? FiltrosBusqueda.VACIO : filtros;
        List<Document> condiciones = new ArrayList<>();
        condiciones.add(new Document("metadata.status", coleccion.estadoVigente()));

        if (f.category() != null) {
            condiciones.add(new Document("metadata.category", f.category()));
        }
        if (coleccion == ColeccionConocimiento.FAQ && f.productName() != null) {
            condiciones.add(new Document("metadata.product_name", f.productName()));
        }
        if (coleccion == ColeccionConocimiento.POLICY) {
            if (f.productCategory() != null) {
                condiciones.add(new Document("$or", List.of(
                        new Document("metadata.product_category", f.productCategory()),
                        new Document("metadata.product_category", new Document("$exists", false))
                )));
            }
            if (f.channel() != null) {
                condiciones.add(new Document("$or", List.of(
                        new Document("metadata.channel", new Document("$in", List.of(f.channel(), "all"))),
                        new Document("metadata.channel", new Document("$exists", false))
                )));
            }
            if (f.purchaseOrigin() != null) {
                condiciones.add(new Document("$or", List.of(
                        new Document("metadata.purchase_origin", f.purchaseOrigin()),
                        new Document("metadata.purchase_origin", new Document("$exists", false))
                )));
            }
        }
        condiciones.add(new Document("metadata.locale", idioma()));
        return new Document("$and", condiciones);
    }

    List<Document> filtroDeTexto(ColeccionConocimiento coleccion, FiltrosBusqueda filtros) {
        FiltrosBusqueda f = filtros == null ? FiltrosBusqueda.VACIO : filtros;
        List<Document> condiciones = new ArrayList<>();
        condiciones.add(new Document("equals",
                new Document("path", "metadata.status").append("value", coleccion.estadoVigente())));

        if (f.category() != null) {
            condiciones.add(new Document("equals",
                    new Document("path", "metadata.category").append("value", f.category())));
        }
        if (coleccion == ColeccionConocimiento.FAQ && f.productName() != null) {
            condiciones.add(new Document("equals",
                    new Document("path", "metadata.product_name").append("value", f.productName())));
        }
        if (coleccion == ColeccionConocimiento.POLICY) {
            if (f.productCategory() != null) {
                condiciones.add(valorOAusente("metadata.product_category", f.productCategory()));
            }
            if (f.channel() != null) {
                condiciones.add(new Document("compound", new Document()
                        .append("should", List.of(
                                new Document("in", new Document("path", "metadata.channel")
                                        .append("value", List.of(f.channel(), "all"))),
                                new Document("compound", new Document("mustNot", List.of(
                                        new Document("exists", new Document("path", "metadata.channel"))
                                )))
                        ))
                        .append("minimumShouldMatch", 1)));
            }
            if (f.purchaseOrigin() != null) {
                condiciones.add(valorOAusente("metadata.purchase_origin", f.purchaseOrigin()));
            }
        }
        condiciones.add(new Document("equals", new Document("path", "metadata.locale").append("value", idioma())));
        return condiciones;
    }

    private static Document valorOAusente(String ruta, String valor) {
        return new Document("compound", new Document()
                .append("should", List.of(
                        new Document("equals", new Document("path", ruta).append("value", valor)),
                        new Document("compound", new Document("mustNot", List.of(
                                new Document("exists", new Document("path", ruta))
                        )))
                ))
                .append("minimumShouldMatch", 1));
    }

    private static List<?> rutasTexto(ColeccionConocimiento coleccion) {
        if ("en".equals(idioma())) {
            return coleccion.rutasTexto().stream()
                    .map(ruta -> new Document("value", ruta).append("multi", "en")).toList();
        }
        return coleccion.rutasTexto();
    }

    private Document etapaTexto(ColeccionConocimiento coleccion, String consulta, FiltrosBusqueda filtros) {
        String escrito = consulta.strip().toUpperCase(Locale.ROOT);
        Matcher seccion = PATRON_SECCION_POLITICA.matcher(escrito);
        boolean esSeccion = coleccion == ColeccionConocimiento.POLICY && esSeccionValida(seccion);

        List<Document> should = new ArrayList<>();
        should.add(new Document("text",
                new Document("query", consulta).append("path", rutasTexto(coleccion))));
        should.add(new Document("equals", new Document()
                .append("path", coleccion.campoIdentificador())
                .append("value", esSeccion ? seccion.group(1) : escrito)
                .append("score", new Document("boost", new Document("value", 10)))));

        if (coleccion == ColeccionConocimiento.POLICY && !esSeccion && "es".equals(idioma())) {
            reforzarVariantes(consulta, should);
        }

        if (esSeccion) {
            should.add(new Document("compound", new Document()
                    .append("must", List.of(
                            new Document("equals", new Document("path", "metadata.policy_id")
                                    .append("value", seccion.group(1))),
                            new Document("equals", new Document("path", "metadata.section_number")
                                    .append("value", Integer.parseInt(seccion.group(2))))
                    ))
                    .append("score", new Document("boost", new Document("value", 20)))));
        }

        return new Document("$search", new Document()
                .append("index", coleccion.indiceTexto())
                .append("compound", new Document()
                        .append("should", should)
                        .append("minimumShouldMatch", 1)
                        .append("filter", filtroDeTexto(coleccion, filtros))));
    }

    /**
     * En una comparación, premia cubrir las dos variantes y conserva el peso del resto de la
     * pregunta mediante pares próximos. Ambos refuerzos son opcionales y se aplican una sola
     * vez, aunque el documento repita la frase. La consulta original sigue intacta.
     */
    private static void reforzarVariantes(String consulta, List<Document> should) {
        if (consulta.length() > LONGITUD_MAXIMA_REFUERZO) {
            return;
        }
        String normalizada = ESPACIOS.matcher(consulta.toLowerCase(Locale.ROOT)).replaceAll(" ");
        Matcher variantes = VARIANTES.matcher(normalizada);
        if (!variantes.find() || variantes.group(2).equals(variantes.group(3))) {
            return;
        }
        String base = variantes.group(1) + " ";
        Document puntaje = new Document("constant", new Document("value", REFUERZO_FRASE));
        should.add(new Document("compound", new Document()
                .append("must", List.of(
                        frase(base + variantes.group(2)),
                        frase(base + variantes.group(3))))
                .append("score", puntaje)));

        // No formar un par artificial entre las palabras anteriores y posteriores a la comparación.
        String resto = variantes.replaceFirst(",");
        List<String> pares = PAR_DE_PALABRAS.matcher(resto).results()
                .filter(par -> !PALABRAS_FUNCIONALES.contains(par.group(1))
                        && !PALABRAS_FUNCIONALES.contains(par.group(2)))
                .map(par -> par.group(1) + " " + par.group(2))
                .distinct()
                .limit(MAXIMO_PARES)
                .toList();
        if (!pares.isEmpty()) {
            should.add(new Document("phrase", new Document("path", "content")
                    .append("query", pares)
                    .append("slop", 1)
                    .append("score", puntaje)));
        }
    }

    private static Document frase(String texto) {
        return new Document("phrase", new Document("path", "content").append("query", texto));
    }

    private Document etapaVectorial(
            ColeccionConocimiento coleccion,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite
    ) {
        return new Document("$vectorSearch", opcionesVectoriales(coleccion, filtros, limite)
                .append("path", coleccion.rutaVector())
                .append("queryVector", vectorConsulta));
    }

    private Document etapaAutoEmbed(
            ColeccionConocimiento coleccion, String consulta, FiltrosBusqueda filtros, int limite
    ) {
        return new Document("$vectorSearch", opcionesVectoriales(coleccion, filtros, limite)
                .append("path", CAMPO_AUTO_EMBED)
                .append("query", new Document("text", consulta)));
    }

    private Document opcionesVectoriales(ColeccionConocimiento coleccion, FiltrosBusqueda filtros, int limite) {
        return new Document("index", coleccion.indiceVectorial())
                .append("numCandidates", Math.max(properties.candidatosVector(), limite))
                .append("limit", limite)
                .append("filter", filtroVectorial(coleccion, filtros));
    }

    private static Document sinVector(ColeccionConocimiento coleccion) {
        return new Document(coleccion.rutaVector(), 0);
    }

    private List<ResultadoFuente> ejecutarAutoEmbed(
            ColeccionConocimiento coleccion, List<Document> etapas, boolean hibrida
    ) {
        return ConsultaAutoEmbed.ejecutar(() -> ejecutarYMapea(coleccion, etapas, hibrida),
                "No se pudo vectorizar la consulta en Atlas. Prueba la búsqueda de texto.");
    }

    private List<ResultadoFuente> ejecutarYMapea(
            ColeccionConocimiento coleccion,
            List<Document> etapas,
            boolean incluirOrigenHibrido
    ) {
        List<AggregationOperation> operaciones = etapas.stream()
                .<AggregationOperation>map(etapa -> contexto -> etapa)
                .toList();
        Aggregation agregacion = Aggregation.newAggregation(operaciones);

        AggregationResults<Document> resultados = mongoTemplate.aggregate(
                agregacion,
                coleccion.nombreColeccion(),
                Document.class
        );

        List<Document> documentos = resultados.getMappedResults();
        List<ResultadoFuente> mapeados = new ArrayList<>(documentos.size());
        for (int i = 0; i < documentos.size(); i++) {
            mapeados.add(mapearDocumento(coleccion, documentos.get(i), i + 1, incluirOrigenHibrido));
        }
        return mapeados;
    }

    private static ResultadoFuente mapearDocumento(
            ColeccionConocimiento coleccion,
            Document doc,
            int posicionInicial,
            boolean incluirOrigenHibrido
    ) {
        // Las citas, anclas y enlaces siempre usan el ID público.
        String id = doc.getString("_id");
        if (id != null && id.endsWith("@en")) {
            id = id.substring(0, id.length() - 3);
        }
        String content = doc.getString("content");
        double puntaje = extraerDecimal(doc, "score", 0.0d);
        Document meta = doc.get("metadata", Document.class);
        if (meta == null) {
            meta = new Document();
        }

        OrigenHibrido origen = null;
        if (incluirOrigenHibrido) {
            Document origenDoc = doc.get("origen", Document.class);
            int posTexto = extraerEntero(origenDoc, "texto", 0);
            int posSemantica = extraerEntero(origenDoc, "semantica", 0);
            origen = new OrigenHibrido(posTexto, posSemantica, extraerDecimal(doc, "puntajeSemantico", 0.0d));
        }

        if (coleccion == ColeccionConocimiento.FAQ) {
            String faqId = meta.getString("faq_id") != null ? meta.getString("faq_id") : id;
            String pregunta = meta.getString("question") != null ? meta.getString("question") : faqId;
            String respuesta = meta.getString("answer") != null ? meta.getString("answer") : (content != null ? content : "");
            return new ResultadoFuente(
                    posicionInicial,
                    puntaje,
                    id,
                    ColeccionConocimiento.FAQ,
                    faqId,
                    null,
                    pregunta,
                    null,
                    respuesta,
                    meta.getString("conditions"),
                    content != null ? content : respuesta,
                    "faq",
                    meta.getString("category"),
                    null,
                    null,
                    meta.getString("locale"),
                    meta.getString("last_verified"),
                    null,
                    null,
                    meta.getString("status"),
                    NIVEL_AUTORIDAD_FAQ,
                    false,
                    origen
            );
        }

        String policyId = meta.getString("policy_id") != null ? meta.getString("policy_id") : id;
        Integer numeroSeccion = extraerEnteroOpcional(meta, "section_number");
        String nombrePolitica = meta.getString("policy_name") != null ? meta.getString("policy_name") : policyId;
        String tituloSeccion = meta.getString("section_title");
        String fragmento = extraerCuerpoSeccionPolitica(content);
        Integer version = extraerEnteroOpcional(meta, "version");
        int autoridad = extraerEntero(meta, "authority_level", 1);
        boolean requiereEscalamiento = Boolean.TRUE.equals(meta.getBoolean("requires_human_escalation"));

        return new ResultadoFuente(
                posicionInicial,
                puntaje,
                id,
                ColeccionConocimiento.POLICY,
                policyId,
                numeroSeccion,
                nombrePolitica,
                tituloSeccion,
                fragmento,
                null,
                content != null ? content : fragmento,
                meta.getString("policy_type"),
                meta.getString("category"),
                version,
                meta.getString("market"),
                meta.getString("locale"),
                meta.getString("last_verified"),
                meta.getString("effective_date"),
                meta.getString("expiration_date"),
                meta.getString("status"),
                autoridad,
                requiereEscalamiento,
                origen
        );
    }

    private static String extraerCuerpoSeccionPolitica(String content) {
        if (content == null || content.isBlank()) {
            return "";
        }
        int primerSalto = content.indexOf('\n');
        if (primerSalto < 0) {
            return content.trim();
        }
        int segundoSalto = content.indexOf('\n', primerSalto + 1);
        if (segundoSalto < 0) {
            return content.substring(primerSalto + 1).trim();
        }
        return content.substring(segundoSalto + 1).trim();
    }

    private static double extraerDecimal(Document doc, String campo, double porOmision) {
        if (doc == null) {
            return porOmision;
        }
        Object val = doc.get(campo);
        return val instanceof Number num ? num.doubleValue() : porOmision;
    }

    private static int extraerEntero(Document doc, String campo, int porOmision) {
        Integer valor = extraerEnteroOpcional(doc, campo);
        return valor != null ? valor : porOmision;
    }

    private static Integer extraerEnteroOpcional(Document doc, String campo) {
        if (doc == null) {
            return null;
        }
        Object val = doc.get(campo);
        return val instanceof Number num ? num.intValue() : null;
    }
}
