package cloud.bigfito.rag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración de Acceso contra el MongoDB real (RF-29, RF-36, RF-37, RF-38 y RF-39):
 * <ul>
 *   <li>Utiliza exclusivamente operadores propios de prueba ({@code prueba.it.uno} a
 *       {@code prueba.it.cuatro}) y comprueba al inicio y al final que los {@code passwordHash}
 *       de los cuatro operadores de la demostración permanecen intactos.</li>
 *   <li>Doble ejecución del perfil {@code seed} con {@code MONGODB_ALTA_URI}, verificando los 4
 *       documentos de prueba, hashes BCrypt costo 12 ({@code $2a$12$} o {@code $2b$12$}) y
 *       ausencia de {@code _class} o campos extra.</li>
 *   <li>Inicio de sesión real con {@code wellmart_app}, contraseña incorrecta y usuario inexistente.</li>
 *   <li>Comparación de tiempos de respuesta entre usuario inexistente (20 intentos) y contraseña
 *       incorrecta (20 intentos), comprobando que sus promedios difieren en menos de 30 %.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.ai.anthropic.api-key=clave-simulada-integracion"
})
class AccesoIntegracionIT {

    private static final Logger log = LoggerFactory.getLogger(AccesoIntegracionIT.class);

    private static final String COLECCION_USUARIO = "USUARIO";
    private static final Pattern PATRON_BCRYPT_12 =
            Pattern.compile("^\\$2[ab]\\$12\\$[./A-Za-z0-9]{53}\\z");
    private static final String ALFABETO =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private static final List<String> OPERADORES_DEMOSTRACION = List.of(
            "ines.molinari", "maria.lopez", "raul.ceballos", "teresa.aguilar"
    );

    private record OperadorPrueba(String usernameCrudoPrimeraCorrida, String usernameNormalizado, String displayName) {
    }

    private static final List<OperadorPrueba> OPERADORES_PRUEBA = List.of(
            new OperadorPrueba("  PRUEBA.IT.UNO  ", "prueba.it.uno", "Prueba IT Uno"),
            new OperadorPrueba("Prueba.It.Dos", "prueba.it.dos", "Prueba IT Dos"),
            new OperadorPrueba("  prueba.it.tres ", "prueba.it.tres", "Prueba IT Tres"),
            new OperadorPrueba("PRUEBA.IT.CUATRO", "prueba.it.cuatro", "Prueba IT Cuatro")
    );

    private static final List<String> USERNAMES_PRUEBA = OPERADORES_PRUEBA.stream()
            .map(OperadorPrueba::usernameNormalizado)
            .sorted()
            .toList();

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatModel chatModel;

    private final List<Path> archivosTemporales = new ArrayList<>();

    @AfterEach
    void borrarArchivosTemporales() throws IOException {
        for (Path archivo : archivosTemporales) {
            Files.deleteIfExists(archivo);
        }
        archivosTemporales.clear();
    }

    @Test
    void operadoresDeLaSuiteDeIntegracionNoIncluyenOperadoresDeLaDemostracion() throws Exception {
        List<String> usadosEnSuite = OPERADORES_PRUEBA.stream()
                .map(OperadorPrueba::usernameNormalizado)
                .toList();
        assertThat(usadosEnSuite)
                .as("La suite de integración no debe tocar a los cuatro operadores de la demostración")
                .doesNotContainAnyElementsOf(OPERADORES_DEMOSTRACION);

        // Consulta de solo lectura (wellmart_app) sobre los cuatro operadores de la demostración
        Map<String, String> hashesDemo = leerHashesOperadoresDemostracion();
        assertThat(hashesDemo.keySet())
                .as("Los cuatro operadores de la demostración deben permanecer registrados en USUARIO")
                .containsExactlyElementsOf(OPERADORES_DEMOSTRACION);
        for (Map.Entry<String, String> entrada : hashesDemo.entrySet()) {
            assertThat(entrada.getValue())
                    .as("El passwordHash de %s debe conservar formato BCrypt costo 12", entrada.getKey())
                    .matches(PATRON_BCRYPT_12);
        }
        comprobarHuellaEntreEjecucionesSiSeIndica(hashesDemo);
    }

