package cloud.bigfito.rag.config.voz;

import java.net.URI;
import java.time.Duration;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Configuración de voz. Las credenciales son opcionales e independientes por dirección. */
@Validated
@ConfigurationProperties(prefix = "wellmart.voz")
public record ElevenLabsProperties(
        @DefaultValue("true") boolean habilitado,
        @JsonIgnore @DefaultValue("") String apiKey,
        @JsonIgnore @DefaultValue("") String webhookSecret,
        @DefaultValue("https://api.elevenlabs.io") String baseUrl,
        @DefaultValue("") String agentId,
        @NotNull @DefaultValue("15s") Duration tiempoMaximo,
        @Valid @DefaultValue Tts tts,
        @Valid @DefaultValue Scribe scribe,
        @Valid @DefaultValue AgenteConversacional agenteConversacional
) {
    /** Un tiempo menor a un milisegundo se convertiría en una espera ilimitada. */
    @AssertTrue
    public boolean isTiempoMaximoValido() {
        return tiempoMaximo != null && tiempoMaximo.compareTo(Duration.ofMillis(1)) >= 0
                && tiempoMaximo.compareTo(Duration.ofMillis(Integer.MAX_VALUE)) <= 0;
    }

    /** Solo se permite HTTP sin cifrar para los servidores locales de pruebas. */
    @AssertTrue
    public boolean isBaseUrlValida() {
        if (baseUrl == null) {
            return false;
        }
        try {
            URI uri = URI.create(baseUrl);
            String host = uri.getHost();
            return host != null && uri.getRawUserInfo() == null && uri.getRawQuery() == null
                    && uri.getRawFragment() == null && ("https".equalsIgnoreCase(uri.getScheme())
                    || ("http".equalsIgnoreCase(uri.getScheme()) && ("127.0.0.1".equals(host)
                    || "localhost".equalsIgnoreCase(host) || "[::1]".equals(host))));
        } catch (IllegalArgumentException invalida) {
            return false;
        }
    }

    @Override
    public String toString() {
        return "ElevenLabsProperties[habilitado=" + habilitado + ", apiKey=***, webhookSecret=***]";
    }

    public record AgenteConversacional(@DefaultValue("false") boolean habilitado) {}

    /** Modelo, voces y diccionarios de síntesis por idioma. */
    public record Tts(
            @NotBlank @Pattern(regexp = "eleven_flash_v2_5|eleven_v4_turbo")
            @DefaultValue("eleven_flash_v2_5") String modelo,
            @DefaultValue("") String voiceIdEs,
            @DefaultValue("") String voiceIdEn,
            @NotBlank @DefaultValue("mp3_44100_128") String formatoSalida,
            @DefaultValue("") String pronunciationDictionaryIdEs,
            @DefaultValue("") String pronunciationDictionaryVersionEs,
            @DefaultValue("") String pronunciationDictionaryIdEn,
            @DefaultValue("") String pronunciationDictionaryVersionEn
    ) {}

    /** Parámetros de transcripción en tiempo real. */
    public record Scribe(
            @NotBlank @DefaultValue("scribe_v3_live") String modelo,
            @NotBlank @DefaultValue("manual") String estrategiaCierre
    ) {}
}
