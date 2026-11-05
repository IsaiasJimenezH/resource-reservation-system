package proyecto.protocol;

import proyecto.logic.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Lista cerrada: no ejecutar nombres de métodos recibidos arbitrariamente por red. */
public enum Operation {
    LOGIN("login", String.class, String.class),
    CHANGE_PASSWORD("changePassword", Usuario.class, String.class, String.class),
    EXTRAER_RESERVA("extraerReserva", String.class),
    BUSCAR_FUNCIONARIOS("buscarFuncionarios", String.class, String.class),
    GUARDAR_FUNCIONARIO("guardarFuncionario", Funcionario.class, String.class, String.class, String.class),
    BORRAR_FUNCIONARIO("borrarFuncionario", Funcionario.class),
    BUSCAR_CATEGORIAS("buscarCategorias", String.class),
    GUARDAR_CATEGORIA("guardarCategoria", Categoria.class, String.class),
    BORRAR_CATEGORIA("borrarCategoria", Categoria.class),
    BUSCAR_RECURSOS("buscarRecursos", Categoria.class, String.class),
    GUARDAR_RECURSO("guardarRecurso", Recurso.class, String.class, Categoria.class, String.class),
    BORRAR_RECURSO("borrarRecurso", Recurso.class),
    RESERVAR("reservar", Funcionario.class, String.class, LocalDate.class, LocalTime.class, LocalTime.class, List.class),
    RESERVAS_DE("reservasDe", Funcionario.class),
    ACTIVIDADES_SEMANA("actividadesSemana", LocalDate.class),
    ESTADISTICAS_RECURSOS("estadisticasRecursos", LocalDate.class, LocalDate.class),
    ESTADISTICAS_ACTIVIDADES("estadisticasActividades", LocalDate.class, LocalDate.class),
    CANCELAR_RESERVA("cancelarReserva", Reserva.class, Funcionario.class),
    GET_FUNCIONARIOS("getFuncionarios"),
    GET_CATEGORIAS("getCategorias"),
    GET_RECURSOS("getRecursos"),
    GET_RESERVAS("getReservas"),
    CALENDARIZAR_RECURSOS("calendarizarRecursos", LocalDate.class, List.class, List.class);
    private final String method;
    private final Class<?>[] parameterTypes;
    Operation(String method, Class<?>... parameterTypes) {
        this.method = method;
        this.parameterTypes = parameterTypes;
    }
    public String method() { return method; }
    public Class<?>[] parameterTypes() { return parameterTypes.clone(); }
    public void validate(Object[] args) {
        if (args.length != parameterTypes.length) throw new IllegalArgumentException("Cantidad de argumentos incorrecta");
        for (int i = 0; i < args.length; i++)
            if (args[i] != null && !parameterTypes[i].isInstance(args[i]))
                throw new IllegalArgumentException("Tipo de argumento incorrecto: " + i);
    }
}
