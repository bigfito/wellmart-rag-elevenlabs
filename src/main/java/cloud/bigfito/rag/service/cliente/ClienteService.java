package cloud.bigfito.rag.service.cliente;

import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.cliente.ClientePorFolio;
import cloud.bigfito.rag.model.cliente.CriterioBusquedaCliente;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.TipoCriterioCliente;
import cloud.bigfito.rag.repository.cliente.PantallaClienteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/** Identifica clientes para la pantalla; nunca expone sus datos al modelo (RF-25). */
@Service
public class ClienteService {

    public static final String MENSAJE_VACIO =
            "Escribe un nombre, correo, teléfono, número de cliente o folio de pedido.";
    public static final String MENSAJE_NINGUNO =
            "No encontramos clientes con ese dato. Revisa la información e inténtalo de nuevo.";
    public static final String MENSAJE_VARIOS =
            "Encontramos varias coincidencias. Selecciona el cliente correcto.";
    public static final String MENSAJE_NUMERO_INVALIDO =
            "El número de cliente debe ser un entero mayor que cero.";
    public static final String MENSAJE_ERROR =
            "No pudimos consultar los clientes en este momento. Inténtalo de nuevo.";

    private static final Logger log = LoggerFactory.getLogger(ClienteService.class);

    private final PantallaClienteRepository clienteRepository;

    public ClienteService(PantallaClienteRepository clienteRepository) {
        this.clienteRepository = clienteRepository;
    }

    public ResultadoIdentificacionCliente identificar(String campo, String entrada) {
        try {
            TipoCriterioCliente tipo = TipoCriterioCliente.desde(campo);
            if (entrada == null || entrada.isBlank()) {
                return resultado(EstadoIdentificacionCliente.INVALIDO, List.of(), MENSAJE_VACIO);
            }
            CriterioBusquedaCliente criterio = CriterioBusquedaCliente.crear(tipo, entrada);
            List<ClientePerfil> coincidencias = buscar(criterio);
            return clasificar(coincidencias);
        } catch (IllegalArgumentException ex) {
            return resultado(EstadoIdentificacionCliente.INVALIDO, List.of(), ex.getMessage());
        } catch (DataAccessException ex) {
            log.error("Fallo controlado al identificar un cliente: {}", ex.getClass().getSimpleName());
            return resultado(EstadoIdentificacionCliente.ERROR, List.of(), MENSAJE_ERROR);
        }
    }

    /** Revalida siempre el identificador antes de establecerlo o utilizarlo desde la sesión. */
    public Optional<ClientePerfil> revalidar(long clienteId) {
        if (clienteId <= 0) {
            return Optional.empty();
        }
        try {
            List<ClientePerfil> coincidencias = clienteRepository.buscarPorNumero(clienteId);
            return coincidencias.size() == 1 ? Optional.of(coincidencias.getFirst()) : Optional.empty();
        } catch (DataAccessException ex) {
            log.error("Fallo controlado al revalidar el cliente de sesión: {}", ex.getClass().getSimpleName());
            throw new ExcepcionDatosCliente();
        }
    }

    private List<ClientePerfil> buscar(CriterioBusquedaCliente criterio) {
        return switch (criterio.tipo()) {
            case FOLIO -> buscarTitularPorFolio(criterio.valor());
            case CORREO -> clienteRepository.buscarPorCorreo(criterio.valor());
            case TELEFONO -> clienteRepository.buscarPorTelefono(criterio.telefonosCandidatos());
            case NUMERO -> clienteRepository.buscarPorNumero(criterio.numeroDeCliente());
            case NOMBRE -> clienteRepository.buscarPorNombre(criterio.valor());
        };
    }

    private List<ClientePerfil> buscarTitularPorFolio(String folio) {
        List<ClientePorFolio> titulares = clienteRepository.buscarPorFolio(folio);
        if (titulares.size() != 1) {
            return List.of();
        }
        return clienteRepository.buscarPorNumero(titulares.getFirst().clienteId());
    }

    private ResultadoIdentificacionCliente clasificar(List<ClientePerfil> coincidencias) {
        if (coincidencias.isEmpty()) {
            return resultado(EstadoIdentificacionCliente.NINGUNO, coincidencias, MENSAJE_NINGUNO);
        }
        if (coincidencias.size() == 1) {
            return resultado(EstadoIdentificacionCliente.UNICO, coincidencias, null);
        }
        return resultado(EstadoIdentificacionCliente.VARIOS, coincidencias, MENSAJE_VARIOS);
    }

    private ResultadoIdentificacionCliente resultado(
            EstadoIdentificacionCliente estado,
            List<ClientePerfil> coincidencias,
            String mensaje
    ) {
        return ResultadoIdentificacionCliente.de(estado, coincidencias, mensaje);
    }
}
