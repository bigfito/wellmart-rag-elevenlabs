package cloud.bigfito.rag.config.i18n;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.web.servlet.LocaleResolver;

/** Infraestructura de internacionalización web y mensajes base de Wellmart ROC. */
@Configuration
public class IdiomaConfig {

    @Bean
    public LocaleResolver localeResolver(
            @Value("${wellmart.acceso.cookie-segura:false}") boolean cookieSegura
    ) {
        return new IdiomaLocaleResolver(cookieSegura);
    }

    @Bean
    public MessageSource messageSource() {
        ResourceBundleMessageSource mensajes = new ResourceBundleMessageSource();
        mensajes.setBasename("messages");
        mensajes.setDefaultEncoding(StandardCharsets.UTF_8.name());
        mensajes.setFallbackToSystemLocale(false);
        mensajes.setDefaultLocale(IdiomaLocaleResolver.ESPANOL);
        return mensajes;
    }
}
