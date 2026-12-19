package cloud.bigfito.rag.model.conversacion.rastro;

/**
 * Si el caso debe salir del operador y por qué canal (RF-21, visto desde el rastro).
 */
public record VistaEscalamiento(boolean requerido, String canal, String motivo) {

    public VistaEscalamiento {
        canal = OfuscadorRastro.limpiar(canal);
        motivo = OfuscadorRastro.limpiar(motivo);
    }
}
