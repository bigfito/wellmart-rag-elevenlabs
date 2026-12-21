package cloud.bigfito.rag.service.voz;

import java.util.List;

/** Operaciones de voz del servidor. Las credenciales de integración nunca forman parte de los DTO. */
public interface ElevenLabsApiClient {

    /** Solicita acceso temporal a una conversación del agente. */
    SignedUrlRespuesta obtenerSignedUrl(String agentId);

    /** Obtiene un token efímero para el servicio indicado. */
    SingleUseTokenRespuesta crearSingleUseToken(String tipoToken);

    /** Reúne en orden los fragmentos de audio y sus marcas de tiempo. */
    TtsConAlineacionRespuesta sintetizarConTimestamps(TtsSolicitud solicitud);

    record SignedUrlRespuesta(String signedUrl) {
        @Override
        public String toString() {
            return "SignedUrlRespuesta[***]";
        }
    }

    record SingleUseTokenRespuesta(String token) {
        @Override
        public String toString() {
            return "SingleUseTokenRespuesta[***]";
        }
    }

    /** El diccionario se aplica solo si se proporcionan sus dos identificadores. */
    record TtsSolicitud(String voiceId, String texto, String modelo, String codigoIdioma, String formatoSalida,
                        String pronunciationDictionaryId, String pronunciationDictionaryVersion) {}

    record TtsConAlineacionRespuesta(String audioBase64, Alineacion alineacion) {}

    /** Un intervalo en segundos por carácter, relativo al inicio del audio completo. */
    record Alineacion(List<String> caracteres, List<Double> iniciosSegundos, List<Double> finesSegundos) {
        public Alineacion {
            caracteres = List.copyOf(caracteres);
            iniciosSegundos = List.copyOf(iniciosSegundos);
            finesSegundos = List.copyOf(finesSegundos);
        }
    }
}
