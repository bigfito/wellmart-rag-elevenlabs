package cloud.bigfito.rag.model.copiloto;

/**
 * Resultado funcional de un turno del copiloto (RF-08 y RF-46).
 */
public enum EstadoRespuestaCopiloto {
    /** Respuesta generada por el modelo con al menos una cita recuperada y vigente. */
    CON_FUENTES,
    /** Las fuentes vigentes no contienen la respuesta o ninguna cita pasó la verificación. */
    SIN_INFORMACION,
    /** El modelo falló, rechazó responder o no hay clave configurada; la búsqueda sí funcionó. */
    FALLO_MODELO
}
