package cloud.bigfito.rag.controller.fuentes;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El contenido de /fuentes usa el mismo margen que /home y /pedidos.
 */
class MargenesFuentesTests {

    @Test
    @DisplayName("la página de fuentes usa el mismo relleno que inicio y pedidos")
    void laPaginaDeFuentesUsaElMismoRellenoQueInicioYPedidos() throws Exception {
        String css = Files.readString(Path.of("src/main/resources/static/css/fuentes.css"), StandardCharsets.UTF_8);
        String pedidos = Files.readString(Path.of("src/main/resources/static/css/clientes-pedidos.css"), StandardCharsets.UTF_8);

        assertThat(css).contains("width: min(100%, var(--wm-ancho-maximo))");
        assertThat(css).contains("margin-inline: auto");
        assertThat(css).contains("padding: var(--wm-espacio-6) var(--wm-espacio-4) var(--wm-espacio-12)");
        assertThat(css).contains("padding: var(--wm-espacio-8) var(--wm-espacio-6) var(--wm-espacio-16)");
        assertThat(pedidos).contains("padding: var(--wm-espacio-6) var(--wm-espacio-4) var(--wm-espacio-12)");
        assertThat(pedidos).contains("padding: var(--wm-espacio-8) var(--wm-espacio-6) var(--wm-espacio-16)");
    }
}
