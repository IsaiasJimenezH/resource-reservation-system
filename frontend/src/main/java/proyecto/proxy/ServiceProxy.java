package proyecto.proxy;

import proyecto.logic.*;
import proyecto.protocol.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** Adaptador tipado listo para conectarse a RpcTransport sin cambiar los controladores. */
@SuppressWarnings("unchecked")
public final class ServiceProxy implements ReservaService, AutoCloseable {
    private final RpcTransport transport;
    public ServiceProxy() { this(SocketTransport.desdePropiedades()); }
    public ServiceProxy(RpcTransport transport) { this.transport = Objects.requireNonNull(transport); }
    private Object invoke(Operation operation, Object... arguments) {
        Request request = new Request(operation, arguments);
        Response response = transport.exchange(request);
        if (response == null || !request.id().equals(response.requestId()))
            throw new ServiceException("PROTOCOL_ERROR", "Respuesta no corresponde a la solicitud");
        if (response.error() != null)
            throw new ServiceException(response.error().code(), response.error().message());
        return response.result();
    }
    @Override public Usuario login(String id, String clave) {
        return (Usuario) invoke(Operation.LOGIN, id, clave);
    }
    @Override public void changePassword(Usuario usuario, String claveActual, String claveNueva) {
        invoke(Operation.CHANGE_PASSWORD, usuario, claveActual, claveNueva);
    }
    @Override public ReservaExtraccion extraerReserva(String frase) {
        return (ReservaExtraccion) invoke(Operation.EXTRAER_RESERVA, frase);
    }
    @Override public List<Funcionario> buscarFuncionarios(String id, String nombre) {
        return (List<Funcionario>) invoke(Operation.BUSCAR_FUNCIONARIOS, id, nombre);
    }
    @Override public Funcionario guardarFuncionario(Funcionario original, String id, String nombre, String telefono) {
        return (Funcionario) invoke(Operation.GUARDAR_FUNCIONARIO, original, id, nombre, telefono);
    }
    @Override public void borrarFuncionario(Funcionario funcionario) {
        invoke(Operation.BORRAR_FUNCIONARIO, funcionario);
    }
    @Override public List<Categoria> buscarCategorias(String descripcion) {
        return (List<Categoria>) invoke(Operation.BUSCAR_CATEGORIAS, descripcion);
    }
    @Override public Categoria guardarCategoria(Categoria original, String descripcion) {
        return (Categoria) invoke(Operation.GUARDAR_CATEGORIA, original, descripcion);
    }
    @Override public void borrarCategoria(Categoria categoria) {
        invoke(Operation.BORRAR_CATEGORIA, categoria);
    }
    @Override public List<Recurso> buscarRecursos(Categoria categoria, String descripcion) {
        return (List<Recurso>) invoke(Operation.BUSCAR_RECURSOS, categoria, descripcion);
    }
    @Override public Recurso guardarRecurso(Recurso original, String id, Categoria categoria, String descripcion) {
        return (Recurso) invoke(Operation.GUARDAR_RECURSO, original, id, categoria, descripcion);
    }
    @Override public void borrarRecurso(Recurso recurso) {
        invoke(Operation.BORRAR_RECURSO, recurso);
    }
    @Override public Reserva reservar(Funcionario funcionario, String actividad, LocalDate fecha, LocalTime horaInicio, LocalTime horaFin, List<Categoria> categorias) {
        return (Reserva) invoke(Operation.RESERVAR, funcionario, actividad, fecha, horaInicio, horaFin, categorias);
    }
    @Override public List<Reserva> reservasDe(Funcionario funcionario) {
        return (List<Reserva>) invoke(Operation.RESERVAS_DE, funcionario);
    }
    @Override public List<Reserva> actividadesSemana(LocalDate fechaReferencia) {
        return (List<Reserva>) invoke(Operation.ACTIVIDADES_SEMANA, fechaReferencia);
    }
    @Override public Map<String, Integer> estadisticasRecursos(LocalDate desde, LocalDate hasta) {
        return (Map<String, Integer>) invoke(Operation.ESTADISTICAS_RECURSOS, desde, hasta);
    }
    @Override public Map<String, Integer> estadisticasActividades(LocalDate desde, LocalDate hasta) {
        return (Map<String, Integer>) invoke(Operation.ESTADISTICAS_ACTIVIDADES, desde, hasta);
    }
    @Override public void cancelarReserva(Reserva reserva, Funcionario funcionario) {
        invoke(Operation.CANCELAR_RESERVA, reserva, funcionario);
    }
    @Override public List<Funcionario> getFuncionarios() {
        return (List<Funcionario>) invoke(Operation.GET_FUNCIONARIOS);
    }
    @Override public List<Categoria> getCategorias() {
        return (List<Categoria>) invoke(Operation.GET_CATEGORIAS);
    }
    @Override public List<Recurso> getRecursos() {
        return (List<Recurso>) invoke(Operation.GET_RECURSOS);
    }
    @Override public List<Reserva> getReservas() {
        return (List<Reserva>) invoke(Operation.GET_RESERVAS);
    }
    @Override public List<List<String>> calendarizarRecursos(LocalDate fecha, List<Recurso> recursos, List<LocalTime> horas) {
        return (List<List<String>>) invoke(Operation.CALENDARIZAR_RECURSOS, fecha, recursos, horas);
    }
    public void addReservaListener(Consumer<ReservaCreada> listener) { transport.addReservaListener(listener); }
    public void removeReservaListener(Consumer<ReservaCreada> listener) { transport.removeReservaListener(listener); }
    @Override public void close() { transport.close(); }
}
