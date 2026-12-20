package cloud.bigfito.rag.model.conversacion.rastro;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.memoria.MotivoFalloTurno;

/**
 * Arma {@link VistaRastro} con los eventos de un turno (RF-10).
 * La ola 3 puede usarlo también en la respuesta del copiloto.
 */
public final class ConstructorRastro {

    private ConstructorRastro() {
    }

    public static List<String> turnosEnOrden(List<EventoRastro> eventos) {
        List<String> ids = new ArrayList<>();
        if (eventos == null) {
            return ids;
        }
        for (EventoRastro evento : eventos) {
            String turnId = evento.turnId();
            if (turnId != null && !turnId.isBlank() && !ids.contains(turnId)) {
                ids.add(turnId);
            }
        }
        return ids;
    }

    /**
     * Empareja por posición solo cuando hay tantos turnos como identificadores.
     * Si no coinciden, devuelve nulos: es preferible un turno sin rastro que un rastro equivocado.
     */
    public static List<VistaRastro> emparejar(int cantidadTurnos, List<String> turnIds, Map<String, VistaRastro> porTurno) {
        List<VistaRastro> salida = new ArrayList<>();
        if (turnIds == null || cantidadTurnos != turnIds.size()) {
            for (int i = 0; i < cantidadTurnos; i++) {
                salida.add(null);
            }
            return salida;
        }
        for (String turnId : turnIds) {
            salida.add(porTurno == null ? null : porTurno.get(turnId));
        }
        return salida;
    }

    public static VistaRastro desde(String turnId, List<EventoRastro> eventos) {
        List<EventoRastro> lista = eventos == null ? List.of() : eventos;
        Map<String, Object> meta = metadatosDelRastro(lista);
        List<VistaPaso> pasos = pasos(meta);
        List<VistaFuenteRastro> consultadas = fuentes(meta.get("retrieved"));
        List<VistaFuenteRastro> citadas = citadas(meta.get("sources"), consultadas);
        List<String> memorias = textos(meta.get("memory_ids"));
        VistaEscalamiento escalamiento = escalamiento(meta.get("escalation"));
        String error = error(lista, pasos);
        return new VistaRastro(
                turnId,
                pasos,
                consultadas,
                citadas,
                memorias,
                escalamiento,
                duracion(lista, pasos),
                error
        );
    }

    private static Map<String, Object> metadatosDelRastro(List<EventoRastro> eventos) {
        Map<String, Object> elegido = Map.of();
        for (EventoRastro evento : eventos) {
            if (evento.metadata().containsKey("steps") || evento.metadata().containsKey("retrieved")
                    || "TURN_FAILED".equals(evento.tipo())) {
                elegido = evento.metadata();
            }
        }
        return elegido;
    }

    private static List<VistaPaso> pasos(Map<String, Object> meta) {
        if (!(meta.get("steps") instanceof List<?> lista)) {
            return List.of();
        }
        List<VistaPaso> pasos = new ArrayList<>();
        for (Object item : lista) {
            Map<String, Object> paso = comoMapa(item);
            if (paso.isEmpty()) {
                continue;
            }
            String nombre = texto(paso.get("step"));
            Instant hora = instante(paso.get("at"));
            EstadoPaso estado = estado(texto(paso.get("status")));
            String detalle = texto(paso.get("detail"));
            pasos.add(new VistaPaso(nombre, hora, estado, detalle == null || detalle.isBlank() ? null : detalle));
        }
        return pasos;
    }

    private static List<VistaFuenteRastro> fuentes(Object recuperadas) {
        if (!(recuperadas instanceof List<?> lista)) {
            return List.of();
        }
        List<VistaFuenteRastro> fuentes = new ArrayList<>();
        for (Object item : lista) {
            Map<String, Object> fuente = comoMapa(item);
            String id = texto(fuente.get("id"));
            if (id == null || id.isBlank()) {
                continue;
            }
            fuentes.add(new VistaFuenteRastro(
                    id,
                    etiquetaDeId(id),
                    texto(fuente.get("collection")),
                    entero(fuente.get("rank_text")),
                    entero(fuente.get("rank_semantic"))
            ));
        }
        return fuentes;
    }

