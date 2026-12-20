package cloud.bigfito.rag.model.conversacion;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;

/**
 * Proyección de presentación de una frase documental, transaccional, de memoria del cliente o
 * de enlace. Una frase de memoria se distingue en pantalla con el texto «Memoria del cliente» y
 * nunca lleva el identificador real de la memoria (RF-04).
 */
public record VistaFrase(
        String texto,
        boolean esFuente,
        String claveDom,
        String etiquetaCita,
        String citaTextual,
        boolean esDato,
        String enlaceDato,
        boolean esMemoria
) {

    /** Etiqueta visible de una frase que sale de una memoria aprobada del cliente. */
    public static final String ETIQUETA_MEMORIA = Mensajes.es("memoria.titulo");

    /** Etiqueta visible de un recuerdo verificado de esta conversación (RF-56): sin enlace ni ID. */
    public static final String ETIQUETA_CONVERSACION = Mensajes.es("chat.recuerdo");

    /** Frase sin memoria del cliente; se conserva para los turnos guardados antes de RF-04. */
    public VistaFrase(
            String texto,
            boolean esFuente,
            String claveDom,
            String etiquetaCita,
            String citaTextual,
            boolean esDato,
            String enlaceDato
    ) {
        this(texto, esFuente, claveDom, etiquetaCita, citaTextual, esDato, enlaceDato, false);
    }

    public static VistaFrase desde(FraseRespuesta frase) {
        if (frase.esDato()) {
            String referencia = frase.referenciaDato();
            return new VistaFrase(
                    frase.texto(), false, null, referencia, frase.evidenciaProducto(), true, enlace(referencia), false
            );
        }
        if (frase.esMemoria()) {
            return new VistaFrase(frase.texto(), false, null, ETIQUETA_MEMORIA, null, false, null, true);
        }
        if (frase.esConversacion()) {
            return new VistaFrase(frase.texto(), false, null, ETIQUETA_CONVERSACION, null, false, null, false);
        }
        if (!frase.esFuente() || frase.fuente() == null) {
            return new VistaFrase(frase.texto(), false, null, null, null, false, null, false);
        }
        return new VistaFrase(
                frase.texto(), true, frase.fuente().claveDom(), frase.fuente().etiquetaCita(),
                frase.citaTextual(), false, null, false
        );
    }

    /** Los turnos antiguos conservan la referencia aunque no tengan ficha en citaTextual. */
    public boolean esProducto() {
        return esDato && etiquetaCita != null && etiquetaCita.startsWith("producto:");
    }

    public boolean esConversacion() {
        return !esFuente && !esDato && !esMemoria && ETIQUETA_CONVERSACION.equals(etiquetaCita);
    }

    public String etiquetaVisible() {
        if (esMemoria) {
            return Mensajes.texto("memoria.titulo");
        }
        if (esConversacion()) {
            return Mensajes.texto("chat.recuerdo");
        }
        if (esDato && etiquetaCita != null) {
            int separador = etiquetaCita.indexOf(':');
            if (separador > 0) {
                String tipo = etiquetaCita.substring(0, separador);
                if ("pedido".equals(tipo) || "producto".equals(tipo)) {
                    return Mensajes.texto("dato." + tipo) + etiquetaCita.substring(separador);
                }
            }
        }
        return esFuente ? VistaFuente.citaVisible(etiquetaCita) : etiquetaCita;
    }

    public String evidenciaVisible() {
        return esProducto() && citaTextual != null
                ? citaTextual.replace(" · " + Mensajes.es("dato.precio") + " ", " · " + Mensajes.texto("dato.precio") + " ")
                : citaTextual;
    }

    private static String enlace(String referencia) {
        if (referencia != null && referencia.startsWith("pedido:")) {
            return "/pedidos/" + referencia.substring("pedido:".length());
        }
        return null;
    }
}
