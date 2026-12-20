package cloud.bigfito.rag.model.conversacion.rastro;

import cloud.bigfito.rag.model.conversacion.VistaAvisoEscalamiento;

/**
 * Si el caso debe salir del operador y por qué canal (RF-21, visto desde el rastro).
 */
public record VistaEscalamiento(boolean requerido, String canal, String motivo) {

    public VistaEscalamiento {
        canal = VistaAvisoEscalamiento.etiqueta(OfuscadorRastro.limpiar(canal));
        motivo = VistaAvisoEscalamiento.etiqueta(OfuscadorRastro.limpiar(motivo));
    }
}