    private static List<VistaFuenteRastro> citadas(Object citadas, List<VistaFuenteRastro> consultadas) {
        List<String> ids = textos(citadas);
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<String, VistaFuenteRastro> porId = new LinkedHashMap<>();
        for (VistaFuenteRastro fuente : consultadas) {
            porId.put(fuente.id(), fuente);
        }
        List<VistaFuenteRastro> salida = new ArrayList<>();
        for (String id : ids) {
            VistaFuenteRastro conocida = porId.get(id);
            salida.add(conocida != null ? conocida : new VistaFuenteRastro(id, etiquetaDeId(id), "", 0, 0));
        }
        return salida;
    }

    private static VistaEscalamiento escalamiento(Object valor) {
        Map<String, Object> mapa = comoMapa(valor);
        if (mapa.isEmpty() || !Boolean.TRUE.equals(mapa.get("required"))) {
            return null;
        }
        return new VistaEscalamiento(true, texto(mapa.get("channel")), texto(mapa.get("reason")));
    }

    private static String error(List<EventoRastro> eventos, List<VistaPaso> pasos) {
        for (EventoRastro evento : eventos) {
            if (!"TURN_FAILED".equals(evento.tipo())) {
                continue;
            }
            for (MotivoFalloTurno motivo : MotivoFalloTurno.values()) {
                if (motivo.codigo().equals(evento.motivo())) {
                    return Mensajes.texto("rastro." + motivo.codigo());
                }
            }
        }
        for (VistaPaso paso : pasos) {
            if ("answer".equals(paso.paso()) && paso.estado() == EstadoPaso.ERROR && paso.detalle() != null) {
                return paso.detalle();
            }
        }
        return null;
    }

    private static Duration duracion(List<EventoRastro> eventos, List<VistaPaso> pasos) {
        Instant inicio = null;
        Instant fin = null;
        for (VistaPaso paso : pasos) {
            if (paso.hora() == null) {
                continue;
            }
            inicio = inicio == null || paso.hora().isBefore(inicio) ? paso.hora() : inicio;
            fin = fin == null || paso.hora().isAfter(fin) ? paso.hora() : fin;
        }
        if (inicio == null) {
            for (EventoRastro evento : eventos) {
                if (evento.marca() == null) {
                    continue;
                }
                inicio = inicio == null || evento.marca().isBefore(inicio) ? evento.marca() : inicio;
                fin = fin == null || evento.marca().isAfter(fin) ? evento.marca() : fin;
            }
        }
        if (inicio == null || fin == null) {
            return null;
        }
        return Duration.between(inicio, fin);
    }

    private static EstadoPaso estado(String codigo) {
        if (codigo == null) {
            return EstadoPaso.OK;
        }
        for (EstadoPaso estado : EstadoPaso.values()) {
            if (estado.codigo().equals(codigo)) {
                return estado;
            }
        }
        return EstadoPaso.OK;
    }

    private static List<String> textos(Object valor) {
        if (!(valor instanceof List<?> lista)) {
            return List.of();
        }
        List<String> salida = new ArrayList<>();
        for (Object item : lista) {
            String texto = texto(item);
            if (texto != null && !texto.isBlank()) {
                salida.add(texto);
            }
        }
        return salida;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> comoMapa(Object valor) {
        if (valor instanceof Map<?, ?> mapa) {
            Map<String, Object> copia = new LinkedHashMap<>();
            mapa.forEach((clave, contenido) -> copia.put(String.valueOf(clave), contenido));
            return copia;
        }
        return Map.of();
    }

    private static String texto(Object valor) {
        return valor == null ? null : String.valueOf(valor);
    }

    private static int entero(Object valor) {
        return valor instanceof Number numero ? numero.intValue() : 0;
    }

    /** Etiqueta de marca para políticas ({@code POL-DEVO-001, sección 2}) y el id en FAQs. */
    static String etiquetaDeId(String id) {
        if (id == null || id.isBlank()) {
            return id;
        }
        int hash = id.lastIndexOf('#');
        if (hash <= 0 || !id.regionMatches(true, 0, "POL-", 0, 4)) {
            return id;
        }
        String politica = id.substring(0, hash);
        String seccion = id.substring(hash + 1);
        if (!seccion.chars().allMatch(Character::isDigit)) {
            return id;
        }
        return Mensajes.texto("fuente.cita", politica, seccion);
    }

    private static Instant instante(Object valor) {
        if (valor instanceof Instant instant) {
            return instant;
        }
        if (valor instanceof java.util.Date fecha) {
            return fecha.toInstant();
        }
        if (valor instanceof String texto && !texto.isBlank()) {
            return Instant.parse(texto);
        }
        return null;
    }
}
