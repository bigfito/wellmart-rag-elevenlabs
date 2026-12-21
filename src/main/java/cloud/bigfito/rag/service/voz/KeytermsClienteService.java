package cloud.bigfito.rag.service.voz;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.pedido.PedidoClienteLista;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.cliente.ClienteService;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/** Conserva únicamente los catálogos públicos. Los términos del cliente viven una sola petición. */
@Service
public final class KeytermsClienteService {
    private static final Logger log = LoggerFactory.getLogger(KeytermsClienteService.class);
    private static final int MAX_PEDIDOS = 5;
    private static final int MAX_TERMINOS = 100;
    private static final int MAX_LONGITUD = 60;
    private static final Pattern FOLIO = Pattern.compile("WM-[0-9]{4,6}");
    private static final Pattern CONTACTO = Pattern.compile(
            "(?U)@|\\+[\\s(]*\\d|\\d(?:[\\s.()\\p{Pd}]*\\d){6}"
                    + "|(?<!\\p{L})(?:calle|av|avenida|colonia|street|ave|blvd|c\\.?\\s*p|zip)(?!\\p{L})");
    private static final Pattern SEPARADOR = Pattern.compile("[^\\p{L}]+");
    private static final Pattern MARCAS = Pattern.compile("[\\p{M}\\p{Cf}]+");
    private static final List<String> BASE_ES = cargar("es");
    private static final List<String> BASE_EN = cargar("en");

    private final @Nullable CopilotoPedidoRepository pedidos;
    private final @Nullable ClienteService clientes;

    public KeytermsClienteService(@Nullable CopilotoPedidoRepository pedidos, @Nullable ClienteService clientes) {
        this.pedidos = pedidos;
        this.clientes = clientes;
    }

    public List<String> obtenerKeyterms(@Nullable Long clienteId, Locale locale) {
        Locale idioma = IdiomaVoz.normalizar(locale.getLanguage());
        List<String> base = Locale.ENGLISH.equals(idioma) ? BASE_EN : BASE_ES;
        if (clienteId == null || clienteId <= 0 || pedidos == null) {
            return base;
        }
        try {
            return Mensajes.conIdioma(idioma, () -> personalizar(pedidos, clienteId, base));
        } catch (DataAccessException | ExcepcionDatosCliente ex) {
            log.warn("No se pudieron consultar los términos del cliente. Se usará el catálogo base.");
            return base;
        }
    }

    private List<String> personalizar(CopilotoPedidoRepository repositorio, long clienteId, List<String> base) {
        Set<String> nombres = Set.of();
        if (clientes != null) {
            var perfil = clientes.revalidar(clienteId);
            if (perfil.isEmpty()) {
                return base;
            }
            nombres = nombresDeCliente(perfil.get());
        }

        // El repositorio ya ordena de más reciente a más antiguo. Reservamos primero los folios.
        var folios = repositorio.pedidosDeCliente(clienteId).stream()
                .limit(MAX_PEDIDOS)
                .map(PedidoClienteLista::numeroOrden)
                .filter(folio -> folio != null)
                .map(folio -> folio.strip().toUpperCase(Locale.ROOT))
                .filter(folio -> FOLIO.matcher(folio).matches())
                .distinct().toList();
        var terminos = new LinkedHashMap<String, String>();
        folios.forEach(folio -> agregar(terminos, folio));
        for (String folio : folios) {
            for (var linea : repositorio.lineasPorFolio(folio, clienteId)) {
                agregarSiSeguro(terminos, linea.sku(), nombres);
                agregarSiSeguro(terminos, linea.nombre(), nombres);
                if (terminos.size() == MAX_TERMINOS) {
                    return List.copyOf(terminos.values());
                }
            }
        }
        base.forEach(termino -> agregar(terminos, termino));
        return List.copyOf(terminos.values());
    }

    private static Set<String> nombresDeCliente(ClientePerfil perfil) {
        return Stream.of(perfil.nombre(), perfil.apellido())
                .filter(nombre -> nombre != null)
                .flatMap(nombre -> SEPARADOR.splitAsStream(normalizar(nombre)))
                .filter(parte -> !parte.isEmpty())
                .collect(Collectors.toSet());
    }

    private static String normalizar(String texto) {
        String descompuesto = Normalizer.normalize(texto, Normalizer.Form.NFKD);
        return MARCAS.matcher(descompuesto).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private static void agregarSiSeguro(Map<String, String> terminos, @Nullable String valor, Set<String> nombres) {
        if (valor == null || valor.isBlank()) {
            return;
        }
        String termino = valor.strip();
        if (termino.length() > MAX_LONGITUD || termino.codePoints().anyMatch(Character::isISOControl)) {
            return;
        }
        String comparable = normalizar(termino);
        if (CONTACTO.matcher(comparable).find()) {
            return;
        }
        // Un SKU puede llevar el nombre pegado al código. Para partes cortas como «Li», exige palabra completa.
        for (String nombre : nombres) {
            if (nombre.length() >= 3 ? comparable.contains(nombre)
                    : SEPARADOR.splitAsStream(comparable).anyMatch(nombre::equals)) {
                return;
            }
        }
        agregar(terminos, termino);
    }

    private static void agregar(Map<String, String> terminos, String termino) {
        if (terminos.size() < MAX_TERMINOS) {
            terminos.putIfAbsent(termino.toLowerCase(Locale.ROOT), termino);
        }
    }

    private static List<String> cargar(String idioma) {
        var recurso = new ClassPathResource("voz/keyterms-" + idioma + ".txt");
        try {
            var terminos = new LinkedHashMap<String, String>();
            recurso.getContentAsString(StandardCharsets.UTF_8).lines()
                    .map(String::strip).filter(termino -> !termino.isEmpty())
                    .forEach(termino -> agregar(terminos, termino));
            return List.copyOf(terminos.values());
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo cargar el catálogo de voz " + idioma, ex);
        }
    }
}
