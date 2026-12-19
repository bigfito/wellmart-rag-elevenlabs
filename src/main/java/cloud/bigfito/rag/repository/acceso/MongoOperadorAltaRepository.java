package cloud.bigfito.rag.repository.acceso;

import java.util.List;

import cloud.bigfito.rag.config.acceso.AccesoProperties;
import cloud.bigfito.rag.model.acceso.ExcepcionAltaOperadores;
import cloud.bigfito.rag.model.acceso.ExcepcionAltaOperadores.Codigo;
import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.model.acceso.ResultadoAltaOperadores;
import com.mongodb.ConnectionString;
import com.mongodb.MongoException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.result.UpdateResult;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/**
 * Repositorio del perfil {@code seed} que se conecta mediante {@code wellmart.acceso.alta.uri}
 * ({@code wellmart_alta}) y realiza operaciones {@code upsert} con documentos BSON puros para
 * respetar el esquema cerrado de {@code USUARIO} sin campo {@code _class} (RF-38).
 */
@Repository
@Profile("seed")
public class MongoOperadorAltaRepository implements OperadorAltaRepository {

    private static final Logger log = LoggerFactory.getLogger(MongoOperadorAltaRepository.class);
    private static final String USUARIO_SOLO_LECTURA_APP = "wellmart_app";

    private final AccesoProperties properties;
    private final String baseDatosPorOmision;

    public MongoOperadorAltaRepository(
            AccesoProperties properties,
            @Value("${spring.mongodb.database:wellmart}") String baseDatosPorOmision
    ) {
        this.properties = properties;
        this.baseDatosPorOmision = baseDatosPorOmision;
    }

    @Override
    public ResultadoAltaOperadores guardarTodos(List<OperadorRegistrado> operadores) {
        ConnectionString connectionString = validarYConstruirCadenaConexion(properties.alta().uri());
        String nombreBase = resolverNombreBase(connectionString, baseDatosPorOmision);

        int insertados = 0;
        int actualizados = 0;

        try (MongoClient cliente = MongoClients.create(connectionString)) {
            MongoCollection<Document> coleccion = cliente
                    .getDatabase(nombreBase)
                    .getCollection(MongoOperadorLecturaRepository.COLECCION_USUARIO);

            for (OperadorRegistrado operador : operadores) {
                Document camposCerrados = construirCamposDocumento(operador);
                Document operacionSet = new Document("$set", camposCerrados);
                UpdateResult resultado = coleccion.updateOne(
                        Filters.eq("username", operador.username()),
                        operacionSet,
                        new UpdateOptions().upsert(true)
                );
                if (resultado.getUpsertedId() != null) {
                    insertados++;
                } else {
                    actualizados++;
                }
            }
        } catch (MongoException ex) {
            log.error("Fallo de MongoDB al registrar operadores en la colección USUARIO (código={}).", ex.getCode());
            throw new ExcepcionAltaOperadores(
                    Codigo.FALLO_PERSISTENCIA,
                    "No se pudieron registrar los operadores en MongoDB (código " + ex.getCode() + ").",
                    ex
            );
        }

        return new ResultadoAltaOperadores(insertados, actualizados, operadores.size());
    }

    /**
     * Construye el subdocumento exacto para {@code $set} conteniendo únicamente los tres campos
     * permitidos por el validador de {@code USUARIO} (nunca {@code _class} ni {@code password}).
     */
    public static Document construirCamposDocumento(OperadorRegistrado operador) {
        Document doc = new Document();
        doc.put("username", operador.username());
        doc.put("passwordHash", operador.passwordHash());
        doc.put("displayName", operador.displayName());
        return doc;
    }

    public static ConnectionString validarYConstruirCadenaConexion(String uriCruda) {
        if (uriCruda == null || uriCruda.isBlank()) {
            throw new ExcepcionAltaOperadores(
                    Codigo.CONFIGURACION_INCOMPLETA,
                    "Configura MONGODB_ATLAS_ALTA_URI en Atlas o MONGODB_ALTA_URI en local para ejecutar seed."
            );
        }

        final ConnectionString cs;
        try {
            cs = new ConnectionString(uriCruda.trim());
        } catch (IllegalArgumentException ex) {
            throw new ExcepcionAltaOperadores(
                    Codigo.CONFIGURACION_INCOMPLETA,
                    "La cadena de conexión configurada para el alta de operadores no tiene un formato MongoDB válido."
            );
        }

        if (USUARIO_SOLO_LECTURA_APP.equalsIgnoreCase(cs.getUsername())) {
            throw new ExcepcionAltaOperadores(
                    Codigo.CREDENCIALES_MONGO_NO_PERMITIDAS,
                    "El alta de operadores debe conectarse con wellmart_alta (wellmart.acceso.alta.uri), nunca con wellmart_app."
            );
        }

        return cs;
    }

    static String resolverNombreBase(ConnectionString connectionString, String respaldo) {
        String baseUri = connectionString.getDatabase();
        if (baseUri != null && !baseUri.isBlank()) {
            return baseUri;
        }
        return (respaldo != null && !respaldo.isBlank()) ? respaldo.trim() : "wellmart";
    }
}
