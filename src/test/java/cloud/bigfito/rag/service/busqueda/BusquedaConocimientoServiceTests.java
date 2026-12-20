package cloud.bigfito.rag.service.busqueda;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.FiltrosBusqueda;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.repository.busqueda.ConocimientoBusquedaRepository;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de {@link BusquedaConocimientoService}: no vectorización en texto,
 * vigencia documental y vigencia por fechas en la zona {@code America/Mexico_City} (T4, RF-23 y RF-43).
 */
class BusquedaConocimientoServiceTests {

    private static final ZoneId ZONA_MEXICO = ZoneId.of("America/Mexico_City");

    private ConocimientoBusquedaRepository repository;
    private EmbeddingsService embeddingsService;
    private BusquedaProperties properties;

    @BeforeEach
    void configurar() {
        repository = mock(ConocimientoBusquedaRepository.class);
        embeddingsService = mock(EmbeddingsService.class);
        properties = new BusquedaProperties(200, 20, 5, 50);
    }

    @Test
    void busquedaDeTextoNuncaLlamaAlServicioDeEmbeddings() {
        // 2026-12-11 23:30 UTC -> en Ciudad de México sigue siendo 2026-12-11 17:30 CST (UTC-06:00)
        Clock reloj = Clock.fixed(Instant.parse("2026-12-11T23:30:00Z"), ZONA_MEXICO);
        BusquedaConocimientoService servicio = new BusquedaConocimientoService(
                repository, embeddingsService, properties, reloj
        );

        when(repository.buscarPorTexto(eq(ColeccionConocimiento.FAQ), eq("BIENVENIDA"), any(), anyInt()))
                .thenReturn(List.of(crearFaq("FAQ-DESC-002", "activo")));
        when(repository.buscarPorTexto(eq(ColeccionConocimiento.POLICY), eq("BIENVENIDA"), any(), anyInt()))
                .thenReturn(List.of(crearPolitica("POL-PROM-002#1", "active", "2026-01-01", null)));

        ResultadosBusqueda resultados = servicio.buscar("BIENVENIDA", TipoBusqueda.TEXTO, 3);

        verify(embeddingsService, never()).vectorizarPregunta(any());
        verify(embeddingsService, never()).vectorizarDocumento(any());
        assertThat(resultados.faqs()).extracting(ResultadoFuente::id).containsExactly("FAQ-DESC-002");
        assertThat(resultados.politicas()).extracting(ResultadoFuente::id).containsExactly("POL-PROM-002#1");
    }

    @Test
    void atlasNormalizaLaConsultaConservaFiltrosYDescartaFuentesNoVigentes() {
        Clock reloj = Clock.fixed(Instant.parse("2026-12-12T03:30:00Z"), ZONA_MEXICO);
        var atlas = new BusquedaProperties(200, 20, 5, 50, BusquedaProperties.ModoVector.ATLAS_AUTO_EMBED);
        var servicio = new BusquedaConocimientoService(repository, embeddingsService, atlas, reloj);
        var filtros = new FiltrosBusqueda("returns", null, null, "online", null);
        when(repository.buscarHibridaTexto(ColeccionConocimiento.FAQ, "devolución", filtros, 3, 20))
                .thenReturn(List.of(crearFaq("FAQ-DEVO-001", "obsoleto")));
        when(repository.buscarHibridaTexto(ColeccionConocimiento.POLICY, "devolución", filtros, 8, 20))
                .thenReturn(List.of(
                        crearPolitica("POL-DEVO-001#1", "active", null, "2026-12-10"),
                        crearPolitica("POL-DEVO-002#1", "active", null, "2026-12-11")));

        ResultadosBusqueda resultado = servicio.buscar("devolucio\u0301n", TipoBusqueda.HIBRIDA, filtros, 3);

        verifyNoInteractions(embeddingsService);
        verify(repository).buscarHibridaTexto(ColeccionConocimiento.FAQ, "devolución", filtros, 3, 20);
        assertThat(resultado.faqs()).isEmpty();
        assertThat(resultado.politicas()).extracting(ResultadoFuente::id).containsExactly("POL-DEVO-002#1");
    }

