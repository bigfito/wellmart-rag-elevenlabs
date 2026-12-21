package cloud.bigfito.rag.evaluacion;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties.ModoVector;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteProperties;
import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.repository.memoriacliente.MemoriaClienteRepository;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoriacliente.MemoriaClienteService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class MemoriasEvaluacionTests {

    private static final Instant AHORA = Instant.parse("2026-12-15T12:00:00Z");
    private static final Clock RELOJ = Clock.fixed(AHORA, ZoneOffset.UTC);
    private static final String SESION = "eval-sintetica";
    private static final MemoriaProperties ATLAS = new MemoriaProperties(20, 10, 30, 120, ModoVector.ATLAS_AUTO_EMBED);

    private final MemoriaClienteRepository repositorio = mock(MemoriaClienteRepository.class);
    private final EmbeddingsService vectores = mock(EmbeddingsService.class);

    @ParameterizedTest
    @ValueSource(strings = {"Q20", "Q21"})
    void atlasPreparaYRecuperaPorTextoSinVectoresLocales(String id) throws InterruptedException {
        var p = pregunta(id);
        var semilla = p.memorias().getFirst();
        var servicio = servicio(ATLAS, 0.68);
        when(repositorio.buscarRelevantesTexto(p.clienteId(), p.texto(), 50, AHORA))
                .thenReturn(List.of(memoria(p, 0.6799)))
                .thenReturn(List.of(memoria(p, 0.68)));

        var resultado = EvaluacionAplicacion.prepararMemorias(
                p, SESION, repositorio, servicio, ATLAS, vectores, RELOJ);

        assertThat(resultado.memorias()).singleElement().satisfies(m -> {
            assertThat(m.memoria().id()).isEqualTo(semilla.id());
            assertThat(m.memoria().puntaje()).isEqualTo(0.68);
        });
        verify(repositorio).guardar(esperada(p, List.of()), AHORA);
        verify(repositorio, org.mockito.Mockito.times(2))
                .buscarRelevantesTexto(p.clienteId(), p.texto(), 50, AHORA);
        verifyNoMoreInteractions(repositorio);
        verifyNoInteractions(vectores);
    }

    @Test
    void localConservaLosVectoresDeDocumentoYDeConsulta() throws InterruptedException {
        var p = pregunta("Q20");
        var local = MemoriaProperties.porOmision();
        var documento = List.of(0.2, 0.8);
        var consulta = List.of(0.8, 0.2);
        when(vectores.vectorizarDocumento(p.memorias().getFirst().contenido())).thenReturn(documento);
        when(vectores.vectorizarPregunta(p.texto())).thenReturn(consulta);
        when(repositorio.buscarRelevantes(p.clienteId(), consulta, 50, AHORA)).thenReturn(List.of(memoria(p, 0.66)));

        var resultado = EvaluacionAplicacion.prepararMemorias(
                p, SESION, repositorio, servicio(local, 0.66), local, vectores, RELOJ);

        assertThat(resultado.estado()).isEqualTo(RecuperacionMemorias.Estado.OK);
        verify(repositorio).guardar(esperada(p, documento), AHORA);
        verify(repositorio).buscarRelevantes(p.clienteId(), consulta, 50, AHORA);
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void sinSemillasNoEscribeNiBuscaDuranteLaPreparacion() throws InterruptedException {
        var resultado = EvaluacionAplicacion.prepararMemorias(
                pregunta("Q05"), SESION, repositorio, servicio(ATLAS, 0.68), ATLAS, vectores, RELOJ);

        assertThat(resultado.estado()).isEqualTo(RecuperacionMemorias.Estado.NO_APLICA);
        verifyNoInteractions(repositorio, vectores);
    }

    private MemoriaClienteService servicio(MemoriaProperties modo, double minimo) {
        return new MemoriaClienteService(repositorio, vectores, null,
                MemoriaClienteProperties.conPuntaje(minimo), modo, RELOJ);
    }

    private static ConjuntoPreguntas.Pregunta pregunta(String id) {
        return ConjuntoPreguntas.cargar().preguntas().stream().filter(p -> id.equals(p.id())).findFirst().orElseThrow();
    }

    private static NuevaMemoria esperada(ConjuntoPreguntas.Pregunta p, List<Double> vector) {
        var dato = p.id().equals("Q20");
        var semilla = p.memorias().getFirst();
        return new NuevaMemoria(semilla.id(), p.clienteId(), dato ? TipoMemoria.DATO : TipoMemoria.RESUMEN,
                dato ? ClaveMemoria.PREFERENCIA_DEVOLUCION : null, semilla.contenido(), vector, SESION, "eval.calidad");
    }

    private static MemoriaCliente memoria(ConjuntoPreguntas.Pregunta p, double puntaje) {
        var s = p.memorias().getFirst();
        return new MemoriaCliente(s.id(), p.clienteId(), TipoMemoria.desdeCodigo(s.tipo()), s.clave(),
                s.contenido(), SESION, "eval.calidad", AHORA, AHORA, AHORA.plusSeconds(3600), puntaje);
    }
}
