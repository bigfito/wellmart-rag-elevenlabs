package cloud.bigfito.rag.service.acceso;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import cloud.bigfito.rag.config.acceso.AccesoProperties;
import cloud.bigfito.rag.model.acceso.EntradaAltaOperador;
import cloud.bigfito.rag.model.acceso.ExcepcionAltaOperadores;
import cloud.bigfito.rag.model.acceso.ExcepcionAltaOperadores.Codigo;
import cloud.bigfito.rag.model.acceso.NormalizadorOperador;
import cloud.bigfito.rag.model.acceso.OperadorPrincipal;
import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.model.acceso.ResultadoAltaOperadores;
import cloud.bigfito.rag.repository.acceso.MongoOperadorAltaRepository;
import cloud.bigfito.rag.repository.acceso.MongoOperadorLecturaRepository;
import cloud.bigfito.rag.repository.acceso.OperadorAltaRepository;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias estrictas del alta de operadores (perfil {@code seed}, RF-38)
 * y de la lectura y exposición del operador autenticado (RF-29, T3).
 * <p>
 * Todos los archivos temporales se crean en {@code %TEMP%} con contraseñas generadas
 * al azar en tiempo de ejecución y se eliminan al terminar cada prueba.
 */
@ExtendWith(OutputCaptureExtension.class)
class OperadoresYAltaTests {

    private static final String ALFABETO =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*_-+=";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final PasswordEncoder BCRYPT_12 = new BCryptPasswordEncoder(12);

    private final AtomicInteger secuenciaArchivos = new AtomicInteger();

    @TempDir
    Path directorioTemporalJunit;

    private RepositorioAltaEnMemoria repositorioAlta;
    private Path raizRepositorioFicticia;
    private Path directorioExternoSimulado;

