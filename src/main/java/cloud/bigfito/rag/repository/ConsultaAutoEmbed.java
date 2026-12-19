package cloud.bigfito.rag.repository;

import java.util.Locale;
import java.util.function.Supplier;

import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import com.mongodb.MongoCommandException;
import org.springframework.dao.DataAccessException;

/**
 * Ejecuta una consulta con {@code query.text} sobre un índice {@code autoEmbed} de Atlas y
 * traduce a {@link ExcepcionEmbeddings} los fallos del proveedor que vectoriza el texto (RF-49 y RF-64).
 * Cualquier otro error de MongoDB se propaga sin cambios.
 */
public final class ConsultaAutoEmbed {

    private ConsultaAutoEmbed() {
    }

    /**
     * Ejecuta {@code consulta}; si falla porque el proveedor de Atlas no pudo vectorizar el texto,
     * lanza {@link ExcepcionEmbeddings} con código {@code SERVICIO_NO_DISPONIBLE} y el error original
     * como causa.
     *
     * @param consulta la agregación que se ejecuta
     * @param mensaje  el mensaje de la excepción de dominio
     * @return lo que devuelve {@code consulta}
     */
    public static <T> T ejecutar(Supplier<T> consulta, String mensaje) {
        try {
            return consulta.get();
        } catch (MongoCommandException | DataAccessException ex) {
            if (!esFalloDeProveedor(ex)) {
                throw ex;
            }
            throw new ExcepcionEmbeddings(ExcepcionEmbeddings.Codigo.SERVICIO_NO_DISPONIBLE, mensaje, ex);
        }
    }

    // RF-49. El código 8 (UnknownError) por sí solo no distingue un fallo de Voyage de uno de MongoDB.
    static boolean esFalloDeProveedor(Throwable fallo) {
        for (Throwable causa = fallo; causa != null; causa = causa.getCause()) {
            String mensaje = causa instanceof MongoCommandException comando
                    ? comando.getErrorMessage() : causa.getMessage();
            if (mensaje == null) {
                continue;
            }
            String detalle = mensaje.toLowerCase(Locale.ROOT);
            if (detalle.contains("embedding provider")
                    || (detalle.contains("embedding") || detalle.contains("$vectorsearch"))
                    && (detalle.contains("rate limit") || detalle.contains("quota") || detalle.contains("too many requests"))) {
                return true;
            }
        }
        return false;
    }
}
