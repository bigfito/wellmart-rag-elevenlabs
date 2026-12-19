package cloud.bigfito.rag.service.cliente;

import java.util.List;

import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ClientePorFolio;
import cloud.bigfito.rag.model.cliente.CriterioBusquedaCliente;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.TipoCriterioCliente;
import cloud.bigfito.rag.repository.cliente.PantallaClienteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClienteServiceTests {

    @Mock
    private PantallaClienteRepository repository;

    @InjectMocks
    private ClienteService service;

    @Test
    void identificaPorCorreo() {
        when(repository.buscarPorCorreo("ana.solis@correo.demo")).thenReturn(List.of(cliente(1, "Ana", "Solís")));

        ResultadoIdentificacionCliente resultado = service.identificar("correo", " ana.solis@correo.demo ");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.UNICO);
        assertThat(resultado.unico().clienteId()).isEqualTo(1L);
        verify(repository).buscarPorCorreo("ana.solis@correo.demo");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void identificaPorTelefonoNormalizado() {
        List<String> candidatos = CriterioBusquedaCliente.crear(
                TipoCriterioCliente.TELEFONO, "55 0001-0001").telefonosCandidatos();
        when(repository.buscarPorTelefono(candidatos)).thenReturn(List.of(cliente(1, "Ana", "Solís")));

        ResultadoIdentificacionCliente resultado = service.identificar("telefono", "55 0001-0001");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.UNICO);
        verify(repository).buscarPorTelefono(candidatos);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void telefonoSinCodigoPuedeEncontrarClienteDeOtroPais() {
        List<String> candidatos = CriterioBusquedaCliente.crear(
                TipoCriterioCliente.TELEFONO, "100010003").telefonosCandidatos();
        when(repository.buscarPorTelefono(candidatos)).thenReturn(List.of(cliente(3, "Camila", "Restrepo")));

        ResultadoIdentificacionCliente resultado = service.identificar("telefono", "100010003");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.UNICO);
        assertThat(resultado.unico().clienteId()).isEqualTo(3L);
        assertThat(candidatos).contains("+57100010003");
        verify(repository).buscarPorTelefono(candidatos);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void identificaPorNumeroDeClienteAunqueTengaNueveDigitos() {
        when(repository.buscarPorNumero(100010003)).thenReturn(List.of(cliente(100010003, "Ana", "Solís")));

        ResultadoIdentificacionCliente resultado = service.identificar("numero", "100010003");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.UNICO);
        verify(repository).buscarPorNumero(100010003);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void identificaPorNombreParcial() {
        when(repository.buscarPorNombre("Solís")).thenReturn(List.of(cliente(1, "Ana", "Solís")));

        ResultadoIdentificacionCliente resultado = service.identificar("nombre", "Solís");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.UNICO);
        verify(repository).buscarPorNombre("Solís");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void identificaNombreConGuionYApostrofo() {
        when(repository.buscarPorNombre("María-José O'Connor"))
                .thenReturn(List.of(cliente(2, "María-José", "O'Connor")));

        ResultadoIdentificacionCliente resultado = service.identificar("nombre", "María-José O'Connor");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.UNICO);
        verify(repository).buscarPorNombre("María-José O'Connor");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void identificaTitularPorFolio() {
        ClientePorFolio titular = new ClientePorFolio(
                1L, "Ana", "Solís", "ana.solis@correo.demo", "+525500010001", "WM-0010"
        );
        when(repository.buscarPorFolio("WM-0010")).thenReturn(List.of(titular));
        when(repository.buscarPorNumero(1)).thenReturn(List.of(cliente(1, "Ana", "Solís")));

        ResultadoIdentificacionCliente resultado = service.identificar("folio", "wm-0010");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.UNICO);
        assertThat(resultado.unico().nombreCompleto()).isEqualTo("Ana Solís");
        var orden = inOrder(repository);
        orden.verify(repository).buscarPorFolio("WM-0010");
        orden.verify(repository).buscarPorNumero(1L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void devuelveVariasCoincidenciasParaSeleccionExplicita() {
        when(repository.buscarPorNombre("Camila")).thenReturn(List.of(
                cliente(4, "Camila", "Hernández"), cliente(7, "Camila", "Torres")
        ));

        ResultadoIdentificacionCliente resultado = service.identificar("nombre", "Camila");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.VARIOS);
        assertThat(resultado.coincidencias()).hasSize(2);
        assertThat(resultado.mensaje()).contains("varias coincidencias");
        verify(repository).buscarPorNombre("Camila");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void informaCuandoNoHayCoincidenciasPorNingunCampo() {
        when(repository.buscarPorNombre("Nadie")).thenReturn(List.of());
        when(repository.buscarPorCorreo("nadie@correo.demo")).thenReturn(List.of());
        when(repository.buscarPorNumero(999)).thenReturn(List.of());
        List<String> telefonos = CriterioBusquedaCliente.crear(
                TipoCriterioCliente.TELEFONO, "+525500010099").telefonosCandidatos();
        when(repository.buscarPorTelefono(telefonos)).thenReturn(List.of());
        when(repository.buscarPorFolio("WM-9999")).thenReturn(List.of());

        List<ResultadoIdentificacionCliente> resultados = List.of(
                service.identificar("nombre", "Nadie"),
                service.identificar("correo", "nadie@correo.demo"),
                service.identificar("numero", "999"),
                service.identificar("telefono", "+525500010099"),
                service.identificar("folio", "WM-9999"));

        assertThat(resultados).allSatisfy(resultado -> {
            assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.NINGUNO);
            assertThat(resultado.coincidencias()).isEmpty();
        });
        verify(repository).buscarPorNombre("Nadie");
        verify(repository).buscarPorCorreo("nadie@correo.demo");
        verify(repository).buscarPorNumero(999L);
        verify(repository).buscarPorTelefono(telefonos);
        verify(repository).buscarPorFolio("WM-9999");
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @CsvSource({
            "nombre,---", "nombre,Ana ٢", "nombre,WM-0010", "correo,Ana", "numero,0", "numero,-2",
            "numero,999999999999999999999999", "telefono,1234567", "folio,Ana Solís"
    })
    void formatoErroneoNoConsulta(String campo, String criterio) {
        assertThat(service.identificar(campo, criterio).estado()).isEqualTo(EstadoIdentificacionCliente.INVALIDO);
        verifyNoInteractions(repository);
    }

    @Test
    void rechazaCampoAusenteDesconocidoYCriterioVacioSinConsultar() {
        assertThat(service.identificar(null, "Ana").estado()).isEqualTo(EstadoIdentificacionCliente.INVALIDO);
        assertThat(service.identificar("automatico", "Ana").estado()).isEqualTo(EstadoIdentificacionCliente.INVALIDO);
        assertThat(service.identificar("nombre", " ").estado()).isEqualTo(EstadoIdentificacionCliente.INVALIDO);
        assertThat(service.revalidar(0)).isEmpty();
        assertThat(service.revalidar(-2)).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    void convierteFalloDePostgresqlEnResultadoControlado() {
        when(repository.buscarPorNombre("Ana")).thenThrow(new DataAccessResourceFailureException("caída simulada"));

        ResultadoIdentificacionCliente resultado = service.identificar("nombre", "Ana");

        assertThat(resultado.estado()).isEqualTo(EstadoIdentificacionCliente.ERROR);
        assertThat(resultado.mensaje()).doesNotContain("simulada");
        assertThat(service.revalidar(1)).isEmpty();
    }

    @Test
    void revalidarDistingueClienteInexistenteDeBaseCaida() {
        when(repository.buscarPorNumero(8L)).thenReturn(List.of());
        assertThat(service.revalidar(8L)).isEmpty();

        when(repository.buscarPorNumero(8L)).thenThrow(new DataAccessResourceFailureException("caída"));
        assertThatThrownBy(() -> service.revalidar(8L)).isInstanceOf(ExcepcionDatosCliente.class);
    }

    private static ClientePerfil cliente(long id, String nombre, String apellido) {
        return new ClientePerfil(id, nombre, apellido, "cliente@correo.demo", "+525500010001", 2);
    }
}
