package cloud.bigfito.rag.service.acceso;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import cloud.bigfito.rag.config.acceso.AccesoProperties;
import cloud.bigfito.rag.model.acceso.EntradaAltaOperador;
import cloud.bigfito.rag.model.acceso.ExcepcionAltaOperadores;
import cloud.bigfito.rag.model.acceso.ExcepcionAltaOperadores.Codigo;
import cloud.bigfito.rag.model.acceso.NormalizadorOperador;
import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.model.acceso.ResultadoAltaOperadores;
import cloud.bigfito.rag.repository.acceso.OperadorAltaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Servicio del perfil {@code seed} que valida un archivo JSON externo de operadores,
 * calcula sus hashes BCrypt con costo 12 y los registra o actualiza en {@code usuario} (RF-38).
 * <p>
 * Nunca escribe ni registra en bitácoras contraseñas en claro ni hashes BCrypt.
 */
@Service
@Profile("seed")
public class AltaOperadoresService {

    private static final Logger log = LoggerFactory.getLogger(AltaOperadoresService.class);

    private static final TypeReference<List<EntradaAltaOperador>> LISTA_ENTRADAS_TYPE =
            new TypeReference<>() {
            };

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .build();

    private final AccesoProperties properties;
    private final OperadorAltaRepository altaRepository;
    private final PasswordEncoder passwordEncoder;
    private final Path raizRepositorio;

    @org.springframework.beans.factory.annotation.Autowired
    public AltaOperadoresService(
            AccesoProperties properties,
            OperadorAltaRepository altaRepository,
            PasswordEncoder passwordEncoder
    ) {
        this(properties, altaRepository, passwordEncoder, Path.of("").toAbsolutePath().normalize());
    }

    public AltaOperadoresService(
            AccesoProperties properties,
            OperadorAltaRepository altaRepository,
            PasswordEncoder passwordEncoder,
            Path raizRepositorio
    ) {
        this.properties = properties;
        this.altaRepository = altaRepository;
        this.passwordEncoder = passwordEncoder;
        this.raizRepositorio = raizRepositorio.toAbsolutePath().normalize();
    }

    /**
     * Ejecuta el alta tomando la ruta del archivo desde {@code wellmart.acceso.alta.archivo}.
     */
    public ResultadoAltaOperadores ejecutarAltaDesdeConfiguracion() {
        String rutaConfigurada = properties.alta().archivo();
        if (rutaConfigurada == null || rutaConfigurada.isBlank()) {
            throw new ExcepcionAltaOperadores(
                    Codigo.CONFIGURACION_INCOMPLETA,
                    "Falta indicar la ruta del archivo JSON externo en wellmart.acceso.alta.archivo."
            );
        }
        return ejecutarAlta(resolverRutaExterna(rutaConfigurada));
    }

    /**
     * Valida todas las entradas del archivo JSON externo antes de persistirlas y luego ejecuta el alta.
     */
    public ResultadoAltaOperadores ejecutarAlta(Path rutaArchivo) {
        Path rutaNormalizada = validarArchivoExterno(rutaArchivo);
        List<EntradaAltaOperador> entradas = leerArchivoJson(rutaNormalizada);
        if (entradas == null || entradas.isEmpty()) {
            throw new ExcepcionAltaOperadores(
                    Codigo.LISTA_VACIA,
                    "El archivo JSON de alta no contiene operadores para registrar."
            );
        }

        List<OperadorRegistrado> validados = prepararOperadoresValidados(entradas);
        ResultadoAltaOperadores resultado = altaRepository.guardarTodos(validados);

        log.info(
                "Alta de operadores completada: {} procesados ({} nuevos, {} actualizados).",
                resultado.totalProcesados(),
                resultado.insertados(),
                resultado.actualizados()
        );
        return resultado;
    }

    private Path resolverRutaExterna(String rutaCruda) {
        try {
            return Path.of(rutaCruda.trim()).toAbsolutePath().normalize();
        } catch (InvalidPathException ex) {
            throw new ExcepcionAltaOperadores(
                    Codigo.ARCHIVO_NO_VALIDO,
                    "La ruta configurada en wellmart.acceso.alta.archivo no es una ruta válida del sistema."
            );
        }
    }

