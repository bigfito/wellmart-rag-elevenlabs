package cloud.bigfito.rag;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/** Las 56 reglas de pedidos y catálogo bilingüe con una violación revertida (RF-45). */
@SpringBootTest
class ReglasPedidosRf45IT {

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${POSTGRES_USER}")
    private String usuario;

    @Value("${POSTGRES_PASSWORD}")
    private String password;

    @Test
    void lasReglasDeIntegridadDanCeroConElDueno() throws Exception {
        try (Connection conexion = abrirConexion()) {
            assertThat(ejecutarReglas(conexion)).allMatch(violacion -> violacion == 0);
        }
    }

    @Test
    void unaViolacionSeDetectaYDesapareceConRollback() throws Exception {
        try (Connection conexion = abrirConexion()) {
            conexion.setAutoCommit(false);
            try (Statement cambio = conexion.createStatement()) {
                cambio.executeUpdate("""
                        UPDATE retail.precio_producto
                           SET precio_lista = precio_lista + 1
                         WHERE producto_id = (SELECT min(producto_id) FROM retail.precio_producto)
                           AND pais = 'MX'
                        """);
            }
            assertThat(ejecutarReglas(conexion)).anyMatch(violacion -> violacion > 0);

            conexion.rollback();
            assertThat(ejecutarReglas(conexion)).allMatch(violacion -> violacion == 0);
        }
    }

    private Connection abrirConexion() throws Exception {
        return DriverManager.getConnection(url, usuario, password);
    }

    private static List<Long> ejecutarReglas(Connection conexion) throws Exception {
        String sql = Files.readString(Path.of("data-models/postgresql-model/05-verificar-datos.sql"));
        List<Long> violaciones = new ArrayList<>();
        try (Statement consulta = conexion.createStatement()) {
            boolean hayResultados = consulta.execute(sql);
            while (true) {
                if (hayResultados) {
                    try (ResultSet rs = consulta.getResultSet()) {
                        while (rs.next()) {
                            violaciones.add(rs.getLong("violaciones"));
                        }
                    }
                } else if (consulta.getUpdateCount() == -1) {
                    break;
                }
                hayResultados = consulta.getMoreResults();
            }
        }
        assertThat(violaciones).hasSize(56);
        return violaciones;
    }
}
