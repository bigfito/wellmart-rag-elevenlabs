package cloud.bigfito.rag.controller.fuentes;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser(username = "prueba.it.fuentes")
@WebMvcTest(FuentesController.class)
class FuentesControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BusquedaConocimientoService busqueda;

    @MockitoBean
    private BusquedaProperties propiedades;

    @Test
    @DisplayName("GET /fuentes redirige al catálogo de FAQs y no busca")
    void fuentesRedirigeAFaqsSinBuscar() throws Exception {
        mockMvc.perform(get("/fuentes").param("consulta", "envio-demo").param("tipo", "hibrida"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/faqs"));
        mockMvc.perform(get("/fuentes"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/faqs"));
        verifyNoInteractions(busqueda);
    }
}
