package cloud.bigfito.rag.service.pedido;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import cloud.bigfito.rag.model.Mensajes;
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
        agregar(TipoEstado.PEDIDO, "recibida", "estado.recibida", "state-badge state-info", "inbox");
        agregar(TipoEstado.PEDIDO, "pagada", "estado.pagada", "state-badge state-success", "credit-card");
        agregar(TipoEstado.PEDIDO, "preparando", "estado.preparando", "state-badge state-accent", "package");
        agregar(TipoEstado.PEDIDO, "enviada", "estado.enviada", "state-badge state-primary", "truck-delivery");
        agregar(TipoEstado.PEDIDO, "lista_para_recoger", "estado.lista", "state-badge state-secondary", "shopping-bag");
        agregar(TipoEstado.PEDIDO, "entregada", "estado.entregada", "state-badge state-success", "circle-check");
        agregar(TipoEstado.PEDIDO, "cancelada", "estado.cancelada", "state-badge state-neutral", "circle-x");
        agregar(TipoEstado.PEDIDO, "parcialmente_devuelta", "estado.parcial", "state-badge state-warning", "arrow-back-up");
        agregar(TipoEstado.PEDIDO, "devuelta", "estado.devuelta", "state-badge state-neutral", "rotate-2");

        agregar(TipoEstado.PAGO, "pendiente", "estado.pendiente", "state-badge state-warning", "clock");
        agregar(TipoEstado.PAGO, "autorizado", "estado.autorizado", "state-badge state-info", "shield-check");
        agregar(TipoEstado.PAGO, "capturado", "estado.capturado", "state-badge state-success", "credit-card");
        agregar(TipoEstado.PAGO, "parcialmente_reembolsado", "estado.parcialReembolso", "state-badge state-accent", "arrow-back-up");
        agregar(TipoEstado.PAGO, "reembolsado", "estado.reembolsado", "state-badge state-neutral", "rotate-2");

        agregar(TipoEstado.DEVOLUCION, "solicitada", "estado.solicitada", "state-badge state-info", "file-description");
        agregar(TipoEstado.DEVOLUCION, "aprobada", "estado.aprobada", "state-badge state-success", "circle-check");
        agregar(TipoEstado.DEVOLUCION, "rechazada", "estado.rechazada", "state-badge state-error", "circle-x");
        agregar(TipoEstado.DEVOLUCION, "reembolsada", "estado.reembolsada", "state-badge state-secondary", "cash");

        agregar(TipoEstado.ENTREGA, "envio", "entrega.envio", "state-badge state-primary", "truck-delivery");
        agregar(TipoEstado.ENTREGA, "recogida", "entrega.recogida", "state-badge state-secondary", "shopping-bag");
        agregar(TipoEstado.ENTREGA, "mostrador", "entrega.mostrador", "state-badge state-accent", "building-store");

        agregar(TipoEstado.CANAL, "ecommerce", "canal.ecommerce", "state-badge state-info", "world");
        agregar(TipoEstado.CANAL, "pos", "canal.tienda", "state-badge state-neutral", "building-store");

        agregar(TipoEstado.FORMA_PAGO, "tarjeta", "forma.tarjeta", "state-text", null);
        agregar(TipoEstado.FORMA_PAGO, "paypal", "forma.paypal", "state-text", null);
        agregar(TipoEstado.FORMA_PAGO, "gift_card", "forma.regalo", "state-text", null);
        agregar(TipoEstado.FORMA_PAGO, "efectivo_tienda", "forma.efectivo", "state-text", null);

        agregar(TipoEstado.MOTIVO_DEVOLUCION, "cambio_de_opinion", "devolucion.opinion", "state-text", null);
        agregar(TipoEstado.MOTIVO_DEVOLUCION, "producto_defectuoso", "devolucion.defecto", "state-text", null);
        agregar(TipoEstado.MOTIVO_DEVOLUCION, "producto_equivocado", "devolucion.equivocado", "state-text", null);
        agregar(TipoEstado.MOTIVO_DEVOLUCION, "dano_en_transito", "devolucion.transito", "state-text", null);
    }

    public VistaEstado presentar(TipoEstado tipo, String valor) {
        VistaEstado vista = VALORES.get(tipo).get(valor);
        if (vista == null) {
            log.warn("Valor operativo no registrado en la guía de marca (tipo={}).", tipo);
            return VistaEstado.desconocido(valor);
        }
        return VistaEstado.de(Mensajes.texto(vista.texto()), vista.clase(), vista.icono());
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
        return VistaEstado.de(Mensajes.texto("estado.identificado"), "state-badge state-success", "circle-check");
    }

    private static void agregar(TipoEstado tipo, String valor, String texto, String clase, String icono) {
        VALORES.computeIfAbsent(tipo, ignorado -> new HashMap<>())
                .put(valor, VistaEstado.de(texto, clase, icono));
    }
}
