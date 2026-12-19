package cloud.bigfito.rag.controller.catalogo;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.FiltrosBusqueda;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.catalogo.FilaPolitica;
import cloud.bigfito.rag.repository.busqueda.ConocimientoBusquedaRepository;
import cloud.bigfito.rag.repository.catalogo.MongoCatalogoPoliticaRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** RF-43 y RF-64. HTML del catálogo con servicios reales y candidatos de Atlas simulados. */
@WebMvcTest(controllers = PoliticasController.class, properties = "wellmart.busqueda.modo-vector=atlas-auto-embed")
@EnableConfigurationProperties(BusquedaProperties.class)
@Import({CatalogoPoliticaService.class, BusquedaConocimientoService.class})
@WithMockUser
class VigenciaAtlasPantallaTests {

    private static final ZoneId MEXICO = ZoneId.of("America/Mexico_City");
    private static final int LIMITE = BusquedaConocimientoService.CANDIDATOS_POLITICA;

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private Clock reloj;
    @MockitoBean
    private ConocimientoBusquedaRepository conocimiento;
    @MockitoBean
    private MongoCatalogoPoliticaRepository catalogo;
    @MockitoBean
    private EmbeddingsService embeddings;

    @ParameterizedTest
    @CsvSource({
            "2026-12-15T05:59:59Z, POL-DEVO-001",
            "2026-12-15T06:00:00Z, POL-DEVO-002",
            "2026-12-16T05:59:59Z, POL-DEVO-002",
            "2026-12-16T06:00:00Z, POL-DEVO-003"
    })
    void filtraYRenumeraLasPoliticasEnAmbosExtremosDelDiaMexicano(String instante, String vigente) throws Exception {
        Clock fijo = Clock.fixed(Instant.parse(instante), MEXICO);
        when(reloj.getZone()).thenReturn(fijo.getZone());
        when(reloj.instant()).thenReturn(fijo.instant());
        List<ResultadoFuente> candidatos = List.of(
                politica(1, "POL-DEVO-004", "expired", null, null),
                politica(2, "POL-DEVO-001", "active", null, "2026-12-14"),
                politica(3, "POL-DEVO-002", "active", "2026-12-15", "2026-12-15"),
                politica(4, "POL-DEVO-003", "active", "2026-12-16", null),
                politica(5, "POL-DEVO-005", "active", null, null));
        when(conocimiento.buscarHibridaTexto(ColeccionConocimiento.POLICY, "devolver",
                FiltrosBusqueda.VACIO, LIMITE, LIMITE)).thenReturn(candidatos);
        when(catalogo.porIds(anyList())).thenReturn(candidatos.stream().map(this::ficha).toList());

        String html = mvc.perform(get("/politicas").param("consulta", "devolver").param("tipo", "hibrida"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("2 resultados").containsSubsequence(
                ">1.º<", ">" + vigente + "<", ">Vigente<",
                ">2.º<", ">POL-DEVO-005<", ">Vigente<")
                .doesNotContain(">3.º<", ">No vigente<");
        for (String id : List.of("POL-DEVO-001", "POL-DEVO-002", "POL-DEVO-003", "POL-DEVO-004")) {
            if (!id.equals(vigente)) {
                assertThat(html).doesNotContain(id);
            }
        }
        verify(catalogo).porIds(List.of(vigente, "POL-DEVO-005"));
        verifyNoInteractions(embeddings);
    }

    private ResultadoFuente politica(int posicion, String id, String estado, String desde, String hasta) {
        return new ResultadoFuente(posicion, 0.03, id + "#1", ColeccionConocimiento.POLICY, id, 1,
                "Devoluciones", "Plazos", "Fragmento", null, "Texto", "policy", "returns", 1, "global", "es",
                "2026-01-01", desde, hasta, estado, 3, false, new OrigenHibrido(posicion, posicion));
    }

    private FilaPolitica ficha(ResultadoFuente fuente) {
        return new FilaPolitica(fuente.documentoId(), fuente.titulo(), "returns", "Plazos", "policy", 3, "all",
                fuente.vigenteDesde(), fuente.vigenteHasta(), fuente.ultimaVerificacion(), 1, 120, fuente.estado(), 1);
    }
}
