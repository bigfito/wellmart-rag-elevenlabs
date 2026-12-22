package cloud.bigfito.rag.service.auditoria;

/** Eventos de la bitácora, cada uno con su categoría. */
public enum EventoAuditoria {
    LOGIN_OK(CategoriaAuditoria.ACCESO),
    LOGIN_FAIL(CategoriaAuditoria.ACCESO),
    LOGIN_BLOQUEADO(CategoriaAuditoria.ACCESO),
    LOGOUT_OK(CategoriaAuditoria.ACCESO),
    SESION_EXPIRADA(CategoriaAuditoria.ACCESO),
    ACCESO_NO_AUTENTICADO(CategoriaAuditoria.ACCESO),

    IDIOMA_CAMBIADO(CategoriaAuditoria.IDIOMA),

    CLIENTE_BUSCADO(CategoriaAuditoria.CLIENTE),
    CLIENTE_IDENTIFICADO(CategoriaAuditoria.CLIENTE),
    CLIENTE_SELECCIONADO(CategoriaAuditoria.CLIENTE),
    CLIENTE_CAMBIADO(CategoriaAuditoria.CLIENTE),
    CLIENTE_QUITADO(CategoriaAuditoria.CLIENTE),

    AGENTE_CONECTADO(CategoriaAuditoria.CONVERSACION),
    AGENTE_CONEXION_RECHAZADA_SIN_CLIENTE(CategoriaAuditoria.CONVERSACION),
    AGENTE_DESCONECTADO(CategoriaAuditoria.CONVERSACION),
    TURNO_INICIADO(CategoriaAuditoria.CONVERSACION),
    TURNO_CANCELADO(CategoriaAuditoria.CONVERSACION),
    TURNO_RECUPERADO(CategoriaAuditoria.CONVERSACION),

    VOZ_SCRIBE_TOKEN(CategoriaAuditoria.VOZ),
    VOZ_TTS_SINTETIZADO(CategoriaAuditoria.VOZ),
    VOZ_AGENTE_SESION_INICIADA(CategoriaAuditoria.VOZ),
    VOZ_AGENTE_SESION_RECHAZADA(CategoriaAuditoria.VOZ),
    VOZ_WEBHOOK_PROCESADO(CategoriaAuditoria.VOZ),
    VOZ_TOOL_EJECUTADA(CategoriaAuditoria.VOZ),

    MEMORIA_APROBADA(CategoriaAuditoria.MEMORIA),
    MEMORIA_DESCARTADA(CategoriaAuditoria.MEMORIA),
    MEMORIA_ELIMINADA(CategoriaAuditoria.MEMORIA),

    PEDIDOS_LISTADOS(CategoriaAuditoria.PEDIDOS),
    PEDIDO_DETALLE_CONSULTADO(CategoriaAuditoria.PEDIDOS),

    CATALOGO_FAQ_CONSULTADO(CategoriaAuditoria.CATALOGOS),
    CATALOGO_POLITICA_CONSULTADA(CategoriaAuditoria.CATALOGOS),

    HISTORIAL_BUSCADO(CategoriaAuditoria.HISTORIAL),
    HISTORIAL_CONVERSACION_ABIERTA(CategoriaAuditoria.HISTORIAL);

    private final CategoriaAuditoria categoria;

    EventoAuditoria(CategoriaAuditoria categoria) {
        this.categoria = categoria;
    }

    public CategoriaAuditoria categoria() {
        return categoria;
    }
}
