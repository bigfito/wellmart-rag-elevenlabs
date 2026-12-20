package cloud.bigfito.rag.model.copiloto;

import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;

/**
 * Lista cerrada de situaciones que el copiloto no resuelve solo (RF-21). Cada motivo fija
 * el destino documentado en {@code POL-ATEN-002}; el destino solo se muestra si la sección
 * está vigente y su texto contiene el equipo y el correo.
 */
public enum MotivoEscalamiento {

    FRAUDE("fraude", "posible fraude",
            "POL-ATEN-002#2", "Seguridad y Prevención de Fraude", "seguridad@wellmart.example"),
    CARGO_DESCONOCIDO("cargo_desconocido", "un cargo que el cliente no reconoce",
            "POL-ATEN-002#2", "Seguridad y Prevención de Fraude", "seguridad@wellmart.example"),
    SEGURIDAD_CUENTA("seguridad_cuenta", "un incidente de seguridad de la cuenta",
            "POL-ATEN-002#2", "Seguridad y Prevención de Fraude", "seguridad@wellmart.example"),
    REACCION_SALUD("reaccion_salud", "una reacción de salud por el uso de un producto",
            "POL-ATEN-002#2", "Calidad y Seguridad de Producto", "calidad@wellmart.example"),
    PRODUCTO_INSEGURO("producto_inseguro", "una falla grave de seguridad del producto",
            "POL-ATEN-002#2", "Calidad y Seguridad de Producto", "calidad@wellmart.example"),
    PUNTOS("puntos", "una discrepancia de puntos o Bonos Aura",
            "POL-ATEN-002#3", "Soporte de Fidelidad Círculo Aura", "aura@wellmart.example"),
    PEDIDO_NO_LOCALIZADO("pedido_no_localizado", "un pedido que no se localiza",
            "POL-ATEN-002#3", "Supervisión de Operaciones y Reembolsos", "supervision@wellmart.example"),
    REEMBOLSO("reembolso", "una discrepancia en el reembolso",
            "POL-ATEN-002#3", "Supervisión de Operaciones y Reembolsos", "supervision@wellmart.example"),
    EXCEPCION("excepcion", "una solicitud de excepción a una política",
            "POL-ATEN-002#3", "Supervisión de Operaciones y Reembolsos", "supervision@wellmart.example"),
    CONFLICTO_POLITICAS("conflicto_politicas", "un conflicto entre políticas",
            null, null, null);

    private final String codigo;
    private final String motivo;
    private final String seccion;
    private final String equipo;
    private final String correo;

    MotivoEscalamiento(String codigo, String motivo, String seccion, String equipo, String correo) {
        this.codigo = codigo;
        this.motivo = motivo;
        this.seccion = seccion;
        this.equipo = equipo;
        this.correo = correo;
    }

    /** Código que escribe el modelo; {@code null} cuando la consulta no es un caso de escalamiento. */
    public String codigo() {
        return codigo;
    }

    /** Frase fija del motivo. */
    public String motivo() {
        return Mensajes.etiqueta(motivo, "motivo.fraude", "motivo.cargo", "motivo.cuenta", "motivo.salud",
                "motivo.producto", "motivo.puntos", "motivo.pedido", "motivo.reembolso", "motivo.excepcion", "motivo.conflicto");
    }

    /** Sección que documenta el destino; {@code null} si el motivo no tiene destino. */
    public String seccion() {
        return seccion;
    }

    /** Equipo destino; {@code null} si el motivo no tiene destino. */
    public String equipo() {
        return Mensajes.etiqueta(equipo, "motivo.seguridad", "motivo.calidad", "motivo.fidelidad", "motivo.operaciones");
    }

    /** Correo del equipo destino; {@code null} si el motivo no tiene destino. */
    public String correo() {
        return correo;
    }

    /** Busca el motivo por el código del modelo; vacío si el código es desconocido. */
    public static Optional<MotivoEscalamiento> desdeCodigo(String codigo) {
        if (codigo == null) {
            return Optional.empty();
        }
        for (MotivoEscalamiento motivo : values()) {
            if (motivo.codigo.equals(codigo)) {
                return Optional.of(motivo);
            }
        }
        return Optional.empty();
    }
}
