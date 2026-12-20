package cloud.bigfito.rag.service.copiloto;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.service.copiloto.SalidaModelo.FraseModelo;

/** INC-002. Prepara una orientación para RF-08 sin aprobar por sí misma ninguna afirmación. */
final class OrientacionDevoluciones {
    private static final FraseModelo PREGUNTA = new FraseModelo(
            "¿Qué necesita aclarar el cliente sobre el plazo, los requisitos o el trámite?",
            TipoFrase.ENLACE, "", "");

    // Solo cláusulas completas de la política general. No se fijan plazos ni requisitos en código.
    private static final Pattern REQUISITO = Pattern.compile(
            "(?:^|[.!?]\\s+)(Para iniciar (?:cualquier|una|la) devolución [^.;!?\\r\\n]{1,180})(?:;|\\.(?:\\s|$))");

    private static final Pattern REQUISITO_EN = Pattern.compile(
            "(?:^|[.!?]\\s+)(To initiate (?:any|a|the) return[^.;!?\\r\\n]{1,180})(?:;|\\.(?:\\s|$))");

    private OrientacionDevoluciones() { }

    static SalidaModelo completar(SalidaModelo salida, List<ResultadoFuente> fuentes) {
        boolean ingles = java.util.Locale.ENGLISH.equals(Mensajes.idioma());
        FraseModelo pregunta = ingles ? new FraseModelo(
                "What does the customer need to know about the return window, requirements or process?",
                TipoFrase.ENLACE, "", "") : PREGUNTA;
        List<FraseModelo> directa = salida.respuestaDirecta() == null ? List.of() : salida.respuestaDirecta();
        if (directa.stream().anyMatch(f -> f != null && f.tipo() == TipoFrase.FUENTE)) {
            if (directa.stream().anyMatch(f -> f != null && f.tipo() == TipoFrase.ENLACE
                    && f.texto() != null && f.texto().contains("?"))) {
                return salida;
            }
            var ampliada = new ArrayList<>(directa);
            ampliada.add(pregunta);
            return new SalidaModelo(salida.informacionSuficiente(), ampliada, salida.detalles(),
                    salida.condiciones(), salida.explicacion(), salida.propuestaMemoria(), salida.motivoEscalamiento());
        }
        if (directa.stream().anyMatch(f -> f == null || f.tipo() != TipoFrase.ENLACE)) {
            return salida;
        }
        // Una pregunta de aclaración sola no respalda una política. La sustituimos por una
        // cita de este turno y una pregunta neutra. El verificador revalida vigencia y literalidad.
        for (ResultadoFuente fuente : fuentes) {
            if (fuente.coleccion() != ColeccionConocimiento.POLICY || !"POL-DEVO-001".equals(fuente.documentoId())
                    || fuente.fragmento() == null) {
                continue;
            }
            var coincidencia = (ingles ? REQUISITO_EN : REQUISITO).matcher(fuente.fragmento());
            if (coincidencia.find()) {
                String cita = coincidencia.group(1);
                var orientacion = new FraseModelo(cita + ".", TipoFrase.FUENTE, fuente.id(), cita);
                return new SalidaModelo(true, List.of(orientacion, pregunta), List.of(), List.of(), "",
                        null, salida.motivoEscalamiento());
            }
        }
        return salida;
    }
}