    @Test
    void descartaSeccionesConFechasFueraDeVigenciaEnZonaDeCiudadDeMexicoYRenumeraPosiciones() {
        // En UTC ya es 2026-12-12 03:30Z, pero en Ciudad de México es 2026-12-11 21:30-06:00.
        Clock relojNocheMexico = Clock.fixed(Instant.parse("2026-12-12T03:30:00Z"), ZONA_MEXICO);
        BusquedaConocimientoService servicio = new BusquedaConocimientoService(
                repository, embeddingsService, properties, relojNocheMexico
        );

        List<Double> vector = List.of(1.0d);
        when(embeddingsService.vectorizarPregunta("promoción vigente")).thenReturn(vector);
        when(repository.buscarHibrida(eq(ColeccionConocimiento.FAQ), any(), eq(vector), eq(FiltrosBusqueda.VACIO), anyInt()))
                .thenReturn(List.of(
                        crearFaq("FAQ-DESC-016", "obsoleto"), // defensa en profundidad: nunca pasa
                        crearFaq("FAQ-DESC-001", "activo")
                ));
        when(repository.buscarHibrida(eq(ColeccionConocimiento.POLICY), any(), eq(vector), eq(FiltrosBusqueda.VACIO), anyInt()))
                .thenReturn(List.of(
                        // Ya venció ayer (2026-12-10 < 2026-12-11 en México): se descarta aunque tenga status=active
                        crearPolitica("POL-PROM-099#1", "active", "2026-01-01", "2026-12-10"),
                        // Vence hoy 2026-12-11 en México (aunque en UTC ya sea 12): DEBE conservarse
                        crearPolitica("POL-PROM-002#1", "active", "2026-01-01", "2026-12-11"),
                        // Empieza mañana 2026-12-12 en México: se descarta
                        crearPolitica("POL-PROM-098#1", "active", "2026-12-12", "2027-05-31"),
                        // Sin fechas de inicio ni fin: vigente
                        crearPolitica("POL-DEVO-001#2", "active", null, null)
                ));

        ResultadosBusqueda resultados = servicio.buscar("promoción vigente", TipoBusqueda.HIBRIDA, 3);

        // El vector de la pregunta se calcula una sola vez para las dos colecciones
        verify(embeddingsService, times(1)).vectorizarPregunta("promoción vigente");

        assertThat(resultados.faqs())
                .extracting(ResultadoFuente::id, ResultadoFuente::posicion)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("FAQ-DESC-001", 1));

        assertThat(resultados.politicas())
                .extracting(ResultadoFuente::id, ResultadoFuente::posicion)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("POL-PROM-002#1", 1),
                        org.assertj.core.groups.Tuple.tuple("POL-DEVO-001#2", 2)
                );
    }

    @Test
    void politicaVigenteDescartaUnaSeccionCaducada() {
        Clock reloj = Clock.fixed(Instant.parse("2026-12-11T18:00:00Z"), ZONA_MEXICO);
        BusquedaConocimientoService servicio = new BusquedaConocimientoService(
                repository, embeddingsService, properties, reloj
        );

        when(repository.buscarPoliticaPorId("POL-ATEN-002#2"))
                .thenReturn(Optional.of(crearPolitica("POL-ATEN-002#2", "active", "2026-01-01", "2026-12-10")));
        assertThat(servicio.politicaVigente("POL-ATEN-002#2")).isEmpty();

        when(repository.buscarPoliticaPorId("POL-ATEN-002#3"))
                .thenReturn(Optional.of(crearPolitica("POL-ATEN-002#3", "active", "2026-01-01", null)));
        assertThat(servicio.politicaVigente("POL-ATEN-002#3")).isPresent();
    }

    @Test
    void descartaResultadosSinIdiomaODeOtroIdiomaInclusoAlLeerUnaSeccion() {
        var servicio = new BusquedaConocimientoService(repository, embeddingsService, properties, Clock.system(ZONA_MEXICO));
        when(repository.buscarPorTexto(eq(ColeccionConocimiento.FAQ), eq("returns"), any(), anyInt()))
                .thenReturn(List.of(crearFaq("FAQ-DEVO-001", "activo"), crearFaq("FAQ-DEVO-002", "activo", "en"),
                        crearFaq("FAQ-DEVO-003", "activo", null)));
        when(repository.buscarPoliticaPorId("POL-DEVO-001#1"))
                .thenReturn(Optional.of(crearPolitica("POL-DEVO-001#1", "active", null, null)));
        var anterior = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.US);
            assertThat(servicio.buscar("returns", TipoBusqueda.TEXTO, 3).faqs())
                    .extracting(ResultadoFuente::id).containsExactly("FAQ-DEVO-002");
            assertThat(servicio.politicaVigente("POL-DEVO-001#1")).isEmpty();
            LocaleContextHolder.setLocale(Locale.forLanguageTag("es-MX"));
            assertThat(servicio.buscar("returns", TipoBusqueda.TEXTO, 3).faqs())
                    .extracting(ResultadoFuente::id).containsExactly("FAQ-DEVO-001");
            assertThat(servicio.politicaVigente("POL-DEVO-001#1")).isPresent();
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }

    private static ResultadoFuente crearFaq(String id, String estado) {
        return crearFaq(id, estado, "es");
    }

    private static ResultadoFuente crearFaq(String id, String estado, String idioma) {
        return new ResultadoFuente(
                1, 0.9d, id, ColeccionConocimiento.FAQ, id, null,
                "Pregunta " + id, null, "Respuesta " + id, null, "Contenido " + id,
                "faq", "discounts", null, null, idioma, "2026-12-10", null, null,
                estado, 5, false, new OrigenHibrido(1, 1)
        );
    }

    private static ResultadoFuente crearPolitica(String id, String estado, String desde, String hasta) {
        String docId = id.substring(0, id.indexOf('#'));
        int seccion = Integer.parseInt(id.substring(id.indexOf('#') + 1));
        return new ResultadoFuente(
                1, 0.9d, id, ColeccionConocimiento.POLICY, docId, seccion,
                "Política " + docId, "Sección " + seccion, "Regla de " + id, null, "Contenido " + id,
                "promotion", "discounts", 1, "global", "es", "2026-12-10", desde, hasta,
                estado, 3, false, new OrigenHibrido(1, 1)
        );
    }
}
