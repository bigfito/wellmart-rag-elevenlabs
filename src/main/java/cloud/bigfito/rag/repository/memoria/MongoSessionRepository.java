package cloud.bigfito.rag.repository.memoria;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import com.mongodb.ClientSessionOptions;
import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.TransactionBody;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventQuery;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.compaction.CompactionBoundary;
import org.springframework.ai.session.support.SessionEventCodec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.stereotype.Repository;
import org.springframework.util.Assert;

/**
 * Almacén de {@link SessionRepository} de Spring AI 2.1.0 sobre las colecciones {@code session} y
 * {@code session_event} de MongoDB, cumpliendo los validadores cerrados de
 * {@code data-models/mongodb-model/04-memoria-colecciones-e-indices.js} y las operaciones de
 * {@code data-models/mongodb-model/05-consultas-memoria.js} (RF-03, MDB-06 y MDB-07).
 *
 * <p>Escribe y lee documentos BSON nativos sin {@code _class}, garantiza {@code customer_id} en
 * 64 bits ({@link Long}), asigna {@code seq} consecutivo por conversación dentro de transacciones
 * condicionadas a {@code event_version}, renueva {@code expires_at} a 30 días en la sesión y en
 * todos sus eventos, e impide leer o resucitar registros caducados aunque el monitor TTL de
 * MongoDB aún no los haya eliminado físicamente.</p>
 */
@Repository
public class MongoSessionRepository implements SessionRepository {

    public static final String COLECCION_SESSION = "session";
    public static final String COLECCION_SESSION_EVENT = "session_event";
    public static final String METADATA_PRINCIPAL_WELLMART = "principal_name";
    public static final String METADATA_CUSTOMER_ID = "customer_id";
    public static final String METADATA_TITLE = "title";

    private static final int DIMENSIONES_TITULO = 1024;
    private static final Instant FECHA_SIN_CADUCIDAD = Instant.parse("9999-12-31T23:59:59Z");
    private static final String PRINCIPAL_ANONIMO = "__anonymous__";
    private static final String PRINCIPAL_VACIO = "__blank__";
    private static final Pattern ENTERO_POSITIVO = Pattern.compile("^[1-9][0-9]*$");

    private static final String MARCA_SIN_CADUCIDAD = "_no_expiry";
    private static final String MARCA_PRINCIPAL_ANONIMO = "_anonymous_principal";
    private static final String MARCA_PRINCIPAL_SPRING_AI = "_principal_from_spring_ai";
    private static final String MARCA_NANOS_CREATED = "_created_nanos";
    private static final String MARCA_NANOS_EXPIRES = "_expires_nanos";
    private static final String MARCA_NANOS_TIMESTAMP = "_ts_nanos";

    private static final Set<String> MARCAS_INTERNAS_SESION = Set.of(
            MARCA_SIN_CADUCIDAD,
            MARCA_PRINCIPAL_ANONIMO,
            MARCA_PRINCIPAL_SPRING_AI,
            MARCA_NANOS_CREATED,
            MARCA_NANOS_EXPIRES
    );

    private static final Set<String> CLAVES_ARREGLO_NO_VACIO_EVENTO = Set.of(
            "sources",
            "retrieved",
            "memory_ids",
            "steps"
    );

    private static final Logger log = LoggerFactory.getLogger(MongoSessionRepository.class);

    private final MongoDatabaseFactory databaseFactory;
    private final Duration duracionCaducidad;
    private final Clock clock;
    private final SessionEventCodec codec;

    @Autowired
    public MongoSessionRepository(
            MongoDatabaseFactory databaseFactory,
            MemoriaProperties properties,
            Clock clock
    ) {
        this(databaseFactory, properties.duracionCaducidad(), clock, new SessionEventCodec());
    }

    public MongoSessionRepository(
            MongoDatabaseFactory databaseFactory,
            Duration duracionCaducidad,
            Clock clock
    ) {
        this(databaseFactory, duracionCaducidad, clock, new SessionEventCodec());
    }

    public MongoSessionRepository(
            MongoDatabaseFactory databaseFactory,
            Duration duracionCaducidad,
            Clock clock,
            SessionEventCodec codec
    ) {
        Assert.notNull(databaseFactory, "databaseFactory no puede ser nulo");
        Assert.notNull(duracionCaducidad, "duracionCaducidad no puede ser nula");
        Assert.isTrue(!duracionCaducidad.isNegative() && !duracionCaducidad.isZero(),
                "duracionCaducidad debe ser positiva");
        Assert.notNull(clock, "clock no puede ser nulo");
        Assert.notNull(codec, "codec no puede ser nulo");
        this.databaseFactory = databaseFactory;
        this.duracionCaducidad = duracionCaducidad;
        this.clock = clock;
        this.codec = codec;
    }

