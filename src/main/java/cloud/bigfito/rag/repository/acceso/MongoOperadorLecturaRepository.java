package cloud.bigfito.rag.repository.acceso;

import java.util.Optional;

import cloud.bigfito.rag.model.acceso.NormalizadorOperador;
import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

/**
 * Implementación sobre {@link MongoTemplate} que ejecuta una sola lectura indexada sobre la
 * colección {@code USUARIO} usando el usuario de solo lectura {@code wellmart_app} (RF-29).
 */
@Repository
public class MongoOperadorLecturaRepository implements OperadorLecturaRepository {

    public static final String COLECCION_USUARIO = "USUARIO";

    private final MongoTemplate mongoTemplate;

    public MongoOperadorLecturaRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Optional<OperadorRegistrado> buscarPorUsername(String usernameNormalizado) {
        String limpio = NormalizadorOperador.normalizarUsername(usernameNormalizado);
        if (limpio.isEmpty()) {
            return Optional.empty();
        }

        Query consulta = Query.query(Criteria.where("username").is(limpio));
        consulta.fields()
                .include("username")
                .include("passwordHash")
                .include("displayName");

        Document doc = mongoTemplate.findOne(consulta, Document.class, COLECCION_USUARIO);
        if (doc == null) {
            return Optional.empty();
        }

        String username = doc.getString("username");
        String passwordHash = doc.getString("passwordHash");
        String displayName = doc.getString("displayName");
        if (username == null || passwordHash == null || displayName == null) {
            return Optional.empty();
        }

        return Optional.of(new OperadorRegistrado(username, passwordHash, displayName));
    }
}
