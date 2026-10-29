package proyecto.server;

import proyecto.logic.*;
import proyecto.protocol.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Recibe una petición ya leída de la red, revisa los permisos del usuario
 * y llama al método correspondiente del ReservaService.
 * No sabe nada de sockets: solo convierte Request -> Response.
 */
public final class RequestDispatcher {

    private static final int MAX_LISTA = 1000;

    private final ReservaService service;
    /** Se llama después de que RESERVAR se guardó bien (aquí el Server avisa a los demás). */
    private final BiConsumer<Usuario, Reserva> alCrearReserva;

    public RequestDispatcher(ReservaService service, BiConsumer<Usuario, Reserva> alCrearReserva) {
        this.service = service;
        this.alCrearReserva = alCrearReserva;
    }

    /**
     * @param usuario el usuario que ya inició sesión en esta conexión, o null si todavía no.
     * @return siempre una Response: con resultado si salió bien, con error si no.
     */
    public Response handle(Usuario usuario, Request request) {
        try {
            return Response.success(request.id(), ejecutar(usuario, request));
        } catch (ServiceException e) {
            return Response.failure(request.id(), e.getCodigo(), texto(e.getMessage()));
        } catch (IllegalArgumentException e) {
            return Response.failure(request.id(), "VALIDATION", texto(e.getMessage()));
        } catch (RuntimeException e) {
            e.printStackTrace();
            return Response.failure(request.id(), "INTERNAL", "Error interno del servidor");
        } catch (Exception e) {
            // El Service lanza Exception normal para errores de negocio ("ID o clave incorrectos"...)
            String codigo = request.operation() == Operation.LOGIN ? "AUTH" : "VALIDATION";
            return Response.failure(request.id(), codigo, texto(e.getMessage()));
        }
    }

    private Object ejecutar(Usuario u, Request request) throws Exception {
        Operation op = request.operation();
        Object[] a = request.arguments();

        if (op != Operation.LOGIN && u == null)
            throw new ServiceException("AUTH", "Debe iniciar sesión primero");

        return switch (op) {
            case LOGIN -> {
                if (u != null) throw new ServiceException("FORBIDDEN", "Ya hay una sesión iniciada");
                yield service.login((String) a[0], (String) a[1]);
            }
            case CHANGE_PASSWORD -> {
                Usuario pedido = (Usuario) a[0];
                if (pedido == null || !u.getId().equals(pedido.getId()))
                    throw new ServiceException("FORBIDDEN", "Solo puede cambiar su propia clave");
                service.changePassword(u, (String) a[1], (String) a[2]);
                yield null;
            }

            // ---- solo administrador ----
            case BUSCAR_FUNCIONARIOS -> {
                exigirAdmin(u);
                yield service.buscarFuncionarios((String) a[0], (String) a[1]);
            }
            case GUARDAR_FUNCIONARIO -> {
                exigirAdmin(u);
                yield service.guardarFuncionario((Funcionario) a[0], (String) a[1], (String) a[2], (String) a[3]);
            }
            case BORRAR_FUNCIONARIO -> {
                exigirAdmin(u);
                service.borrarFuncionario((Funcionario) a[0]);
                yield null;
            }
            case GUARDAR_CATEGORIA -> {
                exigirAdmin(u);
                yield service.guardarCategoria((Categoria) a[0], (String) a[1]);
            }
            case BORRAR_CATEGORIA -> {
                exigirAdmin(u);
                service.borrarCategoria((Categoria) a[0]);
                yield null;
            }
            case GUARDAR_RECURSO -> {
                exigirAdmin(u);
                yield service.guardarRecurso((Recurso) a[0], (String) a[1], (Categoria) a[2], (String) a[3]);
            }
            case BORRAR_RECURSO -> {
                exigirAdmin(u);
                service.borrarRecurso((Recurso) a[0]);
                yield null;
            }

            // ---- solo funcionario (siempre con SU identidad, no la que venga en el mensaje) ----
            case EXTRAER_RESERVA -> {
                exigirFuncionario(u);
                yield service.extraerReserva((String) a[0]);
            }
            case RESERVAR -> {
                Funcionario propio = funcionarioDe(u);
                Reserva creada = service.reservar(propio, (String) a[1], (LocalDate) a[2],
                        (LocalTime) a[3], (LocalTime) a[4], listaDe(a[5], Categoria.class));
                avisar(u, creada);
                yield creada;
            }
            case RESERVAS_DE -> service.reservasDe(funcionarioDe(u));
            case CANCELAR_RESERVA -> {
                service.cancelarReserva((Reserva) a[0], funcionarioDe(u));
                yield null;
            }

            // ---- cualquier usuario con sesión ----
            case BUSCAR_CATEGORIAS -> service.buscarCategorias((String) a[0]);
            case BUSCAR_RECURSOS -> service.buscarRecursos((Categoria) a[0], (String) a[1]);
            case ACTIVIDADES_SEMANA -> service.actividadesSemana((LocalDate) a[0]);
            case ESTADISTICAS_RECURSOS -> service.estadisticasRecursos((LocalDate) a[0], (LocalDate) a[1]);
            case ESTADISTICAS_ACTIVIDADES -> service.estadisticasActividades((LocalDate) a[0], (LocalDate) a[1]);
            case GET_CATEGORIAS -> service.getCategorias();
            case GET_RECURSOS -> service.getRecursos();
            case CALENDARIZAR_RECURSOS -> service.calendarizarRecursos((LocalDate) a[0],
                    listaDe(a[1], Recurso.class), listaDe(a[2], LocalTime.class));

            // ---- el administrador ve todo; el funcionario solo lo suyo ----
            case GET_FUNCIONARIOS -> {
                List<Funcionario> todos = service.getFuncionarios();
                if (u.getRol() == Rol.ADMINISTRADOR) yield todos;
                List<Funcionario> propio = new ArrayList<>();
                for (Funcionario f : todos) if (u.getId().equals(f.getId())) propio.add(f);
                yield propio;
            }
            case GET_RESERVAS -> {
                List<Reserva> todas = service.getReservas();
                if (u.getRol() == Rol.ADMINISTRADOR) yield todas;
                List<Reserva> propias = new ArrayList<>();
                for (Reserva r : todas)
                    if (r.getFuncionario() != null && u.getId().equals(r.getFuncionario().getId())) propias.add(r);
                yield propias;
            }
        };
    }

