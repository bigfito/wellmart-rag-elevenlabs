package cloud.bigfito.rag.model.memoriacliente;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resultado del paso {@code long_term_memory} de un turno (RF-04 y RF-10).
 *
 * @param estado      si el paso aplica y cómo terminó
 * @param encontradas cuántas memorias devolvió la búsqueda, antes del puntaje mínimo
 * @param memorias    las que pasaron el puntaje mínimo, con su referencia corta
 */
public record RecuperacionMemorias(Estado estado, int encontradas, List<MemoriaReferenciada> memorias) {

    /** Estado del paso, con el valor exacto que exige el validador de {@code session_event}. */
    public enum Estado {
        /** Consulta general: no se lee ni se escribe {@code customer_memory}. */
        NO_APLICA(null),
        OK("ok"),
        VACIO("empty"),
        ERROR("error");

        private final String codigo;

        Estado(String codigo) {
            this.codigo = codigo;
        }

        public String codigo() {
            return codigo;
        }
    }

    public RecuperacionMemorias {
        memorias = memorias == null ? List.of() : List.copyOf(memorias);
    }

    /** Una consulta general no usa memoria de largo plazo. */
    public static RecuperacionMemorias consultaGeneral() {
        return new RecuperacionMemorias(Estado.NO_APLICA, 0, List.of());
    }

    /** La búsqueda falló: el turno sigue sin memorias y el paso queda en error. */
    public static RecuperacionMemorias conError() {
        return new RecuperacionMemorias(Estado.ERROR, 0, List.of());
    }

    /** Numera M1, M2… las memorias que pasaron el puntaje mínimo. */
    public static RecuperacionMemorias de(int encontradas, List<MemoriaCliente> utiles) {
        List<MemoriaReferenciada> referenciadas = new ArrayList<>(utiles.size());
        for (int i = 0; i < utiles.size(); i++) {
            referenciadas.add(new MemoriaReferenciada("M" + (i + 1), utiles.get(i)));
        }
        return new RecuperacionMemorias(utiles.isEmpty() ? Estado.VACIO : Estado.OK, encontradas, referenciadas);
    }

    /** Hay al menos una memoria que pasó el puntaje mínimo. */
    public boolean hayMemoriasUtiles() {
        return !memorias.isEmpty();
    }

    /** El paso se registra en el rastro solo cuando el turno tiene cliente. */
    public boolean aplica() {
        return estado != Estado.NO_APLICA;
    }

    /** Memorias por su {@code fuenteId} ({@code memoria:M1}), para el verificador. */
    public Map<String, MemoriaCliente> porFuenteId() {
        Map<String, MemoriaCliente> mapa = new LinkedHashMap<>();
        memorias.forEach(m -> mapa.put(m.fuenteId(), m.memoria()));
        return mapa;
    }

    /** El mejor puntaje entre las memorias útiles, o 0 si no hay. */
    public double mejorPuntaje() {
        return memorias.stream().mapToDouble(m -> m.memoria().puntaje()).max().orElse(0.0d);
    }
}
