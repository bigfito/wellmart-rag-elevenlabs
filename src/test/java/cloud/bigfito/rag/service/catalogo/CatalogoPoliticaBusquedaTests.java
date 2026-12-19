package cloud.bigfito.rag.service.catalogo;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.repository.busqueda.ConocimientoBusquedaRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CatalogoPoliticaBusquedaTests {

    private static final List<Double> VECTOR = List.of(0.25d);
    private static final int CANDIDATOS = BusquedaConocimientoService.CANDIDATOS_POLITICA;

    @Test
    void losTresModosAgrupanSeccionesDeUnaConsultaCoordinadaYRespetanLosCandidatos() {
        String consulta = "envío normal y envío urgente para productos frágiles";
        for (TipoBusqueda tipo : TipoBusqueda.values()) {
            ConocimientoBusquedaRepository repositorio = mock(ConocimientoBusquedaRepository.class);
            EmbeddingsService embeddings = mock(EmbeddingsService.class);
            when(embeddings.vectorizarPregunta(consulta)).thenReturn(VECTOR);
            List<ResultadoFuente> crudas = List.of(
                    seccion("POL-DEVO-001", 2, "Plazo", "active", "2020-01-01", "2099-01-01"),
                    seccion("POL-DEVO-001", 4, "Otra", "active", "2020-01-01", "2099-01-01"),
                    seccion("POL-DEVO-002", 1, "Vieja", "expired", "2020-01-01", "2020-02-01"),
                    seccion("POL-PROM-001", 1, "Futura", "active", "2099-01-01", null));
            when(repositorio.buscarPorTexto(eq(ColeccionConocimiento.POLICY), eq(consulta), any(), eq(CANDIDATOS))).thenReturn(crudas);
            when(repositorio.buscarSemantica(eq(ColeccionConocimiento.POLICY), eq(VECTOR), any(), eq(CANDIDATOS))).thenReturn(crudas);
            when(repositorio.buscarHibrida(eq(ColeccionConocimiento.POLICY), eq(consulta), eq(VECTOR), any(), eq(CANDIDATOS), eq(CANDIDATOS)))
                    .thenReturn(crudas);
            BusquedaConocimientoService servicio = servicio(repositorio, embeddings);

            assertThatThrownBy(() -> servicio.buscarPoliticasCatalogo("\t", tipo)).isInstanceOf(IllegalArgumentException.class);
            verify(embeddings, never()).vectorizarPregunta(any());

            List<ResultadoFuente> politicas = servicio.buscarPoliticasCatalogo(consulta, tipo);
            assertThat(politicas).extracting(ResultadoFuente::documentoId).containsExactly("POL-DEVO-001");
            assertThat(politicas.getFirst().numeroSeccion()).isEqualTo(2);
            assertThat(politicas.getFirst().tituloSeccion()).isEqualTo("Plazo");
            verify(repositorio, never()).buscarPorTexto(eq(ColeccionConocimiento.FAQ), any(), any(), anyInt());
            verify(repositorio, never()).buscarSemantica(eq(ColeccionConocimiento.FAQ), any(), any(), anyInt());
            verify(repositorio, never()).buscarHibrida(eq(ColeccionConocimiento.FAQ), any(), any(), any(), anyInt());
            switch (tipo) {
                case TEXTO -> {
                    verify(repositorio).buscarPorTexto(eq(ColeccionConocimiento.POLICY), eq(consulta), any(), eq(CANDIDATOS));
                    verify(embeddings, never()).vectorizarPregunta(any());
                }
                case SEMANTICA -> verify(repositorio).buscarSemantica(eq(ColeccionConocimiento.POLICY), eq(VECTOR), any(), eq(CANDIDATOS));
                case HIBRIDA -> verify(repositorio).buscarHibrida(
                        eq(ColeccionConocimiento.POLICY), eq(consulta), eq(VECTOR), any(), eq(CANDIDATOS), eq(CANDIDATOS));
            }
        }
    }

    @Test
    void noDevuelveMasDeCincuentaPoliticasDistintas() {
        ConocimientoBusquedaRepository repositorio = mock(ConocimientoBusquedaRepository.class);
        List<ResultadoFuente> crudas = new ArrayList<>();
        for (int i = 1; i <= 51; i++) {
            crudas.add(seccion("POL-DEVO-" + String.format("%03d", i), 1, "S", "active", "2020-01-01", null));
        }
        when(repositorio.buscarPorTexto(eq(ColeccionConocimiento.POLICY), eq("todas"), any(), eq(CANDIDATOS))).thenReturn(crudas);
        List<ResultadoFuente> politicas = servicio(repositorio, mock(EmbeddingsService.class))
                .buscarPoliticasCatalogo("todas", TipoBusqueda.TEXTO);
        assertThat(politicas).hasSize(50);
        assertThat(politicas.getFirst().documentoId()).isEqualTo("POL-DEVO-001");
        assertThat(politicas.get(49).documentoId()).isEqualTo("POL-DEVO-050");
    }

    private static BusquedaConocimientoService servicio(ConocimientoBusquedaRepository repositorio, EmbeddingsService embeddings) {
        return new BusquedaConocimientoService(repositorio, embeddings, new BusquedaProperties(400, 20, 10, 50),
                Clock.fixed(Instant.parse("2026-12-13T18:00:00Z"), ZoneId.of("America/Mexico_City")));
    }

    private static ResultadoFuente seccion(String id, int numero, String titulo, String estado, String desde, String hasta) {
        return new ResultadoFuente(1, 1, id + "#" + numero, ColeccionConocimiento.POLICY, id, numero,
                "Política", titulo, "Fragmento", null, "Texto", "policy", "returns", 1, "global", "es",
                "2026-01-01", desde, hasta, estado, 3, false, new OrigenHibrido(1, 2));
    }
}