    // ---------- ayudas ----------

    private static void exigirAdmin(Usuario u) {
        if (u.getRol() != Rol.ADMINISTRADOR)
            throw new ServiceException("FORBIDDEN", "Solo el administrador puede hacer esto");
    }

    private static void exigirFuncionario(Usuario u) {
        if (u.getRol() != Rol.FUNCIONARIO)
            throw new ServiceException("FORBIDDEN", "Solo un funcionario puede hacer esto");
    }

    /** Devuelve el Funcionario de la sesión (nunca el que venga dentro del mensaje). */
    private Funcionario funcionarioDe(Usuario u) {
        exigirFuncionario(u);
        if (u instanceof Funcionario f) return f;
        for (Funcionario f : service.getFuncionarios())
            if (u.getId().equals(f.getId())) return f;
        throw new ServiceException("FORBIDDEN", "El funcionario ya no existe");
    }

    /** Copia la lista comprobando que no sea enorme y que todos los elementos sean del tipo esperado. */
    private static <T> List<T> listaDe(Object valor, Class<T> tipo) {
        List<T> copia = new ArrayList<>();
        if (valor == null) return copia;
        List<?> lista = (List<?>) valor;
        if (lista.size() > MAX_LISTA)
            throw new ServiceException("VALIDATION", "Lista demasiado grande");
        for (Object elemento : lista) {
            if (!tipo.isInstance(elemento))
                throw new ServiceException("VALIDATION", "La lista contiene elementos inválidos");
            copia.add(tipo.cast(elemento));
        }
        return copia;
    }

    /** Un fallo al avisar a los demás NO debe deshacer ni ocultar una reserva ya guardada. */
    private void avisar(Usuario u, Reserva creada) {
        try {
            alCrearReserva.accept(u, creada);
        } catch (RuntimeException e) {
            System.err.println("No se pudo notificar la reserva: " + e);
        }
    }

    private static String texto(String mensaje) {
        return mensaje == null || mensaje.isBlank() ? "Error" : mensaje;
    }
}