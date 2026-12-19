package cloud.bigfito.rag.controller.fuentes;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MargenesFuentesTests {

    @Test
    @DisplayName("fuentes y pedidos comparten el contenedor v2 y sus márgenes en móvil y escritorio")
    void fuentesYPedidosCompartenElContenedorResponsivo() throws Exception {
        Path recursos = Path.of("src/main/resources");
        for (String pagina : new String[]{"fuentes", "pedidos"}) {
            var doc = Jsoup.parse(Files.readString(recursos.resolve("templates/" + pagina + ".html")));
            String clase = pagina.equals("fuentes") ? "fuentes-main" : "clientes-pedidos-main";
            assertThat(doc.select("main#contenido." + clase)).hasSize(1);
            assertThat(doc.select("head link[rel=stylesheet]").eachAttr("th:href"))
                    .containsSubsequence("@{/css/wellmart.css}", "@{/css/base.css}", "@{/css/paginas.css}");
        }

        String css = Files.readString(recursos.resolve("static/css/paginas.css"), StandardCharsets.UTF_8);
        String contenedor = ".clientes-pedidos-main, .page, .historial-main, .fuentes-main";
        assertThat(css).containsSubsequence(
                contenedor + " { width: min(100%, 78rem); margin-inline: auto; "
                        + "padding: var(--wm-espacio-4) var(--wm-espacio-4) var(--wm-espacio-12);",
                "@media (min-width: 64rem)",
                contenedor + " { padding: var(--wm-espacio-5) var(--wm-espacio-10) var(--wm-espacio-16);",
                ".fuentes-listas { grid-template-columns: repeat(2, minmax(0, 1fr));");
    }
}
