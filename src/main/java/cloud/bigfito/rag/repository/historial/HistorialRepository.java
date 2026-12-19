package cloud.bigfito.rag.repository.historial;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.conversacion.rastro.EventoRastro;
import cloud.bigfito.rag.model.historial.FilaHistorial;
import cloud.bigfito.rag.model.historial.PaginaCruda;

/**
 * Lectura de {@code session} para el historial de un cliente (RF-30).
 * No escribe y no devuelve el vector del título.
 */
public interface HistorialRepository {

    PaginaCruda listar(long clienteId, boolean ascendente, int pagina, int tamano, Instant ahora);

    List<FilaHistorial> buscarTexto(long clienteId, String consulta, int limite, Instant ahora);

    List<FilaHistorial> buscarSemantica(long clienteId, List<Double> vector, int limite, Instant ahora);

    List<FilaHistorial> buscarHibrida(
            long clienteId,
            String consulta,
            List<Double> vector,
            int limite,
            int porBusqueda,
            double puntajeMinimoSemantico,
            Instant ahora
    );

    /**
     * Como {@link #buscarSemantica}, pero envía el texto de la consulta al índice {@code autoEmbed}
     * de Atlas, que calcula el vector (RF-64). Un fallo del proveedor de Atlas lanza
     * {@link cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings}.
     */
    List<FilaHistorial> buscarSemanticaTexto(long clienteId, String consulta, int limite, Instant ahora);

    /**
     * Como {@link #buscarHibrida}, pero la rama semántica envía el texto de la consulta al índice
     * {@code autoEmbed} de Atlas (RF-64). Un fallo del proveedor de Atlas lanza
     * {@link cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings}.
     */
    List<FilaHistorial> buscarHibridaTexto(
            long clienteId,
            String consulta,
            int limite,
            int porBusqueda,
            double puntajeMinimoSemantico,
            Instant ahora
    );

    Optional<FilaHistorial> buscarVigente(String conversacionId, long clienteId, Instant ahora);

    List<EventoRastro> eventos(String conversacionId, Instant ahora);
}
