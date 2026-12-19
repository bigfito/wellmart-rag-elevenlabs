package cloud.bigfito.rag;

import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** RF-49. Impide seleccionar servidor solo en este cliente, con el tiempo de espera de la aplicación. */
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(username = "prueba.it.recuperacion")
@TestPropertySource(properties = "spring.ai.anthropic.api-key=clave-simulada-integracion")
class RecuperacionCatalogoIT {

    @TestConfiguration
    static class AccesoControlado {
        final AtomicBoolean interrumpido = new AtomicBoolean();

        @Bean
        MongoClientSettingsBuilderCustomizer limitarSeleccion() {
            return builder -> builder.applyToClusterSettings(cluster -> cluster.serverSelector(
                    candidatos -> interrumpido.get() ? List.of() : candidatos.getServerDescriptions()));
        }
    }

    @Autowired
    private AccesoControlado acceso;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void reintentarRecuperaLaMismaFaqCuandoElClienteVuelveATenerServidor() throws Exception {
        String ruta = "/faqs?consulta=BIENVENIDA&tipo=texto";
        String antes = consultar(URI.create(ruta));
        assertThat(antes).contains("FAQ-DESC-002");
        String aviso;
        acceso.interrumpido.set(true);
        try {
            aviso = consultar(URI.create(ruta));
        } finally {
            acceso.interrumpido.set(false);
        }
        assertThat(aviso).contains("No pudimos consultar los documentos", "Tu consulta se conservó")
                .doesNotContain("Búsqueda sin resultados", "FAQ-DESC-002", "mongodb.net", "MongoTimeoutException");
        var enlace = Pattern.compile("<a\\b[^>]*href=\"([^\"]+)\"[^>]*>\\s*Reintentar\\s*</a>").matcher(aviso);
        assertThat(enlace.find()).isTrue();
        URI destino = URI.create(enlace.group(1).replace("&amp;", "&"));
        assertThat(destino.getPath()).isEqualTo("/faqs");
        assertThat(destino.getRawQuery()).contains("consulta=BIENVENIDA", "tipo=texto");
        assertThat(consultar(destino)).contains("FAQ-DESC-002").doesNotContain("Reintentar");
    }

    private String consultar(URI destino) throws Exception {
        return mvc.perform(get(destino)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
