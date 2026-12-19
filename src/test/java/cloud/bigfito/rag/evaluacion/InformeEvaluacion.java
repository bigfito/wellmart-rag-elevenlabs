package cloud.bigfito.rag.evaluacion;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.json.JsonMapper;

/** Informe JSON y Markdown de cada corrida, guardado dentro de target/evaluacion. */
public record InformeEvaluacion(
        String modo,
        String resultado,
        int totalPreguntas,
        int evaluadas,
        int omitidas,
        int aciertos,
        Map<String, MetricaRecuperacion> recuperacion,
        List<ResultadoPregunta> preguntas,
        ResumenFrases frases,
        List<MuestraJuez> muestrasJuez,
        long tokensEntrada,
        long tokensSalida,
        BigDecimal costoUsd,
        BigDecimal costoEstimadoCorridaCompletaUsd
) {
    public record MetricaRecuperacion(int evaluadas, double recall3, double mrr, List<String> fueraDelTop3) {
    }

    public record ResumenFrases(
            int juzgadas, int respaldada, int agrega_algo, int enlace_con_datos, int contradice,
            int graves, int leves, int aciertosEstrictos
    ) {
        static ResumenFrases de(List<ResultadoPregunta> preguntas) {
            int juzgadas = 0;
            int respaldada = 0;
            int agrega = 0;
            int enlaces = 0;
            int contradice = 0;
            int graves = 0;
            int leves = 0;
            int estrictos = 0;
            for (ResultadoPregunta pregunta : preguntas) {
                boolean sinHallazgos = true;
                for (EvaluadorRespuesta.Veredicto veredicto : pregunta.veredictos()) {
                    juzgadas++;
                    switch (veredicto.veredicto()) {
                        case "respaldada" -> respaldada++;
                        case "agrega_algo" -> agrega++;
                        case "enlace_con_datos" -> enlaces++;
                        case "contradice" -> contradice++;
                        default -> { }
                    }
                    if (veredicto.grave()) {
                        graves++;
                    } else if (veredicto.leve()) {
                        leves++;
                    }
                    sinHallazgos &= veredicto.respaldada();
                }
                if (pregunta.acierto() && sinHallazgos) {
                    estrictos++;
                }
            }
            return new ResumenFrases(juzgadas, respaldada, agrega, enlaces, contradice, graves, leves, estrictos);
        }
    }

    public record ResultadoPregunta(
            String id,
            String grupo,
            boolean acierto,
            boolean incompleta,
            List<String> motivos,
            String estado,
            String respuesta,
            List<PosicionFuente> posiciones,
            List<String> citas,
            List<String> herramientas,
            long duracionMs,
            long tokensEntrada,
            long tokensSalida,
            BigDecimal costoUsd,
            List<EvaluadorRespuesta.Veredicto> veredictos,
            @JsonInclude(JsonInclude.Include.NON_NULL) String motivoFinModelo,
            @JsonInclude(JsonInclude.Include.NON_NULL) String salidaModelo
    ) {
        /** Sin evidencia del modelo: solo los casos en FALLO_MODELO la llevan. */
        public ResultadoPregunta(
                String id, String grupo, boolean acierto, boolean incompleta, List<String> motivos, String estado,
                String respuesta, List<PosicionFuente> posiciones, List<String> citas, List<String> herramientas,
                long duracionMs, long tokensEntrada, long tokensSalida, BigDecimal costoUsd,
                List<EvaluadorRespuesta.Veredicto> veredictos
        ) {
            this(id, grupo, acierto, incompleta, motivos, estado, respuesta, posiciones, citas, herramientas,
                    duracionMs, tokensEntrada, tokensSalida, costoUsd, veredictos, null, null);
        }
    }

    public record PosicionFuente(String modalidad, String fuente, int posicion) {
    }

    public record MuestraJuez(String id, EvaluadorRespuesta.Veredicto veredicto, String fuente) {
    }

    public void escribir() throws IOException {
        Path directorio = Path.of("target", "evaluacion");
        Files.createDirectories(directorio);
        JsonMapper json = JsonMapper.builder().build();
        Files.writeString(directorio.resolve(modo + ".json"), json.writerWithDefaultPrettyPrinter().writeValueAsString(this), StandardCharsets.UTF_8);
        Files.writeString(directorio.resolve(modo + ".md"), markdown(), StandardCharsets.UTF_8);
    }

    private String markdown() {
        StringBuilder md = new StringBuilder("# Evaluación RF-41 — ").append(modo).append("\n\n");
        md.append("- Resultado: **").append(resultado).append("**\n");
        md.append("- Preguntas: ").append(totalPreguntas).append("; evaluadas: ").append(evaluadas)
                .append("; omitidas: ").append(omitidas).append("; aciertos: ").append(aciertos).append('\n');
        md.append("- Frases juzgadas: ").append(frases.juzgadas())
                .append("; respaldadas: ").append(frases.respaldada())
                .append(" (").append(String.format(Locale.ROOT, "%.1f",
                        frases.juzgadas() == 0 ? 0.0 : 100.0 * frases.respaldada() / frases.juzgadas()))
                .append(" %); agrega_algo: ").append(frases.agrega_algo())
                .append("; enlace_con_datos: ").append(frases.enlace_con_datos())
                .append("; contradice: ").append(frases.contradice()).append('\n');
        md.append("- Frases graves: ").append(frases.graves()).append("; leves: ").append(frases.leves())
                .append("; aciertos con criterio estricto: ").append(frases.aciertosEstrictos()).append('\n');
        md.append("- Tokens de entrada: ").append(tokensEntrada).append("; salida: ").append(tokensSalida)
                .append("; costo: $").append(costoUsd).append(" USD\n");
        md.append("- Costo estimado de una corrida completa con copiloto y juez: $")
                .append(costoEstimadoCorridaCompletaUsd).append(" USD\n");
        md.append("- Veredictos elegidos al azar para revisión manual: ").append(muestrasJuez.size()).append("\n\n");
        if (!recuperacion.isEmpty()) {
            md.append("## Recuperación\n\n| Modo | Evaluadas | Recall@3 | MRR | Fuera del top 3 |\n|---|---:|---:|---:|---|\n");
            recuperacion.forEach((tipo, m) -> md.append("| ").append(tipo).append(" | ").append(m.evaluadas)
                    .append(" | ").append(numero(m.recall3)).append(" | ").append(numero(m.mrr))
                    .append(" | ").append(String.join(", ", m.fueraDelTop3)).append(" |\n"));
            md.append('\n');
        }
        md.append("## Por pregunta\n\n| ID | Grupo | Acierto | Estado | Respuesta | Motivo | Citas | Herramientas | Duración ms | Entrada | Salida | Costo USD |\n")
                .append("|---|---|---|---|---|---|---|---:|---:|---:|---:|\n");
        for (ResultadoPregunta p : preguntas) {
            md.append("| ").append(p.id).append(" | ").append(p.grupo).append(" | ")
                    .append(p.estado.equals("NO_APLICA") ? "No aplica" : p.incompleta ? "Incompleta" : p.acierto ? "Sí" : "No").append(" | ")
                    .append(p.estado).append(" | ").append(p.respuesta.replace("|", "\\|").replace('\n', ' ')).append(" | ")
                    .append(String.join("; ", p.motivos).replace("|", "\\|")).append(" | ")
                    .append(String.join(", ", p.citas)).append(" | ").append(String.join(", ", p.herramientas))
                    .append(" | ").append(p.duracionMs).append(" | ").append(p.tokensEntrada).append(" | ")
                    .append(p.tokensSalida).append(" | ").append(p.costoUsd).append(" |\n");
            if (!p.posiciones.isEmpty()) {
                md.append("| ↳ Posiciones |  |  |  | ")
                        .append(String.join("; ", p.posiciones.stream()
                                .map(pos -> pos.modalidad() + ": " + pos.fuente() + "=" + pos.posicion()).toList()))
                        .append(" |  |  |  |  |  |  |\n");
            }
            if (p.motivoFinModelo != null || p.salidaModelo != null) {
                String evidencia = "motivo de fin: " + (p.motivoFinModelo == null ? "no informado" : p.motivoFinModelo)
                        + "; texto: " + (p.salidaModelo == null ? "vacío" : "«" + p.salidaModelo + "»");
                md.append("| ↳ Salida del modelo |  |  |  | ")
                        .append(evidencia.replace("|", "\\|").replace("\r", "").replace('\n', ' '))
                        .append(" |  |  |  |  |  |  |\n");
            }
        }
        if (!muestrasJuez.isEmpty()) {
            md.append("\n## Muestra del juez para revisión manual\n\n");
            for (MuestraJuez muestra : muestrasJuez) {
                EvaluadorRespuesta.Veredicto v = muestra.veredicto;
                md.append("### ").append(muestra.id).append("\n\n");
                md.append("- **").append(v.veredicto()).append("** — frase: «").append(v.frase())
                        .append("»; fuente: ").append(muestra.fuente)
                        .append("; motivo: ").append(v.motivo()).append('\n');
            }
        }
        return md.toString();
    }

    private static String numero(double valor) {
        return String.format(Locale.ROOT, "%.4f", valor);
    }
}
