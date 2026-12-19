package cloud.bigfito.rag.model.conversacion.rastro;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * Contrato de vista del rastro de un turno (RF-10). La ola 3 lo llenará con el evento real.
 *
 * @param turnId               identificador del turno
 * @param pasos                pasos en orden, con hora y estado
 * @param fuentesConsultadas   fuentes recuperadas, se hayan citado o no
 * @param fuentesCitadas       fuentes que aparecen en la respuesta
 * @param memoriasUsadas       identificadores de memoria, ya ofuscados
 * @param escalamiento         nulo si no hubo decisión de escalamiento
 * @param duracion             tiempo del turno
 * @param error                mensaje de error del turno, o nulo
 */
public record VistaRastro(
        String turnId,
        List<VistaPaso> pasos,
        List<VistaFuenteRastro> fuentesConsultadas,
        List<VistaFuenteRastro> fuentesCitadas,
        List<String> memoriasUsadas,
        VistaEscalamiento escalamiento,
        Duration duracion,
        String error
) {

    public VistaRastro {
        pasos = pasos == null ? List.of() : List.copyOf(pasos);
        fuentesConsultadas = fuentesConsultadas == null ? List.of() : List.copyOf(fuentesConsultadas);
        fuentesCitadas = fuentesCitadas == null ? List.of() : List.copyOf(fuentesCitadas);
        memoriasUsadas = memoriasUsadas == null
                ? List.of()
                : memoriasUsadas.stream().map(OfuscadorRastro::limpiar).toList();
        error = OfuscadorRastro.limpiar(error);
    }

    public String textoDuracion() {
        if (duracion == null) {
            return "";
        }
        long milis = duracion.toMillis();
        if (milis < 1000) {
            return milis + " ms";
        }
        return String.format(Locale.of("es", "MX"), "%.1f s", milis / 1000.0);
    }
}
