package cloud.bigfito.rag.service.copiloto.herramientas;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.util.HashSet;
import java.util.Set;

import cloud.bigfito.rag.model.pedido.DevolucionPedido;
import cloud.bigfito.rag.model.pedido.LineaPedido;
import cloud.bigfito.rag.model.pedido.PagoPedido;
import cloud.bigfito.rag.model.pedido.PedidoClienteLista;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.model.pedido.PedidoEnvio;
import cloud.bigfito.rag.model.pedido.ProductoCatalogo;
import cloud.bigfito.rag.model.pedido.ProductoPrecio;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;

import static org.assertj.core.api.Assertions.assertThat;

class PrivacidadHerramientasTests {

    @Test
    void herramientasNoUsanRepositoriosDePantallaNiCamposDeContacto() throws Exception {
        Path base = Path.of("src/main/java/cloud/bigfito/rag");
        List<Path> archivos;
        try (var rutas = Files.walk(base.resolve("service/copiloto/herramientas"))) {
            archivos = rutas.filter(Files::isRegularFile).toList();
        }
        for (Path archivo : archivos) {
            String codigo = Files.readString(archivo);
            assertThat(codigo)
                    .doesNotContain("PantallaClienteRepository")
                    .doesNotContain("PantallaPedidoRepository")
                    .doesNotContain("pan_")
                    .doesNotContain("correo")
                    .doesNotContain("telefono")
                    .doesNotContain("envioLinea");
        }

        String repositorio = Files.readString(base.resolve("repository/copiloto/herramientas/CopilotoPedidoRepository.java"));
        assertThat(repositorio)
                .doesNotContain("correo")
                .doesNotContain("telefono")
                .doesNotContain("envio_linea")
                .doesNotContain("INSERT ")
                .doesNotContain("UPDATE ")
                .doesNotContain("DELETE ");
    }

    @Test
    void recordsDevueltosNoTienenComponentesPersonalesNiAnidados() {
        Set<String> prohibidos = Set.of(
                "correo", "email", "telefono", "celular", "direccion", "calle",
                "codigopostal", "apellido", "nombrecliente"
        );
        Set<Class<?>> tipos = Set.of(
                PedidoDetalle.class, PedidoClienteLista.class, PedidoEnvio.class, LineaPedido.class,
                PagoPedido.class, DevolucionPedido.class, ProductoPrecio.class, ProductoCatalogo.class
        );
        for (Class<?> tipo : tipos) {
            comprobarComponentes(tipo, prohibidos, new HashSet<>());
        }
    }

    private void comprobarComponentes(Class<?> tipo, Set<String> prohibidos, Set<Class<?>> visitados) {
        if (!visitados.add(tipo)) {
            return;
        }
        for (RecordComponent componente : tipo.getRecordComponents()) {
            assertThat(prohibidos).doesNotContain(componente.getName().toLowerCase());
            if (componente.getType().isRecord()) {
                comprobarComponentes(componente.getType(), prohibidos, visitados);
            }
        }
    }

    @Test
    void elModeloNoPuedeEnviarClienteIdNiContactoComoParametro() {
        for (Class<?> tipo : List.of(PedidoHerramientas.class, ProductoHerramientas.class)) {
            for (Method metodo : tipo.getDeclaredMethods()) {
                if (!metodo.isAnnotationPresent(Tool.class)) {
                    continue;
                }
                for (Parameter parametro : metodo.getParameters()) {
                    if (parametro.getType().equals(ToolContext.class)) {
                        continue;
                    }
                    assertThat(parametro.getName())
                            .isIn("folio", "sku", "pais")
                            .isNotEqualTo("clienteId");
                }
            }
        }
    }
}