    @Override
    public Session save(Session session) {
        Assert.notNull(session, "session no puede ser nula");
        ExclusionBorradoCliente.validarIdentificador(session.id());
        return enTransaccion((clientSession, base) -> {
            MongoCollection<Document> sesiones = base.getCollection(COLECCION_SESSION);
            Document existente = sesiones.find(clientSession, Filters.eq("_id", session.id())).first();
            Instant createdAt = existente != null ? leerFecha(existente, "created_at", MARCA_NANOS_CREATED) : session.createdAt();
            Document metadataDoc = construirMetadataSesion(session.metadata(), createdAt, session.expiresAt());
            Date expiresDate = resolverFechaCaducidadParaGuardar(session.expiresAt());

            // RF-33: crear o reasignar una conversación de un cliente en eliminación se rechaza. Una
            // reasignación toca al cliente anterior y al nuevo.
            Long clienteNuevo = metadataDoc.get(METADATA_CUSTOMER_ID, Long.class);
            Long clienteAnterior = existente != null ? clienteDe(existente) : null;
            ExclusionBorradoCliente.tocar(clientSession, base, clienteAnterior);
            if (clienteNuevo != null && !clienteNuevo.equals(clienteAnterior)) {
                ExclusionBorradoCliente.tocar(clientSession, base, clienteNuevo);
            }

            if (existente == null) {
                Document nuevo = new Document()
                        .append("_id", session.id())
                        .append("created_at", Date.from(createdAt))
                        .append("expires_at", expiresDate)
                        .append("event_version", 0L)
                        .append("last_seq", 0L)
                        .append("metadata", metadataDoc);
                sesiones.insertOne(clientSession, nuevo);
                return mapearSesion(nuevo);
            }

            Document actualizado = sesiones.findOneAndUpdate(
                    clientSession,
                    Filters.eq("_id", session.id()),
                    Updates.combine(
                            Updates.set("expires_at", expiresDate),
                            Updates.set("metadata", metadataDoc)
                    ),
                    new FindOneAndUpdateOptions().returnDocument(ReturnDocument.AFTER)
            );
            return mapearSesion(Objects.requireNonNull(actualizado));
        });
    }

    @Override
    public boolean saveIfAbsent(Session session) {
        Assert.notNull(session, "session no puede ser nula");
        ExclusionBorradoCliente.validarIdentificador(session.id());
        Document metadataDoc = construirMetadataSesion(session.metadata(), session.createdAt(), session.expiresAt());
        Document doc = new Document()
                .append("_id", session.id())
                .append("created_at", Date.from(session.createdAt()))
                .append("expires_at", resolverFechaCaducidadParaGuardar(session.expiresAt()))
                .append("event_version", 0L)
                .append("last_seq", 0L)
                .append("metadata", metadataDoc);
        Long cliente = metadataDoc.get(METADATA_CUSTOMER_ID, Long.class);
        try {
            if (cliente == null) {
                coleccionSesiones().insertOne(doc);
                return true;
            }
            // RF-33: con cliente, la alta pasa por la exclusión dentro de una transacción.
            return enTransaccion((clientSession, base) -> {
                MongoCollection<Document> sesiones = base.getCollection(COLECCION_SESSION);
                if (sesiones.find(clientSession, Filters.eq("_id", session.id())).first() != null) {
                    return false;
                }
                ExclusionBorradoCliente.tocar(clientSession, base, cliente);
                sesiones.insertOne(clientSession, doc);
                return true;
            });
        } catch (MongoWriteException ex) {
            if (ex.getError().getCategory() == ErrorCategory.DUPLICATE_KEY) {
                return false;
            }
            throw ex;
        }
    }

