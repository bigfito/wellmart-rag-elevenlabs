package cloud.bigfito.rag;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import com.mongodb.MongoException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Seguridad real de usuarios mínimos (RF-09), sin confirmar cambios. */
@SpringBootTest
class SeguridadRf09IT {

    private static final List<Double> VECTOR_UNITARIO = nuevoVectorUnitario();

    @Autowired
    private javax.sql.DataSource dataSource;

    @Value("${spring.mongodb.uri}")
    private String mongoUri;

    @Value("${wellmart.acceso.alta.uri}")
    private String mongoAltaUri;

    @Value("${spring.datasource.url}")
    private String postgresUrl;

    @Value("${POSTGRES_USER}")
    private String postgresUser;

    @Value("${POSTGRES_PASSWORD}")
    private String postgresPassword;

    private MongoClient mongoClient;
    private MongoDatabase base;

    @BeforeEach
    void abrirMongoDeAplicacion() {
        mongoClient = MongoClients.create(mongoUri);
        base = mongoClient.getDatabase("wellmart");
    }

    @AfterEach
    void cerrarMongo() {
        if (mongoClient != null) {
            mongoClient.close();
        }
    }

    @Test
    void catalogoYPermisosDeDieciochoObjetosConControlPositivoDelDueno() throws Exception {
        try (Connection dueno = abrirConexionDueno()) {
            List<ObjetoRetail> objetos = objetosRetail(dueno);
            assertThat(objetos).hasSize(18);
            assertThat(objetos).filteredOn(objeto -> objeto.tipo().equals("r")).hasSize(12);
            assertThat(objetos).filteredOn(objeto -> objeto.tipo().equals("v")).hasSize(6);

            for (ObjetoRetail objeto : objetos) {
                for (String privilegio : List.of("INSERT", "UPDATE", "DELETE", "TRUNCATE")) {
                    assertThat(tienePrivilegio(dueno, "wellmart_copilot", objeto.nombre(), privilegio))
                            .as("wellmart_copilot %s %s", privilegio, objeto.nombre()).isFalse();
                }
                boolean esperadoSelect = objeto.tipo().equals("v");
                assertThat(tienePrivilegio(dueno, "wellmart_copilot", objeto.nombre(), "SELECT"))
                        .as("SELECT en %s", objeto.nombre()).isEqualTo(esperadoSelect);
                if (objeto.tipo().equals("r")) {
                    for (String privilegio : List.of("INSERT", "UPDATE", "DELETE", "TRUNCATE")) {
                        assertThat(tienePrivilegio(dueno, postgresUser, objeto.nombre(), privilegio))
                                .as("dueño %s %s", privilegio, objeto.nombre()).isTrue();
                    }
                }
            }
        }
    }

    @Test
    void operacionesRealesEnLasDoceTablasExigen42501() throws Exception {
        try (Connection copilot = dataSource.getConnection(); Connection dueno = abrirConexionDueno()) {
            copilot.setAutoCommit(false);
            for (ObjetoRetail objeto : objetosRetail(dueno)) {
                if (!objeto.tipo().equals("r")) {
                    continue;
                }
                String columna = primeraColumna(dueno, objeto.nombre());
                for (String operacion : List.of("SELECT", "INSERT", "UPDATE", "DELETE")) {
                    String sql = switch (operacion) {
                        case "SELECT" -> "SELECT " + columna + " FROM retail." + objeto.nombre() + " LIMIT 1";
                        case "INSERT" -> "INSERT INTO retail." + objeto.nombre() + " DEFAULT VALUES";
                        case "UPDATE" -> "UPDATE retail." + objeto.nombre() + " SET " + columna + " = " + columna + " WHERE false";
                        default -> "DELETE FROM retail." + objeto.nombre() + " WHERE false";
                    };
                    assertThatThrownBy(() -> ejecutarYRevertir(copilot, sql))
                            .as("%s en retail.%s", operacion, objeto.nombre())
                            .isInstanceOf(PSQLException.class)
                            .satisfies(error -> assertThat(((PSQLException) error).getSQLState()).isEqualTo("42501"));
                }
            }
        }
    }

    private record ObjetoRetail(String nombre, String tipo) {
    }

    @Test
    void wellmartAppSoloRecibeUnauthorizedEnEscriturasYBorrados() {
        for (String coleccion : List.of("faq", "policy", "USUARIO")) {
            MongoCollection<Document> objetivo = base.getCollection(coleccion);
            Document filtro = new Document("_id", "PRUEBA-RF09-ID-INEXISTENTE");
            Document invalido = new Document("_id", "PRUEBA-RF09-ID-INEXISTENTE").append("sinPermiso", true);
            exigeUnauthorized(() -> objetivo.insertOne(invalido));
            exigeUnauthorized(() -> objetivo.updateOne(filtro, new Document("$set", new Document("sinPermiso", true))));
            exigeUnauthorized(() -> objetivo.deleteOne(filtro));
        }

        exigeUnauthorized(() -> base.getCollection("rf09_coleccion_inexistente").drop());
        exigeUnauthorized(() -> base.runCommand(
                new Document("dropIndexes", "faq").append("index", "indice_que_no_existe")
        ));
    }

    @Test
    void controlesPositivosDemuestranQueLasOperacionesSiPuedenPermitirse() {
        try (MongoClient alta = MongoClients.create(mongoAltaUri)) {
            MongoDatabase baseAlta = alta.getDatabase("wellmart");
            Document filtro = new Document("_id", "PRUEBA-RF09-ID-INEXISTENTE");
            assertThatCode(() -> baseAlta.getCollection("USUARIO")
                    .updateOne(filtro, new Document("$set", new Document("displayName", "No se escribe"))))
                    .doesNotThrowAnyException();
        }
        assertThatCode(() -> base.getCollection("session")
                .deleteOne(new Document("_id", "PRUEBA-RF09-ID-INEXISTENTE")))
                .doesNotThrowAnyException();
    }

