package cloud.bigfito.rag.controller.historial;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HistorialPanelTests {

    @Test
    @DisplayName("el panel de inicio tiene las tres pestañas, el enlace sin javascript y la marca de memoria")
    void elPanelDeInicioTieneLasTresPestanas() throws Exception {
        String home = Files.readString(Path.of("src/main/resources/templates/home.html"), StandardCharsets.UTF_8);
        String script = Files.readString(Path.of("src/main/resources/static/js/historial.js"), StandardCharsets.UTF_8);
        String css = Files.readString(Path.of("src/main/resources/static/css/conversacion.css"), StandardCharsets.UTF_8);

        var doc = Jsoup.parse(home);
        var tabs = doc.select("#panel-lateral #context-panel [role=tablist] [role=tab]");
        assertThat(tabs.eachAttr("id")).containsExactly("tab-evidencia", "tab-historial", "tab-memoria");
        for (var tab : tabs) {
            boolean activa = tab.id().equals("tab-evidencia");
            assertThat(tab.attr("aria-selected")).isEqualTo(String.valueOf(activa));
            assertThat(tab.attr("tabindex")).isEqualTo(activa ? "0" : "-1");
            var panel = doc.expectFirst("#" + tab.attr("aria-controls") + "[role=tabpanel]");
            assertThat(panel.attr("aria-labelledby")).isEqualTo(tab.id());
            assertThat(panel.hasAttr("hidden")).isEqualTo(!activa);
        }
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
                .contains(".lateral { position: fixed;", "overflow: auto; overscroll-behavior: contain;")
                .contains(".historial-pestanas { position: sticky;", ".historial-lista a { display: grid;")
                .containsSubsequence("@media (min-width: 64rem)",
                        "grid-template-columns: minmax(0, 1fr) clamp(21rem, 31vw, var(--wm-ancho-evidencia))",
                        ".lateral { position: relative;", "min-height: 0;");
        String paginas = Files.readString(Path.of("src/main/resources/static/css/paginas.css"));
        assertThat(paginas).containsSubsequence("@media (min-width: 48rem)",
                ".historial-main .historial-busqueda { grid-template-columns: minmax(0, 1fr) 11rem 8rem auto auto;");
    }
}
