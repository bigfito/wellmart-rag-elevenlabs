package cloud.bigfito.rag.service.voz;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import cloud.bigfito.rag.service.voz.ElevenLabsApiClient.Alineacion;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Conserva las citas del turno aunque el diccionario cambie el texto pronunciado. */
@Component
public class AlineadorAudioEvidencia {

    public record FraseParaVoz(int indice, String seccion, String texto, @Nullable String claveCita,
                               boolean esProducto) {
        private FraseAlineada conTiempos(long inicioMs, long finMs) {
            return new FraseAlineada(indice, seccion, texto, claveCita, esProducto, inicioMs, finMs);
        }
    }

    public record FraseAlineada(int indice, String seccion, String texto, @Nullable String claveCita,
                                boolean esProducto, long inicioMs, long finMs) {}

    public record ResultadoAlineacion(long duracionTotalMs, List<FraseAlineada> frases) {
        public ResultadoAlineacion {
            frases = List.copyOf(frases);
        }
    }

    public ResultadoAlineacion alinear(List<FraseParaVoz> frases, Alineacion marcas) {
        int cantidad = marcas.caracteres().size();
        if (cantidad != marcas.iniciosSegundos().size() || cantidad != marcas.finesSegundos().size()) {
            throw new IllegalArgumentException("Longitudes de alineación incompatibles");
        }
        long duracion = cantidad == 0 ? 0 : milisegundos(marcas.finesSegundos().getLast());
        String audio = String.join("", marcas.caracteres());
        int[] indices = indicesDeMarca(audio, marcas.caracteres());
        var resultado = new ArrayList<FraseAlineada>(frases.size());
        int cursor = 0;
        long finAnterior = 0;
        for (int i = 0; i < frases.size(); i++) {
            FraseParaVoz frase = frases.get(i);
            Ancla ancla = buscar(audio, cursor, frase.texto().strip());
            if (ancla == null) {
                // Esperamos la siguiente coincidencia para conocer el intervalo disponible.
                continue;
            }
            long inicio = Math.clamp(milisegundos(marcas.iniciosSegundos().get(indices[ancla.inicio()])),
                    finAnterior, duracion);
            long fin = Math.clamp(milisegundos(marcas.finesSegundos().get(indices[ancla.finExclusivo() - 1])),
                    inicio, duracion);
            distribuir(frases.subList(resultado.size(), i), finAnterior, inicio, resultado);
            resultado.add(frase.conTiempos(inicio, fin));
            finAnterior = fin;
            cursor = ancla.finExclusivo();
        }
        distribuir(frases.subList(resultado.size(), frases.size()), finAnterior, duracion, resultado);
        return new ResultadoAlineacion(duracion, resultado);
    }

    private static long milisegundos(double segundos) {
        return Double.isFinite(segundos) ? Math.max(0, Math.round(segundos * 1000.0)) : 0;
    }

    // Los índices de String son unidades UTF-16. Un carácter del proveedor puede ocupar varias.
    private static int[] indicesDeMarca(String audio, List<String> caracteres) {
        int[] indices = new int[audio.length()];
        int posicion = 0;
        for (int i = 0; i < caracteres.size(); i++) {
            int siguiente = posicion + caracteres.get(i).length();
            Arrays.fill(indices, posicion, siguiente, i);
            posicion = siguiente;
        }
        return indices;
    }

    private record Ancla(int inicio, int finExclusivo) {}

    private static @Nullable Ancla buscar(String audio, int desde, String frase) {
        if (frase.isEmpty()) {
            return null;
        }
        for (int i = desde; i < audio.length(); i++) {
            if (i > desde && esAlfanumerico(audio, i - 1) && esAlfanumerico(audio, i)) {
                continue;
            }
            int fin = audio.startsWith(frase, i) ? i + frase.length() : finNormalizado(audio, i, frase);
            if (fin > i && !(esAlfanumerico(audio, fin - 1) && esAlfanumerico(audio, fin))) {
                return new Ancla(i, fin);
            }
        }
        return null;
    }

    // Compara la frase completa sin distinguir mayúsculas, espacios ni puntuación intermedia.
    // Un prefijo común por sí solo podría adjudicar a otra cita parte de una expansión PLS.
    private static int finNormalizado(String audio, int posicion, String frase) {
        if (!esAlfanumerico(audio, posicion) && audio.charAt(posicion) != frase.charAt(0)) {
            return -1;
        }
        for (int i = 0; i < frase.length(); i++) {
            if (!esAlfanumerico(frase, i)) {
                if (posicion < audio.length() && audio.charAt(posicion) == frase.charAt(i)) {
                    posicion++;
                }
                continue;
            }
            while (posicion < audio.length() && !esAlfanumerico(audio, posicion)) {
                posicion++;
            }
            if (posicion == audio.length()
                    || Character.toLowerCase(audio.charAt(posicion)) != Character.toLowerCase(frase.charAt(i))) {
                return -1;
            }
            posicion++;
        }
        return posicion;
    }

    private static boolean esAlfanumerico(String texto, int i) {
        return i < texto.length() && Character.isLetterOrDigit(texto.charAt(i));
    }

    private static void distribuir(List<FraseParaVoz> pendientes, long inicio, long fin,
                                    List<FraseAlineada> resultado) {
        if (pendientes.isEmpty()) {
            return;
        }
        long total = pendientes.stream().mapToLong(f -> f.texto().length()).sum();
        long acumulado = 0;
        long anterior = inicio;
        for (FraseParaVoz frase : pendientes) {
            acumulado += frase.texto().length();
            // Redondear el acumulado evita perder milisegundos al repartir varias frases.
            long limite = acumulado == total ? fin : inicio + Math.round((double) (fin - inicio) * acumulado / total);
            resultado.add(frase.conTiempos(anterior, limite));
            anterior = limite;
        }
    }
}
