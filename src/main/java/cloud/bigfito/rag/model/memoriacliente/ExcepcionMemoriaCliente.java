package cloud.bigfito.rag.model.memoriacliente;

import cloud.bigfito.rag.model.Mensajes;

/**
 * Error de la memoria de largo plazo del cliente (RF-04 y RF-44). Cada código trae el mensaje
 * que ve el operador: qué pasó y qué puede hacer. El mensaje técnico va solo al registro.
 */
public class ExcepcionMemoriaCliente extends RuntimeException {

    /** Motivo del error, con el texto que se muestra en pantalla. */
    public enum Codigo {
        CLIENTE_INVALIDO(
                "memoria.clienteInvalido"),
        SIN_CLIENTE(
                "memoria.sinCliente"),
        CONVERSACION_NO_VIGENTE(
                "memoria.inactiva"),
        PROPUESTA_NO_ENCONTRADA(
                "memoria.ausente"),
        PROPUESTA_YA_DECIDIDA(
                "memoria.decidida"),
        PROPUESTA_NO_PERMITIDA(
                "memoria.rechazada"),
        VECTOR_NO_DISPONIBLE(
                "memoria.sinVectores"),
        SIN_TURNOS(
                "memoria.sinTurnos"),
        SIN_TURNOS_VERIFICADOS(
                "memoria.sinVerificar"),
        TURNO_EN_CURSO(
                "memoria.enCurso"),
        RESUMEN_NO_VIGENTE(
                "memoria.desactualizada"),
        RESUMEN_DESCARTADO_PRIVACIDAD(
                "memoria.privacidadResumen"),
        RESUMEN_NO_DISPONIBLE(
                "memoria.errorResumen");

        private final String mensajeOperador;

        Codigo(String mensajeOperador) {
            this.mensajeOperador = mensajeOperador;
        }

        public String mensajeOperador() {
            return Mensajes.texto(mensajeOperador);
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
