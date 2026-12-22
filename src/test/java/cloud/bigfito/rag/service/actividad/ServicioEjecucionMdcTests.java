package cloud.bigfito.rag.service.actividad;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.MdcAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** Comprueba la transferencia y la limpieza de AUD-01 en un trabajador reutilizable. */
@ExtendWith(MockitoExtension.class)
class ServicioEjecucionMdcTests {

    private static final Map<String, String> CONTEXTO = Map.of(
            MdcAuditoria.REQ_ID, "a1b2c3d4", MdcAuditoria.OPERADOR, "op01",
            MdcAuditoria.SESSION_HASH, "abcdef123456", MdcAuditoria.CLIENTE_ID, "42",
            MdcAuditoria.CONVERSACION_ID, "conv-1");

    @Mock
    private CopilotoService copiloto;

    @ParameterizedTest
    @EnumSource(value = ServicioEjecucionAgente.Estado.class, names = {"COMPLETADA", "FALLIDA", "CANCELADA"})
    void propagaAlLogDelTurnoYLimpiaAntesDeReutilizarElHilo(ServicioEjecucionAgente.Estado destino) throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
        ListAppender<ILoggingEvent> captura = new ListAppender<>();
        CountDownLatch iniciado = new CountDownLatch(1);
        CountDownLatch continuar = new CountDownLatch(1);
        when(copiloto.responder("hola", TipoBusqueda.TEXTO, 42L, "conv-1")).thenAnswer(inv -> {
            new AuditoriaOperativaService().registrar(EventoAuditoria.TURNO_INICIADO, ResultadoAuditoria.OK);
            MDC.put("soloTrabajador", "temporal");
            iniciado.countDown();
            if (!continuar.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("No se liberó el turno");
            }
            if (destino == ServicioEjecucionAgente.Estado.FALLIDA) {
                throw new IllegalStateException("Fallo simulado");
            }
            return respuestaLocal();
        });

        var previo = MDC.getCopyOfContextMap();
        captura.start();
        logger.addAppender(captura);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var trabajador = pool.submit(Thread::currentThread).get(5, TimeUnit.SECONDS);
            assertThat(trabajador).isNotSameAs(Thread.currentThread());
            var servicio = new ServicioEjecucionAgente(copiloto, new ControlConcurrenciaConversacion(),
                    Clock.systemUTC(), ZoneOffset.UTC, pool);
            MDC.setContextMap(CONTEXTO);
            var inicio = servicio.iniciar("op01", 42L, "conv-1", "envio-1", "hola", TipoBusqueda.TEXTO);
            var turno = servicio.buscar(inicio.executionId());
            try {
                assertThat(iniciado.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(MDC.getCopyOfContextMap()).isEqualTo(CONTEXTO);
                if (destino == ServicioEjecucionAgente.Estado.CANCELADA) {
                    assertThat(servicio.cancelar(turno)).isTrue();
                }
            } finally {
                continuar.countDown();
            }

            // Sonda sin envolver, encolada detrás del turno en el mismo hilo.
            var residual = pool.submit(() -> {
                assertThat(Thread.currentThread()).isSameAs(trabajador);
                return MDC.getCopyOfContextMap();
            }).get(5, TimeUnit.SECONDS);
            assertThat(residual).isNullOrEmpty();
            assertThat(turno.estado()).isEqualTo(destino.name());
            assertThat(captura.list).singleElement().satisfies(evento ->
                    assertThat(evento.getFormattedMessage()).contains("operador=op01", "reqId=a1b2c3d4",
                            "sessionHash=abcdef123456", "clienteId=42", "conversacionId=conv-1"));
        } finally {
            logger.detachAppender(captura);
            captura.stop();
            MdcAuditoria.restaurar(previo);
        }
    }

    @Test
    void sinMdcDeOrigenAislaYRestituyeElContextoPrevioDelTrabajador() throws Exception {
        var previo = MDC.getCopyOfContextMap();
        try (var pool = Executors.newSingleThreadExecutor()) {
            MDC.clear();
            pool.submit(() -> MDC.put("previo", "local")).get(5, TimeUnit.SECONDS);
            when(copiloto.responder("hola", TipoBusqueda.TEXTO, 42L, "conv-1")).thenAnswer(inv -> {
                assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
                return respuestaLocal();
            });
            var servicio = new ServicioEjecucionAgente(copiloto, new ControlConcurrenciaConversacion(),
                    Clock.systemUTC(), ZoneOffset.UTC, pool);
            var inicio = servicio.iniciar("op01", 42L, "conv-1", "envio-1", "hola", TipoBusqueda.TEXTO);

            assertThat(pool.submit(MDC::getCopyOfContextMap).get(5, TimeUnit.SECONDS))
                    .isEqualTo(Map.of("previo", "local"));
            assertThat(servicio.buscar(inicio.executionId()).estado()).isEqualTo("COMPLETADA");
            assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
        } finally {
            MdcAuditoria.restaurar(previo);
        }
    }

    private static RespuestaCopiloto respuestaLocal() {
        return new RespuestaCopiloto(EstadoRespuestaCopiloto.SIN_INFORMACION, "hola", TipoBusqueda.TEXTO,
                Instant.EPOCH, List.of(), List.of(), List.of(), "listo", null, List.of(), List.of(),
                new ResultadosBusqueda("hola", TipoBusqueda.TEXTO, List.of(), List.of()));
    }
}
