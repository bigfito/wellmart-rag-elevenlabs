package cloud.bigfito.rag.service.auditoria;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

/**
 * Escribe un evento por línea, en formato {@code clave=valor}, en el logger {@value #NOMBRE_LOGGER}.
 *
 * <p>Los campos fijos van siempre primero y en el mismo orden. Los atributos los siguen por orden
 * alfabético. Un fallo al registrar nunca llega al flujo de negocio.</p>
 *
 * <p>No tiene dependencias: una prueba {@code @WebMvcTest}, que no carga servicios, puede usar
 * {@code new AuditoriaOperativaService()}.</p>
 */
@Service
public class AuditoriaOperativaService {

    public static final String NOMBRE_LOGGER = "wellmart.auditoria";

    /** Cuenta los atributos descartados por su clave, para que el descarte no pase inadvertido. */
    static final String ATRIBUTOS_OMITIDOS = "atributosOmitidos";

    private static final Logger AUDITORIA = LoggerFactory.getLogger(NOMBRE_LOGGER);
    private static final Logger log = LoggerFactory.getLogger(AuditoriaOperativaService.class);

    private static final Set<String> SUSTITUIBLES =
            Set.of(MdcAuditoria.OPERADOR, MdcAuditoria.CLIENTE_ID, MdcAuditoria.CONVERSACION_ID);
    private static final Set<String> RESERVADAS =
            Set.of("evento", "categoria", "resultado", MdcAuditoria.REQ_ID, MdcAuditoria.SESSION_HASH, ATRIBUTOS_OMITIDOS);
    private static final Pattern HEXADECIMAL = Pattern.compile("[0-9a-f]{8,12}");

    public void registrar(EventoAuditoria evento, ResultadoAuditoria resultado) {
        registrar(evento, resultado, Map.of());
    }

    /**
     * Registra el evento con atributos propios. {@code operador}, {@code clienteId} y
     * {@code conversacionId} sustituyen al valor del contexto si el evento acaba de cambiarlo.
     */
    public void registrar(EventoAuditoria evento, ResultadoAuditoria resultado, @Nullable Map<String, ?> atributos) {
        escribir(evento, resultado, atributos, Map.of());
    }

    /** Registra el evento a nombre de un operador que todavía no está, o ya no está, en el contexto. */
    public void registrarConOperador(@Nullable String operador, EventoAuditoria evento, ResultadoAuditoria resultado,
                                     @Nullable Map<String, ?> atributos) {
        escribir(evento, resultado, atributos, Map.of(MdcAuditoria.OPERADOR, limpiar(operador)));
    }

    private static void escribir(EventoAuditoria evento, ResultadoAuditoria resultado,
                                 @Nullable Map<String, ?> atributos, Map<String, String> forzados) {
        try {
            AUDITORIA.info(formatear(evento, resultado, atributos == null ? Map.of() : atributos, forzados));
        } catch (RuntimeException ex) {
            // Sin mensaje ni traza: podrían incluir el valor que se quería proteger.
            log.warn("No se pudo registrar el evento de auditoría {} ({}).", evento, ex.getClass().getSimpleName());
        }
    }

    private static String formatear(EventoAuditoria evento, ResultadoAuditoria resultado,
                                    Map<String, ?> atributos, Map<String, String> forzados) {
        Map<String, String> sustitutos = new LinkedHashMap<>();
        Map<String, String> extras = new TreeMap<>();
        int omitidos = 0;
        for (Map.Entry<String, ?> atributo : atributos.entrySet()) {
            String clave = atributo.getKey();
            if (clave != null && SUSTITUIBLES.contains(clave)) {
                sustitutos.put(clave, limpiar(atributo.getValue()));
            } else if (!SanitizadorAuditoria.validarClave(clave) || RESERVADAS.contains(clave)) {
                omitidos++;
            } else {
                extras.put(clave, limpiar(atributo.getValue()));
            }
        }
        sustitutos.putAll(forzados);
        if (omitidos > 0) {
            extras.put(ATRIBUTOS_OMITIDOS, String.valueOf(omitidos));
        }

        Map<String, String> campos = new LinkedHashMap<>();
        campos.put("evento", evento.name());
        campos.put("categoria", evento.categoria().name());
        campos.put("resultado", resultado.name());
        campos.put(MdcAuditoria.OPERADOR, contexto(MdcAuditoria.OPERADOR, sustitutos));
        campos.put(MdcAuditoria.REQ_ID, huella(MdcAuditoria.REQ_ID));
        campos.put(MdcAuditoria.SESSION_HASH, huella(MdcAuditoria.SESSION_HASH));
        campos.put(MdcAuditoria.CLIENTE_ID, contexto(MdcAuditoria.CLIENTE_ID, sustitutos));
        campos.put(MdcAuditoria.CONVERSACION_ID, contexto(MdcAuditoria.CONVERSACION_ID, sustitutos));
        campos.putAll(extras);
        return campos.entrySet().stream()
                .map(campo -> campo.getKey() + "=" + campo.getValue())
                .collect(Collectors.joining(" "));
    }

    private static String contexto(String clave, Map<String, String> sustitutos) {
        String sustituto = sustitutos.get(clave);
        return sustituto != null ? sustituto : limpiar(MDC.get(clave));
    }

    /** Un hash puede contener solo dígitos, así que se valida su forma en vez de tratarlo como texto. */
    private static String huella(String clave) {
        String valor = MDC.get(clave);
        return valor != null && HEXADECIMAL.matcher(valor).matches() ? valor : SanitizadorAuditoria.SIN_VALOR;
    }

    /** Si un valor no se puede leer, el evento se conserva sin él. */
    private static String limpiar(@Nullable Object valor) {
        try {
            return SanitizadorAuditoria.limpiarValor(valor);
        } catch (RuntimeException ex) {
            return SanitizadorAuditoria.REDACTADO;
        }
    }
}
