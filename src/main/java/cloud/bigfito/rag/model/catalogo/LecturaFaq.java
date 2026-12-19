package cloud.bigfito.rag.model.catalogo;

/** Lectura de una FAQ. El identificador inválido no consulta la base. */
public sealed interface LecturaFaq permits LecturaFaq.Ok, LecturaFaq.Invalido, LecturaFaq.Ausente, LecturaFaq.Fallo {

    record Ok(DocumentoFaq documento) implements LecturaFaq {
    }

    record Invalido() implements LecturaFaq {
    }

    record Ausente() implements LecturaFaq {
    }

    record Fallo() implements LecturaFaq {
    }
}
