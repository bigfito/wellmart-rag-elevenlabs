package cloud.bigfito.rag.repository.jdbc;

import java.util.List;
import java.util.Locale;

import cloud.bigfito.rag.repository.cliente.PantallaClienteRepository;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.repository.pedido.PantallaPedidoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class RepositorioI18nTests {

    private JdbcClient jdbcClient;

    @BeforeEach
    void prepararJdbc() {
        jdbcClient = mock(JdbcClient.class, RETURNS_DEEP_STUBS);
    }

    @AfterEach
    void restaurarEspanol() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));
    }

    @Test
    void pantallaEnEspanolConservaProyeccionesOriginales() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));
        PantallaPedidoRepository repository = new PantallaPedidoRepository(jdbcClient);

        repository.resumenDeCliente("WM-0010", 1);
        repository.lineasDeCliente("WM-0010", 1);
        repository.devolucionesDeCliente("WM-0010", 1);

        assertThat(sqlCapturado(3)).allSatisfy(sql -> assertThat(sql)
                .doesNotContain("nombre_en", "linea_en", "tamano_en", "categoria_en", "pais_en", "producto_en", "envio_pais_en"));
    }

    @Test
    void pantallaEnInglesUsaColumnasEnConFallback() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        PantallaPedidoRepository repository = new PantallaPedidoRepository(jdbcClient);

        repository.resumenDeCliente("WM-0010", 1);
        repository.lineasDeCliente("WM-0010", 1);
        repository.devolucionesDeCliente("WM-0010", 1);

        List<String> sql = sqlCapturado(3);
        assertThat(sql.get(0))
                .contains("pais_en", "envio_pais_en", "COALESCE");
        assertThat(sql.get(1))
                .contains("nombre_en", "linea_en", "tamano_en", "COALESCE");
        assertThat(sql.get(2)).contains("producto_en", "COALESCE");
    }

    @Test
    void copilotoEnEspanolConservaProyeccionesOriginales() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));
        CopilotoPedidoRepository repository = new CopilotoPedidoRepository(jdbcClient);

        repository.pedidoPorFolio("WM-0010", 1);
        repository.lineasPorFolio("WM-0010", 1);
        repository.devolucionesPorFolio("WM-0010", 1);
        repository.precioPorSkuYPais("WM-CC-2401", "MX");
        repository.catalogoPorPais("MX");

        assertThat(sqlCapturado(5)).allSatisfy(sql -> assertThat(sql)
                .doesNotContain("nombre_en", "linea_en", "tamano_en", "categoria_en", "pais_en", "producto_en", "envio_pais_en"));
    }

    @Test
    void copilotoEnInglesUsaColumnasEnConFallback() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        CopilotoPedidoRepository repository = new CopilotoPedidoRepository(jdbcClient);

        repository.pedidoPorFolio("WM-0010", 1);
        repository.lineasPorFolio("WM-0010", 1);
        repository.devolucionesPorFolio("WM-0010", 1);
        repository.precioPorSkuYPais("WM-CC-2401", "MX");
        repository.catalogoPorPais("MX");

        List<String> sql = sqlCapturado(5);
        assertThat(sql.get(0)).contains("pais_en", "COALESCE");
        assertThat(sql.get(1)).contains("nombre_en", "linea_en", "tamano_en", "COALESCE");
        assertThat(sql.get(2)).contains("producto_en", "COALESCE");
        assertThat(sql.get(3))
                .contains("nombre_en", "linea_en", "tamano_en", "categoria_en", "pais_en", "COALESCE");
        assertThat(sql.get(4))
                .contains("nombre_en", "linea_en", "tamano_en", "categoria_en", "COALESCE")
                .contains("COALESCE(NULLIF(pais_en, ''), pais) AS pais", "WHERE pais = :pais")
                .doesNotContain("WHERE pais_en");
    }

    @Test
    void listadosConservanFiltrosYOrdenSinRecortarFilas() {
        new CopilotoPedidoRepository(jdbcClient).pedidosDeCliente(1L);
        new PantallaClienteRepository(jdbcClient).buscarPorNombre("López");

        var sql = sqlCapturado(2);
        assertThat(sql.get(0)).contains("WHERE cliente_id = :clienteId", "ORDER BY fecha_orden DESC, numero_orden")
                .doesNotContainIgnoringCase("LIMIT");
        assertThat(sql.get(1)).contains("ILIKE '%' || :nombre || '%'", "ORDER BY c.apellido, c.nombre, c.cliente_id")
                .doesNotContainIgnoringCase("LIMIT");
    }

    private List<String> sqlCapturado(int llamadas) {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(jdbcClient, times(llamadas)).sql(captor.capture());
        return captor.getAllValues();
    }
}
