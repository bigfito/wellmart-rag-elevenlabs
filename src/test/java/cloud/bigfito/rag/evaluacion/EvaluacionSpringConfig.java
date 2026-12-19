package cloud.bigfito.rag.evaluacion;

import java.net.URI;

import com.anthropic.models.messages.Model;
import com.anthropic.models.messages.OutputConfig;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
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
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;

/** Configuración exclusiva del proceso de evaluación; se registra solo desde EvaluacionAplicacion. */
class EvaluacionSpringConfig {

    private static final String BASE_PRUEBA = "wellmart_rf41";

    // Al declarar la fábrica propia, Boot deja de crear el cliente automáticamente.
    @Bean(destroyMethod = "close")
    @Profile("atlas")
    MongoClient clienteEvaluacionAtlas(Environment entorno,
            ObjectProvider<MongoClientSettingsBuilderCustomizer> ajustes) {
        validarConexionDePrueba(entorno);
        var opciones = MongoClientSettings.builder()
                .applyConnectionString(new ConnectionString(entorno.getRequiredProperty("spring.mongodb.uri")));
        ajustes.orderedStream().forEach(ajuste -> ajuste.customize(opciones));
        return MongoClients.create(opciones.build());
    }

    // El cliente usa una URI sin base. Esta fábrica vincula tanto MongoTemplate como las
    // transacciones de sesión a la misma base desechable. Nunca se registra en el JAR.
    @Bean
    @Profile("atlas")
    MongoDatabaseFactory baseEvaluacionAtlas(MongoClient cliente, Environment entorno) {
        validarConexionDePrueba(entorno);
        return new SimpleMongoClientDatabaseFactory(cliente, BASE_PRUEBA);
    }

    static void validarConexionDePrueba(Environment entorno) {
        String host = entorno.getProperty("RF41_ATLAS_HOST", "");
        try {
            URI uri = URI.create(entorno.getProperty("spring.mongodb.uri", ""));
            String credencial = uri.getRawUserInfo();
            if ("mongodb+srv".equals(uri.getScheme()) && host.endsWith(".mongodb.net")
                    && host.equalsIgnoreCase(uri.getHost()) && uri.getPort() == -1
                    && "/".equals(uri.getRawPath()) && uri.getFragment() == null
                    && "authSource=admin&tls=true".equals(uri.getRawQuery())
                    && credencial != null && credencial.startsWith(BASE_PRUEBA + ":")
                    && credencial.length() > BASE_PRUEBA.length() + 1
                    && !entorno.containsProperty("spring.mongodb.username")
                    && !entorno.containsProperty("spring.mongodb.password")) {
                return;
            }
        } catch (IllegalArgumentException ex) {
            // El mensaje original puede incluir toda la URI.
            throw new IllegalStateException("RF-41 no pudo interpretar la conexión de prueba.");
        }
        throw new IllegalStateException("RF-41 en Atlas requiere la cuenta exclusiva wellmart_rf41 y su host de prueba.");
    }

    static void comprobarBase(Environment entorno, MongoTemplate mongo) {
        if (entorno.matchesProfiles("atlas") && !BASE_PRUEBA.equals(mongo.getDb().getName())) {
            throw new IllegalStateException("RF-41 solo admite wellmart_rf41 en Atlas.");
        }
    }

    @Bean
    @Primary
    @ConditionalOnProperty(name = "evaluacion.modo", havingValue = "simulado")
    ChatClient evaluacionChatClient(ChatModel chatModel) {
        ToolCallingManager administrador = DefaultToolCallingManager.builder()
                .maxCallsPerTool(3)
                .maxTotalToolCalls(3)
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
        builder.defaultOptions(AnthropicChatOptions.builder()
                .model(Model.CLAUDE_OPUS_5_5)
                .effort(OutputConfig.Effort.LOW));
        return builder.build();
    }

    @Bean
    BeanPostProcessor medidorDeChatModel(Environment environment, MongoTemplate mongoTemplate) {
        boolean simulado = "simulado".equals(environment.getProperty("evaluacion.modo", "recuperacion"));
        ChatModelMedidor[] medidor = new ChatModelMedidor[1];
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof ChatModel modelo && !(bean instanceof ChatModelMedidor)) {
                    ChatModel delegado = simulado ? new ModeloSimulado(mongoTemplate) : modelo;
                    medidor[0] = simulado
                            ? new ChatModelMedidor(delegado, ToolCallingChatOptions.builder().build())
                            : new ChatModelMedidor(delegado);
                    return medidor[0];
                }
                return bean;
            }
        };
    }
}
