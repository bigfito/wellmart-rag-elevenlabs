package cloud.bigfito.rag.model.memoriacliente;

/**
 * Error de la memoria de largo plazo del cliente (RF-04 y RF-44). Cada código trae el mensaje
 * que ve el operador: qué pasó y qué puede hacer. El mensaje técnico va solo al registro.
 */
public class ExcepcionMemoriaCliente extends RuntimeException {

    /** Motivo del error, con el texto que se muestra en pantalla. */
    public enum Codigo {
        CLIENTE_INVALIDO(
                "El número de cliente no es válido. Vuelve a identificar al cliente."),
        SIN_CLIENTE(
                "Esta conversación no tiene un cliente identificado: la memoria del cliente no aplica."),
        CONVERSACION_NO_VIGENTE(
                "La conversación ya no está activa o no te pertenece. Actualiza la página."),
        PROPUESTA_NO_ENCONTRADA(
                "No encontramos esa propuesta en la conversación activa. Actualiza la página."),
        PROPUESTA_YA_DECIDIDA(
                "Esta propuesta ya se decidió antes. No se cambió nada."),
        PROPUESTA_NO_PERMITIDA(
                "La propuesta no cumple las reglas de privacidad o de preferencias permitidas. No se guardó."),
        VECTOR_NO_DISPONIBLE(
                "No pudimos guardar la memoria porque el servicio de vectores no respondió. La propuesta sigue pendiente; inténtalo de nuevo."),
        SIN_TURNOS(
                "La conversación todavía no tiene turnos que terminar."),
        SIN_TURNOS_VERIFICADOS(
                "La conversación no tiene respuestas verificadas que resumir. Puedes terminar sin guardar o seguir conversando."),
        TURNO_EN_CURSO(
                "Hay una consulta en curso en esta conversación. Espera a que termine e inténtalo de nuevo."),
        RESUMEN_NO_VIGENTE(
                "El resumen ya no corresponde a la conversación: llegó otro turno o la conversación cambió. Vuelve a pulsar «Terminar conversación»."),
        RESUMEN_DESCARTADO_PRIVACIDAD(
                "El resumen se descartó por privacidad. Puedes terminar sin guardar o seguir conversando."),
        RESUMEN_NO_DISPONIBLE(
                "No pudimos redactar el resumen en este momento. Puedes reintentar o terminar sin guardarlo.");

        private final String mensajeOperador;

        Codigo(String mensajeOperador) {
            this.mensajeOperador = mensajeOperador;
        }

        public String mensajeOperador() {
            return mensajeOperador;
        }
    }

    private final Codigo codigo;

    public ExcepcionMemoriaCliente(Codigo codigo, String detalleTecnico) {
        super(detalleTecnico);
        this.codigo = codigo;
    }

    public ExcepcionMemoriaCliente(Codigo codigo, String detalleTecnico, Throwable causa) {
        super(detalleTecnico, causa);
        this.codigo = codigo;
    }

    public Codigo codigo() {
        return codigo;
    }

    /** Texto para la pantalla, sin detalles técnicos. */
    public String mensajeOperador() {
        return codigo.mensajeOperador();
    }
}
