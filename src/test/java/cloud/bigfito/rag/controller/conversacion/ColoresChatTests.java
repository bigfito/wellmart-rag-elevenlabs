package cloud.bigfito.rag.controller.conversacion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ColoresChatTests {
    private static final Path CSS = Path.of("src/main/resources/static/css");
    private static final Pattern DEFINICION = Pattern.compile("(--(?:wm|v2)-[\\w-]+)\\s*:");
    private static final Pattern USO = Pattern.compile("var\\(\\s*(--[\\w-]+)");
    private static final Pattern COLOR_LITERAL = Pattern.compile("(?i)#[a-f0-9]{3,8}\\b|\\b(?:rgba?|hsla?)\\(");

    private static String reglas(String archivo) throws IOException {
        return Files.readString(CSS.resolve(archivo)).replaceAll("(?s)/\\*.*?\\*/", "");
    }

    @Test
    void elInventarioSoloIncluyeLasSieteHojasProductivas() throws IOException {
        try (var archivos = Files.list(CSS)) {
            assertThat(archivos.map(p -> p.getFileName().toString()).toList())
                    .containsExactlyInAnyOrder("wellmart.css", "base.css", "conversacion.css",
                            "paginas.css", "pedido.css", "acceso.css", "voz.css");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"base.css", "conversacion.css", "paginas.css", "pedido.css", "acceso.css", "voz.css"})
    void cadaHojaUsaVariablesDefinidasSinColoresLocales(String archivo) throws IOException {
        var definidas = DEFINICION.matcher(reglas("wellmart.css") + "\n" + reglas("base.css"))
                .results().map(m -> m.group(1)).collect(Collectors.toSet());
        String reglas = reglas(archivo);
        var usadas = USO.matcher(reglas).results().map(m -> m.group(1)).distinct().toList();
        assertThat(usadas).as(archivo).isNotEmpty().isSubsetOf(definidas);
        var colores = COLOR_LITERAL.matcher(reglas).results().map(m -> m.group()).toList();
        assertThat(colores).as("Colores fuera de la guía en %s", archivo).isEmpty();
    }
}
