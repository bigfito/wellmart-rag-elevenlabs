package cloud.bigfito.rag.config.copiloto;

import java.util.Locale;

import com.anthropic.models.messages.OutputConfig;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.observation.DefaultAdvisorObservationConvention;
import org.springframework.ai.chat.client.observation.DefaultChatClientObservationConvention;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallLimitBehavior;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configura el {@link ChatClient} de Spring AI respetando las restricciones de
 * {@code claude-opus-5-5}: sin parámetros de muestreo ({@code temperature}, {@code top_p},
 * {@code top_k}), sin desactivar {@code thinking} y sin {@code tool_choice} forzado.
 * Fija el tiempo máximo por llamada ({@code wellmart.copiloto.tiempo-maximo}) y el esfuerzo
 * ({@code wellmart.copiloto.esfuerzo}). El límite de tokens va en
 * {@code spring.ai.anthropic.chat.max-tokens}.
 */
@Configuration
public class CopilotoAiConfig {

    @Bean
    public ChatClient copilotoChatClient(
            ChatModel chatModel,
            CopilotoProperties properties,
            @Value("${wellmart.copiloto.maximo-herramientas:0}") int maximoHerramientas
    ) {
        // Spring AI exige límites positivos tanto por herramienta como por turno.
        int limite = maximoHerramientas > 0 ? maximoHerramientas : Integer.MAX_VALUE;
        ToolCallingManager administrador = DefaultToolCallingManager.builder()
                .maxCallsPerTool(limite)
                .maxTotalToolCalls(limite)
                .onLimitExceeded(ToolCallLimitBehavior.THROW)
                .build();
        ChatClient.Builder builder = ChatClient.builder(
                        chatModel,
                        ObservationRegistry.NOOP,
                        new DefaultChatClientObservationConvention(),
                        new DefaultAdvisorObservationConvention(),
                        ToolCallingAdvisor.builder().toolCallingManager(administrador)
                )
                .defaultAdvisors(new SimpleLoggerAdvisor());

        if (chatModel.getOptions() instanceof AnthropicChatOptions opcionesAnthropic) {
            OutputConfig.Effort esfuerzo = OutputConfig.Effort.of(
                    properties.esfuerzo().trim().toLowerCase(Locale.ROOT));
            builder.defaultOptions(opcionesAnthropic.mutate()
                    .timeout(properties.tiempoMaximo())
                    .effort(esfuerzo));
        }

        return builder.build();
    }
}
