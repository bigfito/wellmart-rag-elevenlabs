package cloud.bigfito.rag.evaluacion;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Comprueba que el conjunto RF-41 solo espera fuentes vigentes y referencias existentes. */
@SpringBootTest
class EvaluacionCorpusIT {

    private static final Pattern FOLIO = Pattern.compile("WM-[0-9]{2,}");

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private Clock clock;

    @Autowired
    private BusquedaConocimientoService busquedaService;

    private final ConjuntoPreguntas conjunto = ConjuntoPreguntas.cargar();

    @Test
    void todasLasFuentesYFoliosExisten() {
        for (ConjuntoPreguntas.Pregunta pregunta : conjunto.preguntas()) {
            List<String> referencias = new ArrayList<>();
            referencias.addAll(pregunta.fuentes());
            referencias.addAll(pregunta.fuentesNoPermitidas());
            for (String referencia : referencias) {
                if (referencia.startsWith("POL-")) {
                    assertThat(documento("policy", referencia)).as(referencia).isNotNull();
                } else if (referencia.startsWith("FAQ-")) {
                    assertThat(documento("faq", referencia)).as(referencia).isNotNull();
                } else if (referencia.startsWith("pedido:")) {
                    comprobarPedido(referencia.substring("pedido:".length()));
                } else if (referencia.startsWith("producto:")) {
                    comprobarProducto(referencia.substring("producto:".length()));
                } else if (referencia.startsWith("memoria:eval-")) {
                    String id = referencia.substring("memoria:".length());
                    assertThat(pregunta.memorias().stream().map(ConjuntoPreguntas.MemoriaSemilla::id))
                            .as("Memoria semilla de " + pregunta.id())
                            .contains(id);
                } else {
                    throw new AssertionError("Tipo de fuente desconocido en " + pregunta.id() + ": " + referencia);
                }
            }
            Matcher matcher = FOLIO.matcher(pregunta.texto());
            while (matcher.find()) {
                comprobarPedido(matcher.group());
            }
        }
    }

    @Test
    void todasLasFuentesEsperadasDocumentalesEstanVigentes() {
        LocalDate hoy = LocalDate.now(clock);
        for (ConjuntoPreguntas.Pregunta pregunta : conjunto.preguntas()) {
            for (String referencia : pregunta.fuentes()) {
                if (referencia.startsWith("FAQ-")) {
                    Document documento = documento("faq", referencia);
                    assertThat(documento).as(referencia).isNotNull();
                    assertThat(documento.get("metadata", Document.class).getString("status"))
                            .as("Vigencia de " + referencia)
                            .isEqualTo("activo");
                } else if (referencia.startsWith("POL-")) {
                    Document documento = documento("policy", referencia);
                    assertThat(documento).as(referencia).isNotNull();
                    Document metadata = documento.get("metadata", Document.class);
                    assertThat(metadata.getString("status")).as("Vigencia de " + referencia).isEqualTo("active");
                    assertThat(fechaValida(metadata.getString("effective_date"), hoy, true))
                            .as("Inicio de " + referencia).isTrue();
                    assertThat(fechaValida(metadata.getString("expiration_date"), hoy, false))
                            .as("Fin de " + referencia).isTrue();
                }
            }
        }
    }

    @Test
    void cadaGrupoDocumentalTieneAlMenosUnaFuenteEnviada() {
        for (ConjuntoPreguntas.Pregunta pregunta : conjunto.preguntas()) {
            ResultadosBusqueda resultados = busquedaService.buscar(pregunta.texto(), TipoBusqueda.HIBRIDA, 10);
            List<String> enviadas = new ArrayList<>();
            resultados.politicas().forEach(fuente -> enviadas.add(fuente.id()));
            resultados.faqs().forEach(fuente -> enviadas.add(fuente.id()));
            for (List<String> grupo : pregunta.fuentesEsperadas()) {
                List<String> documentales = grupo.stream()
                        .filter(fuente -> fuente.startsWith("POL-") || fuente.startsWith("FAQ-"))
                        .toList();
                if (documentales.isEmpty()) {
                    continue;
                }
                assertThat(enviadas)
                        .as("Grupo %s de %s; enviadas=%s", String.join(" o ", documentales), pregunta.id(), enviadas)
                        .anyMatch(documentales::contains);
            }
        }
    }

    private Document documento(String coleccion, String id) {
        return mongoTemplate.getCollection(coleccion).find(Filters.eq("_id", id)).first();
    }

    private void comprobarPedido(String folio) {
        Integer total = jdbcClient.sql("SELECT count(*) FROM retail.v_orden_resumen WHERE numero_orden = ?")
                .param(folio)
                .query(Integer.class)
                .single();
        assertThat(total).as("Pedido " + folio).isEqualTo(1);
    }

    private void comprobarProducto(String sku) {
        Integer total = jdbcClient.sql("SELECT count(DISTINCT sku) FROM retail.v_precio_producto WHERE sku = ?")
                .param(sku)
                .query(Integer.class)
                .single();
        assertThat(total).as("Producto " + sku).isEqualTo(1);
    }

    private static boolean fechaValida(String fecha, LocalDate hoy, boolean esInicio) {
        if (fecha == null || fecha.isBlank()) {
            return true;
        }
        LocalDate limite = LocalDate.parse(fecha);
        return esInicio ? !hoy.isBefore(limite) : !hoy.isAfter(limite);
    }
}
