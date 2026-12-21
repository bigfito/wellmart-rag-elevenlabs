package cloud.bigfito.rag.service.voz;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import cloud.bigfito.rag.service.voz.ElevenLabsApiClient.Alineacion;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient.TtsConAlineacionRespuesta;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.MappingIterator;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

/** Lee objetos JSON consecutivos o separados por saltos de línea, sin cargar todo el NDJSON. */
final class LectorTts {
    private static final ObjectReader LECTOR = JsonMapper.builder().build().readerFor(Fragmento.class);

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Fragmento(@JsonProperty("audio_base64") String audio,
                             @JsonProperty("alignment") Marcas marcas) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Marcas(@JsonProperty("characters") List<String> caracteres,
                          @JsonProperty("character_start_times_seconds") List<Double> inicios,
                          @JsonProperty("character_end_times_seconds") List<Double> fines) {}

    private final ByteArrayOutputStream audio = new ByteArrayOutputStream();
    private final List<String> caracteres = new ArrayList<>();
    private final List<Double> inicios = new ArrayList<>();
    private final List<Double> fines = new ArrayList<>();

    static TtsConAlineacionRespuesta leer(InputStream entrada) {
        var resultado = new LectorTts();
        try (MappingIterator<Fragmento> fragmentos = LECTOR.readValues(entrada)) {
            while (fragmentos.hasNextValue()) {
                resultado.agregar(fragmentos.nextValue());
            }
        }
        if (resultado.audio.size() == 0 || resultado.caracteres.isEmpty()) {
            throw new IllegalArgumentException("Síntesis vacía");
        }
        return new TtsConAlineacionRespuesta(Base64.getEncoder().encodeToString(resultado.audio.toByteArray()),
                new Alineacion(resultado.caracteres, resultado.inicios, resultado.fines));
    }

    private void agregar(Fragmento fragmento) {
        if (fragmento == null) {
            throw new IllegalArgumentException("Fragmento incompleto");
        }
        // El cierre puede traer solo audio, solo marcas o ninguno. Se valida el conjunto en leer().
        if (fragmento.audio() != null && !fragmento.audio().isEmpty()) {
            audio.writeBytes(Base64.getDecoder().decode(fragmento.audio()));
        }
        Marcas marcas = fragmento.marcas();
        if (marcas == null) {
            return;
        }
        if (marcas.caracteres() == null || marcas.inicios() == null || marcas.fines() == null
                || marcas.caracteres().size() != marcas.inicios().size()
                || marcas.caracteres().size() != marcas.fines().size()) {
            throw new IllegalArgumentException("Longitudes de alineación incompatibles");
        }

        double finAnterior = fines.isEmpty() ? 0 : fines.getLast();
        double ajuste = 0;
        for (int i = 0; i < marcas.caracteres().size(); i++) {
            String caracter = marcas.caracteres().get(i);
            Double inicio = marcas.inicios().get(i);
            Double fin = marcas.fines().get(i);
            if (caracter == null || caracter.isEmpty() || inicio == null || fin == null || inicio < 0 || fin < inicio
                    || !Double.isFinite(inicio) || !Double.isFinite(fin)) {
                throw new IllegalArgumentException("Intervalo de carácter inválido");
            }
            // Algunos flujos reinician el reloj por fragmento y otros ya traen tiempos absolutos.
            if (i == 0 && inicio < finAnterior) {
                ajuste = finAnterior;
            }
            if (inicio + ajuste < finAnterior || !Double.isFinite(fin + ajuste)) {
                throw new IllegalArgumentException("Alineación fuera de orden");
            }
            caracteres.add(caracter);
            inicios.add(inicio + ajuste);
            finAnterior = fin + ajuste;
            fines.add(finAnterior);
        }
    }
}
