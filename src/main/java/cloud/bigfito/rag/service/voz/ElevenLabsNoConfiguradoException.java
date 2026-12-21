package cloud.bigfito.rag.service.voz;

/** La voz está desactivada o falta la credencial de salida. */
public final class ElevenLabsNoConfiguradoException extends RuntimeException {
    public ElevenLabsNoConfiguradoException() {
        super("La integración de voz no está habilitada o configurada.");
    }
}
