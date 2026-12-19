package cloud.bigfito.rag.repository.cliente;

import java.util.List;

import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ClientePorFolio;
import cloud.bigfito.rag.repository.jdbc.CronometroJdbc;
import cloud.bigfito.rag.repository.jdbc.MapeoJdbc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Consultas pan_* de identificación de clientes, solo para la pantalla. */
@Repository
public class PantallaClienteRepository {

    private static final Logger log = LoggerFactory.getLogger(PantallaClienteRepository.class);

    private static final String POR_CORREO = """
            SELECT c.cliente_id, c.nombre, c.apellido, c.correo, c.telefono,
                   (SELECT count(*) FROM retail.v_orden_resumen o WHERE o.cliente_id = c.cliente_id) AS pedidos
              FROM retail.v_cliente c
             WHERE lower(c.correo) = lower(:correo)
            """;

    private static final String POR_TELEFONO = """
            SELECT c.cliente_id, c.nombre, c.apellido, c.correo, c.telefono,
                   (SELECT count(*) FROM retail.v_orden_resumen o WHERE o.cliente_id = c.cliente_id) AS pedidos
              FROM retail.v_cliente c
             WHERE c.telefono = ANY(CAST(:telefonos AS text[]))
             ORDER BY c.cliente_id
            """;

    private static final String POR_NUMERO = """
            SELECT c.cliente_id, c.nombre, c.apellido, c.correo, c.telefono,
                   (SELECT count(*) FROM retail.v_orden_resumen o WHERE o.cliente_id = c.cliente_id) AS pedidos
              FROM retail.v_cliente c
             WHERE c.cliente_id = :clienteId
            """;

    private static final String POR_NOMBRE = """
            SELECT c.cliente_id, c.nombre, c.apellido, c.correo, c.telefono,
                   (SELECT count(*) FROM retail.v_orden_resumen o WHERE o.cliente_id = c.cliente_id) AS pedidos
              FROM retail.v_cliente c
             WHERE (c.nombre || ' ' || c.apellido) ILIKE '%' || :nombre || '%'
             ORDER BY c.apellido, c.nombre, c.cliente_id
             LIMIT 50
            """;

    private static final String POR_FOLIO = """
            SELECT cliente_id, nombre, apellido, correo, telefono, numero_orden
              FROM retail.v_orden_resumen
             WHERE numero_orden = :numeroOrden
            """;

    private final JdbcClient jdbcClient;

    public PantallaClienteRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<ClientePerfil> buscarPorCorreo(String correo) {
        return CronometroJdbc.medir(log, "pan_cliente_por_correo", () -> jdbcClient.sql(POR_CORREO)
                .param("correo", correo).query(MapeoJdbc.CLIENTE_PERFIL).list());
    }

    public List<ClientePerfil> buscarPorTelefono(List<String> telefonos) {
        return CronometroJdbc.medir(log, "pan_cliente_por_telefono", () -> jdbcClient.sql(POR_TELEFONO)
                .param("telefonos", telefonos.toArray(String[]::new))
                .query(MapeoJdbc.CLIENTE_PERFIL).list());
    }

    public List<ClientePerfil> buscarPorNumero(long clienteId) {
        return CronometroJdbc.medir(log, "pan_cliente_por_numero", () -> jdbcClient.sql(POR_NUMERO)
                .param("clienteId", clienteId).query(MapeoJdbc.CLIENTE_PERFIL).list());
    }

    public List<ClientePerfil> buscarPorNombre(String nombre) {
        return CronometroJdbc.medir(log, "pan_cliente_por_nombre", () -> jdbcClient.sql(POR_NOMBRE)
                .param("nombre", nombre).query(MapeoJdbc.CLIENTE_PERFIL).list());
    }

    public List<ClientePorFolio> buscarPorFolio(String folio) {
        return CronometroJdbc.medir(log, "pan_cliente_por_folio", () -> jdbcClient.sql(POR_FOLIO)
                .param("numeroOrden", folio).query(MapeoJdbc.CLIENTE_POR_FOLIO).list());
    }
}
