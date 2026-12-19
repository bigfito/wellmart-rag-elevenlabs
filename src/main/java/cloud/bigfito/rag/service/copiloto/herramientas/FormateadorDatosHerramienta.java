package cloud.bigfito.rag.service.copiloto.herramientas;

import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.model.conversacion.FormateadorMarcaWellmart;

/** Convierte resultados transaccionales a datos JSON con fechas de BRANDING 14. */
public final class FormateadorDatosHerramienta {

    private static final ZoneId MEXICO = ZoneId.of("America/Mexico_City");

    private FormateadorDatosHerramienta() {
    }

    /** Usa la zona de {@code wellmart.zona-horaria}. Hoy es {@code America/Mexico_City}. */
    public static Object paraModelo(Object valor) {
        return paraModelo(valor, MEXICO);
    }

    /** La etiqueta horaria sale de {@code zonaHoraria} y de cada instante, no de un texto fijo. */
    public static Object paraModelo(Object valor, ZoneId zonaHoraria) {
        if (valor == null || valor instanceof Number || valor instanceof Boolean || valor instanceof CharSequence) {
            return valor;
        }
        if (valor instanceof OffsetDateTime instante) {
            return FormateadorMarcaWellmart.formatearInstante(instante, zonaHoraria);
        }
        if (valor instanceof Instant instante) {
            return FormateadorMarcaWellmart.formatearInstante(instante, zonaHoraria);
        }
        if (valor instanceof LocalDate fecha) {
            return FormateadorMarcaWellmart.formatearFecha(fecha);
        }
        if (valor instanceof Map<?, ?> mapa) {
            Map<String, Object> convertido = new LinkedHashMap<>();
            mapa.forEach((clave, contenido) -> convertido.put(String.valueOf(clave), paraModelo(contenido, zonaHoraria)));
            return convertido;
        }
        if (valor instanceof Iterable<?> iterable) {
            List<Object> convertido = new ArrayList<>();
            iterable.forEach(elemento -> convertido.add(paraModelo(elemento, zonaHoraria)));
            return convertido;
        }
        if (valor.getClass().isRecord()) {
            Map<String, Object> convertido = new LinkedHashMap<>();
            for (RecordComponent componente : valor.getClass().getRecordComponents()) {
                convertido.put(componente.getName(), paraModelo(leer(componente, valor), zonaHoraria));
            }
            return convertido;
        }
        return valor;
    }

    private static Object leer(RecordComponent componente, Object valor) {
        try {
            return componente.getAccessor().invoke(valor);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("No se pudo preparar el resultado transaccional.", ex);
        }
    }
}
