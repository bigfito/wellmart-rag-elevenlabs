package cloud.bigfito.rag.service.actividad;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ActividadBusquedaTests {

    private final BusquedaConocimientoService busqueda = mock(BusquedaConocimientoService.class);

    @Test
    void capacidadesNoAnunciaBusquedaNiComoPendiente() {
        var eventos = ejecutar("Hey. En qué me puedes ayudar?");
        assertThat(eventos).extracting(EventoAgente::activityType).doesNotContain("knowledge_search");
        verifyNoInteractions(busqueda);
    }

    @Test
    void saludoConPreguntaComercialAnunciaLaBusquedaAunqueNoHayaCoincidencias() {
        when(busqueda.buscar(anyString(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("consulta", TipoBusqueda.HIBRIDA, List.of(), List.of()));
        var eventos = ejecutar("Hola. Leí que solo tengo 15 días para devolver, ¿ese es el plazo actual?");
        verify(busqueda).buscar(anyString(), any(), anyInt());
        assertThat(eventos).filteredOn(e -> "knowledge_search".equals(e.activityType()))
                .extracting(EventoAgente::status).containsExactly("RUNNING", "COMPLETED");
    }

    @Test
    void laBusquedaHeredaElIdiomaDeLaPeticionYElEjecutorRecuperaSuContexto() {
        var observado = new AtomicReference<Locale>();
        when(busqueda.buscar(anyString(), any(), anyInt())).thenAnswer(invocacion -> {
            observado.set(LocaleContextHolder.getLocale());
            return new ResultadosBusqueda("consulta", TipoBusqueda.HIBRIDA, List.of(), List.of());
        });
        var anterior = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.US);
            ejecutar("¿Cuál es el plazo de devolución?", tarea -> {
                LocaleContextHolder.setLocale(Locale.forLanguageTag("es-MX"));
                tarea.run();
                assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.forLanguageTag("es-MX"));
            });
            assertThat(observado.get()).isEqualTo(Locale.ENGLISH);
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }

    private List<EventoAgente> ejecutar(String consulta) {
        return ejecutar(consulta, Runnable::run);
    }

    private List<EventoAgente> ejecutar(String consulta, Executor ejecutor) {
        Clock reloj = Clock.systemUTC();
        var copiloto = new CopilotoService(busqueda, mock(ChatClient.class),
                CopilotoProperties.basicas(5, Duration.ofSeconds(30)), reloj, () -> false,
                new ClassPathResource("prompts/instrucciones-sistema.txt"));
        var servicio = new ServicioEjecucionAgente(copiloto, new ControlConcurrenciaConversacion(),
                reloj, ZoneId.of("America/Mexico_City"), ejecutor);
        String id = servicio.iniciar("ana", null, "conv", "envio", consulta, TipoBusqueda.HIBRIDA).executionId();
        var eventos = servicio.buscar(id).desde(0);
        assertThat(eventos).extracting(EventoAgente::eventType).endsWith("AGENT_COMPLETED");
        return eventos;
    }

    @Test
    void elPoolReutilizadoAislaDosPeticionesYLosEventosSeLocalizanAlReconectar() {
        var idiomas = new java.util.concurrent.CopyOnWriteArrayList<String>();
        when(busqueda.buscar(anyString(), any(), anyInt())).thenAnswer(inv -> {
            idiomas.add(Mensajes.idioma().getLanguage());
            return new ResultadosBusqueda("consulta", TipoBusqueda.HIBRIDA, List.of(), List.of());
        });
        var anterior = LocaleContextHolder.getLocaleContext();
        try (var pool = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            Executor esperar = tarea -> java.util.concurrent.CompletableFuture.runAsync(tarea, pool)
                    .orTimeout(10, java.util.concurrent.TimeUnit.SECONDS).join();
            esperar.execute(() -> LocaleContextHolder.setLocale(Locale.FRANCE));
            LocaleContextHolder.setLocale(Locale.US);
            var eventos = ejecutar("Which products can be returned?", esperar);
            var paso = eventos.stream().filter(e -> "knowledge_search".equals(e.activityType())
                    && "RUNNING".equals(e.status())).findFirst().orElseThrow();
            assertThat(paso.json()).contains("Searching policies and FAQs");
            LocaleContextHolder.setLocale(Locale.forLanguageTag("es-MX"));
            assertThat(paso.json()).contains("Consultando políticas y preguntas frecuentes");
            ejecutar("¿Cuáles son las condiciones de devolución?", esperar);
            assertThat(idiomas).containsExactly("en", "es");
            esperar.execute(() -> {
                assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.FRANCE);
                LocaleContextHolder.resetLocaleContext();
            });
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }
}
