package cloud.bigfito.rag.model.copiloto;

/**
 * Tipo de cada frase de una respuesta del copiloto (RF-04 y RF-08).
 */
public enum TipoFrase {
    /** Habla de una política o de una FAQ: lleva su cita y la frase copiada de la fuente. */
    FUENTE,
    /** Dato transaccional obtenido por una herramienta en este turno. */
    DATO,
    /**
     * Dato o preferencia del cliente tomado de una memoria aprobada entregada en este turno
     * (RF-04). No afirma reglas de una política: eso sigue siendo FUENTE.
     */
    MEMORIA,
    /**
     * Recuerdo de lo dicho en esta misma conversación (RF-55 y RF-56): se comprueba contra los
     * eventos originales del operador y del copiloto, nunca contra el resumen ni el modelo.
     * No afirma reglas, plazos, importes ni el estado actual: eso exige respaldo de este turno.
     */
    CONVERSACION,
    /** Une la respuesta: un saludo, una pregunta al operador o el paso siguiente. Sin datos ni cifras. */
    ENLACE
}
