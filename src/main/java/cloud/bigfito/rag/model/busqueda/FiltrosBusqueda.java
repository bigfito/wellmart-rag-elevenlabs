package cloud.bigfito.rag.model.busqueda;

import java.util.Set;

/**
 * Filtros opcionales de negocio para búsquedas sobre {@code faq} y {@code policy}.
 * No expone el estado documental: la vigencia se impone siempre en el código (RF-43).
 */
public record FiltrosBusqueda(
        String category,
        String productName,
        String productCategory,
        String channel,
        String purchaseOrigin
) {

    public static final FiltrosBusqueda VACIO = new FiltrosBusqueda(null, null, null, null, null);

    public static final Set<String> CATEGORIAS_FAQ = Set.of(
            "product", "purchase", "returns", "discounts", "loyalty"
    );

    public static final Set<String> CATEGORIAS_POLICY = Set.of(
            "returns", "shipping", "orders", "payments", "gift_cards", "discounts", "loyalty",
            "product_ingredients", "product_safety", "product_availability", "customer_care",
            "privacy", "security", "terms", "accessibility"
    );

    public static final Set<String> CANALES_VALIDOS = Set.of("online", "store", "all");

    public static final Set<String> ORIGENES_COMPRA_VALIDOS = Set.of("online", "store", "authorized_seller");

    public FiltrosBusqueda {
        category = normalizarOpcional(category);
        productName = normalizarOpcional(productName);
        productCategory = normalizarOpcional(productCategory);
        channel = normalizarOpcional(channel);
        purchaseOrigin = normalizarOpcional(purchaseOrigin);

        if (category != null && !CATEGORIAS_FAQ.contains(category) && !CATEGORIAS_POLICY.contains(category)) {
            throw new IllegalArgumentException("Categoría fuera de la taxonomía permitida: " + category);
        }
        if (channel != null && !CANALES_VALIDOS.contains(channel)) {
            throw new IllegalArgumentException("Canal fuera de la lista permitida: " + channel);
        }
        if (purchaseOrigin != null && !ORIGENES_COMPRA_VALIDOS.contains(purchaseOrigin)) {
            throw new IllegalArgumentException("Origen de compra fuera de la lista permitida: " + purchaseOrigin);
        }
    }

    private static String normalizarOpcional(String valor) {
        if (valor == null) {
            return null;
        }
        String limpio = valor.trim();
        return limpio.isEmpty() ? null : limpio;
    }
}
