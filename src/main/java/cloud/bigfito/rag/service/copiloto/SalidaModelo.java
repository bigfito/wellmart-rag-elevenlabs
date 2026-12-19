package cloud.bigfito.rag.service.copiloto;

import java.util.List;

import cloud.bigfito.rag.model.copiloto.TipoFrase;

/**
 * Esquema estructurado que el modelo devuelve en cada turno (RF-04 y RF-08).
 * <p>
 * La respuesta llega como listas de frases. Cada frase que habla de una política o de una
 * FAQ es de tipo {@code FUENTE} y trae el identificador de su fuente y la frase exacta que
 * copió de ella. Un dato del cliente tomado de una memoria aprobada es de tipo
 * {@code MEMORIA}. Las demás son de tipo {@code ENLACE}.
 *
 * @param informacionSuficiente {@code false} si las fuentes no contienen la respuesta
 * @param respuestaDirecta      frases de la conclusión directa
 * @param detalles              frases de pasos o precisiones adicionales
 * @param condiciones           frases de plazos, requisitos o exclusiones
 * @param explicacion           solo si {@code informacionSuficiente} es {@code false}: qué dato no consta
 * @param propuestaMemoria      opcional: una preferencia duradera del cliente que vale la pena
 *                              recordar; {@code null} si no hay. La aplicación la valida antes de mostrarla
 * @param motivoEscalamiento    opcional: código de la lista cerrada de {@link cloud.bigfito.rag.model.copiloto.MotivoEscalamiento}
 *                              cuando la consulta describe un caso que debe escalarse; {@code null} si no
 */
public record SalidaModelo(
        Boolean informacionSuficiente,
        List<FraseModelo> respuestaDirecta,
        List<FraseModelo> detalles,
        List<FraseModelo> condiciones,
        String explicacion,
        PropuestaModelo propuestaMemoria,
        String motivoEscalamiento
) {

    /** Salida sin propuesta de memoria ni motivo de escalamiento. */
    public SalidaModelo(
            Boolean informacionSuficiente,
            List<FraseModelo> respuestaDirecta,
            List<FraseModelo> detalles,
            List<FraseModelo> condiciones,
            String explicacion
    ) {
        this(informacionSuficiente, respuestaDirecta, detalles, condiciones, explicacion, null, null);
    }

    /** Salida sin motivo de escalamiento. */
    public SalidaModelo(
            Boolean informacionSuficiente,
            List<FraseModelo> respuestaDirecta,
            List<FraseModelo> detalles,
            List<FraseModelo> condiciones,
            String explicacion,
            PropuestaModelo propuestaMemoria
    ) {
        this(informacionSuficiente, respuestaDirecta, detalles, condiciones, explicacion, propuestaMemoria, null);
    }

    /**
     * Una frase tal como la escribe el modelo, antes de comprobarla.
     *
     * @param texto       la frase para el operador
     * @param tipo        {@code FUENTE}, {@code DATO}, {@code MEMORIA}, {@code CONVERSACION} o {@code ENLACE}
     * @param fuenteId    ID documental, referencia {@code pedido:...}/{@code producto:...} o {@code memoria:M1}
     * @param citaTextual frase copiada de una fuente; vacía en {@code DATO}, {@code MEMORIA}, {@code CONVERSACION} y {@code ENLACE}
     */
    public record FraseModelo(String texto, TipoFrase tipo, String fuenteId, String citaTextual) {
    }

    /**
     * Lo que el modelo propone recordar del cliente, antes de validarlo. El modelo solo indica la
     * clave y la opción cerrada; nunca redacta el texto.
     *
     * @param clave  una de las claves permitidas que recibe en sus instrucciones
     * @param opcion una de las opciones cerradas definidas para esa clave
     */
    public record PropuestaModelo(String clave, String opcion) {
    }
}
