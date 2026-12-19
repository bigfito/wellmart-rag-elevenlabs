package cloud.bigfito.rag.controller.historial;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HistorialPanelTests {

    @Test
    @DisplayName("el panel de inicio tiene las dos pestañas, el enlace sin javascript y la marca de memoria")
    void elPanelDeInicioTieneLasDosPestanas() throws Exception {
        String home = Files.readString(Path.of("src/main/resources/templates/home.html"), StandardCharsets.UTF_8);
        String script = Files.readString(Path.of("src/main/resources/static/js/historial.js"), StandardCharsets.UTF_8);
        String css = Files.readString(Path.of("src/main/resources/static/css/historial.css"), StandardCharsets.UTF_8);

        assertThat(home)
                .contains("id=\"tab-historial\"")
                .contains("id=\"tab-memoria\"")
                .contains("role=\"tablist\"")
                .contains("Abrir el historial")
                .contains("~{fragments/customer-memory :: memorias-cliente}")
                .contains("/js/historial.js");
        assertThat(script)
                .contains("data-icon")
                .contains("createElementNS")
                .doesNotContain("WM_ICONOS.aplicar")
                .contains("data-fragment=\"panel-historial\"")
                .contains("aria-busy")
                .contains("ultimaUrl")
                .contains("Reintentar")
                .contains("ArrowRight")
                .contains("ArrowLeft")
                .contains("/historial/panel")
                .contains("document.activeElement")
                .contains("\"busqueda\"")
                .contains("\"pagina\"")
                .contains("\"orden\"")
                .contains("\"tamano\"")
                .doesNotContain("consulta=")
                .doesNotContain("Acceso de operadores");
        assertThat(home).doesNotContain("historial-sin-js");
        assertThat(css)
                .contains("grid-template-columns: minmax(0, 1fr) minmax(16rem, 22rem)")
                .contains("align-items: start")
                .contains("max-height: min(33rem, 60vh)");
    }
}
