package cloud.bigfito.rag.service.copiloto;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import cloud.bigfito.rag.config.copiloto.CopilotoAiConfig;
import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.copiloto.herramientas.ContadorHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.EjecutorHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.PedidoHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.ProductoHerramientas;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TopeHerramientasTests {

    @Mock
    private BusquedaConocimientoService busquedaService;

    @Mock
    private CopilotoPedidoRepository repository;

    @Test
    void modeloQueNoDejaDePedirHerramientasSeDetieneEnElTope() {
        AtomicInteger llamadasModelo = new AtomicInteger();
        ChatModel modeloInfinito = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                int turno = llamadasModelo.incrementAndGet();
                AssistantMessage.ToolCall llamada = new AssistantMessage.ToolCall(
                        "llamada-" + turno, "function", "detalle_pedido", "{\"folio\":\"WM-0010\"}"
                );
                AssistantMessage mensaje = AssistantMessage.builder().content("").toolCalls(List.of(llamada)).build();
                ChatGenerationMetadata metadata = ChatGenerationMetadata.builder()
                        .finishReason("tool_calls").finishReasonCategory(FinishReasonCategory.COMPLETED).build();
                return new ChatResponse(List.of(new Generation(mensaje, metadata)));
            }

            @Override
            public ChatOptions getOptions() {
                return ToolCallingChatOptions.builder().build();
            }
        };
        when(repository.pedidoPorFolio("WM-0010", 1)).thenReturn(java.util.Optional.of(pedido()));
        when(busquedaService.buscar(any(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("pedido", TipoBusqueda.TEXTO, List.of(), List.of()));

        EjecutorHerramientas ejecutor = new EjecutorHerramientas(3);
        PedidoHerramientas pedidoHerramientas = new PedidoHerramientas(repository, ejecutor, ZoneId.of("America/Mexico_City"));
        ProductoHerramientas productoHerramientas = new ProductoHerramientas(repository, ejecutor, ZoneId.of("America/Mexico_City"));
        CopilotoProperties properties = CopilotoProperties.basicas(5, Duration.ofSeconds(30));
        ChatClient chatClient = new CopilotoAiConfig().copilotoChatClient(modeloInfinito, properties, 3);
        CopilotoService servicio = new CopilotoService(
                busquedaService, chatClient, properties,
                Clock.fixed(Instant.parse("2026-12-11T18:00:00Z"), ZoneId.of("America/Mexico_City")),
                () -> true, new ClassPathResource(CopilotoService.RUTA_INSTRUCCIONES),
                pedidoHerramientas, productoHerramientas, ejecutor
        );

        RespuestaCopiloto respuesta = servicio.responder("pedido", TipoBusqueda.TEXTO, 1L);

        assertThat(llamadasModelo).hasValueLessThanOrEqualTo(4);
        verify(repository, times(3)).pedidoPorFolio("WM-0010", 1);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.mensaje()).isEqualTo(CopilotoService.MENSAJE_LIMITE_HERRAMIENTAS);
        assertThat(respuesta.mensaje()).doesNotContain("ToolCall").doesNotContain("WM-0010");
    }

    @Test
    void sinTopeEjecutaSeisConsultasConsecutivasYVerificaLaRespuestaFinal() {
        AtomicInteger llamadasModelo = new AtomicInteger();
        ChatModel modelo = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                int turno = llamadasModelo.incrementAndGet();
                if (turno > 6) {
                    String respuesta = """
                            {"informacionSuficiente":true,"respuestaDirecta":[
                              {"texto":"El pedido WM-0010 totaliza 602.10 MXN.","tipo":"DATO",
                               "fuenteId":"pedido:WM-0010","citaTextual":""}
                            ],"detalles":[],"condiciones":[],"explicacion":""}
                            """;
                    return new ChatResponse(List.of(new Generation(new AssistantMessage(respuesta))));
                }
                var llamada = new AssistantMessage.ToolCall(
                        "llamada-" + turno, "function", "detalle_pedido", "{\"folio\":\"WM-0010\"}");
                var mensaje = AssistantMessage.builder().content("").toolCalls(List.of(llamada)).build();
                var metadata = ChatGenerationMetadata.builder()
                        .finishReason("tool_calls").finishReasonCategory(FinishReasonCategory.COMPLETED).build();
                return new ChatResponse(List.of(new Generation(mensaje, metadata)));
            }

            @Override
            public ChatOptions getOptions() {
                return ToolCallingChatOptions.builder().build();
            }
        };
        when(repository.pedidoPorFolio("WM-0010", 1)).thenReturn(java.util.Optional.of(pedido()));
        when(busquedaService.buscar(any(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("pedido", TipoBusqueda.TEXTO, List.of(), List.of()));

        var ejecutor = new EjecutorHerramientas(0);
        var properties = CopilotoProperties.basicas(50, Duration.ofSeconds(180));
        var cliente = new CopilotoAiConfig().copilotoChatClient(modelo, properties, 0);
        var zona = ZoneId.of("America/Mexico_City");
        var servicio = new CopilotoService(
                busquedaService, cliente, properties, Clock.fixed(Instant.parse("2026-12-11T18:00:00Z"), zona),
                () -> true, new ClassPathResource(CopilotoService.RUTA_INSTRUCCIONES),
                new PedidoHerramientas(repository, ejecutor, zona),
                new ProductoHerramientas(repository, ejecutor, zona), ejecutor);

        var respuesta = servicio.responder("pedido", TipoBusqueda.TEXTO, 1L);

        assertThat(llamadasModelo).hasValue(7);
        verify(repository, times(6)).pedidoPorFolio("WM-0010", 1);
        assertThat(respuesta.mensaje()).isNotEqualTo(CopilotoService.MENSAJE_LIMITE_HERRAMIENTAS);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.respuestaDirecta().getFirst().referenciaDato()).isEqualTo("pedido:WM-0010");
    }

    @Test
    void cuentaCadaIntentoInclusoSinTopeOCuandoSeRechaza() {
        for (int maximo : new int[]{-1, 0, 3}) {
            var contador = new ContadorHerramientas(maximo);
            assertThat(contador.esIlimitado()).isEqualTo(maximo <= 0);
            for (int i = 1; i <= 6; i++) {
                assertThat(contador.intentar()).isEqualTo(maximo <= 0 || i <= maximo);
                assertThat(contador.intentos()).isEqualTo(i);
            }
        }
    }

    private static PedidoDetalle pedido() {
        return new PedidoDetalle(
                "WM-0010", 1L, "entregada", "ecommerce", "MX", "MXN", "envio",
                OffsetDateTime.parse("2026-12-04T18:00:00Z"), "STORE-1", "Wellmart Reforma", "CDMX",
                new BigDecimal("697.00"), new BigDecimal("34.90"), new BigDecimal("99.00"),
                new BigDecimal("602.10"), null, "capturado", "Centro Envíos", "CE-1010",
                null, null, null, 0L, 0L, new BigDecimal("0.00")
        );
    }
}
