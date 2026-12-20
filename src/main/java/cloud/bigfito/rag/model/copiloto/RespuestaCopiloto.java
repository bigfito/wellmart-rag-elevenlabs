package cloud.bigfito.rag.model.copiloto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.memoriacliente.PropuestaMemoria;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import org.jspecify.annotations.Nullable;

/**
 * Respuesta completa de un turno del copiloto lista para presentarse al operador (RF-08 y RF-46).
 *
 * @param estado             estado funcional del turno
 * @param consulta           pregunta original del operador
 * @param tipoBusqueda       modalidad ejecutada en MongoDB
 * @param instante           marca de tiempo UTC en que concluyó el turno
 * @param respuestaDirecta   frases de la conclusión directa, ya comprobadas
 * @param detalles           frases de precisiones adicionales, ya comprobadas
 * @param condiciones        frases de condiciones o límites, ya comprobadas
 * @param mensaje            explicación de información insuficiente cuando {@code estado == SIN_INFORMACION}
 * @param avisoFalloModelo   mensaje sin detalles técnicos cuando {@code estado == FALLO_MODELO}
 * @param citasVerificadas   fuentes que respaldan alguna frase mostrada, sin repetir
 * @param fuentesEnviadas    subconjunto de fuentes enviadas al contexto del modelo
 * @param resultadosBusqueda listas completas recuperadas de {@code faq} y {@code policy}
 * @param memoriasDelTurno   paso {@code long_term_memory}: memorias del cliente entregadas al modelo (RF-04)
 * @param propuestaMemoria   propuesta de memoria ya validada por la aplicación, o {@code null} (RF-04)
 * @param escalamiento       decisión de remitir el turno a un equipo, o {@code null} si no escala (RF-21)
 * @param descartes          motivo de cada frase quitada por el verificador, sin el texto de la frase (RF-08)
 */
