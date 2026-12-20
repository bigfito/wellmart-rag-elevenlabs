package cloud.bigfito.rag.model.memoriacliente;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;
import org.jspecify.annotations.Nullable;

/**
 * Lista cerrada de las preferencias que el copiloto puede proponer recordar (RF-04).
 * <p>
 * Cada clave existe porque una política vigente le permite al cliente elegir entre opciones
 * cerradas, y cada opción corresponde a una frase fija escrita por la aplicación. Lo que una
 * política no deja elegir, como el medio de reembolso (H-034), no tiene clave.
 */
public enum ClaveMemoria {

    /** Devolver en la tienda física o por paquetería, en los países con tienda. */
    PREFERENCIA_DEVOLUCION(
            "return_preference",
            "POL-DEVO-002#4",
            "Cómo prefiere devolver: en la tienda física del país o por paquetería.",
            opcionesEnOrden(
                    "tienda", "Prefiere devolver sus compras en la tienda física de su país.",
                    "paqueteria", "Prefiere devolver sus compras por paquetería."
            )
    ),
    /** Recibir el pedido en su domicilio o recogerlo en la tienda, en los países con tienda. */
    PREFERENCIA_ENTREGA(
            "delivery_preference",
            "POL-ENVI-005#1",
            "Cómo prefiere recibir sus compras en línea: envío a domicilio o recogida en tienda.",
            opcionesEnOrden(
                    "domicilio", "Prefiere recibir sus compras en línea en su domicilio.",
                    "recogida", "Prefiere recoger sus compras en línea en la tienda."
            )
    );

    private final String codigo;
    private final String fuentePolitica;
    private final String descripcion;
    private final Map<String, String> opciones;

    ClaveMemoria(String codigo, String fuentePolitica, String descripcion, Map<String, String> opciones) {
        this.codigo = codigo;
        this.fuentePolitica = fuentePolitica;
        this.descripcion = descripcion;
        this.opciones = opciones;
    }

    private static Map<String, String> opcionesEnOrden(
            String opcion1, String frase1,
            String opcion2, String frase2
    ) {
        Map<String, String> mapa = new LinkedHashMap<>();
        mapa.put(opcion1, frase1);
        mapa.put(opcion2, frase2);
        return Collections.unmodifiableMap(mapa);
    }

    /** Valor exacto que se guarda en {@code metadata.key}. */
    public String codigo() {
        return codigo;
    }

    /** Sección de política que permite elegir esta preferencia, por ejemplo {@code POL-DEVO-002#4}. */
    public String fuentePolitica() {
        return fuentePolitica;
    }

    /** Identificador de la política sin la sección, por ejemplo {@code POL-DEVO-002}. */
    public String idPolitica() {
        return fuentePolitica.substring(0, fuentePolitica.indexOf('#'));
    }

    public String descripcion() {
        return Mensajes.etiqueta(descripcion, "memoria.devolucion", "memoria.entrega");
    }

    /** Mapa cerrado e inmutable {@code opcion -> frase fija} de esta clave. */
    public Map<String, String> opciones() {
        return opciones;
    }

    /** Devuelve la frase fija de una opción permitida para esta clave, o vacío si no existe. */
    public Optional<String> fraseDeOpcion(@Nullable String opcion) {
        if (opcion == null || opcion.isBlank()) {
            return Optional.empty();
        }
        String limpia = opcion.trim().toLowerCase(Locale.ROOT);
        return Optional.ofNullable(opciones.get(limpia)).map(frase -> fraseVisible(frase));
    }

    /** Comprueba si el texto coincide exactamente con alguna de las frases fijas de esta clave. */
    public boolean admiteFrase(@Nullable String contenido) {
        return contenido != null && opciones.keySet().stream()
                .anyMatch(opcion -> Mensajes.esEtiqueta(contenido, "agente.preferencia." + opcion));
    }

    /** Solo traduce opciones cerradas ya validadas. Los resúmenes libres se conservan íntegros. */
    public String fraseVisible(String contenido) {
        for (String opcion : opciones.keySet()) {
            String clave = "agente.preferencia." + opcion;
            if (Mensajes.esEtiqueta(contenido, clave)) return Mensajes.texto(clave);
        }
        return contenido;
    }

    /** Busca una clave por su código, sin distinguir mayúsculas ni espacios en los extremos. */
    public static Optional<ClaveMemoria> desdeCodigo(@Nullable String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return Optional.empty();
        }
        String limpio = codigo.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(clave -> clave.codigo.equals(limpio)).findFirst();
    }
}
