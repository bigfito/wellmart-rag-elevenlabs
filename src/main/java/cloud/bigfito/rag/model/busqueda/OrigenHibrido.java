package cloud.bigfito.rag.model.busqueda;

/**
 * Posición en cada subconsulta dentro de una búsqueda híbrida ({@code $rankFusion}).
 * Un valor {@code 0} significa que esa búsqueda no devolvió el documento.
 *
 * @param posicionTexto     posición en la subconsulta de texto ({@code $search}), o {@code 0}
 * @param posicionSemantica posición en la subconsulta vectorial ({@code $vectorSearch}), o {@code 0}
 * @param puntajeSemantico  puntaje de la subconsulta vectorial ({@code vectorSearchScore}), o
 *                          {@code 0} si no salió en ella. Es el que se compara con el umbral de
 *                          relevancia de la búsqueda híbrida (RF-08)
 */
public record OrigenHibrido(int posicionTexto, int posicionSemantica, double puntajeSemantico) {

    /** Origen sin puntaje semántico registrado. */
    public OrigenHibrido(int posicionTexto, int posicionSemantica) {
        this(posicionTexto, posicionSemantica, 0.0d);
    }
}
