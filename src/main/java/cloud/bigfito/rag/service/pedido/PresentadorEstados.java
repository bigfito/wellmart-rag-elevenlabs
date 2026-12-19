package cloud.bigfito.rag.service.pedido;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import cloud.bigfito.rag.model.pedido.TipoEstado;
import cloud.bigfito.rag.model.pedido.VistaEstado;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Único mapeo de valores internos a texto, color e icono de BRANDING.md 6.1–6.7. */
@Component
public class PresentadorEstados {

    private static final Logger log = LoggerFactory.getLogger(PresentadorEstados.class);
    private static final Map<TipoEstado, Map<String, VistaEstado>> VALORES =
            new EnumMap<>(TipoEstado.class);

    static {
        agregar(TipoEstado.PEDIDO, "recibida", "Recibida", "state-badge state-info", "inbox");
        agregar(TipoEstado.PEDIDO, "pagada", "Pagada", "state-badge state-success", "credit-card");
        agregar(TipoEstado.PEDIDO, "preparando", "Preparando", "state-badge state-accent", "package");
        agregar(TipoEstado.PEDIDO, "enviada", "Enviada", "state-badge state-primary", "truck-delivery");
        agregar(TipoEstado.PEDIDO, "lista_para_recoger", "Lista para recoger", "state-badge state-secondary", "shopping-bag");
        agregar(TipoEstado.PEDIDO, "entregada", "Entregada", "state-badge state-success", "circle-check");
        agregar(TipoEstado.PEDIDO, "cancelada", "Cancelada", "state-badge state-neutral", "circle-x");
        agregar(TipoEstado.PEDIDO, "parcialmente_devuelta", "Parcialmente devuelta", "state-badge state-warning", "arrow-back-up");
        agregar(TipoEstado.PEDIDO, "devuelta", "Devuelta", "state-badge state-neutral", "rotate-2");

        agregar(TipoEstado.PAGO, "pendiente", "Pendiente", "state-badge state-warning", "clock");
        agregar(TipoEstado.PAGO, "autorizado", "Autorizado", "state-badge state-info", "shield-check");
        agregar(TipoEstado.PAGO, "capturado", "Capturado", "state-badge state-success", "credit-card");
        agregar(TipoEstado.PAGO, "parcialmente_reembolsado", "Parcialmente reembolsado", "state-badge state-accent", "arrow-back-up");
        agregar(TipoEstado.PAGO, "reembolsado", "Reembolsado", "state-badge state-neutral", "rotate-2");

        agregar(TipoEstado.DEVOLUCION, "solicitada", "Solicitada", "state-badge state-info", "file-description");
        agregar(TipoEstado.DEVOLUCION, "aprobada", "Aprobada", "state-badge state-success", "circle-check");
        agregar(TipoEstado.DEVOLUCION, "rechazada", "Rechazada", "state-badge state-error", "circle-x");
        agregar(TipoEstado.DEVOLUCION, "reembolsada", "Reembolsada", "state-badge state-secondary", "cash");

        agregar(TipoEstado.ENTREGA, "envio", "Envío a domicilio", "state-badge state-primary", "truck-delivery");
        agregar(TipoEstado.ENTREGA, "recogida", "Recogida en tienda", "state-badge state-secondary", "shopping-bag");
        agregar(TipoEstado.ENTREGA, "mostrador", "Entrega en mostrador", "state-badge state-accent", "building-store");

        agregar(TipoEstado.CANAL, "ecommerce", "Tienda en línea", "state-badge state-info", "world");
        agregar(TipoEstado.CANAL, "pos", "Tienda física", "state-badge state-neutral", "building-store");

        agregar(TipoEstado.FORMA_PAGO, "tarjeta", "Tarjeta", "state-text", null);
        agregar(TipoEstado.FORMA_PAGO, "paypal", "PayPal", "state-text", null);
        agregar(TipoEstado.FORMA_PAGO, "gift_card", "Tarjeta de regalo", "state-text", null);
        agregar(TipoEstado.FORMA_PAGO, "efectivo_tienda", "Efectivo en tienda", "state-text", null);

        agregar(TipoEstado.MOTIVO_DEVOLUCION, "cambio_de_opinion", "Cambio de opinión", "state-text", null);
        agregar(TipoEstado.MOTIVO_DEVOLUCION, "producto_defectuoso", "Producto defectuoso", "state-text", null);
        agregar(TipoEstado.MOTIVO_DEVOLUCION, "producto_equivocado", "Producto equivocado", "state-text", null);
        agregar(TipoEstado.MOTIVO_DEVOLUCION, "dano_en_transito", "Daño en tránsito", "state-text", null);
    }

    public VistaEstado presentar(TipoEstado tipo, String valor) {
        VistaEstado vista = VALORES.get(tipo).get(valor);
        if (vista == null) {
            log.warn("Valor operativo no registrado en la guía de marca (tipo={}).", tipo);
            return VistaEstado.desconocido(valor);
        }
        return vista;
    }

    public VistaEstado pedido(String valor) {
        return presentar(TipoEstado.PEDIDO, valor);
    }

    public VistaEstado pago(String valor) {
        return presentar(TipoEstado.PAGO, valor);
    }

    public VistaEstado devolucion(String valor) {
        return presentar(TipoEstado.DEVOLUCION, valor);
    }

    public VistaEstado entrega(String valor) {
        return presentar(TipoEstado.ENTREGA, valor);
    }

    public VistaEstado canal(String valor) {
        return presentar(TipoEstado.CANAL, valor);
    }

    public VistaEstado formaPago(String valor) {
        return presentar(TipoEstado.FORMA_PAGO, valor);
    }

    public VistaEstado motivoDevolucion(String valor) {
        return presentar(TipoEstado.MOTIVO_DEVOLUCION, valor);
    }

    public VistaEstado identificado() {
        return VistaEstado.de("Identificado", "state-badge state-success", "circle-check");
    }

    private static void agregar(TipoEstado tipo, String valor, String texto, String clase, String icono) {
        VALORES.computeIfAbsent(tipo, ignorado -> new HashMap<>())
                .put(valor, VistaEstado.de(texto, clase, icono));
    }
}
