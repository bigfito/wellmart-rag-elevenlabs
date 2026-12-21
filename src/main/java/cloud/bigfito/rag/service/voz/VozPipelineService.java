package cloud.bigfito.rag.service.voz;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.conversacion.VistaFrase;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.voz.AlineadorAudioEvidencia.FraseAlineada;
import cloud.bigfito.rag.service.voz.AlineadorAudioEvidencia.FraseParaVoz;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient.TtsSolicitud;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Emite acceso efímero a Scribe y sintetiza exclusivamente texto de turnos autorizados. */
@Service
public class VozPipelineService {
    private final ElevenLabsProperties voz;
    private final ElevenLabsApiClient cliente;
    private final KeytermsClienteService vocabulario;
    private final ConversacionMemoriaService memoria;
    private final ZoneId zonaHoraria;
    private final AlineadorAudioEvidencia alineador;

    public VozPipelineService(ElevenLabsProperties voz, ElevenLabsApiClient cliente, KeytermsClienteService vocabulario,
                              ConversacionMemoriaService memoria, ZoneId zonaHoraria, AlineadorAudioEvidencia alineador) {
        this.voz = voz;
        this.cliente = cliente;
        this.vocabulario = vocabulario;
        this.memoria = memoria;
        this.zonaHoraria = zonaHoraria;
        this.alineador = alineador;
    }

    public record AccesoScribe(String token, String languageCode, String modelId, String commitStrategy,
                               List<String> keyterms) {
        @Override
        public String toString() {
            return "AccesoScribe[token=***, languageCode=" + languageCode + ", keyterms=***]";
        }
    }

    public record Sintesis(String audioBase64, String mimeType, String locale, String modelo,
                           long duracionTotalMs, List<FraseAlineada> frases) {
        @Override
        public String toString() {
            return "Sintesis[locale=" + locale + ", duracionTotalMs=" + duracionTotalMs + "]";
        }
    }

    /** Códigos públicos que no distinguen entre conversación ajena, ausente y vencida. */
    public static final class LecturaNoDisponible extends RuntimeException {
        private LecturaNoDisponible(String codigo) {
            super(codigo);
        }
    }

    public AccesoScribe scribe(@Nullable Long clienteId) {
        exigirConfiguracion();
        Locale idioma = Mensajes.idioma();
        var keyterms = vocabulario.obtenerKeyterms(clienteId, idioma);
        var acceso = cliente.crearSingleUseToken("realtime_scribe");
        return new AccesoScribe(acceso.token(), idioma.getLanguage(), voz.scribe().modelo(),
                voz.scribe().estrategiaCierre(), keyterms);
    }

    /** El índice de turno es de base uno. Sin índice se busca el último turno legible. */
    public Sintesis sintetizar(String operador, @Nullable Long clienteId, @Nullable String conversacionId,
                               @Nullable Integer turnoIndice) {
        if (!StringUtils.hasText(conversacionId)) {
            throw new LecturaNoDisponible("turno_no_encontrado");
        }
        String id = conversacionId.strip();
        if (memoria.obtenerConversacionVigentePropia(id, operador, clienteId).isEmpty()) {
            throw new LecturaNoDisponible("conversacion_no_encontrada");
        }
        exigirConfiguracion();
        String idioma = Mensajes.idioma().getLanguage();
        boolean ingles = "en".equals(idioma);
        var tts = voz.tts();
        String voiceId = ingles ? tts.voiceIdEn() : tts.voiceIdEs();
        if (!StringUtils.hasText(voiceId)) {
            throw new ElevenLabsNoConfiguradoException();
        }

        var frases = seleccionar(memoria.listarTurnosDeConversacion(id, zonaHoraria), turnoIndice);
        String texto = frases.stream().map(FraseParaVoz::texto).collect(Collectors.joining(" "));
        var solicitud = new TtsSolicitud(voiceId, texto, tts.modelo(), idioma, tts.formatoSalida(),
                ingles ? tts.pronunciationDictionaryIdEn() : tts.pronunciationDictionaryIdEs(),
                ingles ? tts.pronunciationDictionaryVersionEn() : tts.pronunciationDictionaryVersionEs());
        var audio = cliente.sintetizarConTimestamps(solicitud);
        var resultado = alineador.alinear(frases, audio.alineacion());
        return new Sintesis(audio.audioBase64(), tipoMime(tts.formatoSalida()), idioma, tts.modelo(),
                resultado.duracionTotalMs(), resultado.frases());
    }

    private void exigirConfiguracion() {
        if (!voz.habilitado() || !StringUtils.hasText(voz.apiKey())) {
            throw new ElevenLabsNoConfiguradoException();
        }
    }

    private static List<FraseParaVoz> seleccionar(List<VistaTurno> turnos, @Nullable Integer indice) {
        if (turnos.isEmpty() || indice != null && (indice < 1 || indice > turnos.size())) {
            throw new LecturaNoDisponible("turno_no_encontrado");
        }
        if (indice != null) {
            var frases = extraer(turnos.get(indice - 1));
            if (frases.isEmpty()) {
                throw new LecturaNoDisponible("turno_sin_texto");
            }
            return frases;
        }
        for (var turno : turnos.reversed()) {
            var frases = extraer(turno);
            if (!frases.isEmpty()) {
                return frases;
            }
        }
        throw new LecturaNoDisponible("turno_sin_texto");
    }

    private static List<FraseParaVoz> extraer(VistaTurno turno) {
        var frases = new ArrayList<FraseParaVoz>();
        if (turno.esConFuentes()) {
            agregar(frases, turno.respuestaDirecta(), "directa");
            agregar(frases, turno.detalles(), "detalles");
            agregar(frases, turno.condiciones(), "condiciones");
        } else if (turno.esSinInformacion() && !turno.cancelada()) {
            String mensaje = turno.mensajeVisible();
            if (StringUtils.hasText(mensaje)) {
                frases.add(new FraseParaVoz(0, "mensaje", mensaje.strip(), null, false));
            }
        }
        return frases;
    }

    private static void agregar(List<FraseParaVoz> destino, @Nullable List<VistaFrase> origen, String seccion) {
        if (origen == null) {
            return;
        }
        for (var frase : origen) {
            if (!StringUtils.hasText(frase.texto())) {
                continue;
            }
            String clave = frase.esFuente() ? frase.claveDom() : null;
            if (frase.esProducto()) {
                // Los turnos históricos en inglés pueden conservar el prefijo product:.
                String etiqueta = frase.etiquetaCita();
                clave = "producto:" + etiqueta.substring(etiqueta.indexOf(':') + 1).strip();
            }
            destino.add(new FraseParaVoz(destino.size(), seccion, frase.texto().strip(), clave, frase.esProducto()));
        }
    }

    private static String tipoMime(String formato) {
        if (formato.startsWith("pcm_")) return "audio/pcm";
        if (formato.startsWith("ulaw_")) return "audio/basic";
        if (formato.startsWith("opus_")) return "audio/ogg";
        return "audio/mpeg";
    }
}
