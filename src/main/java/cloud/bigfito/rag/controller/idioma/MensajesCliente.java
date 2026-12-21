package cloud.bigfito.rag.controller.idioma;

import java.util.Locale;
import java.util.TreeMap;

import cloud.bigfito.rag.model.Mensajes;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/** Recurso público por idioma. Solo incluye claves de interfaz, sin datos de la petición ni de sesión. */
@RestController
public class MensajesCliente {

    private static final String CLAVES = """
            accion.reintentar actividad.cancelado actividad.cancelando actividad.completada
            actividad.comprobada actividad.conservada actividad.contexto actividad.continua
            actividad.enCurso actividad.error actividad.errorRecuperar actividad.expiro actividad.fallida
            actividad.interrumpida actividad.menos actividad.noCancelada actividad.ocupado
            actividad.omitida actividad.pausa actividad.reconexion actividad.recuperar
            actividad.sinConfirmar actividad.trabajando buscar.enTexto campo.sinRegistro chat.actividad
            chat.cancelada chat.conectado chat.conectarParaEscribir chat.conservada chat.copiloto
            chat.desconectado chat.error chat.espera chat.identificarParaConectar chat.listo chat.original chat.placeholder
            chat.reintento chat.requiereCliente chat.respondiendo chat.sinVectores chat.tu chat.turno chat.verActividad
            cierre.preparando cierre.redactando cliente.ayuda.correo cliente.ayuda.folio
            cliente.ayuda.nombre cliente.ayuda.numero cliente.ayuda.telefono cliente.correo
            cliente.ejemplo.correo cliente.ejemplo.folio cliente.ejemplo.nombre cliente.ejemplo.numero
            cliente.ejemplo.telefono cliente.folio cliente.nombre cliente.numero cliente.telefono
            copia.copiado copia.dato copia.error copia.exito copia.falla copia.noDisponible
            dato.precio estado.cancelada estado.pendiente evento.CANCELLED evento.drafting.COMPLETED
            evento.drafting.FAILED evento.drafting.RUNNING evento.knowledge_search.COMPLETED
            evento.knowledge_search.FAILED evento.knowledge_search.RUNNING
            evento.long_term_memory.COMPLETED evento.long_term_memory.FAILED
            evento.long_term_memory.RUNNING evento.order_tool.COMPLETED evento.order_tool.FAILED
            evento.order_tool.RUNNING evento.short_term_memory.COMPLETED evento.short_term_memory.FAILED
            evento.short_term_memory.RUNNING evento.validity_check.COMPLETED evento.validity_check.FAILED
            evento.validity_check.RUNNING evidencia.anuncio evidencia.ficha evidencia.frase
            evidencia.memoria evidencia.producto evidencia.referencia evidencia.sinCitas
            evidencia.sinVigencia evidencia.vacia evidencia.verificada faq.nombre fuente.citada
            fuente.conCondiciones fuente.detalle fuente.metadata fuentes.bajar fuentes.buscando
            fuentes.consulta fuentes.consultando fuentes.contexto fuentes.guia fuentes.hibrida
            fuentes.metodo fuentes.operador fuentes.orden fuentes.pregunta fuentes.preguntas fuentes.rango
            fuentes.relevancia fuentes.revisar fuentes.rrf fuentes.seccion fuentes.secciones
            fuentes.semantica fuentes.sinCitas fuentes.soloCitadas fuentes.subir fuentes.texto
            fuentes.tipo fuentes.vacio historial.cargando historial.errorCarga login.entrar
            login.faltaClave login.faltaUsuario login.mostrar login.ocultar login.verificando
            meta.categoria meta.idioma meta.mercado meta.origen meta.relevancia meta.seccion meta.tipo
            meta.verificacion meta.version meta.vigencia nav.politicas validar.correo validar.folio
            validar.nombre validar.numero validar.telefono voz.agente.alertaEscalamiento
            voz.agente.avisoCliente voz.agente.conectado voz.agente.conectando voz.agente.desconectado
            voz.agente.detener voz.agente.error voz.agente.escuchando voz.agente.fuenteResaltada
            voz.agente.hablando
            voz.agente.iniciar voz.agente.noConfigurado voz.agente.productoMostrado
            voz.agente.propuestaPendiente voz.agente.requiereCliente voz.agente.titulo voz.escuchar.conectando voz.escuchar.error
            voz.escuchar.escribirEnSuLugar voz.escuchar.iniciar voz.escuchar.parcial
            voz.escuchar.sinMicrofono voz.escuchar.terminarRevisar voz.escuchar.titulo voz.leer.cargando
            voz.leer.completado voz.leer.detener voz.leer.error voz.leer.estadoInicial voz.leer.iniciar
            voz.leer.irAFrase voz.leer.leyendo voz.leer.pausada voz.leer.pausar voz.leer.progreso
            voz.leer.reanudar voz.revisar.guia voz.revisar.titulo
            """;

    private static final String ES = generar(Locale.forLanguageTag("es"));
    private static final String EN = generar(Locale.ENGLISH);

    @GetMapping(value = "/js/i18n/{idioma:es|en}.js", produces = "text/javascript;charset=UTF-8")
    public String diccionario(@PathVariable String idioma) {
        return "en".equals(idioma) ? EN : ES;
    }

    private static String generar(Locale idioma) {
        var textos = new TreeMap<String, String>();
        for (String clave : CLAVES.strip().split("\\s+")) {
            textos.put(clave, Mensajes.fuente().getMessage(clave, null, idioma));
        }
        return "window.WellmartMensajes = Object.freeze(" + JsonMapper.builder().build().writeValueAsString(textos) + ");";
    }
}