public record RespuestaCopiloto(
        EstadoRespuestaCopiloto estado,
        String consulta,
        TipoBusqueda tipoBusqueda,
        Instant instante,
        List<FraseRespuesta> respuestaDirecta,
        List<FraseRespuesta> detalles,
        List<FraseRespuesta> condiciones,
        String mensaje,
        String avisoFalloModelo,
        List<ResultadoFuente> citasVerificadas,
        List<ResultadoFuente> fuentesEnviadas,
        ResultadosBusqueda resultadosBusqueda,
        RecuperacionMemorias memoriasDelTurno,
        @Nullable PropuestaMemoria propuestaMemoria,
        @Nullable Escalamiento escalamiento,
        List<String> descartes
) {

    public static final String AVISO_IDENTIFICAR_CLIENTE =
            "Primero identifica al cliente para consultar sus pedidos o los datos de su cuenta.";
    public static final String AVISO_PRIVACIDAD_PEDIDOS =
            "Solo puedo mostrar pedidos del cliente identificado. El chat no permite cambiar de cliente. "
            + "Verifica el folio y el cliente seleccionado.";
    public static final String AVISO_FALLO_CONSULTA_PEDIDO =
            "No se pudo consultar el pedido en este momento. Inténtalo de nuevo más tarde.";

    public RespuestaCopiloto {
        respuestaDirecta = respuestaDirecta == null ? List.of() : List.copyOf(respuestaDirecta);
        detalles = detalles == null ? List.of() : List.copyOf(detalles);
        condiciones = condiciones == null ? List.of() : List.copyOf(condiciones);
        citasVerificadas = citasVerificadas == null ? List.of() : List.copyOf(citasVerificadas);
        fuentesEnviadas = fuentesEnviadas == null ? List.of() : List.copyOf(fuentesEnviadas);
        memoriasDelTurno = memoriasDelTurno == null ? RecuperacionMemorias.consultaGeneral() : memoriasDelTurno;
        descartes = descartes == null ? List.of() : List.copyOf(descartes);
    }

    /** Respuesta sin memoria del cliente (consulta general o turnos anteriores a RF-04). */
    public RespuestaCopiloto(
            EstadoRespuestaCopiloto estado,
            String consulta,
            TipoBusqueda tipoBusqueda,
            Instant instante,
            List<FraseRespuesta> respuestaDirecta,
            List<FraseRespuesta> detalles,
            List<FraseRespuesta> condiciones,
            String mensaje,
            String avisoFalloModelo,
            List<ResultadoFuente> citasVerificadas,
            List<ResultadoFuente> fuentesEnviadas,
            ResultadosBusqueda resultadosBusqueda
    ) {
        this(estado, consulta, tipoBusqueda, instante, respuestaDirecta, detalles, condiciones, mensaje,
                avisoFalloModelo, citasVerificadas, fuentesEnviadas, resultadosBusqueda,
                RecuperacionMemorias.consultaGeneral(), null);
    }

    /** Respuesta sin escalamiento (turnos anteriores a RF-21). */
    public RespuestaCopiloto(
            EstadoRespuestaCopiloto estado,
            String consulta,
            TipoBusqueda tipoBusqueda,
            Instant instante,
            List<FraseRespuesta> respuestaDirecta,
            List<FraseRespuesta> detalles,
            List<FraseRespuesta> condiciones,
            String mensaje,
            String avisoFalloModelo,
            List<ResultadoFuente> citasVerificadas,
            List<ResultadoFuente> fuentesEnviadas,
            ResultadosBusqueda resultadosBusqueda,
            RecuperacionMemorias memoriasDelTurno,
            @Nullable PropuestaMemoria propuestaMemoria
    ) {
        this(estado, consulta, tipoBusqueda, instante, respuestaDirecta, detalles, condiciones, mensaje,
                avisoFalloModelo, citasVerificadas, fuentesEnviadas, resultadosBusqueda,
                memoriasDelTurno, propuestaMemoria, null, List.of());
    }

    /** Copia de la respuesta con la decisión de escalamiento aplicada (RF-21). */
    public RespuestaCopiloto conEscalamiento(@Nullable Escalamiento escalamiento) {
        return new RespuestaCopiloto(estado, consulta, tipoBusqueda, instante, respuestaDirecta, detalles,
                condiciones, mensaje, avisoFalloModelo, citasVerificadas, fuentesEnviadas, resultadosBusqueda,
                memoriasDelTurno, propuestaMemoria, escalamiento, descartes);
    }

    /** Copia de la respuesta con los motivos de las frases descartadas por el verificador (RF-08). */
    public RespuestaCopiloto conDescartes(List<String> descartes) {
        return new RespuestaCopiloto(estado, consulta, tipoBusqueda, instante, respuestaDirecta, detalles,
                condiciones, mensaje, avisoFalloModelo, citasVerificadas, fuentesEnviadas, resultadosBusqueda,
                memoriasDelTurno, propuestaMemoria, escalamiento, descartes);
    }

    /**
     * Identificadores reales de las memorias citadas por frases de tipo MEMORIA que pasaron el
     * verificador, sin repetir. Son las que se guardan en {@code metadata.memory_ids} y las
     * únicas que se renuevan.
     */
    public List<String> memoriasUsadas() {
        Set<String> ids = new LinkedHashSet<>();
        List<FraseRespuesta> todas = new ArrayList<>(respuestaDirecta);
        todas.addAll(detalles);
        todas.addAll(condiciones);
        for (FraseRespuesta frase : todas) {
            if (frase.esMemoria() && frase.idMemoria() != null) {
                ids.add(frase.idMemoria());
            }
        }
        return List.copyOf(ids);
    }

    /** Las frases de la conclusión directa, unidas en un párrafo. */
    public String textoRespuestaDirecta() {
        return unir(respuestaDirecta);
    }

    /** Texto plano completo para la acción «Copiar respuesta» de la interfaz. */
    public String textoParaCopiar() {
        StringBuilder sb = new StringBuilder();
        agregarSeccion(sb, null, unir(respuestaDirecta));
        agregarSeccion(sb, Mensajes.texto("chat.detalles") + ": ", unir(detalles));
        agregarSeccion(sb, Mensajes.texto("fuente.condiciones") + ": ", unir(condiciones));
        if (!citasVerificadas.isEmpty()) {
            agregarSeccion(sb, Mensajes.texto("nav.fuentes") + ": ",
                    String.join("; ", citasVerificadas.stream().map(ResultadoFuente::etiquetaCita)
                            .map(cloud.bigfito.rag.model.conversacion.VistaFuente::citaVisible).toList()));
        }
        return sb.toString();
    }

    private static String unir(List<FraseRespuesta> frases) {
        return frases.stream().map(FraseRespuesta::texto).map(String::trim).collect(Collectors.joining(" "));
    }

    private static void agregarSeccion(StringBuilder sb, String prefijo, String texto) {
        if (texto == null || texto.isBlank()) {
            return;
        }
        if (!sb.isEmpty()) {
            sb.append("\n\n");
        }
        if (prefijo != null) {
            sb.append(prefijo);
        }
        sb.append(texto.trim());
    }
}
