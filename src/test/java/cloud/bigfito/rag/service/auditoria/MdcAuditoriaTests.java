package cloud.bigfito.rag.service.auditoria;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MdcAuditoriaTests {

    /** Un solo hilo: si una tarea deja contexto, la siguiente lo vería. */
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();

    @BeforeEach
    void preparar() {
        MDC.clear();
    }

    @AfterEach
    void limpiar() {
        MDC.clear();
        hilo.shutdownNow();
    }

    @Test
    void llevaElContextoAOtroHiloYLoLimpiaAlTerminar() throws Exception {
        MdcAuditoria.actualizarOperador("maria.lopez");
        MdcAuditoria.actualizarCliente(2L);
        CompletableFuture<Map<String, String>> visto = new CompletableFuture<>();
        Runnable tarea = MdcAuditoria.envolver(() -> {
            visto.complete(MDC.getCopyOfContextMap());
            MDC.put("intruso", "x");
        });
        // Se captura al envolver, no al ejecutar.
        MdcAuditoria.actualizarOperador("ines.molinari");

        hilo.submit(tarea).get();

        assertThat(visto.get()).containsOnly(Map.entry("operador", "maria.lopez"), Map.entry("clienteId", "2"));
        assertThat(contextoDelHilo()).isNullOrEmpty();
        assertThat(MDC.get("operador")).isEqualTo("ines.molinari");
    }

    @Test
    void elProveedorDevuelveSuValorConElContexto() throws Exception {
        MdcAuditoria.actualizarConversacion("conv-123");
        Supplier<String> tarea = MdcAuditoria.envolver(() -> MDC.get(MdcAuditoria.CONVERSACION_ID));

        assertThat(CompletableFuture.supplyAsync(tarea, hilo).get()).isEqualTo("conv-123");
        assertThat(contextoDelHilo()).isNullOrEmpty();
    }

    @Test
    void restauraElContextoPrevioDelHiloAunqueLaTareaFalle() throws Exception {
        hilo.submit(() -> MDC.put("propio", "previo")).get();
        MdcAuditoria.actualizarOperador("maria.lopez");
        Runnable fallida = MdcAuditoria.envolver((Runnable) () -> {
            assertThat(MDC.get("propio")).isNull();
            throw new IllegalStateException("fallo");
        });

        Future<?> resultado = hilo.submit(fallida);

        assertThatThrownBy(resultado::get).isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
        assertThat(contextoDelHilo()).containsOnly(Map.entry("propio", "previo"));
    }

    @Test
    void sinContextoLaTareaCorreConElMdcVacio() throws Exception {
        hilo.submit(() -> MDC.put("ajeno", "x")).get();
        Supplier<Map<String, String>> tarea = MdcAuditoria.envolver(MDC::getCopyOfContextMap);

        assertThat(CompletableFuture.supplyAsync(tarea, hilo).get()).isNullOrEmpty();
    }

    @Test
    void sanitizaAntesDeEscribirYQuitaLosValoresVacios() {
        MdcAuditoria.actualizarOperador("ana@correo.demo");
        MdcAuditoria.actualizarConversacion("conv\r\nevento=X");
        MdcAuditoria.actualizarCliente(2L);
        assertThat(MDC.getCopyOfContextMap()).containsOnly(Map.entry("operador", "[REDACTADO]"),
                Map.entry("conversacionId", "conv_evento_X"), Map.entry("clienteId", "2"));

        MdcAuditoria.actualizarOperador(null);
        MdcAuditoria.actualizarConversacion(" ");
        MdcAuditoria.actualizarCliente(null);
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    private Map<String, String> contextoDelHilo() throws Exception {
        return hilo.submit(MDC::getCopyOfContextMap).get();
    }
}
