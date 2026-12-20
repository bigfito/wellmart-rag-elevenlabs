package cloud.bigfito.rag.service.copiloto;

import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.copiloto.Escalamiento;
import cloud.bigfito.rag.model.copiloto.MotivoEscalamiento;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decide si un turno debe escalarse y a qué equipo (RF-21). El código de la lista cerrada que
 * devuelve el modelo manda; sin código, una cita marcada con {@code requires_human_escalation}
 * también escala. El destino solo se muestra si su sección está vigente y su texto contiene el
 * equipo y el correo. Nunca hace fallar el turno.
 */
public class DecisorEscalamiento {

    static final String MOTIVO_REVISION_HUMANA = "una política citada pide revisión humana";

    private static final Logger log = LoggerFactory.getLogger(DecisorEscalamiento.class);

    private final BusquedaConocimientoService busquedaService;

    public DecisorEscalamiento(BusquedaConocimientoService busquedaService) {
        this.busquedaService = busquedaService;
    }

    /**
     * @param codigoModelo     código de {@link MotivoEscalamiento} devuelto por el modelo, o {@code null}
     * @param citasVerificadas citas que pasaron el verificador en este turno
     */
    public Optional<Escalamiento> decidir(@Nullable String codigoModelo, List<ResultadoFuente> citasVerificadas) {
        if (codigoModelo != null) {
            if (!codigoModelo.isBlank()) {
                Optional<MotivoEscalamiento> motivo = MotivoEscalamiento.desdeCodigo(codigoModelo.trim());
                if (motivo.isPresent()) {
                    MotivoEscalamiento m = motivo.get();
                    return Optional.of(conDestinoVerificado(m.motivo(), m));
                }
            }
            log.warn("Código de escalamiento del modelo vacío o desconocido; se ignora.");
        }

        for (ResultadoFuente cita : citasVerificadas) {
            if (cita.requiereEscalamiento()) {
                return Optional.of(conDestinoVerificado(Mensajes.texto("motivo.revision"), destinoPorCita(cita.id())));
            }
        }
        return Optional.empty();
    }

    /** Destino documentado para una cita marcada; {@code null} cuando la política no fija equipo. */
    private static @Nullable MotivoEscalamiento destinoPorCita(String id) {
        if (id.startsWith("POL-SEGU-") || id.startsWith("POL-PAGO-003")) {
            return MotivoEscalamiento.FRAUDE;
        }
        if (id.startsWith("POL-USO-") || id.startsWith("POL-INGR-")) {
            return MotivoEscalamiento.REACCION_SALUD;
        }
        return null;
    }

    private Escalamiento conDestinoVerificado(String motivo, @Nullable MotivoEscalamiento destino) {
        if (destino == null || destino.seccion() == null) {
            return new Escalamiento(motivo, null, null, null);
        }
        try {
            Optional<ResultadoFuente> seccion = busquedaService.politicaVigente(destino.seccion());
            if (seccion.isPresent()) {
                String texto = seccion.get().contenidoCompleto();
                if (texto != null && texto.contains(destino.equipo()) && texto.contains(destino.correo())) {
                    return new Escalamiento(motivo, destino.equipo(), destino.correo(), destino.seccion());
                }
            }
        } catch (RuntimeException ex) {
            log.warn("No se pudo leer la sección de destino {}; se escala sin destino.", destino.seccion());
        }
        return new Escalamiento(motivo, null, null, null);
    }
}
