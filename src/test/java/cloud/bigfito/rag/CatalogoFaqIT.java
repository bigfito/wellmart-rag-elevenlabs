package cloud.bigfito.rag;

import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.controller.catalogo.FaqsController;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.catalogo.DocumentoFaq;
import cloud.bigfito.rag.model.catalogo.FilaFaq;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.TextosFaq;
import cloud.bigfito.rag.repository.catalogo.CatalogoFaqRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Catálogo de FAQs con el servicio real y la base simulada. No usa MongoDB ni Claude. */
@WebMvcTest(FaqsController.class)
@Import(CatalogoFaqService.class)
@WithMockUser(username = "prueba.it.faqs")
class CatalogoFaqIT {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CatalogoFaqRepository repositorio;

    @MockitoBean
    private BusquedaConocimientoService busqueda;

    @Test
    void laListaSaleDelRepositorio() throws Exception {
        when(repositorio.listar(any(), any(), anyInt(), anyInt())).thenReturn(new PaginaFaqs(
                List.of(new FilaFaq("FAQ-PROD-001", "¿Cuál es el aroma?", "product", "Fragancia",
                        "producto", "Cedro Nocturno", "2026-12-01", 128, "activo", false)),
                87, 1, 25
        ));

        mockMvc.perform(get("/faqs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ-PROD-001")))
                .andExpect(content().string(containsString("87 FAQs")))
                .andExpect(content().string(not(containsString("faq_embedding"))));
        verify(busqueda, never()).buscarFaqs(any(), any(), anyInt());
    }

    @Test
    void laBusquedaSoloPideFaqs() throws Exception {
        when(busqueda.buscarFaqs(eq("devolver un regalo"), eq(TipoBusqueda.HIBRIDA), eq(50)))
                .thenReturn(List.of(fuente()));
        when(repositorio.porIds(any())).thenReturn(List.of(
                new FilaFaq("FAQ-DEVO-001", "¿Puedo devolver un regalo?", "returns", "Plazos",
                        "general", null, "2026-12-01", 80, "activo", false)
        ));

        mockMvc.perform(get("/faqs").param("consulta", "devolver un regalo").param("tipo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ-DEVO-001")))
                .andExpect(content().string(containsString("Puedo devolverlo")));
        verify(busqueda, never()).buscar(any(), any(), anyInt());
    }

    @Test
    void unIdMalFormadoNoConsultaYUnoAusenteLoDice() throws Exception {
        when(repositorio.buscarPorId("FAQ-DEVO-999")).thenReturn(Optional.empty());

        mockMvc.perform(get("/faqs/no-es-faq"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TextosFaq.ERROR_ID)));
        verify(repositorio, never()).buscarPorId(any());

        mockMvc.perform(get("/faqs/FAQ-DEVO-999"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TextosFaq.ERROR_AUSENTE)));
    }

    @Test
    void elDetalleYLaCaidaNoExponenDetallesInternos() throws Exception {
        when(repositorio.buscarPorId("FAQ-PROD-001")).thenReturn(Optional.of(new DocumentoFaq(
                "FAQ-PROD-001", "¿Cuál es el aroma?", "Un aroma amaderado.", null,
                List.of(), List.of("aroma"), List.of("POL-DEVO-002#5"),
                "product", "Fragancia", "producto", "Cedro Nocturno", "consultar_aroma", "es",
                false, "2026-12-01", "activo", 128
        )));
        when(repositorio.listar(any(), any(), anyInt(), anyInt()))
                .thenThrow(new DataAccessResourceFailureException("caida-interna-xyz"));

        mockMvc.perform(get("/faqs/FAQ-PROD-001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Un aroma amaderado.")))
                .andExpect(content().string(containsString("/politicas/POL-DEVO-002#seccion-5")))
                .andExpect(content().string(not(containsString("faq_embedding"))));

        mockMvc.perform(get("/faqs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No pudimos consultar los documentos")))
                .andExpect(content().string(not(containsString("caida-interna-xyz"))));
    }

    private static ResultadoFuente fuente() {
        return new ResultadoFuente(
                1, 0.8d, "FAQ-DEVO-001", ColeccionConocimiento.FAQ, "FAQ-DEVO-001", null,
                "¿Puedo devolver un regalo?", null, "Puedo devolverlo", null, "Puedo devolverlo",
                "faq", "returns", null, null, "es", "2026-12-01", null, null,
                "activo", 5, false, null
        );
    }
}
