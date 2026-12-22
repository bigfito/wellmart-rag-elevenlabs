package cloud.bigfito.rag.config.auditoria;

import ch.qos.logback.core.PropertyDefinerBase;

/**
 * Decide dónde se escribe la bitácora. La usa {@code logback-spring.xml}.
 *
 * <p>Manda {@code WELLMART_AUDIT_LOG_FILE}. Si no está, el archivo va junto al log principal: con la
 * configuración por omisión es {@value #POR_OMISION}. En el contenedor, que solo puede escribir en
 * {@code /tmp}, queda en esa carpeta. Con una ruta fija la aplicación no arrancaría allí.</p>
 */
public class RutaArchivoAuditoria extends PropertyDefinerBase {

    static final String NOMBRE = "auditoria-operativa.log";
    static final String POR_OMISION = "target/logs/" + NOMBRE;

    private String configurada;
    private String logPrincipal;

    public void setConfigurada(String configurada) {
        this.configurada = configurada;
    }

    public void setLogPrincipal(String logPrincipal) {
        this.logPrincipal = logPrincipal;
    }

    @Override
    public String getPropertyValue() {
        if (configurada != null && !configurada.isBlank()) {
            return configurada.trim();
        }
        if (logPrincipal == null || logPrincipal.isBlank()) {
            return POR_OMISION;
        }
        String principal = logPrincipal.trim();
        int carpeta = Math.max(principal.lastIndexOf('/'), principal.lastIndexOf('\\'));
        return principal.substring(0, carpeta + 1) + NOMBRE;
    }
}
