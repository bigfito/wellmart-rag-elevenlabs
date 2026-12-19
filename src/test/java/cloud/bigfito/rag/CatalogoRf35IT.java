package cloud.bigfito.rag;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.service.copiloto.herramientas.EjecutorHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.ProductoHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.RegistroHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.ResultadoHerramienta;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Los 15 productos y sus 105 precios coinciden con SQL independiente (RF-35). */
@SpringBootTest
class CatalogoRf35IT {

    private record PrecioSql(String sku, String pais, BigDecimal precio) {
    }

    @Autowired
    private ProductoHerramientas productoHerramientas;

    @Autowired
    private EjecutorHerramientas ejecutorHerramientas;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void losQuinceProductosCoincidenEnTodosLosPaises() {
        List<PrecioSql> precios = jdbcClient.sql("""
                        SELECT sku, pais, precio_lista FROM retail.v_precio_producto
                        ORDER BY sku, pais
                        """)
                .query((rs, fila) -> new PrecioSql(
                        rs.getString("sku"), rs.getString("pais"), rs.getBigDecimal("precio_lista")
                )).list();

        assertThat(precios).hasSize(105);
        assertThat(precios.stream().map(PrecioSql::sku).collect(java.util.stream.Collectors.toSet())).hasSize(15);

        for (PrecioSql esperado : precios) {
            ResultadoHerramienta resultado = productoHerramientas.precioProducto(
                    esperado.sku(), esperado.pais(), ejecutorHerramientas.nuevoContexto(null, new RegistroHerramientas())
            );
            assertThat(resultado.estado()).as("%s / %s", esperado.sku(), esperado.pais()).isEqualTo("ENCONTRADO");
            assertThat(resultado.datos()).isInstanceOf(Map.class);
            Map<?, ?> producto = (Map<?, ?>) resultado.datos();
            assertThat(producto.get("sku")).isEqualTo(esperado.sku());
            assertThat(producto.get("pais")).isEqualTo(esperado.pais());
            assertThat((BigDecimal) producto.get("precioLista")).isEqualByComparingTo(esperado.precio());
        }
    }
}