    @BeforeEach
    void preparar() throws IOException {
        repositorioAlta = new RepositorioAltaEnMemoria();
        raizRepositorioFicticia = Files.createDirectories(directorioTemporalJunit.resolve("repo-simulado"));
        directorioExternoSimulado = Files.createDirectories(directorioTemporalJunit.resolve("externo"));
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    @AfterAll
    static void comprobarAusenciaDeCarpetasResidualesEnTemp() throws IOException {
        Path tmpSistema = Path.of(System.getProperty("java.io.tmpdir"));
        try (Stream<Path> entradas = Files.list(tmpSistema)) {
            List<String> residuales = entradas
                    .map(p -> p.getFileName().toString())
                    .filter(nombre -> nombre.startsWith("wellmart-repo-simulado-")
                            || nombre.startsWith("wellmart-seed-test-"))
                    .toList();
            assertThat(residuales)
                    .as("No deben quedar carpetas wellmart-repo-simulado-* ni archivos wellmart-seed-test-* en %%TEMP%%")
                    .isEmpty();
        }
    }

    @Test
    void altaEjecutadaDosVecesActualizaExistenteSinDuplicarGeneraHashCosto12YNoEscribeClassNiRegistraSecretos(
            CapturedOutput output
    ) throws IOException {
        String claveMaria1 = generarContrasenaAleatoria(18);
        String claveTeresa1 = generarContrasenaAleatoria(18);

        Path archivo1 = crearJsonTemporal("""
                [
                  {"username": "  MARIA.LOPEZ  ", "displayName": "  María López  ", "password": "%s"},
                  {"username": "Teresa.Aguilar", "displayName": "Teresa Aguilar", "password": "%s"}
                ]
                """.formatted(claveMaria1, claveTeresa1));

        AltaOperadoresService servicio = crearServicio(archivo1);
        ResultadoAltaOperadores res1 = servicio.ejecutarAltaDesdeConfiguracion();

        assertThat(res1.insertados()).isEqualTo(2);
        assertThat(res1.actualizados()).isZero();
        assertThat(res1.totalProcesados()).isEqualTo(2);
        assertThat(repositorioAlta.documentos()).hasSize(2);

        Document docMaria1 = repositorioAlta.documentos().get("maria.lopez");
        assertThat(docMaria1).isNotNull();
        // Valida ausencia estricta de _class, password o campos fuera del esquema cerrado
        assertThat(docMaria1.keySet()).containsExactlyInAnyOrder("_id", "username", "passwordHash", "displayName");
        assertThat(docMaria1).doesNotContainKey("_class").doesNotContainKey("password");
        assertThat(docMaria1.getString("username")).isEqualTo("maria.lopez");
        assertThat(docMaria1.getString("displayName")).isEqualTo("María López");

        String hashMaria1 = docMaria1.getString("passwordHash");
        assertThat(hashMaria1).matches(NormalizadorOperador.PATRON_HASH_BCRYPT_12);
        assertThat(BCRYPT_12.matches(claveMaria1, hashMaria1)).isTrue();

        // Segunda ejecución: actualiza hash y displayName de maria.lopez sin duplicar documentos
        String claveMaria2 = generarContrasenaAleatoria(20);
        Path archivo2 = crearJsonTemporal("""
                [
                  {"username": "maria.lopez", "displayName": "María López (Supervisora)", "password": "%s"},
                  {"username": "teresa.aguilar", "displayName": "Teresa Aguilar", "password": "%s"}
                ]
                """.formatted(claveMaria2, claveTeresa1));

        AltaOperadoresService servicio2 = crearServicio(archivo2);
        ResultadoAltaOperadores res2 = servicio2.ejecutarAltaDesdeConfiguracion();

        assertThat(res2.insertados()).isZero();
        assertThat(res2.actualizados()).isEqualTo(2);
        assertThat(repositorioAlta.documentos()).hasSize(2);

        Document docMaria2 = repositorioAlta.documentos().get("maria.lopez");
        assertThat(docMaria2.getObjectId("_id")).isEqualTo(docMaria1.getObjectId("_id"));
        assertThat(docMaria2.keySet()).containsExactlyInAnyOrder("_id", "username", "passwordHash", "displayName");
        assertThat(docMaria2.getString("displayName")).isEqualTo("María López (Supervisora)");
        String hashMaria2 = docMaria2.getString("passwordHash");
        assertThat(BCRYPT_12.matches(claveMaria2, hashMaria2)).isTrue();
        assertThat(BCRYPT_12.matches(claveMaria1, hashMaria2)).isFalse();

        // Comprueba que ni los registros ni toString() contienen contraseñas o hashes
        String bitacora = output.getAll();
        assertThat(bitacora)
                .doesNotContain(claveMaria1)
                .doesNotContain(claveMaria2)
                .doesNotContain(claveTeresa1)
                .doesNotContain(hashMaria1)
                .doesNotContain(hashMaria2);

        assertThat(new EntradaAltaOperador("maria.lopez", "María López", claveMaria1).toString())
                .doesNotContain(claveMaria1);
        assertThat(new OperadorRegistrado("maria.lopez", hashMaria1, "María López").toString())
                .doesNotContain(hashMaria1);
    }

    @Test
    void altaRechazaUsuarioRepetidoEnElMismoArchivoAunqueDifieraEnMayusculasOEspacios() throws IOException {
        String clave1 = generarContrasenaAleatoria(16);
        String clave2 = generarContrasenaAleatoria(16);
        Path archivo = crearJsonTemporal("""
                [
                  {"username": "raul.ceballos", "displayName": "Raúl Ceballos", "password": "%s"},
                  {"username": "  RAUL.CEBALLOS  ", "displayName": "Raúl Duplicado", "password": "%s"}
                ]
                """.formatted(clave1, clave2));

        AltaOperadoresService servicio = crearServicio(archivo);

        assertThatThrownBy(servicio::ejecutarAltaDesdeConfiguracion)
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .extracting(ex -> ((ExcepcionAltaOperadores) ex).codigo())
                .isEqualTo(Codigo.USUARIO_DUPLICADO);

        // No debe haberse persistido ningún documento a medias
        assertThat(repositorioAlta.documentos()).isEmpty();
    }

    @Test
    void altaRechazaContrasenaCortaDeMenosDeDoceCaracteresONula() throws IOException {
        String claveCorta11 = generarContrasenaAleatoria(11);
        Path archivoCorto = crearJsonTemporal("""
                [
                  {"username": "ines.molinari", "displayName": "Inés Molinari", "password": "%s"}
                ]
                """.formatted(claveCorta11));

        AltaOperadoresService servicio = crearServicio(archivoCorto);

        assertThatThrownBy(servicio::ejecutarAltaDesdeConfiguracion)
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .satisfies(ex -> {
                    assertThat(((ExcepcionAltaOperadores) ex).codigo()).isEqualTo(Codigo.CONTRASENA_CORTA);
                    assertThat(ex.getMessage()).doesNotContain(claveCorta11);
                });

        Path archivoNulo = crearJsonTemporal("""
                [
                  {"username": "ines.molinari", "displayName": "Inés Molinari", "password": null}
                ]
                """);
        assertThatThrownBy(() -> crearServicio(archivoNulo).ejecutarAltaDesdeConfiguracion())
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .extracting(ex -> ((ExcepcionAltaOperadores) ex).codigo())
                .isEqualTo(Codigo.CONTRASENA_CORTA);
    }

    @Test
    void altaRechazaContrasenaLargaDeMasDeSetentaYDosBytesEnUtf8MientrasAceptaExactamenteSetentaYDos()
            throws IOException {
        // Exactamente 72 bytes ASCII -> válida
        String exacta72 = generarContrasenaAleatoria(72);
        Path archivo72 = crearJsonTemporal("""
                [
                  {"username": "maria.lopez", "displayName": "María López", "password": "%s"}
                ]
                """.formatted(exacta72));
        assertThat(crearServicio(archivo72).ejecutarAltaDesdeConfiguracion().insertados()).isEqualTo(1);

        // 73 bytes ASCII -> rechazada
        String larga73 = generarContrasenaAleatoria(73);
        Path archivo73 = crearJsonTemporal("""
                [
                  {"username": "teresa.aguilar", "displayName": "Teresa Aguilar", "password": "%s"}
                ]
                """.formatted(larga73));
        assertThatThrownBy(() -> crearServicio(archivo73).ejecutarAltaDesdeConfiguracion())
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .satisfies(ex -> {
                    assertThat(((ExcepcionAltaOperadores) ex).codigo()).isEqualTo(Codigo.CONTRASENA_EXCEDE_72_BYTES);
                    assertThat(ex.getMessage()).doesNotContain(larga73);
                });

        // 37 caracteres con tilde = 74 bytes UTF-8 (< 72 caracteres pero > 72 bytes UTF-8) -> rechazada
        String multibyte74Bytes = "á".repeat(37);
        assertThat(multibyte74Bytes.length()).isLessThan(72);
        assertThat(multibyte74Bytes.getBytes(StandardCharsets.UTF_8).length).isEqualTo(74);
        Path archivoMultibyte = crearJsonTemporal("""
                [
                  {"username": "raul.ceballos", "displayName": "Raúl Ceballos", "password": "%s"}
                ]
                """.formatted(multibyte74Bytes));
        assertThatThrownBy(() -> crearServicio(archivoMultibyte).ejecutarAltaDesdeConfiguracion())
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .extracting(ex -> ((ExcepcionAltaOperadores) ex).codigo())
                .isEqualTo(Codigo.CONTRASENA_EXCEDE_72_BYTES);
    }

    @Test
    void altaRechazaUsernameInvalidoDisplayNameVacioArchivoDentroDelRepositorioYCredencialesWellmartApp()
            throws IOException {
        String claveValida = generarContrasenaAleatoria(16);

        // Username que empieza con guion bajo o tiene menos de 3 caracteres
        Path archivoUserInvalido = crearJsonTemporal("""
                [
                  {"username": "_mal.usuario", "displayName": "Inválido", "password": "%s"}
                ]
                """.formatted(claveValida));
        assertThatThrownBy(() -> crearServicio(archivoUserInvalido).ejecutarAltaDesdeConfiguracion())
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .extracting(ex -> ((ExcepcionAltaOperadores) ex).codigo())
                .isEqualTo(Codigo.USUARIO_INVALIDO);

        // DisplayName vacío
        Path archivoSinNombre = crearJsonTemporal("""
                [
                  {"username": "maria.lopez", "displayName": "   ", "password": "%s"}
                ]
                """.formatted(claveValida));
        assertThatThrownBy(() -> crearServicio(archivoSinNombre).ejecutarAltaDesdeConfiguracion())
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .extracting(ex -> ((ExcepcionAltaOperadores) ex).codigo())
                .isEqualTo(Codigo.NOMBRE_MOSTRADO_INVALIDO);

        // Campo desconocido en JSON (como _class o rol) rechazado
        Path archivoCampoExtra = crearJsonTemporal("""
                [
                  {"username": "maria.lopez", "displayName": "María", "password": "%s", "_class": "Usuario"}
                ]
                """.formatted(claveValida));
        assertThatThrownBy(() -> crearServicio(archivoCampoExtra).ejecutarAltaDesdeConfiguracion())
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .satisfies(ex -> {
                    assertThat(((ExcepcionAltaOperadores) ex).codigo()).isEqualTo(Codigo.JSON_INVALIDO);
                    assertThat(ex.getMessage()).doesNotContain(claveValida);
                });

        // Archivo ubicado dentro del repositorio -> rechazado
        Path archivoDentroDeRepo = raizRepositorioFicticia.resolve("operadores-interno.json");
        Files.writeString(archivoDentroDeRepo, "[]", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> crearServicio(archivoDentroDeRepo).ejecutarAltaDesdeConfiguracion())
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .extracting(ex -> ((ExcepcionAltaOperadores) ex).codigo())
                .isEqualTo(Codigo.ARCHIVO_DENTRO_DE_REPOSITORIO);

        // Conexión con wellmart_app rechazada explícitamente en el repositorio de alta
        assertThatThrownBy(() -> MongoOperadorAltaRepository.validarYConstruirCadenaConexion(
                "mongodb://wellmart_app:simulada@localhost:27017/wellmart?authSource=admin"
        ))
                .isInstanceOf(ExcepcionAltaOperadores.class)
                .extracting(ex -> ((ExcepcionAltaOperadores) ex).codigo())
                .isEqualTo(Codigo.CREDENCIALES_MONGO_NO_PERMITIDAS);
    }

    @Test
    void lecturaYServicioDeOperadorNormalizanMayusculasYEspaciosHacenUnaSolaConsultaYExponenUsername() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        String hashSimulado = BCRYPT_12.encode(generarContrasenaAleatoria(16));
        Document docMongo = new Document("_id", new ObjectId())
                .append("username", "maria.lopez")
                .append("passwordHash", hashSimulado)
                .append("displayName", "María López");

        when(mongoTemplate.findOne(any(Query.class), eq(Document.class), eq("USUARIO")))
                .thenReturn(docMongo);

        MongoOperadorLecturaRepository lecturaRepo = new MongoOperadorLecturaRepository(mongoTemplate);
        OperadorUserDetailsService userDetailsService = new OperadorUserDetailsService(lecturaRepo);

        OperadorPrincipal principal = (OperadorPrincipal) userDetailsService.loadUserByUsername("  MARIA.LOPEZ  ");
        assertThat(principal.getUsername()).isEqualTo("maria.lopez");
        assertThat(principal.displayName()).isEqualTo("María López");
        assertThat(principal.iniciales()).isEqualTo("ML");
        assertThat(principal.toString()).doesNotContain(hashSimulado);
        verify(mongoTemplate, times(1)).findOne(any(Query.class), eq(Document.class), eq("USUARIO"));

        // eraseCredentials limpia el hash en memoria tras autenticar
        principal.eraseCredentials();
        assertThat(principal.getPassword()).isNull();

        // Exposición del username normalizado en OperadorAutenticadoService
        OperadorAutenticadoService autenticadoService = new OperadorAutenticadoService();
        assertThat(autenticadoService.obtenerUsernameActual()).isEmpty();

        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "anon-key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))
        ));
        assertThat(autenticadoService.obtenerUsernameActual()).isEmpty();
        assertThatThrownBy(autenticadoService::exigirUsernameActual).isInstanceOf(IllegalStateException.class);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities())
        );
        assertThat(autenticadoService.obtenerUsernameActual()).contains("maria.lopez");
        assertThat(autenticadoService.exigirUsernameActual()).isEqualTo("maria.lopez");
        assertThat(autenticadoService.obtenerVistaOperadorActual())
                .isPresent()
                .get()
                .satisfies(vista -> {
                    assertThat(vista.username()).isEqualTo("maria.lopez");
                    assertThat(vista.displayName()).isEqualTo("María López");
                    assertThat(vista.iniciales()).isEqualTo("ML");
                });

        // Casos negativos: usuario vacío o inexistente lanzan UsernameNotFoundException
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("   "))
                .isInstanceOf(UsernameNotFoundException.class);
        when(mongoTemplate.findOne(any(Query.class), eq(Document.class), eq("USUARIO")))
                .thenReturn(null);
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("no.existe"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    private AltaOperadoresService crearServicio(Path rutaArchivo) {
        AccesoProperties props = new AccesoProperties(
                false,
                12,
                new AccesoProperties.Intentos(5, Duration.ofMinutes(15), 20, Duration.ofMinutes(15), 1000),
                new AccesoProperties.Alta("mongodb://wellmart_alta:simulada@localhost:27017/wellmart", rutaArchivo.toString())
        );
        return new AltaOperadoresService(props, repositorioAlta, BCRYPT_12, raizRepositorioFicticia);
    }

    private Path crearJsonTemporal(String json) throws IOException {
        Path temp = directorioExternoSimulado.resolve(
                "operadores-" + secuenciaArchivos.incrementAndGet() + ".json"
        );
        Files.writeString(temp, json, StandardCharsets.UTF_8);
        return temp;
    }

    private static String generarContrasenaAleatoria(int longitud) {
        StringBuilder sb = new StringBuilder(longitud);
        for (int i = 0; i < longitud; i++) {
            sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    /**
     * Simula en memoria la colección cerrada {@code USUARIO} usando exactamente el mismo constructor
     * de campos BSON que {@link MongoOperadorAltaRepository#construirCamposDocumento(OperadorRegistrado)}.
     */
    private static final class RepositorioAltaEnMemoria implements OperadorAltaRepository {

        private final Map<String, Document> porUsername = new LinkedHashMap<>();

        @Override
        public ResultadoAltaOperadores guardarTodos(List<OperadorRegistrado> operadores) {
            int insertados = 0;
            int actualizados = 0;
            for (OperadorRegistrado op : operadores) {
                Document campos = MongoOperadorAltaRepository.construirCamposDocumento(op);
                Document existente = porUsername.get(op.username());
                if (existente == null) {
                    Document nuevo = new Document("_id", new ObjectId());
                    nuevo.putAll(campos);
                    porUsername.put(op.username(), nuevo);
                    insertados++;
                } else {
                    existente.putAll(campos);
                    actualizados++;
                }
            }
            return new ResultadoAltaOperadores(insertados, actualizados, Optional.of(operadores.size()).orElse(0));
        }

        Map<String, Document> documentos() {
            return porUsername;
        }
    }
}
