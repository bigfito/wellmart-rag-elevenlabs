package cloud.bigfito.rag.model.copiloto;

import cloud.bigfito.rag.model.busqueda.ResultadoFuente;

/**
 * Una frase de la respuesta que ya pasó la comprobación de RF-08.
 *
 * @param texto       la frase que ve el operador
 * @param tipo        {@link TipoFrase#FUENTE}, {@link TipoFrase#DATO}, {@link TipoFrase#MEMORIA},
 *                    {@link TipoFrase#CONVERSACION} o {@link TipoFrase#ENLACE}
 * @param fuente      la fuente que la respalda; {@code null} en una frase de enlace, dato, memoria o recuerdo
 * @param citaTextual la frase exacta de la fuente; en DATO la referencia y en MEMORIA el
 *                    identificador real de la memoria, que nunca se muestra ni se envía al modelo
 */
public record FraseRespuesta(String texto, TipoFrase tipo, ResultadoFuente fuente, String citaTextual) {

    public static FraseRespuesta enlace(String texto) {
        return new FraseRespuesta(texto, TipoFrase.ENLACE, null, null);
    }

    /** En DATO, citaTextual contiene la referencia pedido:... o producto:.... */
    public static FraseRespuesta dato(String texto, String referencia) {
        return new FraseRespuesta(texto, TipoFrase.DATO, null, referencia);
    }

    /** En MEMORIA, citaTextual guarda el identificador real de la memoria citada (RF-04). */
    public static FraseRespuesta memoria(String texto, String idMemoria) {
        return new FraseRespuesta(texto, TipoFrase.MEMORIA, null, idMemoria);
    }

    /** Recuerdo verificado contra los eventos originales de esta conversación (RF-56): sin ID visible. */
    public static FraseRespuesta conversacion(String texto) {
        return new FraseRespuesta(texto, TipoFrase.CONVERSACION, null, null);
    }

    public boolean esFuente() {
        return tipo == TipoFrase.FUENTE;
    }

    public boolean esDato() {
        return tipo == TipoFrase.DATO;
    }

    public boolean esMemoria() {
        return tipo == TipoFrase.MEMORIA;
    }

    public boolean esConversacion() {
        return tipo == TipoFrase.CONVERSACION;
    }

    /** Identificador real de la memoria citada, o {@code null} si la frase no es de memoria. */
    public String idMemoria() {
        return esMemoria() ? citaTextual : null;
    }

    public String referenciaDato() {
        return esDato() ? citaTextual : null;
    }
}
