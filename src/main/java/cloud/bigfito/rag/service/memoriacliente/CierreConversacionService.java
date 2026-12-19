package cloud.bigfito.rag.service.memoriacliente;

import cloud.bigfito.rag.model.memoriacliente.CierrePendiente;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.IdentificadorCliente;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Reglas de «Terminar conversación» (RF-04 y RF-44). Con cliente, el copiloto propone un
 * resumen y el operador decide si lo guarda; en una consulta general solo se confirma el
 * cierre, sin resumen y sin llamar al modelo. El resumen pendiente queda ligado a la
 * conversación y a su {@code event_version}.
 */
@Service
public class CierreConversacionService {

    private static final Logger log = LoggerFactory.getLogger(CierreConversacionService.class);

    private final ConversacionMemoriaService conversaciones;
    private final ResumenConversacionService resumenService;
    private final MemoriaClienteService memorias;

    public CierreConversacionService(
            ConversacionMemoriaService conversaciones,
            ResumenConversacionService resumenService,
            MemoriaClienteService memorias
    ) {
        this.conversaciones = conversaciones;
        this.resumenService = resumenService;
        this.memorias = memorias;
    }

    /**
     * Prepara el cierre de la conversación vigente del operador.
     *
     * @throws ExcepcionMemoriaCliente si la conversación no es vigente, no tiene turnos o el resumen no se pudo redactar
     */
    public CierrePendiente preparar(@Nullable String conversacionId, String operador, @Nullable Long clienteId) {
        exigirConversacionVigente(conversacionId, operador, clienteId);
        if (conversaciones.listarTurnosDeConversacion(conversacionId, java.time.ZoneOffset.UTC).isEmpty()) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.SIN_TURNOS,
                    "Se pidió terminar una conversación sin turnos.");
        }
        long version = conversaciones.versionDeEventos(conversacionId);
        if (clienteId == null) {
            log.info("Cierre de una consulta general: se confirma sin resumen ni modelo.");
            return new CierrePendiente(conversacionId, version, null);
        }
        String resumen = resumenService.redactar(conversacionId, IdentificadorCliente.validar(clienteId));
        return new CierrePendiente(conversacionId, version, resumen);
    }

    /**
     * Guarda el resumen pendiente como memoria {@code summary} del cliente, aprobada por el operador.
     *
     * @throws ExcepcionMemoriaCliente con {@code RESUMEN_NO_VIGENTE} si llegó otro turno o cambió la
     *                                 conversación, o con {@code VECTOR_NO_DISPONIBLE} si no hay vector
     */
    public String guardarResumen(
            @Nullable CierrePendiente pendiente,
            @Nullable String conversacionId,
            String operador,
            @Nullable Long clienteId
    ) {
        if (clienteId == null) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.SIN_CLIENTE,
                    "Se pidió guardar un resumen en una consulta general.");
        }
        exigirConversacionVigente(conversacionId, operador, clienteId);
        if (pendiente == null || pendiente.esConsultaGeneral()
                || !pendiente.conversacionId().equals(conversacionId)
                || pendiente.versionEventos() != conversaciones.versionDeEventos(conversacionId)) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.RESUMEN_NO_VIGENTE,
                    "El resumen pendiente no corresponde a la conversación o a su versión actual.");
        }
        String id = memorias.guardarAprobada(clienteId, TipoMemoria.RESUMEN, null, pendiente.resumen(),
                conversacionId, operador);
        log.info("Resumen de la conversación guardado en la memoria del cliente con la aprobación del operador.");
        return id;
    }

    private void exigirConversacionVigente(@Nullable String conversacionId, String operador, @Nullable Long clienteId) {
        if (conversacionId == null || conversacionId.isBlank()
                || conversaciones.obtenerConversacionVigentePropia(conversacionId, operador, clienteId).isEmpty()) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.CONVERSACION_NO_VIGENTE,
                    "La conversación de la sesión no existe, venció o pertenece a otro operador o cliente.");
        }
    }
}
