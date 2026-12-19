package cloud.bigfito.rag.controller.conversacion;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser
@WebMvcTest(RastroDemostracionController.class)
class RastroRenderTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("los pasos muestran los tres estados con su texto")
    void losPasosMuestranLosTresEstados() throws Exception {
        mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Correcto")))
                .andExpect(content().string(containsString("Sin resultados")))
                .andExpect(content().string(containsString("Error")))
                .andExpect(content().string(containsString("trail-ok")))
                .andExpect(content().string(containsString("trail-empty")))
                .andExpect(content().string(containsString("trail-error")))
                .andExpect(content().string(containsString("Cómo se obtuvo la respuesta")))
                .andExpect(content().string(not(containsString(" open"))));
    }

    @Test
    @DisplayName("la híbrida muestra el origen de la fuente")
    void laHibridaMuestraElOrigenDeLaFuente() throws Exception {
        mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Texto y semántica")))
                .andExpect(content().string(containsString("Fuentes consultadas")))
                .andExpect(content().string(containsString("Fuentes citadas")));
    }

    @Test
    @DisplayName("el folio se ve ofuscado")
    void elFolioSeVeOfuscado() throws Exception {
        mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("WM-••16")))
                .andExpect(content().string(containsString("WM-••99")))
                .andExpect(content().string(not(containsString("WM-0016"))))
                .andExpect(content().string(not(containsString("WM-0099"))));
    }

    @Test
    @DisplayName("un error del turno se muestra en el rastro")
    void unErrorDelTurnoSeMuestra() throws Exception {
        mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Fallo al consultar el pedido WM-••16")));
    }

    @Test
    @DisplayName("un escalamiento se muestra con su canal")
    void unEscalamientoSeMuestraConSuCanal() throws Exception {
        mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Escalamiento:")))
                .andExpect(content().string(containsString("Supervisión de operaciones")));
    }

    @Test
    @DisplayName("los pasos muestran su nombre en español y uno desconocido queda neutro")
    void losPasosMuestranSuNombreEnEspanol() throws Exception {
        String html = mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        String css = Files.readString(Path.of("src/main/resources/static/css/conversacion.css"), StandardCharsets.UTF_8);

        assertThat(html)
                .contains("Memoria de corto plazo")
                .contains("Memoria de largo plazo")
                .contains("Búsqueda de conocimiento")
                .contains("Consulta de pedido")
                .contains("Comprobación de vigencia")
                .contains("Respuesta")
                .contains("paso_extra")
                .contains("trail-nombre-neutro")
                .doesNotContain("knowledge_search")
                .doesNotContain("short_term_memory")
                .doesNotContain("order_tool");
        assertThat(css).contains(".trail-nombre-neutro { color: var(--wm-color-texto-secundario);")
                .contains(".trail > summary {", ".trail[open] > summary .icon { transform: rotate(90deg);")
                .contains(".trail-pasos { display: grid;", ".trail-ok { color: var(--wm-color-exito-texto);");
    }

    @Test
    @DisplayName("la hora del paso usa la zona de la aplicación")
    void laHoraDelPasoUsaLaZonaDeLaAplicacion() throws Exception {
        mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("10 dic 2026, 12:35:08")))
                .andExpect(content().string(not(containsString("14:35:08"))))
                .andExpect(content().string(not(containsString("America/Mexico_City"))));
    }

    @Test
    @DisplayName("las memorias usadas se muestran cuando las hay")
    void lasMemoriasUsadasSeMuestranCuandoLasHay() throws Exception {
        mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("memoria aprobada"))));

        mockMvc.perform(get("/prueba-rastro").param("memorias", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1 memoria aprobada del cliente")))
                .andExpect(content().string(not(containsString("mem-corta-7"))));
    }

    @Test
    @DisplayName("no aparecen correos, teléfonos ni folios completos")
    void noAparecenCorreosTelefonosNiFoliosCompletos() throws Exception {
        mockMvc.perform(get("/prueba-rastro"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("ana.solis@correo.demo"))))
                .andExpect(content().string(not(containsString("+525500010001"))))
                .andExpect(content().string(not(containsString("WM-0016"))))
                .andExpect(content().string(containsString("correo oculto")))
                .andExpect(content().string(containsString("teléfono oculto")));
    }

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Tijuana");
        }
    }
}
