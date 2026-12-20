package cloud.bigfito.rag.config.i18n;

import cloud.bigfito.rag.model.Mensajes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
        return Mensajes.fuente();
    }
}
