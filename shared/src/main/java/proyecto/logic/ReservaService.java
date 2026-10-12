package proyecto.logic;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/** Contrato común de Service (backend) y ServiceProxy (frontend).
 * Los objetos recibidos son copias: se identifican por ID, no por referencia.
 * Los métodos de consulta pueden lanzar ServiceException ante fallos remotos.
 * No expone store(), findUser() ni las credenciales del repositorio.
 */
public interface ReservaService {
    Usuario login(String id, String clave) throws Exception;
    void changePassword(Usuario usuario, String claveActual, String claveNueva) throws Exception;
    ReservaExtraccion extraerReserva(String frase) throws Exception;
    List<Funcionario> buscarFuncionarios(String id, String nombre);
    Funcionario guardarFuncionario(Funcionario original, String id, String nombre, String telefono) throws Exception;
    void borrarFuncionario(Funcionario funcionario) throws Exception;
    List<Categoria> buscarCategorias(String descripcion);
    Categoria guardarCategoria(Categoria original, String descripcion) throws Exception;
    void borrarCategoria(Categoria categoria) throws Exception;
    List<Recurso> buscarRecursos(Categoria categoria, String descripcion);
    Recurso guardarRecurso(Recurso original, String id, Categoria categoria, String descripcion) throws Exception;
    void borrarRecurso(Recurso recurso) throws Exception;
    Reserva reservar(Funcionario funcionario, String actividad, LocalDate fecha, LocalTime horaInicio,
                     LocalTime horaFin, List<Categoria> categorias) throws Exception;
    List<Reserva> reservasDe(Funcionario funcionario);
    List<Reserva> actividadesSemana(LocalDate fechaReferencia) throws Exception;
    Map<String, Integer> estadisticasRecursos(LocalDate desde, LocalDate hasta) throws Exception;
    Map<String, Integer> estadisticasActividades(LocalDate desde, LocalDate hasta) throws Exception;
    void cancelarReserva(Reserva reserva, Funcionario funcionario) throws Exception;
    List<Funcionario> getFuncionarios();
    List<Categoria> getCategorias();
    List<Recurso> getRecursos();
    List<Reserva> getReservas();
    List<List<String>> calendarizarRecursos(LocalDate fecha, List<Recurso> recursos, List<LocalTime> horas);
}
