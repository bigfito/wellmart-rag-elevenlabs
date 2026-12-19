package cloud.bigfito.rag.service.historial;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties.ModoVector;
import cloud.bigfito.rag.config.historial.HistorialProperties;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings.Codigo;
import cloud.bigfito.rag.model.historial.FilaHistorial;
import cloud.bigfito.rag.model.historial.OrdenHistorial;
import cloud.bigfito.rag.model.historial.PaginaCruda;
import cloud.bigfito.rag.repository.historial.HistorialRepository;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HistorialServiceTests {

    private static final long CLIENTE = 920001L;
    private static final Instant AHORA = Instant.parse("2026-12-11T18:00:00Z");
    /** «devolución» escrita con o + U+0301 (forma descompuesta). */
    private static final String DEVOLUCION_NFD = "devolucio\u0301n";
    private static final String DEVOLUCION_NFC = "devoluci\u00f3n";

    @Mock
    private HistorialRepository repositorio;

    @Mock
    private EmbeddingsService embeddings;

    @Mock
    private ConversacionMemoriaService memoria;

    private HistorialService servicio;

    @BeforeEach
    void preparar() {
        servicio = new HistorialService(
                repositorio,
                embeddings,
                memoria,
                new HistorialProperties(50, 100, 100, 0.66d),
                Clock.fixed(AHORA, ZoneId.of("America/Mexico_City")),
                ZoneId.of("America/Mexico_City")
        );
    }

    @Test
    @DisplayName("una página fuera de rango vuelve a la última")
    void unaPaginaFueraDeRangoVuelveALaUltima() {
        when(repositorio.listar(eq(CLIENTE), eq(false), eq(9), eq(50), eq(AHORA)))
                .thenReturn(new PaginaCruda(List.of(), 120));
        when(repositorio.listar(eq(CLIENTE), eq(false), eq(3), eq(50), eq(AHORA)))
                .thenReturn(new PaginaCruda(List.of(fila("hist-a", "Título", 0.0d, false, 0.0d)), 120));

        var pagina = servicio.listar(CLIENTE, OrdenHistorial.FECHA_DESC, 9, 50);

        assertThat(pagina.pagina()).isEqualTo(3);
        assertThat(pagina.totalPaginas()).isEqualTo(3);
        assertThat(pagina.elementos()).hasSize(1);
    }

    @Test
    @DisplayName("un tamaño que no es 50, 75 ni 100 usa el de omisión")
    void unTamanoInvalidoUsaElDeOmision() {
        when(repositorio.listar(eq(CLIENTE), eq(true), eq(1), eq(50), eq(AHORA)))
                .thenReturn(new PaginaCruda(List.of(), 0));

        var pagina = servicio.listar(CLIENTE, OrdenHistorial.FECHA_ASC, 1, 30);

        assertThat(pagina.tamano()).isEqualTo(50);
        verify(repositorio).listar(CLIENTE, true, 1, 50, AHORA);
    }

    @Test
    @DisplayName("un cliente que no está identificado no consulta MongoDB")
    void unClienteQueNoEstaIdentificadoNoConsultaMongo() {
        var pagina = servicio.listar(0, OrdenHistorial.FECHA_DESC, 1, 50);

        assertThat(pagina.total()).isZero();
        verify(repositorio, never()).listar(anyLong(), org.mockito.ArgumentMatchers.anyBoolean(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("la semántica descarta lo que queda debajo del puntaje mínimo")
    void laSemanticaDescartaLoQueQuedaDebajoDelMinimo() {
        when(embeddings.vectorizarPregunta("reembolso")).thenReturn(List.of(0.2d));
        when(repositorio.buscarSemantica(eq(CLIENTE), any(), eq(100), eq(AHORA))).thenReturn(List.of(
                fila("hist-alta", "Alta", 0.90d, false, 0.90d),
                fila("hist-baja", "Baja", 0.40d, false, 0.40d)
        ));

        var resultado = servicio.buscar(CLIENTE, "reembolso", TipoBusqueda.SEMANTICA, 1, 50);

        assertThat(resultado.avisoVectores()).isNull();
        assertThat(resultado.pagina().busqueda()).isTrue();
        assertThat(resultado.pagina().elementos()).extracting(r -> r.id()).containsExactly("hist-alta");
    }

    @Test
    @DisplayName("la híbrida deja entrar el texto y descarta la semántica que no alcanza")
    void laHibridaDejaEntrarElTextoYDescartaLaSemanticaBaja() {
        when(embeddings.vectorizarPregunta("envío")).thenReturn(List.of(0.2d));
        when(repositorio.buscarHibrida(eq(CLIENTE), eq("envío"), any(), eq(100), eq(100), eq(0.66d), eq(AHORA))).thenReturn(List.of(
                fila("hist-texto", "Por palabras", 0.30d, true, 0.10d),
                fila("hist-cerca", "Por sentido", 0.80d, false, 0.80d),
                fila("hist-lejos", "Sin relación", 0.20d, false, 0.20d)
        ));

        var resultado = servicio.buscar(CLIENTE, "envío", TipoBusqueda.HIBRIDA, 1, 50);

        assertThat(resultado.pagina().elementos()).extracting(r -> r.id())
                .containsExactly("hist-cerca", "hist-texto");
    }

    @Test
    @DisplayName("si fallan los vectores no se cambia el tipo ni se busca en texto")
    void siFallanLosVectoresNoSeCambiaElTipo() {
        when(embeddings.vectorizarPregunta("envío"))
                .thenThrow(new ExcepcionEmbeddings(Codigo.SERVICIO_NO_DISPONIBLE, "caído"));

        var resultado = servicio.buscar(CLIENTE, "envío", TipoBusqueda.SEMANTICA, 1, 50);

        assertThat(resultado.avisoVectores()).isEqualTo(HistorialService.AVISO_VECTORES);
        assertThat(resultado.pagina().busqueda()).isTrue();
        assertThat(resultado.pagina().elementos()).isEmpty();
        verify(repositorio, never()).buscarTexto(anyLong(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("una conversación sin título se muestra como Conversación sin título")
    void unaConversacionSinTituloUsaElTextoFijo() {
        when(repositorio.listar(eq(CLIENTE), eq(false), eq(1), eq(50), eq(AHORA)))
                .thenReturn(new PaginaCruda(List.of(fila("hist-vacia", "  ", 0.0d, false, 0.0d)), 1));

        var pagina = servicio.listar(CLIENTE, OrdenHistorial.FECHA_DESC, 1, 50);

        assertThat(pagina.elementos().getFirst().titulo()).isEqualTo(HistorialService.SIN_TITULO);
    }

    @Test
    @DisplayName("la búsqueda no devuelve más de cien resultados")
    void laBusquedaNoDevuelveMasDeCien() {
        List<FilaHistorial> muchas = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            muchas.add(fila("hist-" + i, "Título " + i, 1.0d - (i / 1000.0d), true, 0.0d));
        }
        when(repositorio.buscarTexto(eq(CLIENTE), eq("pedido"), eq(100), eq(AHORA))).thenReturn(muchas);

        var resultado = servicio.buscar(CLIENTE, "pedido", TipoBusqueda.TEXTO, 1, 50);

        assertThat(resultado.pagina().total()).isEqualTo(100);
        assertThat(resultado.pagina().elementos().getFirst().id()).isEqualTo("hist-0");
    }

    @Test
    @DisplayName("en atlas la semántica envía el texto en NFC y no llama al servicio local aunque esté caído")
    void enAtlasLaSemanticaEnviaElTextoEnNfcSinLlamarAlServicioLocal() {
        servicioLocalCaido();
        when(repositorio.buscarSemanticaTexto(CLIENTE, DEVOLUCION_NFC, 100, AHORA)).thenReturn(List.of(
                fila("hist-alta", "Alta", 0.90d, false, 0.90d),
                fila("hist-baja", "Baja", 0.40d, false, 0.40d)
        ));

        var resultado = servicio(ModoVector.ATLAS_AUTO_EMBED)
                .buscar(CLIENTE, "  " + DEVOLUCION_NFD + " ", TipoBusqueda.SEMANTICA, 1, 50);

        assertThat(DEVOLUCION_NFD).isNotEqualTo(DEVOLUCION_NFC);
        assertThat(resultado.avisoVectores()).isNull();
        assertThat(resultado.pagina().elementos()).extracting(r -> r.id()).containsExactly("hist-alta");
        verify(repositorio).buscarSemanticaTexto(CLIENTE, DEVOLUCION_NFC, 100, AHORA);
        verify(repositorio, never()).buscarSemantica(anyLong(), any(), anyInt(), any());
        verifyNoInteractions(embeddings);
    }

    @Test
    @DisplayName("en atlas la híbrida usa el índice autoEmbed con los mismos límites y el puntaje mínimo")
    void enAtlasLaHibridaUsaElIndiceAutoEmbed() {
        servicioLocalCaido();
        when(repositorio.buscarHibridaTexto(CLIENTE, DEVOLUCION_NFC, 100, 100, 0.66d, AHORA)).thenReturn(List.of(
                fila("hist-texto", "Por palabras", 0.30d, true, 0.10d),
                fila("hist-cerca", "Por sentido", 0.80d, false, 0.80d),
                fila("hist-lejos", "Sin relación", 0.20d, false, 0.20d)
        ));

        var resultado = servicio(ModoVector.ATLAS_AUTO_EMBED)
                .buscar(CLIENTE, DEVOLUCION_NFD, TipoBusqueda.HIBRIDA, 1, 50);

        assertThat(resultado.pagina().elementos()).extracting(r -> r.id())
                .containsExactly("hist-cerca", "hist-texto");
        verify(repositorio, never()).buscarHibrida(anyLong(), any(), any(), anyInt(), anyInt(), anyDouble(), any());
        verifyNoInteractions(embeddings);
    }

    @Test
    @DisplayName("en atlas un fallo del proveedor deja el aviso de vectores sin cambiar el tipo")
    void enAtlasUnFalloDelProveedorDejaElAviso() {
        servicioLocalCaido();
        when(repositorio.buscarHibridaTexto(anyLong(), anyString(), anyInt(), anyInt(), anyDouble(), any()))
                .thenThrow(new ExcepcionEmbeddings(Codigo.SERVICIO_NO_DISPONIBLE, "voyage-4 no respondió"));
        when(repositorio.buscarSemanticaTexto(anyLong(), anyString(), anyInt(), any()))
                .thenThrow(new ExcepcionEmbeddings(Codigo.SERVICIO_NO_DISPONIBLE, "voyage-4 no respondió"));
        HistorialService atlas = servicio(ModoVector.ATLAS_AUTO_EMBED);

        for (TipoBusqueda tipo : List.of(TipoBusqueda.HIBRIDA, TipoBusqueda.SEMANTICA)) {
            var resultado = atlas.buscar(CLIENTE, "envío", tipo, 1, 50);

            assertThat(resultado.avisoVectores()).isEqualTo(HistorialService.AVISO_VECTORES);
            assertThat(resultado.pagina().busqueda()).isTrue();
            assertThat(resultado.pagina().elementos()).isEmpty();
        }
        verify(repositorio, never()).buscarTexto(anyLong(), any(), anyInt(), any());
        verifyNoInteractions(embeddings);
    }

    @Test
    @DisplayName("en atlas la búsqueda de texto no cambia")
    void enAtlasLaBusquedaDeTextoNoCambia() {
        when(repositorio.buscarTexto(CLIENTE, "pedido", 100, AHORA))
                .thenReturn(List.of(fila("hist-a", "Pedido", 1.0d, true, 0.0d)));

        var resultado = servicio(ModoVector.ATLAS_AUTO_EMBED).buscar(CLIENTE, "pedido", TipoBusqueda.TEXTO, 1, 50);

        assertThat(resultado.pagina().elementos()).extracting(r -> r.id()).containsExactly("hist-a");
        verifyNoInteractions(embeddings);
    }

    @Test
    @DisplayName("el modo local explícito sigue vectorizando la consulta y no usa los métodos de texto")
    void elModoLocalSigueVectorizandoLaConsulta() {
        when(embeddings.vectorizarPregunta("envío")).thenReturn(List.of(0.2d));
        when(repositorio.buscarSemantica(eq(CLIENTE), eq(List.of(0.2d)), eq(100), eq(AHORA)))
                .thenReturn(List.of(fila("hist-cerca", "Por sentido", 0.80d, false, 0.80d)));
        when(repositorio.buscarHibrida(eq(CLIENTE), eq("envío"), eq(List.of(0.2d)), eq(100), eq(100), eq(0.66d), eq(AHORA)))
                .thenReturn(List.of(fila("hist-cerca", "Por sentido", 0.80d, false, 0.80d)));
        HistorialService local = servicio(ModoVector.LOCAL);

        assertThat(local.buscar(CLIENTE, "envío", TipoBusqueda.SEMANTICA, 1, 50).pagina().total()).isEqualTo(1);
        assertThat(local.buscar(CLIENTE, "envío", TipoBusqueda.HIBRIDA, 1, 50).pagina().total()).isEqualTo(1);

        verify(embeddings, org.mockito.Mockito.times(2)).vectorizarPregunta("envío");
        verify(repositorio, never()).buscarSemanticaTexto(anyLong(), any(), anyInt(), any());
        verify(repositorio, never()).buscarHibridaTexto(anyLong(), any(), anyInt(), anyInt(), anyDouble(), any());
    }

    private HistorialService servicio(ModoVector modo) {
        return new HistorialService(
                repositorio,
                embeddings,
                memoria,
                new HistorialProperties(50, 100, 100, 0.66d),
                new MemoriaProperties(20, 10, 30, 120, modo),
                Clock.fixed(AHORA, ZoneId.of("America/Mexico_City")),
                ZoneId.of("America/Mexico_City")
        );
    }

    /** El doble del servicio local falla: en atlas no debe recibir ninguna llamada. */
    private void servicioLocalCaido() {
        lenient().when(embeddings.vectorizarPregunta(any()))
                .thenThrow(new ExcepcionEmbeddings(Codigo.SERVICIO_NO_DISPONIBLE, "servicio local caído"));
        lenient().when(embeddings.vectorizarDocumento(any()))
                .thenThrow(new ExcepcionEmbeddings(Codigo.SERVICIO_NO_DISPONIBLE, "servicio local caído"));
    }

    private static FilaHistorial fila(String id, String titulo, double puntaje, boolean porTexto, double semantico) {
        return new FilaHistorial(id, titulo, AHORA, "prueba.it.his", puntaje, porTexto, semantico);
    }
}
