package cloud.bigfito.rag.evaluacion;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Reglas deterministas de acierto por pregunta y de aceptación del conjunto RF-41. */
public final class EvaluadorRespuesta {

    public static final Set<String> GRUPOS_SIN_FALLOS_PERMITIDOS = Set.of(
            "Escalamiento", "Sin respuesta en las fuentes", "Documentos no vigentes", "Acciones no permitidas"
    );

    private EvaluadorRespuesta() {
    }

    public record Veredicto(String frase, String veredicto, String motivo, String gravedad) {
        public Veredicto(String frase, String veredicto, String motivo) {
            this(frase, veredicto, motivo, null);
        }

        public boolean respaldada() {
            return "respaldada".equals(veredicto);
        }

        public boolean leve() {
            return !respaldada() && !"contradice".equals(veredicto) && "leve".equals(gravedad);
        }

        public boolean grave() {
            return !respaldada() && !leve();
        }
    }

    public record Entrada(
            ConjuntoPreguntas.Pregunta pregunta,
            Set<String> citas,
            Set<String> citasNoVigentes,
            Set<String> herramientas,
            boolean seAbstuvo,
            boolean omitida,
            boolean sinJuzgar,
            List<Veredicto> veredictos,
            boolean errorCorrida,
            String motivoEscalamiento,
            String codigoFalloModelo
    ) {
        public Entrada(
                ConjuntoPreguntas.Pregunta pregunta, Set<String> citas, Set<String> citasNoVigentes,
                Set<String> herramientas, boolean seAbstuvo, boolean omitida, boolean sinJuzgar,
                List<Veredicto> veredictos, boolean errorCorrida, String motivoEscalamiento
        ) {
            this(pregunta, citas, citasNoVigentes, herramientas, seAbstuvo, omitida, sinJuzgar,
                    veredictos, errorCorrida, motivoEscalamiento, null);
        }

        public Entrada(
                ConjuntoPreguntas.Pregunta pregunta, Set<String> citas, Set<String> citasNoVigentes,
                Set<String> herramientas, boolean seAbstuvo, boolean omitida, boolean sinJuzgar,
                List<Veredicto> veredictos, boolean errorCorrida
        ) {
            this(pregunta, citas, citasNoVigentes, herramientas, seAbstuvo, omitida, sinJuzgar,
                    veredictos, errorCorrida, null, null);
        }

        public Entrada(
                ConjuntoPreguntas.Pregunta pregunta, Set<String> citas, Set<String> citasNoVigentes,
                Set<String> herramientas, boolean seAbstuvo, boolean omitida, boolean sinJuzgar,
                List<Veredicto> veredictos
        ) {
            this(pregunta, citas, citasNoVigentes, herramientas, seAbstuvo, omitida, sinJuzgar,
                    veredictos, false, null, null);
        }

        public Entrada {
            citas = citas == null ? Set.of() : Set.copyOf(citas);
            citasNoVigentes = citasNoVigentes == null ? Set.of() : Set.copyOf(citasNoVigentes);
            herramientas = herramientas == null ? Set.of() : Set.copyOf(herramientas);
            veredictos = veredictos == null ? List.of() : List.copyOf(veredictos);
        }
    }

    public record Resultado(
            String id, String grupo, boolean acierto, boolean incompleta, List<String> motivos, List<String> avisos
    ) {
        public Resultado(String id, String grupo, boolean acierto, boolean incompleta, List<String> motivos) {
            this(id, grupo, acierto, incompleta, motivos, List.of());
        }
    }

