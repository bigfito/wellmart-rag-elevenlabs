package cloud.bigfito.rag.model.conversacion;

import java.time.ZoneId;
import java.util.List;

import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.memoriacliente.VistaPropuestaMemoria;
import org.jspecify.annotations.Nullable;

/**
 * Modelo de vista completo de un turno para {@code templates/home.html}.
 * {@code propuestaMemoria} es la propuesta de memoria del cliente del turno, con su decisión,
 * o {@code null} si no la hubo (RF-04). No se guarda en {@code ui_turn}: se reconstruye desde
 * {@code metadata.memory_proposal} y el evento {@code MEMORY_REVIEWED}.
 */
public record VistaTurno(
        EstadoRespuestaCopiloto estado,
        String consulta,
        String modalidadEtiqueta,
        String instanteIso,
        String instanteFormateado,
        List<VistaFrase> respuestaDirecta,
        List<VistaFrase> detalles,
        List<VistaFrase> condiciones,
        String mensaje,
        String avisoFalloModelo,
        String textoParaCopiar,
        List<VistaFuente> citas,
        List<VistaFuente> fuentesConsultadas,
        List<VistaFuente> politicasRecuperadas,
        List<VistaFuente> faqsRecuperadas,
        @Nullable VistaPropuestaMemoria propuestaMemoria,
        @Nullable VistaAvisoEscalamiento avisoEscalamiento
) {

    /** Turno sin propuesta de memoria. */
    public VistaTurno(
            EstadoRespuestaCopiloto estado,
            String consulta,
            String modalidadEtiqueta,
            String instanteIso,
            String instanteFormateado,
            List<VistaFrase> respuestaDirecta,
            List<VistaFrase> detalles,
            List<VistaFrase> condiciones,
            String mensaje,
            String avisoFalloModelo,
            String textoParaCopiar,
            List<VistaFuente> citas,
            List<VistaFuente> fuentesConsultadas,
            List<VistaFuente> politicasRecuperadas,
            List<VistaFuente> faqsRecuperadas
    ) {
        this(estado, consulta, modalidadEtiqueta, instanteIso, instanteFormateado, respuestaDirecta, detalles,
                condiciones, mensaje, avisoFalloModelo, textoParaCopiar, citas, fuentesConsultadas,
                politicasRecuperadas, faqsRecuperadas, null);
    }

    /** Turno sin aviso de escalamiento (turnos anteriores a RF-21). */
    public VistaTurno(
            EstadoRespuestaCopiloto estado,
            String consulta,
            String modalidadEtiqueta,
            String instanteIso,
            String instanteFormateado,
            List<VistaFrase> respuestaDirecta,
            List<VistaFrase> detalles,
            List<VistaFrase> condiciones,
            String mensaje,
            String avisoFalloModelo,
            String textoParaCopiar,
            List<VistaFuente> citas,
            List<VistaFuente> fuentesConsultadas,
            List<VistaFuente> politicasRecuperadas,
            List<VistaFuente> faqsRecuperadas,
            @Nullable VistaPropuestaMemoria propuestaMemoria
    ) {
        this(estado, consulta, modalidadEtiqueta, instanteIso, instanteFormateado, respuestaDirecta, detalles,
                condiciones, mensaje, avisoFalloModelo, textoParaCopiar, citas, fuentesConsultadas,
                politicasRecuperadas, faqsRecuperadas, propuestaMemoria, null);
    }

    /** El mismo turno con su propuesta de memoria. */
    public VistaTurno conPropuestaMemoria(@Nullable VistaPropuestaMemoria propuesta) {
        return new VistaTurno(estado, consulta, modalidadEtiqueta, instanteIso, instanteFormateado, respuestaDirecta,
                detalles, condiciones, mensaje, avisoFalloModelo, textoParaCopiar, citas, fuentesConsultadas,
                politicasRecuperadas, faqsRecuperadas, propuesta, avisoEscalamiento);
    }

    /** El mismo turno con su aviso de escalamiento (RF-21). */
    public VistaTurno conAvisoEscalamiento(@Nullable VistaAvisoEscalamiento aviso) {
        return new VistaTurno(estado, consulta, modalidadEtiqueta, instanteIso, instanteFormateado, respuestaDirecta,
                detalles, condiciones, mensaje, avisoFalloModelo, textoParaCopiar, citas, fuentesConsultadas,
                politicasRecuperadas, faqsRecuperadas, propuestaMemoria, aviso);
    }

    public boolean tienePropuestaMemoria() {
        return propuestaMemoria != null;
    }

    public boolean tieneAvisoEscalamiento() {
        return avisoEscalamiento != null;
    }

    public boolean esConFuentes() {
        return estado == EstadoRespuestaCopiloto.CON_FUENTES;
    }

    public boolean esSinInformacion() {
        return estado == EstadoRespuestaCopiloto.SIN_INFORMACION;
    }

    /** Conserva el título genérico para avisos anteriores y consultas sin respaldo documental. */
    public String tituloSinInformacion() {
        return switch (mensaje) {
            case RespuestaCopiloto.AVISO_IDENTIFICAR_CLIENTE -> "Identificación del cliente";
            case RespuestaCopiloto.AVISO_PRIVACIDAD_PEDIDOS -> "Acceso a pedidos";
            case RespuestaCopiloto.AVISO_FALLO_CONSULTA_PEDIDO -> "Consulta de pedido no disponible";
            case null, default -> "No tengo información suficiente";
        };
    }

    /** Los avisos de pedido ya incluyen el siguiente paso para el operador. */
    public boolean esAvisoPedido() {
        return esSinInformacion() && (RespuestaCopiloto.AVISO_IDENTIFICAR_CLIENTE.equals(mensaje)
                || RespuestaCopiloto.AVISO_PRIVACIDAD_PEDIDOS.equals(mensaje)
                || RespuestaCopiloto.AVISO_FALLO_CONSULTA_PEDIDO.equals(mensaje));
    }

    public boolean esFalloModelo() {
        return estado == EstadoRespuestaCopiloto.FALLO_MODELO;
    }

    public boolean tieneResultadosBusqueda() {
        return !politicasRecuperadas.isEmpty() || !faqsRecuperadas.isEmpty();
    }

    /** La coincidencia recuperada solo es una cita si este turno verificó el mismo documento y sección. */
    public boolean citaFuente(VistaFuente fuente) {
        return citas.stream().anyMatch(cita -> fuente.id().equals(cita.id()));
    }

    public long cantidadCitadas() {
        return java.util.stream.Stream.concat(politicasRecuperadas.stream(), faqsRecuperadas.stream())
                .filter(this::citaFuente).count();
    }

    public static VistaTurno desde(RespuestaCopiloto r, ZoneId zonaHoraria) {
        List<VistaFuente> citas = r.citasVerificadas().stream()
                .map(f -> VistaFuente.desde(f, r.tipoBusqueda()))
                .toList();
        List<VistaFuente> consultadas = r.fuentesEnviadas().stream()
                .map(f -> VistaFuente.desde(f, r.tipoBusqueda()))
                .toList();
        List<VistaFuente> politicas = r.resultadosBusqueda().politicas().stream()
                .map(f -> VistaFuente.desde(f, r.tipoBusqueda()))
                .toList();
        List<VistaFuente> faqs = r.resultadosBusqueda().faqs().stream()
                .map(f -> VistaFuente.desde(f, r.tipoBusqueda()))
                .toList();

        VistaTurno vista = new VistaTurno(
                r.estado(),
                r.consulta(),
                r.tipoBusqueda().etiqueta(),
                r.instante().toString(),
                FormateadorMarcaWellmart.formatearInstante(r.instante(), zonaHoraria),
                frases(r.respuestaDirecta()),
                frases(r.detalles()),
                frases(r.condiciones()),
                r.mensaje(),
                r.avisoFalloModelo(),
                r.textoParaCopiar(),
                citas,
                consultadas,
                politicas,
                faqs
        );
        if (r.escalamiento() == null) {
            return vista;
        }
        return vista.conAvisoEscalamiento(
                VistaAvisoEscalamiento.desde(vista, r.escalamiento().motivo(), r.escalamiento().canal()));
    }

    private static List<VistaFrase> frases(List<FraseRespuesta> frases) {
        return frases.stream().map(VistaFrase::desde).toList();
    }
}
