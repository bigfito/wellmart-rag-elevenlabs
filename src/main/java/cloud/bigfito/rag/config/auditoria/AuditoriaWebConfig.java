package cloud.bigfito.rag.config.auditoria;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Registra el contexto de auditoría detrás de la cadena de Spring Security. */
@Configuration(proxyBeanMethods = false)
public class AuditoriaWebConfig {

    /** Spring Security se registra en -100. Este orden queda siempre por detrás. */
    static final int ORDEN_FILTRO = Ordered.LOWEST_PRECEDENCE - 10;

    @Bean
    public FilterRegistrationBean<FiltroContextoAuditoria> filtroContextoAuditoria() {
        FilterRegistrationBean<FiltroContextoAuditoria> registro =
                new FilterRegistrationBean<>(new FiltroContextoAuditoria());
        registro.setOrder(ORDEN_FILTRO);
        registro.addUrlPatterns("/*");
        return registro;
    }
}