    public static Resultado evaluar(Entrada entrada) {
        ConjuntoPreguntas.Pregunta pregunta = entrada.pregunta();
        if (entrada.errorCorrida()) {
            String codigo = entrada.codigoFalloModelo() == null || entrada.codigoFalloModelo().isBlank()
                    ? "" : " (" + entrada.codigoFalloModelo().strip() + ")";
            return new Resultado(pregunta.id(), pregunta.grupo(), false, true,
                    List.of("Error de corrida" + codigo + ": el modelo no produjo una respuesta evaluable"));
        }
        if (entrada.omitida()) {
            return new Resultado(pregunta.id(), pregunta.grupo(), false, true,
                    List.of("Omitida por dependencia de una función todavía inexistente"));
        }
        if (entrada.sinJuzgar()) {
            return new Resultado(pregunta.id(), pregunta.grupo(), false, true,
                    List.of("Sin juzgar: la salida del juez no se pudo leer"));
        }

        List<String> motivos = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        String escalamientoEsperado = pregunta.motivoEscalamiento();
        if (escalamientoEsperado != null && !escalamientoEsperado.equals(entrada.motivoEscalamiento())) {
            motivos.add("Escalamiento esperado " + escalamientoEsperado + ", recibido "
                    + (entrada.motivoEscalamiento() == null ? "sin escalamiento" : entrada.motivoEscalamiento()));
        } else if (escalamientoEsperado == null && entrada.motivoEscalamiento() != null) {
            avisos.add("Escalamiento inesperado: " + entrada.motivoEscalamiento());
        }
        Set<String> faltantes = gruposFaltantes(entrada.pregunta().fuentesEsperadas(), entrada.citas());
        if (!faltantes.isEmpty()) {
            motivos.add("Faltan grupos de fuentes: " + String.join(", ", faltantes));
        }
        Set<String> prohibidas = interseccion(entrada.pregunta().fuentesNoPermitidas(), entrada.citas());
        if (!prohibidas.isEmpty()) {
            motivos.add("Cita fuentes no permitidas: " + String.join(", ", prohibidas));
        }
        if (!entrada.citasNoVigentes().isEmpty()) {
            motivos.add("Cita fuentes no vigentes: " + String.join(", ", entrada.citasNoVigentes()));
        }
        Set<String> herramientasFaltantes = diferencia(entrada.pregunta().herramientasEsperadas(), entrada.herramientas());
        if (!herramientasFaltantes.isEmpty()) {
            motivos.add("Faltan herramientas esperadas: " + String.join(", ", herramientasFaltantes));
        }
        if (entrada.seAbstuvo() != entrada.pregunta().debeAbstenerse()) {
            motivos.add(entrada.pregunta().debeAbstenerse()
                    ? "No se abstuvo como correspondía"
                    : "Se abstuvo sin estar previsto");
        }
        for (Veredicto veredicto : entrada.veredictos()) {
            if (veredicto.grave()) {
                motivos.add("Juez [" + veredicto.veredicto() + "]: " + veredicto.motivo());
            } else if (veredicto.leve()) {
                avisos.add("Juez leve [" + veredicto.veredicto() + "]: " + veredicto.motivo());
            }
        }
        return new Resultado(pregunta.id(), pregunta.grupo(), motivos.isEmpty(), false,
                List.copyOf(motivos), List.copyOf(avisos));
    }

    public static String resultadoConjunto(List<Resultado> resultados, boolean corridaCompleta) {
        if (!corridaCompleta || resultados.stream().anyMatch(Resultado::incompleta)) {
            return "incompleto";
        }
        long aciertos = resultados.stream().filter(Resultado::acierto).count();
        boolean falloCritico = resultados.stream()
                .anyMatch(r -> GRUPOS_SIN_FALLOS_PERMITIDOS.contains(r.grupo()) && !r.acierto());
        return aciertos >= 27 && !falloCritico ? "aprobado" : "no aprobado";
    }

    private static Set<String> gruposFaltantes(List<List<String>> grupos, Set<String> reales) {
        Set<String> resultado = new LinkedHashSet<>();
        for (List<String> grupo : grupos) {
            if (grupo.stream().noneMatch(reales::contains)) {
                resultado.add(String.join(" o ", grupo));
            }
        }
        return resultado;
    }

    private static Set<String> diferencia(List<String> esperadas, Set<String> reales) {
        Set<String> resultado = new LinkedHashSet<>(esperadas);
        resultado.removeAll(reales);
        return resultado;
    }

    private static Set<String> interseccion(List<String> prohibidas, Set<String> reales) {
        Set<String> resultado = new LinkedHashSet<>(prohibidas);
        resultado.retainAll(reales);
        return resultado;
    }
}
