package cloud.bigfito.rag.controller.conversacion;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import cloud.bigfito.rag.model.conversacion.rastro.EstadoPaso;
import cloud.bigfito.rag.model.conversacion.rastro.VistaEscalamiento;
import cloud.bigfito.rag.model.conversacion.rastro.VistaFuenteRastro;
import cloud.bigfito.rag.model.conversacion.rastro.VistaPaso;
import cloud.bigfito.rag.model.conversacion.rastro.VistaRastro;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Solo existe en las pruebas: renderiza el rastro con datos simulados. */
@Controller
class RastroDemostracionController {

    private final ZoneId zonaHoraria;

    RastroDemostracionController(ZoneId zonaHoraria) {
        this.zonaHoraria = zonaHoraria;
    }

    static VistaRastro ejemplo(List<String> memorias) {
        return new VistaRastro(
                "t1",
                List.of(
                        new VistaPaso("short_term_memory", Instant.parse("2026-12-10T20:35:08Z"), EstadoPaso.VACIO, "Sin memoria previa disponible"),
                        new VistaPaso("long_term_memory", Instant.parse("2026-12-10T20:35:09Z"), EstadoPaso.OK, "Sin coincidencias nuevas"),
                        new VistaPaso("knowledge_search", Instant.parse("2026-12-10T20:35:09Z"), EstadoPaso.OK, "Documentos vigentes"),
                        new VistaPaso("order_tool", Instant.parse("2026-12-10T20:35:10Z"), EstadoPaso.OK, "Pedido WM-0016 de ana.solis@correo.demo, teléfono +525500010001"),
                        new VistaPaso("validity_check", Instant.parse("2026-12-10T20:35:11Z"), EstadoPaso.OK, "Vigencia comprobada"),
                        new VistaPaso("answer", Instant.parse("2026-12-10T20:35:12Z"), EstadoPaso.ERROR, "No se pudo cerrar el paso"),
                        new VistaPaso("paso_extra", Instant.parse("2026-12-10T20:35:13Z"), EstadoPaso.OK, "Dato no catalogado")
                ),
                List.of(new VistaFuenteRastro("POL-ENVI-004#1", "POL-ENVI-004, sección 1", "policy", 1, 2)),
                List.of(new VistaFuenteRastro("POL-ENVI-004#1", "POL-ENVI-004, sección 1", "policy", 1, 2)),
                memorias,
                new VistaEscalamiento(true, "Supervisión de operaciones", "El folio WM-0099 no se resuelve en primer nivel"),
                Duration.ofMillis(850),
                "Fallo al consultar el pedido WM-0016"
        );
    }

    @GetMapping("/prueba-rastro")
    String pagina(@RequestParam(name = "memorias", defaultValue = "false") boolean memorias, Model model) {
        model.addAttribute("zonaHoraria", zonaHoraria);
        model.addAttribute("rastro", ejemplo(memorias ? List.of("mem-corta-7") : List.of()));
        return "prueba-rastro";
    }
}