    private static void exigeUnauthorized(Runnable operacion) {
        assertThatThrownBy(operacion::run)
                .isInstanceOf(MongoException.class)
                .satisfies(error -> assertThat(((MongoException) error).getCode()).isEqualTo(13));
    }

    @Test
    void wellmartAppSoloLeeUsuarios() {
        assertThatCode(() -> base.getCollection("USUARIO").find().limit(1).first()).doesNotThrowAnyException();
    }

    @Test
    void wellmartAppEjecutaLasTresBusquedasDelHistorial() {
        Document condicionTexto = new Document("text",
                new Document("query", "pedido").append("path", "metadata.title"));
        Document filtroCliente = new Document("equals",
                new Document("path", "metadata.customer_id").append("value", 1));
        Document filtroFecha = new Document("range",
                new Document("path", "expires_at").append("gt", new Date(0)));
        Document texto = new Document("index", "session_text_index")
                .append("compound", new Document("must", List.of(condicionTexto))
                        .append("filter", List.of(filtroCliente, filtroFecha)));
        Document semantica = new Document("index", "session_vector_index")
                .append("path", "title_embedding")
                .append("queryVector", VECTOR_UNITARIO)
                .append("exact", true)
                .append("limit", 5)
                .append("filter", new Document("$and", List.of(
                        new Document("metadata.customer_id", 1),
                        new Document("expires_at", new Document("$gt", new Date(0))))));

        assertThatCode(() -> base.getCollection("session").aggregate(List.of(new Document("$search", texto))).first())
                .doesNotThrowAnyException();
        assertThatCode(() -> base.getCollection("session").aggregate(List.of(new Document("$vectorSearch", semantica))).first())
                .doesNotThrowAnyException();

        Document fusion = new Document("input", java.util.Map.of("pipelines", java.util.Map.of(
                "semantica", List.of(new Document("$vectorSearch", semantica)),
                "texto", List.of(new Document("$search", texto), new Document("$limit", 5))
        )));
        assertThatCode(() -> base.getCollection("session").aggregate(List.of(new Document("$rankFusion", fusion), new Document("$limit", 5))).first())
                .doesNotThrowAnyException();
    }

    @Test
    void herramientasDelModeloNoContienenEscrituras() throws Exception {
        Path raiz = Path.of("src/main/java/cloud/bigfito/rag");
        for (String carpeta : List.of("service/copiloto/herramientas", "repository/copiloto/herramientas")) {
            try (var rutas = Files.walk(raiz.resolve(carpeta))) {
                for (Path archivo : rutas.filter(Files::isRegularFile).toList()) {
                    String codigo = Files.readString(archivo)
                            .replaceAll("(?s)/\\*.*?\\*/", "")
                            .replaceAll("//[^\\n]*", "");
                    assertThat(codigo)
                            .doesNotContain("INSERT ", "UPDATE ", "DELETE ", "insertOne", "insertMany",
                                    "updateOne", "updateMany", "deleteOne", "deleteMany", "dropIndex", "createCollection");
                }
            }
        }
    }

    private static List<Double> nuevoVectorUnitario() {
        List<Double> vector = new ArrayList<>(java.util.Collections.nCopies(1024, 0.0d));
        vector.set(0, 1.0d);
        return vector;
    }

    private Connection abrirConexionDueno() throws Exception {
        return java.sql.DriverManager.getConnection(postgresUrl, postgresUser, postgresPassword);
    }

    private static boolean tienePrivilegio(
            Connection conexion,
            String rol,
            String objeto,
            String privilegio
    ) throws Exception {
        String sql = """
                SELECT has_table_privilege(?, c.oid, ?)
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname = 'retail' AND c.relname = ?
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setString(1, rol);
            consulta.setString(2, privilegio);
            consulta.setString(3, objeto);
            try (ResultSet rs = consulta.executeQuery()) {
                assertThat(rs.next()).isTrue();
                return rs.getBoolean(1);
            }
        }
    }

    private static void ejecutarYRevertir(Connection conexion, String sql) throws Exception {
        try (Statement sentencia = conexion.createStatement()) {
            sentencia.execute("SET TRANSACTION READ WRITE");
            sentencia.execute(sql);
        } finally {
            conexion.rollback();
        }
    }

    private static List<ObjetoRetail> objetosRetail(Connection conexion) throws Exception {
        List<ObjetoRetail> objetos = new ArrayList<>();
        String sql = """
                SELECT c.relname, c.relkind
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname = 'retail' AND c.relkind IN ('r', 'v')
                 ORDER BY c.relname
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql); ResultSet rs = consulta.executeQuery()) {
            while (rs.next()) {
                objetos.add(new ObjetoRetail(rs.getString(1), rs.getString(2)));
            }
        }
        assertThat(objetos).isNotEmpty();
        return objetos;
    }

    private static String primeraColumna(Connection conexion, String objeto) throws Exception {
        String sql = """
                SELECT a.attname
                  FROM pg_attribute a
                  JOIN pg_class c ON c.oid = a.attrelid
                  JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname = 'retail' AND c.relname = ?
                   AND a.attnum > 0 AND NOT a.attisdropped
                 ORDER BY a.attnum LIMIT 1
                """;
        try (PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setString(1, objeto);
            try (ResultSet rs = consulta.executeQuery()) {
                assertThat(rs.next()).isTrue();
                return rs.getString(1);
            }
        }
    }
}
