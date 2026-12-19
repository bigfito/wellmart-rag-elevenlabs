package cloud.bigfito.rag.model.catalogo;

import java.util.List;

/** Documento de FAQ para la ficha, sin vector. Los campos ausentes quedan nulos o en lista vacía. */
public record DocumentoFaq(
        String id,
        String pregunta,
        String respuesta,
        String condiciones,
        List<String> alternativas,
        List<String> palabrasClave,
        List<String> fuentes,
        String categoria,
        String subcategoria,
        String alcance,
        String producto,
        String intencion,
        String idioma,
        Boolean sensibleAlTiempo,
        String verificacion,
        String estado,
        int tamano
) {
}
