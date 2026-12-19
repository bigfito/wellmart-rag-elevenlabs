package cloud.bigfito.rag.config.embeddings;

import java.net.http.HttpClient;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Configura el cliente HTTP dedicado al servidor local {@code llama.cpp} de embeddings (RF-34).
 */
@Configuration
public class EmbeddingsClientConfig {

    @Bean
    @Qualifier("embeddingsRestClient")
    public RestClient embeddingsRestClient(EmbeddingsProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.tiempoMaximo())
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.tiempoMaximo());

        return RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }
}
