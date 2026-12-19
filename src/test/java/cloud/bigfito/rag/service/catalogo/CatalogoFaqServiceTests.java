package cloud.bigfito.rag.service.catalogo;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.catalogo.CriteriosCatalogo;
import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.FilaBusqueda;
import cloud.bigfito.rag.model.catalogo.FilaFaq;
import cloud.bigfito.rag.model.catalogo.LecturaFaq;
import cloud.bigfito.rag.model.catalogo.OrdenCatalogo;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.repository.busqueda.ConocimientoBusquedaRepository;
import cloud.bigfito.rag.repository.catalogo.CatalogoFaqRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CatalogoFaqServiceTests {

    private CatalogoFaqRepository repositorio;
    private BusquedaConocimientoService busqueda;
    private CatalogoFaqService servicio;

    @BeforeEach
    void configurar() {
        repositorio = mock(CatalogoFaqRepository.class);
        busqueda = mock(BusquedaConocimientoService.class);
        servicio = new CatalogoFaqService(repositorio, busqueda);
    }

    @Test
    void abrirLaListaYUnaConsultaVaciaNoBuscan() {
        when(repositorio.listar(any(), any(), anyInt(), anyInt()))
                .thenReturn(new cloud.bigfito.rag.model.catalogo.PaginaFaqs(List.of(), 0, 1, 25));

        servicio.consultar(CriteriosCatalogo.interpretar(null, null, null, null, null, null));
        servicio.consultar(CriteriosCatalogo.interpretar("   ", "hibrida", null, null, null, null));
        servicio.consultar(CriteriosCatalogo.interpretar("\u2003", "texto", null, null, null, null));
        servicio.consultar(CriteriosCatalogo.interpretar("\u00A0", "texto", null, null, null, null));
        servicio.consultar(CriteriosCatalogo.interpretar(" \u00A0\u2003 ", "texto", null, null, null, null));
        servicio.consultar(CriteriosCatalogo.interpretar("\t", "hibrida", null, null, null, null));
        servicio.consultar(CriteriosCatalogo.interpretar("\n", "hibrida", null, null, null, null));
        servicio.consultar(CriteriosCatalogo.interpretar("\u3000", "hibrida", null, null, null, null));
        servicio.consultar(CriteriosCatalogo.interpretar(" \t\u00A0", "hibrida", null, null, null, null));

        verify(busqueda, never()).buscarFaqs(any(), any(), anyInt());
        verify(repositorio, org.mockito.Mockito.times(9)).listar(eq(OrdenCatalogo.ID), eq(DireccionCatalogo.ASC), eq(1), eq(25));
    }

    @Test
    void laBusquedaReutilizaFaqsVigentesYConservaElEmpatePorId() {
        when(busqueda.buscarFaqs(eq("devolver un regalo"), eq(TipoBusqueda.HIBRIDA), eq(50)))
                .thenReturn(List.of(
                        fuente("FAQ-DEVO-002", new OrigenHibrido(0, 2)),
                        fuente("FAQ-DEVO-001", new OrigenHibrido(1, 0))
                ));
        when(repositorio.porIds(any())).thenReturn(List.of(
                ficha("FAQ-DEVO-002", "2026-01-01", 10),
                ficha("FAQ-DEVO-001", "2026-01-01", 10)
        ));

        ResultadoCatalogo resultado = servicio.consultar(
                CriteriosCatalogo.interpretar("devolver un regalo", "hibrida", "verificacion", "desc", "25", "1")
        );

        assertThat(resultado.busqueda()).extracting(fila -> fila.ficha().id())
                .containsExactly("FAQ-DEVO-001", "FAQ-DEVO-002");
        assertThat(resultado.busqueda().get(1).origen()).isEqualTo("Semántica: 2.º");
        assertThat(resultado.busqueda().get(0).origen()).isEqualTo("Texto: 1.º");
        assertThat(resultado.busqueda()).extracting(FilaBusqueda::lugar).containsExactly(2, 1);
    }

    @Test
    void ordenaPorEtiquetaVisibleSubcategoriaYDesempataPorId() {
        List<FilaBusqueda> filas = List.of(
                busqueda("FAQ-DEVO-003", "loyalty", "Alfa", "activo"),
                busqueda("FAQ-DESC-002", "discounts", "Zeta", "obsoleto"),
                busqueda("FAQ-DEVO-001", "loyalty", "Alfa", "revisión"),
                busqueda("FAQ-DESC-001", "discounts", "Alfa", "activo")
        );

        assertThat(ids(filas, "categoria", "asc")).containsExactly(
                "FAQ-DEVO-001", "FAQ-DEVO-003", "FAQ-DESC-001", "FAQ-DESC-002");
        assertThat(ids(filas, "categoria", "desc").subList(0, 1)).containsExactly("FAQ-DESC-002");
        assertThat(ids(filas, "categoria", "desc")).containsExactly(
                "FAQ-DESC-002", "FAQ-DESC-001", "FAQ-DEVO-001", "FAQ-DEVO-003");
        assertThat(ids(filas, "estado", "asc")).containsExactly(
                "FAQ-DEVO-001", "FAQ-DESC-002", "FAQ-DESC-001", "FAQ-DEVO-003");
        assertThat(ids(filas, "estado", "desc")).containsExactly(
                "FAQ-DESC-001", "FAQ-DEVO-003", "FAQ-DESC-002", "FAQ-DEVO-001");
    }

    @Test
    void siFallanLosVectoresNoSeFingeUnaListaVacia() {
        when(busqueda.buscarFaqs(any(), any(), anyInt())).thenThrow(new ExcepcionEmbeddings(
                ExcepcionEmbeddings.Codigo.SERVICIO_NO_DISPONIBLE, "caida-vectores"
        ));

        ResultadoCatalogo resultado = servicio.consultar(CriteriosCatalogo.interpretar("devolver", "hibrida", null, null, null, null));

        assertThat(resultado.fallo()).isEqualTo(ResultadoCatalogo.Fallo.VECTORES);
        assertThat(resultado.busqueda()).isNull();
        verify(repositorio, never()).listar(any(), any(), anyInt(), anyInt());
    }

    @Test
    void unaCaidaDeMongoNoSeReportaComoCeroResultados() {
        when(repositorio.listar(any(), any(), anyInt(), anyInt()))
                .thenThrow(new DataAccessResourceFailureException("caida-interna-xyz"));

        ResultadoCatalogo resultado = servicio.consultar(CriteriosCatalogo.interpretar(null, null, null, null, null, null));

        assertThat(resultado.fallo()).isEqualTo(ResultadoCatalogo.Fallo.DATOS);
    }

    @Test
    void elIdSeValidaAntesDeConsultar() {
        when(repositorio.buscarPorId("FAQ-DEVO-999")).thenReturn(Optional.empty());
        assertThat(servicio.leer("no-es-faq")).isInstanceOf(LecturaFaq.Invalido.class);
        assertThat(servicio.leer("FAQ-DEVO-999")).isInstanceOf(LecturaFaq.Ausente.class);
        verify(repositorio, never()).buscarPorId("no-es-faq");
        verify(repositorio).buscarPorId("FAQ-DEVO-999");
    }

    @Test
    void laRecuperacionRealSoloUsaFaqConLimite50() {
        List<Double> vector = List.of(0.2d, -0.5d);
        Logger logger = (Logger) LoggerFactory.getLogger(BusquedaConocimientoService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            for (TipoBusqueda tipo : TipoBusqueda.values()) {
                ConocimientoBusquedaRepository busquedas = mock(ConocimientoBusquedaRepository.class);
                EmbeddingsService embeddings = mock(EmbeddingsService.class);
                when(embeddings.vectorizarPregunta("SECRETO-FAQ")).thenReturn(vector);
                BusquedaConocimientoService real = servicioReal(busquedas, embeddings);
                List<ResultadoFuente> crudas = List.of(fuente("FAQ-DEVO-001", new OrigenHibrido(1, 2)), fuenteObsoleta());
                when(busquedas.buscarPorTexto(eq(ColeccionConocimiento.FAQ), eq("SECRETO-FAQ"), any(), eq(50))).thenReturn(crudas);
                when(busquedas.buscarSemantica(eq(ColeccionConocimiento.FAQ), eq(vector), any(), eq(50))).thenReturn(crudas);
                when(busquedas.buscarHibrida(eq(ColeccionConocimiento.FAQ), eq("SECRETO-FAQ"), eq(vector), any(), eq(50))).thenReturn(crudas);

                for (String blanco : List.of(" ", "\u00A0", "\u2003", "\t", "\n", "\u3000", " \t\u00A0")) {
                    assertThatThrownBy(() -> real.buscarFaqs(blanco, tipo, 10)).isInstanceOf(IllegalArgumentException.class);
                }
                verify(busquedas, never()).buscarPorTexto(any(), any(), any(), anyInt());
                verify(busquedas, never()).buscarSemantica(any(), any(), any(), anyInt());
                verify(busquedas, never()).buscarHibrida(any(), any(), any(), any(), anyInt());
                verify(embeddings, never()).vectorizarPregunta(any());

                List<ResultadoFuente> faqs = real.buscarFaqs("SECRETO-FAQ", tipo, 80);

                assertThat(faqs).extracting(ResultadoFuente::id).containsExactly("FAQ-DEVO-001");
                if (tipo.requiereVector()) {
                    verify(embeddings).vectorizarPregunta("SECRETO-FAQ");
                } else {
                    verify(embeddings, never()).vectorizarPregunta(any());
                }
                verify(busquedas, never()).buscarPorTexto(eq(ColeccionConocimiento.POLICY), any(), any(), anyInt());
                verify(busquedas, never()).buscarSemantica(eq(ColeccionConocimiento.POLICY), any(), any(), anyInt());
                verify(busquedas, never()).buscarHibrida(eq(ColeccionConocimiento.POLICY), any(), any(), any(), anyInt());
                switch (tipo) {
                    case TEXTO -> verify(busquedas).buscarPorTexto(eq(ColeccionConocimiento.FAQ), eq("SECRETO-FAQ"), any(), eq(50));
                    case SEMANTICA -> verify(busquedas).buscarSemantica(eq(ColeccionConocimiento.FAQ), eq(vector), any(), eq(50));
                    case HIBRIDA -> verify(busquedas).buscarHibrida(
                            eq(ColeccionConocimiento.FAQ), eq("SECRETO-FAQ"), eq(vector), any(), eq(50));
                }
            }
            assertThat(appender.list).allSatisfy(evento ->
                    assertThat(evento.getFormattedMessage()).doesNotContain("SECRETO-FAQ"));
        } finally {
            logger.detachAppender(appender);
        }
    }

    private static BusquedaConocimientoService servicioReal(
            ConocimientoBusquedaRepository busquedas, EmbeddingsService embeddings
    ) {
        return new BusquedaConocimientoService(
                busquedas, embeddings, new BusquedaProperties(200, 20, 5, 50),
                Clock.fixed(Instant.parse("2026-12-13T18:00:00Z"), ZoneId.of("America/Mexico_City"))
        );
    }

    private List<String> ids(List<FilaBusqueda> filas, String orden, String direccion) {
        return servicio.ordenar(filas, CriteriosCatalogo.interpretar("q", "texto", orden, direccion, "1", "1")).stream()
                .map(fila -> fila.ficha().id())
                .toList();
    }

    private static FilaBusqueda busqueda(String id, String categoria, String subcategoria, String estado) {
        return new FilaBusqueda(
                new FilaFaq(id, "Pregunta", categoria, subcategoria, "general", null, "2026-01-01", 10, estado, false),
                1, null, null
        );
    }

    private static ResultadoFuente fuente(String id, OrigenHibrido origen) {
        return new ResultadoFuente(
                id.endsWith("001") ? 2 : 1, 0.5d, id, ColeccionConocimiento.FAQ, id, null,
                "Pregunta " + id, null, "Respuesta " + id, null, "Contenido " + id,
                "faq", "returns", null, null, "es", "2026-01-01", null, null,
                "activo", 5, false, origen
        );
    }

    private static ResultadoFuente fuenteObsoleta() {
        return new ResultadoFuente(
                1, 0.5d, "FAQ-DESC-016", ColeccionConocimiento.FAQ, "FAQ-DESC-016", null,
                "Vieja", null, "Respuesta", null, "Contenido",
                "faq", "discounts", null, null, "es", "2026-01-01", null, null,
                "obsoleto", 5, false, null
        );
    }

    private static FilaFaq ficha(String id, String verificacion, int tamano) {
        return new FilaFaq(id, "Pregunta " + id, "returns", "Plazos", "general", null, verificacion, tamano, "activo", false);
    }

    @Test
    void unFalloAlLeerNoDevuelveElDocumento() {
        when(repositorio.buscarPorId("FAQ-PROD-001")).thenThrow(new DataAccessResourceFailureException("caida"));
        when(repositorio.buscarPorId("FAQ-DEVO-001")).thenReturn(Optional.empty());

        assertThat(servicio.leer("FAQ-PROD-001")).isInstanceOf(LecturaFaq.Fallo.class);
        assertThat(servicio.leer("FAQ-DEVO-001")).isInstanceOf(LecturaFaq.Ausente.class);
    }
}
