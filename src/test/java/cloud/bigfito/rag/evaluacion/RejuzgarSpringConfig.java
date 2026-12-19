package cloud.bigfito.rag.evaluacion;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.anthropic.autoconfigure.AnthropicChatAutoConfiguration;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** Configuración mínima de rejuzgar: solo Anthropic, sin aplicación ni MongoDB. */
@TestConfiguration(proxyBeanMethods = false)
@Import(AnthropicChatAutoConfiguration.class)
class RejuzgarSpringConfig {

    @Bean
    ToolCallingManager toolCallingManagerRejuzgar() {
        return DefaultToolCallingManager.builder().build();
    }

    @Bean
    ChatModelMedidor medidorRejuzgar(ChatModel chatModel) {
        return new ChatModelMedidor(chatModel);
    }
}