    @Test
    void altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion() throws Exception {
        // 0. Captura inicial de los passwordHash de los cuatro operadores de la demostración
        Map<String, String> hashesDemoAntes = leerHashesOperadoresDemostracion();

        // 1. Primera ejecución del perfil seed (con nombres preliminares y mayúsculas/espacios en username)
        Map<String, String> clavesPrimeraCorrida = generarMapaClavesAleatorias();
        Path jsonPrimeraCorrida = escribirJsonTemporal(clavesPrimeraCorrida, true);
        ejecutarPerfilSeedReal(jsonPrimeraCorrida);
        Files.deleteIfExists(jsonPrimeraCorrida);

        List<Document> trasPrimera = leerDocumentosOperadoresPruebaOrdenados();
        assertThat(trasPrimera).hasSize(4);

        // 2. Segunda ejecución del perfil seed (actualiza hashes y displayName definitivos sin duplicar)
        Map<String, String> clavesDefinitivas = generarMapaClavesAleatorias();
        Path jsonSegundaCorrida = escribirJsonTemporal(clavesDefinitivas, false);
        ejecutarPerfilSeedReal(jsonSegundaCorrida);
        Files.deleteIfExists(jsonSegundaCorrida);
        assertThat(Files.exists(jsonPrimeraCorrida)).isFalse();
        assertThat(Files.exists(jsonSegundaCorrida)).isFalse();

        List<Document> documentosPruebaFinales = leerDocumentosOperadoresPruebaOrdenados();
        assertThat(documentosPruebaFinales)
                .as("Después de ejecutar el alta dos veces deben existir exactamente los 4 operadores de prueba")
                .hasSize(4);

        assertThat(documentosPruebaFinales)
                .extracting(doc -> doc.getString("username"))
                .containsExactlyElementsOf(USERNAMES_PRUEBA);

        for (Document doc : documentosPruebaFinales) {
            assertThat(doc.keySet())
                    .as("El documento de USUARIO debe ser cerrado y no contener _class ni campos extra")
                    .containsExactlyInAnyOrder("_id", "username", "passwordHash", "displayName");

            String hash = doc.getString("passwordHash");
            assertThat(hash)
                    .as("El hash debe ser BCrypt costo 12 sin prefijo {bcrypt}")
                    .matches(PATRON_BCRYPT_12);
        }

        Document docUno = documentosPruebaFinales.stream()
                .filter(d -> "prueba.it.uno".equals(d.getString("username")))
                .findFirst()
                .orElseThrow();
        assertThat(docUno.getString("displayName")).isEqualTo("Prueba IT Uno");

        // 3. Inicio de sesión real con uno de los operadores de prueba, contraseña incorrecta y usuario inexistente
        String claveUno = clavesDefinitivas.get("prueba.it.uno");
        String claveIncorrecta = generarClaveAleatoria(18) + "!";

        // La clave de la primera corrida ya no debe servir tras la actualización de la segunda corrida
        mockMvc.perform(peticionLogin("prueba.it.uno", clavesPrimeraCorrida.get("prueba.it.uno"), "10.77.0.1"))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        // Contraseña incorrecta -> /login?error
        mockMvc.perform(peticionLogin("prueba.it.uno", claveIncorrecta, "10.77.0.2"))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        // Usuario inexistente -> /login?error
        mockMvc.perform(peticionLogin("operador.no.registrado", claveIncorrecta, "10.77.0.3"))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        // Inicio de sesión real exitoso con normalización -> /home mostrando "Prueba IT Uno"
        MvcResult loginExitoso = mockMvc.perform(peticionLogin("  Prueba.It.Uno ", claveUno, "10.77.0.4"))
                .andExpect(authenticated().withUsername("prueba.it.uno"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"))
                .andReturn();

        MockHttpSession sesionUno = (MockHttpSession) loginExitoso.getRequest().getSession(false);
        assertThat(sesionUno).isNotNull();

        mockMvc.perform(get("/home").session(sesionUno))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Prueba IT Uno")))
                .andExpect(content().string(containsString("Cerrar sesión")));

        // 4. Medición de tiempos: 20 intentos de usuario inexistente vs 20 de contraseña incorrecta
        for (int w = 1; w <= 2; w++) {
            mockMvc.perform(peticionLogin("prueba.it.cuatro", claveIncorrecta, "10.80.0." + w))
                    .andExpect(redirectedUrl("/login?error"));
            mockMvc.perform(peticionLogin("calentamiento.inexistente." + w, claveIncorrecta, "10.81.0." + w))
                    .andExpect(redirectedUrl("/login?error"));
        }
        mockMvc.perform(peticionLogin("prueba.it.cuatro", clavesDefinitivas.get("prueba.it.cuatro"), "10.80.0.99"))
                .andExpect(authenticated().withUsername("prueba.it.cuatro"));

        long sumaNanosIncorrecta = 0L;
        long sumaNanosInexistente = 0L;
        int totalIntentosPorCaso = 20;

        for (int i = 1; i <= totalIntentosPorCaso; i++) {
            if (i == 17) {
                for (int k = 0; k < OPERADORES_PRUEBA.size(); k++) {
                    String userReset = OPERADORES_PRUEBA.get(k).usernameNormalizado();
                    mockMvc.perform(peticionLogin(userReset, clavesDefinitivas.get(userReset), "10.85.0." + (k + 1)))
                            .andExpect(authenticated().withUsername(userReset));
                }
            }

            String usuarioExistente = OPERADORES_PRUEBA.get((i - 1) % OPERADORES_PRUEBA.size()).usernameNormalizado();
            String usuarioInexistente = "operador.ausente." + i;
            String ipExistente = "10.82.1." + i;
            String ipInexistente = "10.83.2." + i;

            long t0Incorrecta = System.nanoTime();
            mockMvc.perform(peticionLogin(usuarioExistente, claveIncorrecta, ipExistente))
                    .andExpect(unauthenticated())
                    .andExpect(redirectedUrl("/login?error"));
            sumaNanosIncorrecta += (System.nanoTime() - t0Incorrecta);

            long t0Inexistente = System.nanoTime();
            mockMvc.perform(peticionLogin(usuarioInexistente, claveIncorrecta, ipInexistente))
                    .andExpect(unauthenticated())
                    .andExpect(redirectedUrl("/login?error"));
            sumaNanosInexistente += (System.nanoTime() - t0Inexistente);
        }

        // Deja limpios los contadores en memoria de los operadores de prueba usados tras la medición
        for (int k = 0; k < OPERADORES_PRUEBA.size(); k++) {
            String userReset = OPERADORES_PRUEBA.get(k).usernameNormalizado();
            mockMvc.perform(peticionLogin(userReset, clavesDefinitivas.get(userReset), "10.86.0." + (k + 1)))
                    .andExpect(authenticated().withUsername(userReset));
        }

        double promedioIncorrectaMs = (sumaNanosIncorrecta / 1_000_000.0d) / totalIntentosPorCaso;
        double promedioInexistenteMs = (sumaNanosInexistente / 1_000_000.0d) / totalIntentosPorCaso;
        double diferenciaRelativa = Math.abs(promedioInexistenteMs - promedioIncorrectaMs)
                / Math.min(promedioInexistenteMs, promedioIncorrectaMs);

        log.info(
                "Tiempos promedio login (20 intentos c/u): contraseña incorrecta = {} ms, usuario inexistente = {} ms, diferencia relativa = {} %",
                String.format("%.2f", promedioIncorrectaMs),
                String.format("%.2f", promedioInexistenteMs),
                String.format("%.2f", diferenciaRelativa * 100.0d)
        );

        assertThat(promedioIncorrectaMs)
                .as("BCrypt costo 12 debe tomar un tiempo apreciable por intento")
                .isGreaterThan(50.0d);
        assertThat(promedioInexistenteMs)
                .as("Usuario inexistente también debe ejecutar verificación BCrypt simulada")
                .isGreaterThan(50.0d);
        assertThat(diferenciaRelativa)
                .as("Los promedios (incorrecta=%.2f ms, inexistente=%.2f ms) deben quedar a menos de 30 %% uno del otro",
                        promedioIncorrectaMs, promedioInexistenteMs)
                .isLessThan(0.30d);

        // 5. Comprobación final: los passwordHash de los cuatro operadores de la demostración son idénticos
        Map<String, String> hashesDemoDespues = leerHashesOperadoresDemostracion();
        assertThat(hashesDemoDespues)
                .as("Los passwordHash de los cuatro operadores de la demostración no deben cambiar durante la suite")
                .containsExactlyEntriesOf(hashesDemoAntes);
        log.info("Inmutabilidad verificada: los {} operadores de demostración conservan exactamente su mismo passwordHash.",
                hashesDemoDespues.size());
    }

    private void ejecutarPerfilSeedReal(Path rutaJson) {
        ConfigurableApplicationContext contextoSeed = new SpringApplicationBuilder(WellmartRagApplication.class)
                .profiles("local", "seed")
                .run(
                        "--wellmart.acceso.alta.archivo=" + rutaJson.toAbsolutePath(),
                        "--spring.ai.anthropic.api-key=clave-simulada-seed"
                );
        assertThat(contextoSeed.isActive())
                .as("El perfil seed debe terminar y cerrar el contexto sin dejar servidor web activo")
                .isFalse();
    }

    private List<Document> leerDocumentosOperadoresPruebaOrdenados() {
        Query consulta = Query.query(Criteria.where("username").in(USERNAMES_PRUEBA))
                .with(Sort.by(Sort.Direction.ASC, "username"));
        return mongoTemplate.find(consulta, Document.class, COLECCION_USUARIO);
    }

    private Map<String, String> leerHashesOperadoresDemostracion() {
        Query consulta = Query.query(Criteria.where("username").in(OPERADORES_DEMOSTRACION))
                .with(Sort.by(Sort.Direction.ASC, "username"));
        List<Document> docs = mongoTemplate.find(consulta, Document.class, COLECCION_USUARIO);
        Map<String, String> hashes = new LinkedHashMap<>();
        for (Document doc : docs) {
            hashes.put(doc.getString("username"), doc.getString("passwordHash"));
        }
        return hashes;
    }

    /**
     * Si se indica {@code -Dwellmart.huella.demo=<ruta>}, guarda en la primera corrida una firma
     * HMAC-SHA256 con llave efímera (sin almacenar jamás los hashes reales en disco ni en logs) y
     * comprueba en corridas siguientes que los cuatro {@code passwordHash} de demostración son idénticos.
     */
    private void comprobarHuellaEntreEjecucionesSiSeIndica(Map<String, String> hashesDemo)
            throws IOException, GeneralSecurityException {
        String rutaProp = System.getProperty("wellmart.huella.demo");
        if (rutaProp == null || rutaProp.isBlank()) {
            return;
        }
        Path archivoHuella = Path.of(rutaProp);
        HexFormat hex = HexFormat.of();
        if (!Files.exists(archivoHuella)) {
            byte[] llave = new byte[32];
            RANDOM.nextBytes(llave);
            String firma = calcularHmacDemo(llave, hashesDemo);
            Files.writeString(archivoHuella, hex.formatHex(llave) + ":" + firma, StandardCharsets.UTF_8);
            log.info("Huella HMAC inicial registrada en solo lectura para los {} operadores de demostración.",
                    hashesDemo.size());
            return;
        }
        String[] partes = Files.readString(archivoHuella, StandardCharsets.UTF_8).trim().split(":", 2);
        byte[] llave = hex.parseHex(partes[0]);
        String firmaEsperada = partes[1];
        String firmaActual = calcularHmacDemo(llave, hashesDemo);
        boolean intactos = MessageDigest.isEqual(
                firmaEsperada.getBytes(StandardCharsets.UTF_8),
                firmaActual.getBytes(StandardCharsets.UTF_8)
        );
        assertThat(intactos)
                .as("Los passwordHash de los cuatro operadores de la demostración cambiaron respecto de la huella previa")
                .isTrue();
        log.info("Confirmación de solo lectura (wellmart_app): los {} operadores de demostración conservan exactamente los mismos passwordHash (sin cambios).",
                hashesDemo.size());
    }

    private static String calcularHmacDemo(byte[] llave, Map<String, String> hashesDemo)
            throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(llave, "HmacSHA256"));
        for (Map.Entry<String, String> e : hashesDemo.entrySet()) {
            mac.update(e.getKey().getBytes(StandardCharsets.UTF_8));
            mac.update((byte) '=');
            mac.update(e.getValue().getBytes(StandardCharsets.UTF_8));
            mac.update((byte) '\n');
        }
        return HexFormat.of().formatHex(mac.doFinal());
    }

