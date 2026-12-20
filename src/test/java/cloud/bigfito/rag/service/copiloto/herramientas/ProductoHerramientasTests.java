package cloud.bigfito.rag.service.copiloto.herramientas;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.pedido.ProductoCatalogo;
import cloud.bigfito.rag.model.pedido.ProductoPrecio;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductoHerramientasTests {

    @Mock
    private CopilotoPedidoRepository repository;

    private ProductoHerramientas herramientas;
    private EjecutorHerramientas ejecutor;
    private RegistroHerramientas registro;

    @BeforeEach
    void preparar() {
        ejecutor = new EjecutorHerramientas(3);
        herramientas = new ProductoHerramientas(repository, ejecutor, ZoneId.of("America/Mexico_City"));
        registro = new RegistroHerramientas();
    }

    @Test
    void precioFuncionaEnConsultaGeneralYRegistraProducto() {
        ProductoPrecio producto = precio();
        when(repository.precioPorSkuYPais("SKU-001", "MX")).thenReturn(Optional.of(producto));
        ToolContext contexto = ejecutor.nuevoContexto(null, registro);

        ResultadoHerramienta resultado = herramientas.precioProducto("sku-001", "mx", contexto);

        assertThat(resultado.estado()).isEqualTo("ENCONTRADO");
        assertThat(resultado.datos()).isInstanceOf(Map.class);
        assertThat(((Map<?, ?>) resultado.datos()).get("precioLista")).isEqualTo(new BigDecimal("1250.00"));
        assertThat(registro.resultados().get("producto:SKU-001")).contains("1250.00");
    }

    @Test
    void catalogoFuncionaSinCliente() {
        ProductoCatalogo producto = new ProductoCatalogo(
                "SKU-001", "Producto Demo", "Cuidado", "100 ml", 100, "demo", "MXN", new BigDecimal("1250.00")
        );
        when(repository.catalogoPorPais("MX")).thenReturn(List.of(producto));
        ToolContext contexto = ejecutor.nuevoContexto(null, registro);

        ResultadoHerramienta resultado = herramientas.catalogoProductos("MX", contexto);

        assertThat(resultado.estado()).isEqualTo("ENCONTRADO");
        assertThat(registro.resultados()).containsOnlyKeys("producto:SKU-001");
    }

    @Test
    void precioEnInglesDevuelveNombreLineaCategoriaYPaisLocalizados() {
        ProductoPrecio producto = new ProductoPrecio(
                "WM-CC-2401", "Orange Blossom Moon", "Silk Body Cream", "226 g", 226,
                "Body Care", "Mexico", "MXN", new BigDecimal("349.00")
        );
        when(repository.precioPorSkuYPais("WM-CC-2401", "MX")).thenReturn(Optional.of(producto));
        ToolContext contexto = ejecutor.nuevoContexto(null, registro);

        ResultadoHerramienta resultado = herramientas.precioProducto("wm-cc-2401", "mx", contexto);

        assertThat(resultado.estado()).isEqualTo("ENCONTRADO");
        assertThat(registro.resultados().get("producto:WM-CC-2401"))
                .contains("Orange Blossom Moon", "Silk Body Cream", "Body Care", "Mexico", "349.00");
    }

    @Test
    void catalogoEnInglesDevuelveProductosLocalizados() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        try {
            ProductoCatalogo producto = new ProductoCatalogo(
                    "WM-CC-2401", "Orange Blossom Moon", "Silk Body Cream", "226 g", 226,
                    "Body Care", "Mexico", "MXN", new BigDecimal("349.00")
            );
            when(repository.catalogoPorPais("MX")).thenReturn(List.of(producto));
            ToolContext contexto = ejecutor.nuevoContexto(null, registro);

            ResultadoHerramienta resultado = herramientas.catalogoProductos("mx", contexto);

            assertThat(resultado.estado()).isEqualTo("ENCONTRADO");
            Object elemento = ((List<?>) resultado.datos()).getFirst();
            assertThat(elemento).isInstanceOf(Map.class);
            Map<String, Object> datos = (Map<String, Object>) elemento;
            assertThat(datos)
                    .containsEntry("nombre", "Orange Blossom Moon")
                    .containsEntry("linea", "Silk Body Cream")
                    .containsEntry("categoria", "Body Care")
                    .containsEntry("pais", "Mexico");
            assertThat(registro.resultados().get("producto:WM-CC-2401"))
                    .contains("Orange Blossom Moon", "Silk Body Cream", "Body Care", "Mexico", "349.00");
        } finally {
            LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));
        }
    }

    @Test
    void maximoTresEsCompartidoPorElTurno() {
        when(repository.precioPorSkuYPais("SKU-001", "MX")).thenReturn(Optional.of(precio()));
        ToolContext contexto = ejecutor.nuevoContexto(null, registro);

        herramientas.precioProducto("SKU-001", "MX", contexto);
        herramientas.precioProducto("SKU-001", "MX", contexto);
        herramientas.precioProducto("SKU-001", "MX", contexto);
        ResultadoHerramienta cuarta = herramientas.precioProducto("SKU-001", "MX", contexto);

        assertThat(cuarta.estado()).isEqualTo("LIMITE");
        assertThat(cuarta.mensaje()).contains("máximo de 3");
        verify(repository, times(3)).precioPorSkuYPais("SKU-001", "MX");
        assertThat(registro.llamadas()).hasSize(3);
    }

    @Test
    void postgresCaidoDevuelveErrorControlado() {
        when(repository.precioPorSkuYPais("SKU-001", "MX"))
                .thenThrow(new DataAccessResourceFailureException("caída simulada"));
        ToolContext contexto = ejecutor.nuevoContexto(null, registro);

        ResultadoHerramienta resultado = herramientas.precioProducto("SKU-001", "MX", contexto);

        assertThat(resultado.estado()).isEqualTo("ERROR");
        assertThat(resultado.mensaje()).contains("fuentes documentales");
        assertThat(resultado.mensaje()).doesNotContain("simulada");
    }

    private static ProductoPrecio precio() {
        return new ProductoPrecio(
                "SKU-001", "Producto Demo", "Cuidado", "100 ml", 100, "demo", "MX", "MXN", new BigDecimal("1250.00")
        );
    }
}