    @Override
    public @Nullable Session findById(String sessionId) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        Instant ahora = Instant.now(clock);
        Document doc = coleccionSesiones()
                .find(Filters.and(
                        Filters.eq("_id", sessionId),
                        Filters.gt("expires_at", Date.from(ahora))
                ))
                .projection(Projections.exclude("title_embedding"))
                .first();
        if (doc == null || !esSesionVigente(doc, ahora)) {
            return null;
        }
        return mapearSesion(doc);
    }

    @Override
    public List<Session> findByMetadata(String name, String value) {
        Assert.hasText(name, "name no puede estar vacío");
        Assert.notNull(value, "value no puede ser nulo");
        Instant ahora = Instant.now(clock);
        Date ahoraDate = Date.from(ahora);

        Bson filtro;
        if (METADATA_PRINCIPAL_WELLMART.equals(name) || SessionAttributes.PRINCIPAL_NAME.equals(name)) {
            String valorIndice = value.isEmpty() ? PRINCIPAL_VACIO : value;
            filtro = Filters.and(
                    Filters.eq("metadata." + METADATA_PRINCIPAL_WELLMART, valorIndice),
                    Filters.gt("expires_at", ahoraDate)
            );
        } else {
            filtro = Filters.and(
                    Filters.exists("metadata." + name, true),
                    Filters.gt("expires_at", ahoraDate)
            );
        }

        List<Session> resultado = new ArrayList<>();
        for (Document doc : coleccionSesiones().find(filtro).projection(Projections.exclude("title_embedding"))) {
            if (!esSesionVigente(doc, ahora)) {
                continue;
            }
            Session sesion = mapearSesion(doc);
            if (sesion.metadata().containsKey(name)
                    && value.equals(String.valueOf(sesion.metadata().get(name)))) {
                resultado.add(sesion);
            }
        }
        resultado.sort(Comparator.comparing(Session::createdAt).thenComparing(Session::id));
        return List.copyOf(resultado);
    }

    @Override
    public void delete(String sessionId) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        enTransaccion((clientSession, base) -> {
            // Nunca un documento de coordinación de RF-33, aunque comparta session_id (R2, P07-D).
            base.getCollection(COLECCION_SESSION_EVENT)
                    .deleteMany(clientSession, Filters.and(Filters.eq("session_id", sessionId), ExclusionBorradoCliente.sinCerrojos()));
            base.getCollection(COLECCION_SESSION)
                    .deleteOne(clientSession, Filters.eq("_id", sessionId));
            return null;
        });
    }

    @Override
    public int deleteExpiredSessions(Instant before) {
        return deleteExpiredSessions(before, null);
    }

    int deleteExpiredSessions(Instant before, @Nullable Pattern filtroId) {
        Assert.notNull(before, "before no puede ser nulo");
        Date limiteMillis = Date.from(before.plusMillis(1));
        List<Bson> criterios = new ArrayList<>();
        criterios.add(Filters.lt("expires_at", limiteMillis));
        criterios.add(Filters.ne("metadata." + MARCA_SIN_CADUCIDAD, true));
        if (filtroId != null) {
            criterios.add(Filters.regex("_id", filtroId));
        }
        List<String> candidatas = new ArrayList<>();
        for (Document doc : coleccionSesiones()
                .find(Filters.and(criterios))
                .projection(Projections.include("_id", "expires_at", "metadata"))) {
            Instant expira = leerCaducidad(doc);
            if (expira != null && expira.isBefore(before)) {
                candidatas.add(doc.getString("_id"));
            }
        }

        int eliminadas = 0;
        for (String id : candidatas) {
            boolean borrada = enTransaccion((clientSession, base) -> {
                MongoCollection<Document> sesiones = base.getCollection(COLECCION_SESSION);
                Document actual = sesiones.find(clientSession, Filters.eq("_id", id)).first();
                if (actual == null) {
                    return false;
                }
                Instant expiraActual = leerCaducidad(actual);
                if (expiraActual == null || !expiraActual.isBefore(before)) {
                    return false;
                }
                sesiones.deleteOne(clientSession, Filters.eq("_id", id));
                base.getCollection(COLECCION_SESSION_EVENT)
                        .deleteMany(clientSession, Filters.and(Filters.eq("session_id", id), ExclusionBorradoCliente.sinCerrojos()));
                return true;
            });
            if (borrada) {
                eliminadas++;
            }
        }
        return eliminadas;
    }

    @Override
    public void appendEvent(SessionEvent event) {
        Assert.notNull(event, "event no puede ser nulo");
        String sessionId = event.getSessionId();
        ExclusionBorradoCliente.validarIdentificador(sessionId);
        ExclusionBorradoCliente.validarIdentificador(event.getId());
        enTransaccion((clientSession, base) -> {
            MongoCollection<Document> sesiones = base.getCollection(COLECCION_SESSION);
            MongoCollection<Document> eventos = base.getCollection(COLECCION_SESSION_EVENT);

            Document eventoExistente = eventos.find(clientSession, Filters.eq("_id", event.getId()))
                    .projection(Projections.include("session_id"))
                    .first();
            if (eventoExistente != null) {
                if (sessionId.equals(eventoExistente.getString("session_id"))) {
                    return null;
                }
                throw new IllegalStateException(
                        "El identificador de evento '" + event.getId() + "' ya pertenece a otra conversación.");
            }

            Document sesionActual = sesiones.find(clientSession, Filters.eq("_id", sessionId)).first();
            if (sesionActual == null) {
                throw new IllegalArgumentException("Conversación no encontrada: " + sessionId);
            }
            ExclusionBorradoCliente.tocar(clientSession, base, clienteDe(sesionActual));

            Instant ahora = Instant.now(clock);
            Date nuevaCaducidad = calcularCaducidadAlEscribir(sesionActual, ahora);
            boolean renuevaCaducidad = !Objects.equals(sesionActual.getDate("expires_at"), nuevaCaducidad);

            List<Bson> cambiosSesion = new ArrayList<>();
            cambiosSesion.add(Updates.inc("event_version", 1L));
            cambiosSesion.add(Updates.inc("last_seq", 1L));
            cambiosSesion.add(Updates.set("expires_at", nuevaCaducidad));
            if (renuevaCaducidad) {
                cambiosSesion.add(Updates.unset("metadata." + MARCA_NANOS_EXPIRES));
            }

            Document sesionActualizada = sesiones.findOneAndUpdate(
                    clientSession,
                    Filters.eq("_id", sessionId),
                    Updates.combine(cambiosSesion),
                    new FindOneAndUpdateOptions().returnDocument(ReturnDocument.AFTER)
            );
            if (sesionActualizada == null) {
                throw new IllegalArgumentException("Conversación no encontrada: " + sessionId);
            }

            long seq = sesionActualizada.getLong("last_seq");
            eventos.insertOne(clientSession, construirDocumentoEvento(event, seq, nuevaCaducidad));

            if (renuevaCaducidad) {
                eventos.updateMany(
                        clientSession,
                        Filters.and(
                                Filters.eq("session_id", sessionId),
                                Filters.ne("expires_at", nuevaCaducidad)
                        ),
                        Updates.set("expires_at", nuevaCaducidad)
                );
            }
            return null;
        });
    }

    @Override
    public boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        Assert.notEmpty(events, "events no puede estar vacío");
        ExclusionBorradoCliente.validarIdentificador(sessionId);
        events.forEach(e -> ExclusionBorradoCliente.validarIdentificador(e != null ? e.getId() : null));

        Set<String> idsLote = new HashSet<>(events.size());
        for (SessionEvent event : events) {
            Assert.notNull(event, "Ningún evento del lote puede ser nulo");
            Assert.isTrue(sessionId.equals(event.getSessionId()),
                    () -> "El evento '" + event.getId() + "' pertenece a otra conversación: " + event.getSessionId());
            Assert.isTrue(idsLote.add(event.getId()),
                    () -> "Identificador de evento repetido dentro del mismo lote: " + event.getId());
        }

        return enTransaccion((clientSession, base) -> {
            MongoCollection<Document> sesiones = base.getCollection(COLECCION_SESSION);
            MongoCollection<Document> eventos = base.getCollection(COLECCION_SESSION_EVENT);

            Document sesionActual = sesiones.find(clientSession, Filters.eq("_id", sessionId)).first();
            if (sesionActual == null) {
                throw new IllegalArgumentException("Conversación no encontrada: " + sessionId);
            }

            Instant ahora = Instant.now(clock);
            if (!esSesionVigente(sesionActual, ahora)) {
                return false;
            }
            long versionActual = sesionActual.getLong("event_version");
            if (versionActual != expectedVersion) {
                return false;
            }

            long existentes = eventos.countDocuments(clientSession, Filters.in("_id", idsLote));
            if (existentes > 0) {
                throw new IllegalArgumentException(
                        "Uno o más identificadores de evento ya existen en la bitácora.");
            }
            ExclusionBorradoCliente.tocar(clientSession, base, clienteDe(sesionActual));

            Date nuevaCaducidad = calcularCaducidadAlEscribir(sesionActual, ahora);
            boolean renuevaCaducidad = !Objects.equals(sesionActual.getDate("expires_at"), nuevaCaducidad);
            List<Bson> cambiosSesion = new ArrayList<>();
            cambiosSesion.add(Updates.inc("event_version", 1L));
            cambiosSesion.add(Updates.inc("last_seq", (long) events.size()));
            cambiosSesion.add(Updates.set("expires_at", nuevaCaducidad));
            if (renuevaCaducidad) {
                cambiosSesion.add(Updates.unset("metadata." + MARCA_NANOS_EXPIRES));
            }
            Document sesionActualizada = sesiones.findOneAndUpdate(
                    clientSession,
                    Filters.and(
                            Filters.eq("_id", sessionId),
                            Filters.eq("event_version", expectedVersion),
                            Filters.gt("expires_at", Date.from(ahora))
                    ),
                    Updates.combine(cambiosSesion),
                    new FindOneAndUpdateOptions().returnDocument(ReturnDocument.AFTER)
            );
            if (sesionActualizada == null) {
                return false;
            }

            long primero = sesionActualizada.getLong("last_seq") - events.size() + 1L;
            List<Document> nuevos = new ArrayList<>(events.size());
            for (int i = 0; i < events.size(); i++) {
                nuevos.add(construirDocumentoEvento(events.get(i), primero + i, nuevaCaducidad));
            }
            eventos.insertMany(clientSession, nuevos);

            eventos.updateMany(
                    clientSession,
                    Filters.and(
                            Filters.eq("session_id", sessionId),
                            Filters.ne("expires_at", nuevaCaducidad)
                    ),
                    Updates.set("expires_at", nuevaCaducidad)
            );
            return true;
        });
    }

    @Override
    public long getEventVersion(String sessionId) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        Instant ahora = Instant.now(clock);
        Document doc = coleccionSesiones()
                .find(Filters.and(
                        Filters.eq("_id", sessionId),
                        Filters.gt("expires_at", Date.from(ahora))
                ))
                .projection(Projections.include("event_version", "expires_at", "metadata"))
                .first();
        if (doc == null || !esSesionVigente(doc, ahora)) {
            return 0L;
        }
        Long version = doc.getLong("event_version");
        return version != null ? version : 0L;
    }

    @Override
    public List<SessionEvent> findEvents(String sessionId, EventFilter filter) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        Assert.notNull(filter, "filter no puede ser nulo");

        Instant ahora = Instant.now(clock);
        if (!sesionVigenteEnBase(sessionId, ahora)) {
            return List.of();
        }
        Date ahoraDate = Date.from(ahora);

        if (filter.activeView()) {
            List<SessionEvent> vista = leerVistaActiva(sessionId, ahoraDate);
            return filter.toBuilder().activeView(false).build().apply(vista);
        }

        List<Bson> criterios = new ArrayList<>();
        criterios.add(Filters.eq("session_id", sessionId));
        criterios.add(Filters.gt("expires_at", ahoraDate));

        Set<EventType> tipos = filter.eventTypes();
        if (tipos != null && !tipos.isEmpty() && filter.window() instanceof EventFilter.Window.All) {
            criterios.add(Filters.in("event_type", tipos.stream().map(EventType::name).toList()));
        }

        List<SessionEvent> todos = new ArrayList<>();
        for (Document doc : coleccionEventos().find(Filters.and(criterios)).sort(Sorts.ascending("seq"))) {
            todos.add(mapearEvento(doc));
        }
        return filter.apply(todos);
    }

    @Override
    public List<SessionEvent> searchEvents(String sessionId, EventQuery query) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        Assert.notNull(query, "query no puede ser nulo");

        Instant ahora = Instant.now(clock);
        if (!sesionVigenteEnBase(sessionId, ahora)) {
            return List.of();
        }

        List<Bson> criterios = new ArrayList<>();
        criterios.add(Filters.eq("session_id", sessionId));
        criterios.add(Filters.gt("expires_at", Date.from(ahora)));
        criterios.add(Filters.eq("event_type", EventType.MESSAGE.name()));
        criterios.add(Filters.exists("message_content", true));
        criterios.add(Filters.nin("metadata." + SessionEvent.METADATA_SYNTHETIC, List.of(true, "true")));

        Set<MessageType> tiposMensaje = query.messageTypes();
        if (tiposMensaje != null && !tiposMensaje.isEmpty()) {
            criterios.add(Filters.in("message_type", tiposMensaje.stream().map(MessageType::name).toList()));
        }
        if (query.since() != null) {
            criterios.add(Filters.gte("timestamp", Date.from(query.since().truncatedTo(ChronoUnit.MILLIS))));
        }

        List<Bson> patronesPalabras = query.keywords().stream()
                .<Bson>map(palabra -> Filters.regex(
                        "message_content",
                        Pattern.compile(Pattern.quote(palabra), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                ))
                .toList();
        criterios.add(query.matchMode() == EventQuery.MatchMode.ALL
                ? Filters.and(patronesPalabras)
                : Filters.or(patronesPalabras));

        List<SessionEvent> candidatos = new ArrayList<>();
        for (Document doc : coleccionEventos().find(Filters.and(criterios)).sort(Sorts.ascending("seq"))) {
            SessionEvent evento = mapearEvento(doc);
            if (query.matches(evento)) {
                candidatos.add(evento);
                if (candidatos.size() == query.limit()) {
                    break;
                }
            }
        }
        return query.pageOf(candidatos);
    }

    /**
     * Asigna el título y opcionalmente su vector de 1024 dimensiones a una conversación vigente,
     * una sola vez ({@code ponerTitulo} en {@code 05-consultas-memoria.js}). Si el servicio de
     * vectores falla, permite pasar {@code vectorTitulo == null} para guardar el título sin el
     * campo {@code title_embedding}.
     *
     * @param sessionId    identificador de la conversación
     * @param titulo       inicio de la primera pregunta del operador
     * @param vectorTitulo vector de 1024 dimensiones {@code double}, o {@code null} si falló el servicio
     * @return {@code true} si se asignó el título; {@code false} si ya tenía título o caducó
     */
    public boolean ponerTitulo(String sessionId, String titulo, @Nullable List<Double> vectorTitulo) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        if (titulo == null || titulo.isBlank()) {
            throw new IllegalArgumentException("Se requiere un título no vacío para la conversación.");
        }

        List<Bson> cambios = new ArrayList<>();
        cambios.add(Updates.set("metadata." + METADATA_TITLE, titulo.trim()));
        if (vectorTitulo != null) {
            cambios.add(Updates.set("title_embedding", validarVectorTitulo(vectorTitulo)));
        }

        Date ahora = Date.from(Instant.now(clock));
        return coleccionSesiones().updateOne(
                Filters.and(
                        Filters.eq("_id", sessionId),
                        Filters.gt("expires_at", ahora),
                        Filters.exists("metadata." + METADATA_TITLE, false)
                ),
                Updates.combine(cambios)
        ).getModifiedCount() == 1L;
    }

    /**
     * Devuelve todos los eventos asociados a un {@code turn_id} dentro de una conversación vigente,
     * ordenados por {@code seq} ascendente ({@code eventosDeTurno} en {@code 05-consultas-memoria.js}).
     */
    public List<SessionEvent> eventosDeTurno(String sessionId, String turnId) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        Assert.hasText(turnId, "turnId no puede estar vacío");

        Instant ahora = Instant.now(clock);
        if (!sesionVigenteEnBase(sessionId, ahora)) {
            return List.of();
        }
        List<SessionEvent> resultado = new ArrayList<>();
        for (Document doc : coleccionEventos()
                .find(Filters.and(
                        Filters.eq("session_id", sessionId),
                        Filters.eq("metadata.turn_id", turnId),
                        Filters.gt("expires_at", Date.from(ahora))
                ))
                .sort(Sorts.ascending("seq"))) {
            resultado.add(mapearEvento(doc));
        }
        return List.copyOf(resultado);
    }

    /**
     * Devuelve los últimos {@code cuantos} eventos del registro completo de una conversación vigente,
     * del más antiguo al más reciente ({@code ultimosEventos} en {@code 05-consultas-memoria.js}).
     */
    public List<SessionEvent> ultimosEventos(String sessionId, int cuantos) {
        Assert.hasText(sessionId, "sessionId no puede estar vacío");
        Assert.isTrue(cuantos > 0, "cuantos debe ser mayor que cero");

        Instant ahora = Instant.now(clock);
        if (!sesionVigenteEnBase(sessionId, ahora)) {
            return List.of();
        }
        List<Document> invertidos = new ArrayList<>();
        for (Document doc : coleccionEventos()
                .find(Filters.and(
                        Filters.eq("session_id", sessionId),
                        Filters.gt("expires_at", Date.from(ahora))
                ))
                .sort(Sorts.descending("seq"))
                .limit(cuantos)) {
            invertidos.add(doc);
        }
        List<SessionEvent> resultado = new ArrayList<>(invertidos.size());
        for (int i = invertidos.size() - 1; i >= 0; i--) {
            resultado.add(mapearEvento(invertidos.get(i)));
        }
        return List.copyOf(resultado);
    }

    /**
     * Convierte y valida un identificador de cliente como entero positivo de 64 bits ({@link Long}).
     */
    public static Long validarIdCliente(Object valor) {
        if (valor == null || valor instanceof Boolean) {
            throw new IllegalArgumentException("Se requiere un customer_id entero positivo.");
        }
        if (valor instanceof Long l) {
            if (l < 1L) {
                throw new IllegalArgumentException("customer_id inválido: debe ser mayor que cero.");
            }
            return l;
        }
        if (valor instanceof Integer i) {
            if (i < 1) {
                throw new IllegalArgumentException("customer_id inválido: debe ser mayor que cero.");
            }
            return i.longValue();
        }
        String texto = String.valueOf(valor).trim();
        if (!ENTERO_POSITIVO.matcher(texto).matches()) {
            throw new IllegalArgumentException("customer_id inválido: debe ser un entero positivo.");
        }
        return Long.valueOf(texto);
    }

    private List<SessionEvent> leerVistaActiva(String sessionId, Date ahoraDate) {
        MongoCollection<Document> eventos = coleccionEventos();
        Document fronteraDoc = eventos
                .find(Filters.and(
                        Filters.eq("session_id", sessionId),
                        Filters.eq("event_type", EventType.COMPACTION.name()),
                        Filters.gt("expires_at", ahoraDate)
                ))
                .sort(Sorts.descending("seq"))
                .limit(1)
                .first();

        if (fronteraDoc == null) {
            List<SessionEvent> todos = new ArrayList<>();
            for (Document doc : eventos
                    .find(Filters.and(
                            Filters.eq("session_id", sessionId),
                            Filters.gt("expires_at", ahoraDate)
                    ))
                    .sort(Sorts.ascending("seq"))) {
                todos.add(mapearEvento(doc));
            }
            return todos;
        }

        long seqFrontera = fronteraDoc.getLong("seq");
        CompactionBoundary frontera = CompactionBoundary.from(mapearEvento(fronteraDoc));
        Set<String> ordenNombrados = new LinkedHashSet<>();
        ordenNombrados.addAll(frontera.pinnedEventIds());
        ordenNombrados.addAll(frontera.summaryEventIds());
        ordenNombrados.addAll(frontera.preservedEventIds());

        List<SessionEvent> vista = new ArrayList<>();
        if (!ordenNombrados.isEmpty()) {
            Map<String, SessionEvent> porId = new HashMap<>();
            for (Document doc : eventos.find(Filters.and(
                    Filters.eq("session_id", sessionId),
                    Filters.in("_id", ordenNombrados),
                    Filters.gt("expires_at", ahoraDate)
            ))) {
                porId.put(doc.getString("_id"), mapearEvento(doc));
            }
            for (String id : ordenNombrados) {
                SessionEvent nombrado = porId.get(id);
                if (nombrado != null) {
                    vista.add(nombrado);
                }
            }
        }

        List<Bson> filtroPosteriores = new ArrayList<>();
        filtroPosteriores.add(Filters.eq("session_id", sessionId));
        filtroPosteriores.add(Filters.gt("seq", seqFrontera));
        filtroPosteriores.add(Filters.gt("expires_at", ahoraDate));
        if (!ordenNombrados.isEmpty()) {
            filtroPosteriores.add(Filters.nin("_id", ordenNombrados));
        }
        for (Document doc : eventos.find(Filters.and(filtroPosteriores)).sort(Sorts.ascending("seq"))) {
            vista.add(mapearEvento(doc));
        }
        return vista;
    }

    private boolean sesionVigenteEnBase(String sessionId, Instant ahora) {
        Document doc = coleccionSesiones()
                .find(Filters.and(
                        Filters.eq("_id", sessionId),
                        Filters.gt("expires_at", Date.from(ahora))
                ))
                .projection(Projections.include("expires_at", "metadata"))
                .first();
        return doc != null && esSesionVigente(doc, ahora);
    }

    private static boolean esSesionVigente(Document doc, Instant ahora) {
        if (esSinCaducidad(doc)) {
            return true;
        }
        Instant expira = leerCaducidad(doc);
        return expira != null && expira.isAfter(ahora);
    }

    private static boolean esSinCaducidad(Document doc) {
        Document meta = doc.get("metadata", Document.class);
        return meta != null && Boolean.TRUE.equals(meta.getBoolean(MARCA_SIN_CADUCIDAD));
    }

    private Date calcularCaducidadAlEscribir(Document sesionActual, Instant ahora) {
        if (esSinCaducidad(sesionActual)) {
            return Date.from(FECHA_SIN_CADUCIDAD);
        }
        Instant expiraActual = leerCaducidad(sesionActual);
        if (expiraActual != null && !expiraActual.isAfter(ahora)) {
            return sesionActual.getDate("expires_at");
        }
        return Date.from(ahora.truncatedTo(ChronoUnit.MILLIS).plus(duracionCaducidad));
    }

    private static Date resolverFechaCaducidadParaGuardar(@Nullable Instant expiresAt) {
        return Date.from(expiresAt != null ? expiresAt : FECHA_SIN_CADUCIDAD);
    }

    private static Document construirMetadataSesion(
            Map<String, Object> entrada,
            Instant createdAt,
            @Nullable Instant expiresAt
    ) {
        Document meta = new Document();
        for (Map.Entry<String, Object> par : entrada.entrySet()) {
            String clave = par.getKey();
            Object valor = par.getValue();
            if (valor == null || MARCAS_INTERNAS_SESION.contains(clave)) {
                continue;
            }
            if (METADATA_CUSTOMER_ID.equals(clave)) {
                meta.put(METADATA_CUSTOMER_ID, validarIdCliente(valor));
            } else {
                meta.put(clave, normalizarValorBson(valor));
            }
        }

        Object principalWellmart = meta.get(METADATA_PRINCIPAL_WELLMART);
        if (principalWellmart != null) {
            String texto = String.valueOf(principalWellmart).trim();
            if (texto.isEmpty()) {
                throw new IllegalArgumentException("metadata.principal_name no puede estar vacío.");
            }
            meta.put(METADATA_PRINCIPAL_WELLMART, texto);
        } else if (meta.containsKey(SessionAttributes.PRINCIPAL_NAME)) {
            String texto = String.valueOf(meta.get(SessionAttributes.PRINCIPAL_NAME));
            meta.put(METADATA_PRINCIPAL_WELLMART, texto.isEmpty() ? PRINCIPAL_VACIO : texto);
            meta.put(MARCA_PRINCIPAL_SPRING_AI, true);
        } else {
            meta.put(METADATA_PRINCIPAL_WELLMART, PRINCIPAL_ANONIMO);
            meta.put(MARCA_PRINCIPAL_ANONIMO, true);
        }

        if (expiresAt == null) {
            meta.put(MARCA_SIN_CADUCIDAD, true);
        } else if (tieneSubMilisegundos(expiresAt)) {
            meta.put(MARCA_NANOS_EXPIRES, expiresAt.getNano());
        }
        if (tieneSubMilisegundos(createdAt)) {
            meta.put(MARCA_NANOS_CREATED, createdAt.getNano());
        }
        return meta;
    }

    private static Session mapearSesion(Document doc) {
        Instant createdAt = leerFecha(doc, "created_at", MARCA_NANOS_CREATED);
        Instant expiresAt = leerCaducidad(doc);

        Document metaDoc = doc.get("metadata", Document.class);
        Map<String, Object> metaLimpia = new LinkedHashMap<>();
        if (metaDoc != null) {
            boolean ocultarPrincipalWellmart = Boolean.TRUE.equals(metaDoc.getBoolean(MARCA_PRINCIPAL_ANONIMO))
                    || Boolean.TRUE.equals(metaDoc.getBoolean(MARCA_PRINCIPAL_SPRING_AI));
            for (Map.Entry<String, Object> par : metaDoc.entrySet()) {
                String clave = par.getKey();
                if (MARCAS_INTERNAS_SESION.contains(clave)) {
                    continue;
                }
                if (ocultarPrincipalWellmart && METADATA_PRINCIPAL_WELLMART.equals(clave)) {
                    continue;
                }
                metaLimpia.put(clave, par.getValue());
            }
        }

        return Session.builder()
                .id(doc.getString("_id"))
                .createdAt(createdAt)
                .expiresAt(expiresAt)
                .metadata(metaLimpia)
                .build();
    }

    private Document construirDocumentoEvento(SessionEvent event, long seq, Date expiresAt) {
        SessionEventCodec.EncodedEvent codificado = codec.encode(event);
        Map<String, Object> payloadMap = codec.fromJsonMap(codificado.payload());
        Document metadataDoc = construirMetadataEvento(event.getMetadata(), event.getTimestamp());

        Document doc = new Document()
                .append("_id", event.getId())
                .append("session_id", event.getSessionId())
                .append("seq", seq)
                .append("timestamp", Date.from(event.getTimestamp()))
                .append("event_type", codificado.type().name())
                .append("payload", new Document(payloadMap))
                .append("metadata", metadataDoc)
                .append("expires_at", expiresAt);

        if (codificado.messageType() != null) {
            doc.append("message_type", codificado.messageType().name());
        }
        if (codificado.text() != null) {
            doc.append("message_content", codificado.text());
        }
        return doc;
    }

    private SessionEvent mapearEvento(Document doc) {
        EventType tipo = EventType.of(doc.getString("event_type"));
        String messageTypeStr = doc.getString("message_type");
        MessageType tipoMensaje = messageTypeStr != null ? MessageType.valueOf(messageTypeStr) : null;
        String textoMensaje = doc.getString("message_content");
        Document payloadDoc = doc.get("payload", Document.class);
        String payloadJson = payloadDoc != null ? codec.toJson(payloadDoc) : "{}";

        Instant timestamp = leerFecha(doc, "timestamp", MARCA_NANOS_TIMESTAMP);
        Document metaDoc = doc.get("metadata", Document.class);
        Map<String, Object> metaLimpia = new LinkedHashMap<>();
        if (metaDoc != null) {
            for (Map.Entry<String, Object> par : metaDoc.entrySet()) {
                if (!MARCA_NANOS_TIMESTAMP.equals(par.getKey())) {
                    metaLimpia.put(par.getKey(), par.getValue());
                }
            }
        }

        SessionEventCodec.EncodedEvent codificado =
                new SessionEventCodec.EncodedEvent(tipo, tipoMensaje, textoMensaje, payloadJson);
        return codec.decode(codificado)
                .id(doc.getString("_id"))
                .sessionId(doc.getString("session_id"))
                .timestamp(timestamp)
                .metadata(metaLimpia)
                .build();
    }

    private static Document construirMetadataEvento(Map<String, Object> entrada, Instant timestamp) {
        Document meta = new Document();
        for (Map.Entry<String, Object> par : entrada.entrySet()) {
            String clave = par.getKey();
            Object valor = par.getValue();
            if (valor == null || MARCA_NANOS_TIMESTAMP.equals(clave)) {
                continue;
            }
            if (CLAVES_ARREGLO_NO_VACIO_EVENTO.contains(clave) && valor instanceof List<?> lista && lista.isEmpty()) {
                continue;
            }
            meta.put(clave, normalizarValorBson(valor));
        }
        if (tieneSubMilisegundos(timestamp)) {
            meta.put(MARCA_NANOS_TIMESTAMP, timestamp.getNano());
        }
        return meta;
    }

    private static Object normalizarValorBson(Object valor) {
        if (valor instanceof Instant instante) {
            return Date.from(instante);
        }
        if (valor instanceof Map<?, ?> mapa) {
            Document doc = new Document();
            for (Map.Entry<?, ?> par : mapa.entrySet()) {
                if (par.getKey() != null && par.getValue() != null) {
                    doc.put(String.valueOf(par.getKey()), normalizarValorBson(par.getValue()));
                }
            }
            return doc;
        }
        if (valor instanceof List<?> lista) {
            List<Object> resultado = new ArrayList<>(lista.size());
            for (Object elemento : lista) {
                resultado.add(elemento != null ? normalizarValorBson(elemento) : null);
            }
            return resultado;
        }
        return valor;
    }

    private static List<Double> validarVectorTitulo(List<Double> vector) {
        if (vector.size() != DIMENSIONES_TITULO) {
            throw new IllegalArgumentException(
                    "El vector del título debe tener exactamente " + DIMENSIONES_TITULO + " dimensiones.");
        }
        List<Double> salida = new ArrayList<>(DIMENSIONES_TITULO);
        for (Double componente : vector) {
            if (componente == null || !Double.isFinite(componente)) {
                throw new IllegalArgumentException("El vector del título contiene un componente nulo o no finito.");
            }
            salida.add(Double.valueOf(componente.doubleValue()));
        }
        return salida;
    }

    private static @Nullable Instant leerCaducidad(Document doc) {
        if (esSinCaducidad(doc)) {
            return null;
        }
        return leerFecha(doc, "expires_at", MARCA_NANOS_EXPIRES);
    }

    private static Instant leerFecha(Document doc, String campoFecha, String marcaNanos) {
        Date fecha = Objects.requireNonNull(doc.getDate(campoFecha), () -> "Falta campo de fecha: " + campoFecha);
        Instant base = fecha.toInstant();
        Document meta = doc.get("metadata", Document.class);
        if (meta != null && meta.get(marcaNanos) instanceof Number nanos) {
            return Instant.ofEpochSecond(base.getEpochSecond(), nanos.longValue());
        }
        return base;
    }

    private static boolean tieneSubMilisegundos(Instant instante) {
        return instante.getNano() % 1_000_000 != 0;
    }

    /** Cliente de una conversación, o {@code null} en una consulta general. */
    private static @Nullable Long clienteDe(Document sesion) {
        Document metadata = sesion.get("metadata", Document.class);
        Object valor = metadata != null ? metadata.get(METADATA_CUSTOMER_ID) : null;
        return valor instanceof Number numero ? numero.longValue() : null;
    }

    private MongoCollection<Document> coleccionSesiones() {
        return databaseFactory.getMongoDatabase().getCollection(COLECCION_SESSION);
    }

    private MongoCollection<Document> coleccionEventos() {
        return databaseFactory.getMongoDatabase().getCollection(COLECCION_SESSION_EVENT);
    }

    private <T> T enTransaccion(OperacionTransaccional<T> operacion) {
        try (ClientSession clientSession = databaseFactory.getSession(ClientSessionOptions.builder().build())) {
            TransactionBody<T> cuerpo = () -> operacion.ejecutar(clientSession, databaseFactory.getMongoDatabase());
            return clientSession.withTransaction(cuerpo);
        } catch (RuntimeException ex) {
            log.debug("Operación transaccional de memoria abortada: {}", ex.getMessage());
            throw ex;
        }
    }

    @FunctionalInterface
    private interface OperacionTransaccional<T> {
        T ejecutar(ClientSession clientSession, MongoDatabase database);
    }
}