    private Map<String, String> generarMapaClavesAleatorias() {
        Map<String, String> claves = new LinkedHashMap<>();
        for (OperadorPrueba op : OPERADORES_PRUEBA) {
            claves.put(op.usernameNormalizado(), generarClaveAleatoria(20));
        }
        return claves;
    }

    private Path escribirJsonTemporal(Map<String, String> clavesPorUsuario, boolean primeraCorrida) throws IOException {
        Path directorioTemp = Path.of(System.getProperty("java.io.tmpdir"));
        Path archivo = Files.createTempFile(directorioTemp, "wellmart-operadores-it-", ".json");
        archivosTemporales.add(archivo);

        List<Map<String, String>> entradas = new ArrayList<>();
        for (OperadorPrueba op : OPERADORES_PRUEBA) {
            Map<String, String> item = new LinkedHashMap<>();
            item.put("username", primeraCorrida ? op.usernameCrudoPrimeraCorrida() : op.usernameNormalizado());
            item.put("displayName", primeraCorrida ? op.displayName() + " (Inicial)" : op.displayName());
            item.put("password", clavesPorUsuario.get(op.usernameNormalizado()));
            entradas.add(item);
        }

        String json = JSON_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(entradas);
        Files.writeString(archivo, json, StandardCharsets.UTF_8);
        return archivo;
    }

    private static MockHttpServletRequestBuilder peticionLogin(String username, String password, String ip) {
        return post("/login")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .with(csrf())
                .param("username", username)
                .param("password", password)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                });
    }

    private static String generarClaveAleatoria(int longitud) {
        StringBuilder sb = new StringBuilder(longitud);
        for (int i = 0; i < longitud; i++) {
            sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }
}
