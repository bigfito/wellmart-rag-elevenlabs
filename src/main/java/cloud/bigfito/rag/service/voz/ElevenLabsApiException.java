package cloud.bigfito.rag.service.voz;

/** Error seguro para el llamador. El estado es cero cuando no se recibió respuesta HTTP. */
public final class ElevenLabsApiException extends RuntimeException {
    public enum Categoria {
        NO_AUTORIZADO, PROHIBIDO, LIMITE_EXCEDIDO, SERVIDOR, HTTP, TIEMPO_AGOTADO, RED, RESPUESTA_INVALIDA
    }

    private final int statusCode;
    private final Categoria categoria;

    ElevenLabsApiException(int statusCode, Categoria categoria) {
        super("ElevenLabs: " + categoria + " (HTTP " + statusCode + ")");
        this.statusCode = statusCode;
        this.categoria = categoria;
    }

    static ElevenLabsApiException deEstado(int estado) {
        return new ElevenLabsApiException(estado, switch (estado) {
            case 401 -> Categoria.NO_AUTORIZADO;
            case 403 -> Categoria.PROHIBIDO;
            case 429 -> Categoria.LIMITE_EXCEDIDO;
            default -> estado >= 500 && estado < 600 ? Categoria.SERVIDOR : Categoria.HTTP;
        });
    }

    public int statusCode() {
        return statusCode;
    }

    public Categoria categoria() {
        return categoria;
    }
}
