package cloud.bigfito.rag.controller.conversacion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ColoresChatTests {
    private static final Path CSS = Path.of("src/main/resources/static/css");
    private static final Pattern DEFINICION = Pattern.compile("(--wm-[\\w-]+)\\s*:");
    private static final Pattern USO = Pattern.compile("var\\(\\s*(--[\\w-]+)");
    private static final Pattern COLOR_LITERAL = Pattern.compile("(?i)#[a-f0-9]{3,8}\\b|\\b(?:rgba?|hsla?)\\(");

    @ParameterizedTest
    @ValueSource(strings = {"chat.css", "conexion-agente.css"})
    void elChatUsaVariablesExistentesDeLaGuiaSinColoresLocales(String archivo) throws IOException {
        var definidas = DEFINICION.matcher(Files.readString(CSS.resolve("wellmart.css")))
                .results().map(m -> m.group(1)).collect(Collectors.toSet());
        String reglas = Files.readString(CSS.resolve(archivo)).replaceAll("(?s)/\\*.*?\\*/", "");
        var usadas = USO.matcher(reglas).results().map(m -> m.group(1)).distinct().toList();
        assertThat(usadas).as(archivo).isNotEmpty().isSubsetOf(definidas);
        var colores = COLOR_LITERAL.matcher(reglas).results().map(m -> m.group()).toList();
        assertThat(colores).as("Colores fuera de la guía en %s", archivo).isEmpty();
    }
}
