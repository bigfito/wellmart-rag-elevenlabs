package cloud.bigfito.rag.model.busqueda;

/**
 * Resultado individual recuperado de {@code faq} o {@code policy} (RF-05, RF-23 y RF-43).
 */
public record ResultadoFuente(
        int posicion,
        double puntaje,
        String id,
        ColeccionConocimiento coleccion,
        String documentoId,
        Integer numeroSeccion,
        String titulo,
        String tituloSeccion,
        String fragmento,
        String condiciones,
        String contenidoCompleto,
        String tipoDocumento,
        String categoria,
        Integer version,
        String mercado,
        String idioma,
        String ultimaVerificacion,
        String vigenteDesde,
        String vigenteHasta,
        String estado,
        int nivelAutoridad,
        boolean requiereEscalamiento,
        OrigenHibrido origen
) {

    /**
     * Etiqueta visible de la cita conforme a {@code branding/BRANDING.md}, sección 13.2:
     * {@code FAQ-DEVO-009} o {@code POL-DEVO-002, sección 5}.
     */
    public String etiquetaCita() {
        if (coleccion == ColeccionConocimiento.POLICY && numeroSeccion != null) {
            return documentoId + ", sección " + numeroSeccion;
        }
        return id;
    }

    /** Identificador seguro para atributos HTML {@code id} y anclas {@code href}. */
    public String claveDom() {
        return id.replace('#', '-');
    }

    /** Crea una copia del resultado con la posición definitiva (1..N) tras aplicar filtros. */
    public ResultadoFuente conPosicion(int nuevaPosicion) {
        return new ResultadoFuente(
                nuevaPosicion,
                puntaje,
                id,
                coleccion,
                documentoId,
                numeroSeccion,
                titulo,
                tituloSeccion,
                fragmento,
                condiciones,
                contenidoCompleto,
                tipoDocumento,
                categoria,
                version,
                mercado,
                idioma,
                ultimaVerificacion,
                vigenteDesde,
                vigenteHasta,
                estado,
                nivelAutoridad,
                requiereEscalamiento,
                origen
        );
    }
}
