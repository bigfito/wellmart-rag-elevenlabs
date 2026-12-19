package cloud.bigfito.rag.service.memoriacliente;

import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.IdentificadorCliente;
import cloud.bigfito.rag.model.memoriacliente.PropuestaRegistrada;
import cloud.bigfito.rag.model.memoriacliente.ResultadoDecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Aplica la decisión del operador sobre una propuesta de memoria (RF-04, RF-28 y RF-44).
 * <p>
 * El contenido se lee de la conversación en MongoDB, nunca del navegador. Solo decide el
 * operador dueño de la conversación vigente y con el cliente de la sesión del servidor.
 * Repetir la petición no duplica nada: la primera decisión registrada es la que vale.
 */
@Service
public class DecisionMemoriaService {

    private static final int MAXIMO_INTENTOS = 3;
    private static final Logger log = LoggerFactory.getLogger(DecisionMemoriaService.class);

    private final ConversacionMemoriaService conversaciones;
    private final MemoriaClienteService memorias;

    public DecisionMemoriaService(ConversacionMemoriaService conversaciones, MemoriaClienteService memorias) {
        this.conversaciones = conversaciones;
        this.memorias = memorias;
    }

    /**
     * Registra la decisión. Si es aprobar, primero guarda la memoria: si el servicio de vectores
     * falla no se guarda nada y la propuesta sigue pendiente.
     *
     * @param conversacionId conversación activa de la sesión del servidor
     * @param operador       operador autenticado
     * @param clienteId      cliente de la sesión del servidor
     * @param turnId         turno de la propuesta, el único dato que envía el navegador
     * @throws ExcepcionMemoriaCliente con el motivo para el operador
     */
    public ResultadoDecisionMemoria decidir(
            @Nullable String conversacionId,
            String operador,
            @Nullable Long clienteId,
            @Nullable String turnId,
            DecisionMemoria decision
    ) {
        if (clienteId == null) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.SIN_CLIENTE,
                    "Decisión de memoria en una conversación sin cliente.");
        }
        Long cliente = IdentificadorCliente.validar(clienteId);
        if (conversacionId == null || conversacionId.isBlank()
                || conversaciones.obtenerConversacionVigentePropia(conversacionId, operador, cliente).isEmpty()) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.CONVERSACION_NO_VIGENTE,
                    "La conversación de la sesión no existe, venció o pertenece a otro operador o cliente.");
        }
        if (turnId == null || turnId.isBlank()) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.PROPUESTA_NO_ENCONTRADA,
                    "La petición no trae el turno de la propuesta.");
        }

        for (int intento = 0; intento < MAXIMO_INTENTOS; intento++) {
            long version = conversaciones.versionDeEventos(conversacionId);
            PropuestaRegistrada propuesta = conversaciones.buscarPropuesta(conversacionId, turnId.trim())
                    .orElseThrow(() -> new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.PROPUESTA_NO_ENCONTRADA,
                            "El turno no tiene una propuesta de memoria en esta conversación."));
            if (!propuesta.pendiente()) {
                log.info("Decisión de memoria repetida: la propuesta ya estaba {}.", propuesta.decision().codigo());
                return new ResultadoDecisionMemoria(propuesta.decision(), true, propuesta.contenido());
            }
            if (decision == DecisionMemoria.APROBADA) {
                guardarPropuesta(propuesta, cliente, conversacionId, operador);
            }
            if (conversaciones.registrarDecisionMemoria(conversacionId, propuesta.turnId(), decision, version)) {
                log.info("Propuesta de memoria {} por el operador (clave={}).", decision.codigo(), propuesta.clave());
                return new ResultadoDecisionMemoria(decision, false, propuesta.contenido());
            }
            log.info("Otra escritura llegó antes a la conversación; se vuelve a revisar la propuesta.");
        }
        throw new IllegalStateException("No se pudo registrar la decisión de memoria tras varios intentos.");
    }

    private void guardarPropuesta(PropuestaRegistrada propuesta, Long cliente, String conversacionId, String operador) {
        ClaveMemoria clave = ClaveMemoria.desdeCodigo(propuesta.clave())
                .orElseThrow(() -> new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.PROPUESTA_NO_PERMITIDA,
                        "La clave guardada ya no está en la lista permitida."));
        if (!clave.admiteFrase(propuesta.contenido())) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.PROPUESTA_NO_PERMITIDA,
                    "El contenido guardado no corresponde a ninguna frase fija permitida de " + clave.codigo() + ".");
        }
        memorias.motivoDeRechazoDelContenido(cliente, propuesta.contenido()).ifPresent(motivo -> {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.PROPUESTA_NO_PERMITIDA,
                    "La propuesta no pasa el filtro de privacidad: " + motivo);
        });
        memorias.guardarAprobada(cliente, TipoMemoria.DATO, clave, propuesta.contenido(), conversacionId, operador);
    }
}