    private Path validarArchivoExterno(Path rutaArchivo) {
        if (rutaArchivo == null) {
            throw new ExcepcionAltaOperadores(
                    Codigo.CONFIGURACION_INCOMPLETA,
                    "La ruta del archivo de alta no puede ser nula."
            );
        }
        Path normalizada = rutaArchivo.toAbsolutePath().normalize();
        if (normalizada.startsWith(raizRepositorio)) {
            throw new ExcepcionAltaOperadores(
                    Codigo.ARCHIVO_DENTRO_DE_REPOSITORIO,
                    "El archivo JSON de operadores debe ubicarse fuera del repositorio para proteger las contraseñas."
            );
        }
        if (!Files.isRegularFile(normalizada) || !Files.isReadable(normalizada)) {
            throw new ExcepcionAltaOperadores(
                    Codigo.ARCHIVO_NO_VALIDO,
                    "El archivo JSON de operadores no existe o no se puede leer: " + normalizada.getFileName()
            );
        }
        return normalizada;
    }

    private static List<EntradaAltaOperador> leerArchivoJson(Path archivo) {
        final String contenido;
        try {
            contenido = Files.readString(archivo, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new ExcepcionAltaOperadores(
                    Codigo.ARCHIVO_NO_VALIDO,
                    "No se pudo leer el archivo externo de operadores: " + archivo.getFileName()
            );
        }

        try {
            return JSON_MAPPER.readValue(contenido, LISTA_ENTRADAS_TYPE);
        } catch (JacksonException ex) {
            // Nunca se incluye el mensaje crudo del parser para no filtrar fragmentos con contraseñas.
            throw new ExcepcionAltaOperadores(
                    Codigo.JSON_INVALIDO,
                    "El archivo JSON de operadores no cumple la estructura esperada [{username, displayName, password}]."
            );
        }
    }

    private List<OperadorRegistrado> prepararOperadoresValidados(List<EntradaAltaOperador> entradas) {
        List<OperadorRegistrado> preparados = new ArrayList<>(entradas.size());
        Set<String> usernamesVistos = new LinkedHashSet<>();

        for (int i = 0; i < entradas.size(); i++) {
            EntradaAltaOperador entrada = entradas.get(i);
            int posicion = i + 1;
            if (entrada == null) {
                throw new ExcepcionAltaOperadores(
                        Codigo.JSON_INVALIDO,
                        "La entrada #" + posicion + " del archivo de operadores es nula."
                );
            }

            String username = NormalizadorOperador.normalizarUsername(entrada.username());
            if (!NormalizadorOperador.esUsernameValido(username)) {
                throw new ExcepcionAltaOperadores(
                        Codigo.USUARIO_INVALIDO,
                        "El username de la entrada #" + posicion + " («" + username + "») no cumple el patrón de usuario."
                );
            }

            if (!usernamesVistos.add(username)) {
                throw new ExcepcionAltaOperadores(
                        Codigo.USUARIO_DUPLICADO,
                        "El username normalizado «" + username + "» aparece repetido en el archivo de alta."
                );
            }

            String displayName = NormalizadorOperador.normalizarDisplayName(entrada.displayName());
            if (displayName.isEmpty()) {
                throw new ExcepcionAltaOperadores(
                        Codigo.NOMBRE_MOSTRADO_INVALIDO,
                        "El displayName del operador «" + username + "» es obligatorio."
                );
            }

            validarContrasena(username, entrada.password());
            String hash = passwordEncoder.encode(entrada.password());
            if (hash == null || !NormalizadorOperador.PATRON_HASH_BCRYPT_12.matcher(hash).matches()) {
                throw new ExcepcionAltaOperadores(
                        Codigo.CONFIGURACION_INCOMPLETA,
                        "El codificador no produjo un hash BCrypt de costo 12 válido para «" + username + "»."
                );
            }

            preparados.add(new OperadorRegistrado(username, hash, displayName));
        }

        return preparados;
    }

    private static void validarContrasena(String username, String password) {
        if (password == null || password.length() < NormalizadorOperador.LONGITUD_MINIMA_CONTRASENA_CARACTERES) {
            throw new ExcepcionAltaOperadores(
                    Codigo.CONTRASENA_CORTA,
                    "La contraseña del operador «" + username + "» debe tener al menos "
                            + NormalizadorOperador.LONGITUD_MINIMA_CONTRASENA_CARACTERES + " caracteres."
            );
        }

        int bytesUtf8 = NormalizadorOperador.longitudBytesUtf8(password);
        if (bytesUtf8 > NormalizadorOperador.LONGITUD_MAXIMA_CONTRASENA_BYTES_UTF8) {
            throw new ExcepcionAltaOperadores(
                    Codigo.CONTRASENA_EXCEDE_72_BYTES,
                    "La contraseña del operador «" + username + "» supera el máximo de "
                            + NormalizadorOperador.LONGITUD_MAXIMA_CONTRASENA_BYTES_UTF8 + " bytes en UTF-8."
            );
        }
    }
}
