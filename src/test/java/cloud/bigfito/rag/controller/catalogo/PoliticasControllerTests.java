package cloud.bigfito.rag.controller.catalogo;

import java.util.List;

import cloud.bigfito.rag.config.WellmartConfig;
import cloud.bigfito.rag.model.catalogo.CriteriosPolitica;
import cloud.bigfito.rag.model.catalogo.DocumentoPolitica;
import cloud.bigfito.rag.model.catalogo.FilaPolitica;
import cloud.bigfito.rag.model.catalogo.PaginaPoliticas;
import cloud.bigfito.rag.model.catalogo.SeccionPolitica;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser
@WebMvcTest(PoliticasController.class)
@Import(WellmartConfig.class)
class PoliticasControllerTests {

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private CatalogoPoliticaService catalogo;

    @Test
    void listaYDetalle() throws Exception {
        when(catalogo.consultar(any())).thenReturn(CatalogoPoliticaService.Resultado.catalogo(
                new PaginaPoliticas(List.of(fila(), filaVencida()), 55, 1, 25)),
                CatalogoPoliticaService.Resultado.busqueda(List.of(new CatalogoPoliticaService.Hit(
                        fila(), 1, "Treinta días", "Texto: 1.º", 4, "Plazo"))));
        when(catalogo.leer("POL-DEVO-001")).thenReturn(new CatalogoPoliticaService.Lectura.Ok(documento()));
        when(catalogo.leer("POL-DEVO-016")).thenReturn(new CatalogoPoliticaService.Lectura.Ok(vencida()));
        when(catalogo.leer("no")).thenReturn(new CatalogoPoliticaService.Lectura.Invalido());
        when(catalogo.leer("POL-DEVO-999")).thenReturn(new CatalogoPoliticaService.Lectura.Ausente());

        String html = mockMvc.perform(get("/politicas"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Versión 2")))
                .andExpect(content().string(containsString("No vigente")))
                .andExpect(content().string(containsString("pagina=2")))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).doesNotContain("consulta=");
        mockMvc.perform(get("/politicas").param("consulta", "\t"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Escribe una consulta para buscar")))
                .andExpect(content().string(containsString("id=\"aplicar\"")))
                .andExpect(content().string(not(containsString("0 resultados"))));
        mockMvc.perform(get("/politicas").param("consulta", "devolver").param("tipo", "hibrida"))
                .andExpect(content().string(containsString("Sección 4. Plazo")))
                .andExpect(content().string(containsString("Treinta días")));
        ArgumentCaptor<CriteriosPolitica> captor = ArgumentCaptor.forClass(CriteriosPolitica.class);
        verify(catalogo, org.mockito.Mockito.times(3)).consultar(captor.capture());
        assertThat(captor.getAllValues().get(0).consultaVacia()).isFalse();
        assertThat(captor.getAllValues().get(1).consultaVacia()).isTrue();

        mockMvc.perform(get("/politicas/POL-DEVO-001").param("consulta", "A+B & 10%").param("pagina", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"seccion-4\"")))
                .andExpect(content().string(containsString("A%2BB")))
                .andExpect(content().string(containsString("No sirve para responder")))
                .andExpect(content().string(containsString("Nivel de autoridad")))
                .andExpect(content().string(containsString(">4<")))
                .andExpect(content().string(not(containsString("de 5"))));
        mockMvc.perform(get("/politicas/POL-DEVO-016"))
                .andExpect(content().string(containsString("No vigente")))
                .andExpect(content().string(not(containsString("badge badge-success"))))
                .andExpect(content().string(containsString("Estado en la base")))
                .andExpect(content().string(containsString("active")));
        mockMvc.perform(get("/politicas/no")).andExpect(content().string(containsString("El identificador no es válido.")));
        mockMvc.perform(get("/politicas/POL-DEVO-999")).andExpect(content().string(containsString("No encontramos ese documento.")));
    }

    private static FilaPolitica fila() {
        return new FilaPolitica("POL-DEVO-001", "Devoluciones", "returns", "Plazos", "policy", 3, "all",
                "2020-01-01", null, "2026-01-01", 4, 120, "active", 2);
    }

    private static FilaPolitica filaVencida() {
        return new FilaPolitica("POL-DEVO-016", "Vencida", "returns", "Plazos", "policy", 4, "all",
                "2020-01-01", "2020-06-01", "2026-01-01", 1, 10, "active", 1);
    }

    private static DocumentoPolitica documento() {
        FilaPolitica base = new FilaPolitica("POL-DEVO-001", "Devoluciones", "returns", "Plazos", "policy", 4, "all",
                "2020-01-01", "2020-06-01", "2026-01-01", 1, 40, "expired", 2);
        return new DocumentoPolitica(base, List.of(new SeccionPolitica(4, "Plazo", "Treinta días")),
                List.of("POL-DEVO-002"), List.of("FAQ-DEVO-001"), "global", "es", "online", null, null,
                null, "Legal", false, false, "Este documento no está vigente: venció. No sirve para responder.");
    }

    private static DocumentoPolitica vencida() {
        FilaPolitica base = new FilaPolitica("POL-DEVO-016", "Vencida", "returns", "Plazos", "policy", 4, "all",
                "2020-01-01", "2020-06-01", "2026-01-01", 1, 10, "active", 1);
        return new DocumentoPolitica(base, List.of(new SeccionPolitica(1, "Fin", "Texto")),
                List.of(), List.of(), "global", "es", null, null, null, null, null, null, null,
                "Este documento no está vigente: está fuera de sus fechas. No sirve para responder.");
    }
}
