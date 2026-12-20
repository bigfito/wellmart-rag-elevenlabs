package cloud.bigfito.rag.service.copiloto.herramientas;

import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.model.pedido.ProductoCatalogo;
import cloud.bigfito.rag.model.pedido.ProductoPrecio;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Herramientas públicas de catálogo y precio; no consultan identidad ni pedidos. */
@Component
public class ProductoHerramientas {

    private final CopilotoPedidoRepository repository;
    private final EjecutorHerramientas ejecutor;
    private final ZoneId zonaHoraria;

    public ProductoHerramientas(
            CopilotoPedidoRepository repository,
            EjecutorHerramientas ejecutor,
            ZoneId zonaHoraria
    ) {
        this.repository = repository;
        this.ejecutor = ejecutor;
        this.zonaHoraria = zonaHoraria;
    }

    @Tool(name = "precio_producto", description = "Consulta el precio de lista de un SKU en un país con código ISO, por ejemplo MX, CO, CL, AR, PE, ES o PT.")
    public ResultadoHerramienta precioProducto(
            @ToolParam(description = "SKU exacto del producto") String sku,
            @ToolParam(description = "Código de país de dos letras") String pais,
            ToolContext contexto
    ) {
        String skuNormalizado = normalizar(sku);
        String paisNormalizado = normalizar(pais);
        return ejecutor.ejecutar(contexto, "precio_producto", () -> {
            Optional<ProductoPrecio> producto = repository.precioPorSkuYPais(skuNormalizado, paisNormalizado);
            if (producto.isEmpty()) {
                return ResultadoHerramienta.noEncontrado();
            }
            String referencia = "producto:" + producto.get().sku();
            ejecutor.registrar(contexto, referencia, producto.get());
            return ResultadoHerramienta.encontrado(referencia, producto.get(), zonaHoraria);
        });
    }

    @Tool(name = "catalogo_productos", description = "Lista productos activos y precios de un país; no contiene ingredientes ni instrucciones de uso.")
    public ResultadoHerramienta catalogoProductos(
            @ToolParam(description = "Código de país de dos letras") String pais,
            ToolContext contexto
    ) {
        String paisNormalizado = normalizar(pais);
        return ejecutor.ejecutar(contexto, "catalogo_productos", () -> {
            List<ProductoCatalogo> productos = repository.catalogoPorPais(paisNormalizado);
            // El país visible coincide con precio_producto. El ISO sigue siendo el filtro SQL.
            productos.forEach(p -> ejecutor.registrar(contexto, "producto:" + p.sku(),
                    new ProductoPrecio(p.sku(), p.nombre(), p.linea(), p.tamano(), p.pesoGramos(),
                            p.categoria(), p.pais() == null || p.pais().isBlank() ? paisNormalizado : p.pais(),
                            p.moneda(), p.precioLista())));
            return ResultadoHerramienta.encontrado(null, productos, zonaHoraria);
        });
    }

    private static String normalizar(String valor) {
        return valor == null ? "" : valor.trim().toUpperCase(Locale.ROOT);
    }
}
