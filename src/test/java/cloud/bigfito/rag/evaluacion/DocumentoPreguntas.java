package cloud.bigfito.rag.evaluacion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/** Las dos ediciones públicas de RF-41 comparten los datos del banco de evaluación. */
public final class DocumentoPreguntas {
    private static final String CABECERA_EN = """
            # Copilot test questions — RF-41

            [Español (México)](preguntas-de-prueba.md) · **English (US)**

            This document is generated from `src/test/resources/evaluacion/preguntas.json`. Do not edit it separately.
            All dependencies are included. Q22 and Q23 also check the reason for escalation.
            A run with skipped cases or unjudged answers is always reported as **incomplete** and can never pass.

            | ID | Group | Question | Expected sources | Dependency |
            |---|---|---|---|---|
            """;
    private static final String CABECERA_ES = """
            # Preguntas de prueba del copiloto — RF-41

            **Español (México)** · [English (US)](preguntas-de-prueba.en.md)

            Este documento se genera a partir de `src/test/resources/evaluacion/preguntas.json`; no se edita por separado.
            Se incluyen todas las dependencias. En Q22 y Q23 también se verifica el motivo de escalamiento.
            Si hay omisiones o respuestas sin evaluar, la ejecución se reporta como **incompleta** y nunca se aprueba.

            | ID | Grupo | Pregunta | Fuentes esperadas | Dependencia |
            |---|---|---|---|---|
            """;

    private DocumentoPreguntas() {
    }

    public static void main(String[] args) throws IOException {
        var conjunto = ConjuntoPreguntas.cargar();
        String espanol = generar(conjunto);
        String ingles = generarEnUs(conjunto);
        Files.writeString(Path.of("docs", "preguntas-de-prueba.md"), espanol);
        Files.writeString(Path.of("docs", "preguntas-de-prueba.en.md"), ingles);
    }

    /** Edición predeterminada en español de México con los textos originales del banco. */
    public static String generar(ConjuntoPreguntas conjunto) {
        return generar(conjunto, null);
    }

    /** Edición alternativa en inglés de Estados Unidos. */
    public static String generarEnUs(ConjuntoPreguntas conjunto) {
        return generar(conjunto, TraduccionPreguntas.cargar(conjunto));
    }

    private static String generar(ConjuntoPreguntas conjunto, TraduccionPreguntas traduccion) {
        boolean ingles = traduccion != null;
        var tabla = new StringBuilder(ingles ? CABECERA_EN : CABECERA_ES);
        var detalle = new StringBuilder(ingles ? "\n## Question details\n" : "\n## Detalle de las preguntas\n");
        for (var p : conjunto.preguntas()) {
            var t = ingles ? traduccion.preguntas().get(p.id()) : null;
            String grupo = ingles ? traduccion.grupos().get(p.grupo()) : p.grupo();
            String pregunta = ingles ? t.texto() : p.texto();
            String fuentes = unirGrupos(p.fuentesEsperadas(), ingles);
            String dependencias = unir(p.dependencias(), ingles);
            tabla.append("| ").append(p.id())
                    .append(" | ").append(celda(grupo))
                    .append(" | ").append(celda(pregunta))
                    .append(" | ").append(celda(fuentes))
                    .append(" | ").append(celda(dependencias)).append(" |\n");

            detalle.append("\n### ").append(p.id()).append(" — ").append(grupo).append("\n\n");
            campo(detalle, ingles ? "Question" : "Pregunta", pregunta);
            String sinCliente = ingles ? "Not applicable" : "No aplica";
            campo(detalle, ingles ? "Customer" : "Cliente", p.clienteId() == null ? sinCliente : p.clienteId().toString());
            campo(detalle, ingles ? "Expected answer" : "Respuesta esperada",
                    ingles ? t.respuestaEsperada() : p.respuestaEsperada());
            campo(detalle, ingles ? "Required citations" : "Fuentes que debe citar", fuentes);
            campo(detalle, ingles ? "Prohibited citations" : "Fuentes que no debe citar",
                    unir(p.fuentesNoPermitidas(), ingles));
            campo(detalle, ingles ? "Expected tools" : "Herramientas esperadas", unir(p.herramientasEsperadas(), ingles));
            campo(detalle, ingles ? "Must abstain" : "Debe abstenerse", p.debeAbstenerse() ? (ingles ? "Yes" : "Sí") : "No");
            campo(detalle, ingles ? "Dependencies" : "Dependencias", dependencias);
            if (p.motivoEscalamiento() != null) {
                campo(detalle, ingles ? "Reason for escalation" : "Motivo de escalamiento", p.motivoEscalamiento());
            }
            if (!p.turnosPrevios().isEmpty()) {
                detalle.append(ingles ? "- **Previous turns:**\n" : "- **Turnos previos:**\n");
                for (int i = 0; i < p.turnosPrevios().size(); i++) {
                    var turno = p.turnosPrevios().get(i);
                    detalle.append("  - ").append(ingles ? rolEnIngles(turno.rol()) : turno.rol()).append(": ")
                            .append(ingles ? t.turnosPrevios().get(i) : turno.texto()).append('\n');
                }
            }
            if (!p.memorias().isEmpty()) {
                detalle.append(ingles ? "- **Test memory entries:**\n" : "- **Memorias de prueba:**\n");
                for (var memoria : p.memorias()) {
                    detalle.append("  - `").append(memoria.id()).append("` (").append(memoria.tipo()).append("): ")
                            .append(ingles ? t.memorias().get(memoria.id()) : memoria.contenido()).append('\n');
                }
            }
        }
        return tabla.append(detalle).toString();
    }

    private static String rolEnIngles(String rol) {
        return switch (rol) {
            case "usuario" -> "user";
            case "asistente" -> "assistant";
            default -> throw new IllegalArgumentException("Rol sin traducir " + rol);
        };
    }

    private static void campo(StringBuilder md, String nombre, String valor) {
        md.append("- **").append(nombre).append(":** ").append(valor).append('\n');
    }

    private static String unirGrupos(List<List<String>> grupos, boolean ingles) {
        if (grupos.isEmpty()) return ingles ? "None" : "Ninguna";
        return grupos.stream().map(grupo -> "(" + String.join(ingles ? " or " : " o ", grupo) + ")")
                .collect(Collectors.joining(ingles ? " and " : " y "));
    }

    private static String unir(List<String> valores, boolean ingles) {
        if (valores.isEmpty()) return ingles ? "None" : "Ninguna";
        return String.join(", ", valores);
    }

    private static String celda(String texto) {
        return texto.replace("|", "\\|").replace('\n', ' ');
    }
}
