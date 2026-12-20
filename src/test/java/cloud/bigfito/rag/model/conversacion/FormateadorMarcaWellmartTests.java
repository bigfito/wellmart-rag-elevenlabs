package cloud.bigfito.rag.model.conversacion;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import cloud.bigfito.rag.model.catalogo.TextosFaq;
import cloud.bigfito.rag.model.catalogo.TextosPolitica;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class FormateadorMarcaWellmartTests {

    private static final ZoneId MEXICO = ZoneId.of("America/Mexico_City");

    @Test
    void diaNoLlevaCeroInicial() {
        assertThat(FormateadorMarcaWellmart.formatearFecha(LocalDate.parse("2026-12-04")))
                .isEqualTo("4 dic 2026");
        assertThat(FormateadorMarcaWellmart.formatearInstante(
                OffsetDateTime.parse("2026-12-04T18:15:08Z"), MEXICO
        )).isEqualTo("4 dic 2026, 12:15:08 CST (UTC−06:00)");
    }

    @Test
    void instanteSeConvierteAMexicoYFechaSinHoraNoSeConvierte() {
        assertThat(FormateadorMarcaWellmart.formatearInstante(
                Instant.parse("2026-12-11T01:30:00Z"), MEXICO
        )).isEqualTo("10 dic 2026, 19:30:00 CST (UTC−06:00)");
        assertThat(FormateadorMarcaWellmart.formatearFecha(LocalDate.parse("2026-12-11")))
                .isEqualTo("11 dic 2026");
    }

    @Test
    void fechaAusenteTieneTextoDeMarca() {
        assertThat(FormateadorMarcaWellmart.formatearFecha(null)).isEqualTo("No registrado");
    }

    @Test
    void instanteActualConservaLaPresentacionDeMexico() {
        Instant ahora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        ZonedDateTime mexico = ahora.atZone(MEXICO);

        assertThat(mexico.getOffset()).isEqualTo(ZoneOffset.ofHours(-6));
        assertThat(FormateadorMarcaWellmart.formatearInstante(ahora, MEXICO)).isEqualTo(
                mexico.getDayOfMonth() + " " + mes(mexico) + " " + mexico.getYear()
                        + String.format(", %02d:%02d:%02d CST (UTC\u221206:00)",
                        mexico.getHour(), mexico.getMinute(), mexico.getSecond())
        );
    }

    @Test
    void otroOffsetUsaLaZonaYElInstante() {
        assertThat(FormateadorMarcaWellmart.formatearInstante(
                Instant.parse("2022-07-15T18:00:00Z"), MEXICO
        )).isEqualTo("15 jul 2022, 13:00:00 CDT (UTC\u221205:00)");
        assertThat(FormateadorMarcaWellmart.formatearInstante(
                Instant.parse("2026-12-11T18:00:00Z"), ZoneId.of("America/New_York")
        )).isEqualTo("11 dic 2026, 13:00:00 EST (UTC\u221205:00)");
    }

    @Test
    void idiomaActivoCambiaFechaYEstadosSinCambiarZonaNiContaminarOtraPeticion() {
        var anterior = LocaleContextHolder.getLocaleContext();
        var presentador = new PresentadorEstados();
        try {
            LocaleContextHolder.setLocale(Locale.US);
            assertThat(FormateadorMarcaWellmart.formatearInstante(
                    Instant.parse("2026-12-11T01:30:00Z"), MEXICO))
                    .isEqualTo("Dec 10, 2026, 19:30:00 CST (UTC−06:00)");
            assertThat(FormateadorMarcaWellmart.formatearFechaIso("2026-12-11"))
                    .isEqualTo("Dec 11, 2026 (2026-12-11)");
            assertThat(FormateadorMarcaWellmart.formatearFecha(null)).isEqualTo("Not recorded");
            assertThat(presentador.pedido("lista_para_recoger").texto()).isEqualTo("Ready for pickup");
            assertThat(presentador.pago("capturado").texto()).isEqualTo("Captured");
            assertThat(presentador.entrega("envio").texto()).isEqualTo("Home delivery");
            assertThat(presentador.devolucion("rechazada").texto()).isEqualTo("Rejected");
            assertThat(TextosFaq.categoria("purchase")).isEqualTo("Purchases and payments");
            assertThat(TextosFaq.estado("revisión").texto()).isEqualTo("Under review");
            assertThat(TextosPolitica.etiquetaVigencia("active", null, "2025-01-01", LocalDate.of(2026, 2, 1)))
                    .isEqualTo("Not current");
            LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));
            assertThat(presentador.pedido("lista_para_recoger").texto()).isEqualTo("Lista para recoger");
            assertThat(TextosFaq.estado("revisión").texto()).isEqualTo("En revisión");
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }

    private static String mes(ZonedDateTime fecha) {
        return new String[] {
                "ene", "feb", "mar", "abr", "may", "jun",
                "jul", "ago", "sep", "oct", "nov", "dic"
        }[fecha.getMonthValue() - 1];
    }
}
