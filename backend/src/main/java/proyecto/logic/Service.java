package proyecto.logic;

import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.service.AiServices;
import proyecto.data.CategoriaDao;
import proyecto.data.Database;
import proyecto.data.FuncionarioDao;
import proyecto.data.RecursoDao;
import proyecto.data.ReservaDao;
import proyecto.data.SecuenciaDao;
import proyecto.data.UsuarioDao;

import java.sql.Connection;
import java.sql.SQLException;
import java.io.IOException;
import java.io.InputStream;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;


public class Service implements ReservaService {
    private static final Logger LOG = Logger.getLogger(Service.class.getName());

    private static final String VALIDATION = "VALIDATION";
    private static final String NOT_FOUND = "NOT_FOUND";
    private static final String CONFLICT = "CONFLICT";
    private static final String AUTH = "AUTH";
    private static final String INTERNAL = "INTERNAL";
    private static final String FORBIDDEN = "FORBIDDEN";

    private static final String CREDENCIALES_INCORRECTAS = "ID o clave incorrectos";
    private static final int MAX_ID = 64;
    private static final int MAX_TEXTO = 255;
    private static final int MAX_TELEFONO = 30;
    private static final int MAX_CLAVE = 128;

    private final Database db;

    public Service(Database db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    /** Usa la configuración de database.properties (ver database.properties.example). */
    public Service() {
        this(Database.fromProperties());
    }

    /** Hash de relleno: un login con ID inexistente cuesta lo mismo que uno con clave errada. */
    private static final class HashDeRelleno {
        static final String VALOR = PasswordHasher.hash("clave-de-relleno");
    }


    @Override
    public Usuario login(String id, String clave) {
        if (id == null || id.isBlank() || clave == null || clave.isBlank())
            throw error(VALIDATION, "Debe indicar el ID y la clave");
        String idLimpio = id.trim();
        Optional<UsuarioDao.Credencial> encontrado = lectura(c -> new UsuarioDao(c).buscarCredencial(idLimpio));
        if (encontrado.isEmpty()) {
            PasswordHasher.verify(clave, HashDeRelleno.VALOR);
            throw error(AUTH, CREDENCIALES_INCORRECTAS);
        }
        if (!PasswordHasher.verify(clave, encontrado.get().hash()))
            throw error(AUTH, CREDENCIALES_INCORRECTAS);
        return encontrado.get().usuario(); // sin hash: la entidad nunca lleva la clave
    }

    @Override
    public void changePassword(Usuario usuario, String claveActual, String claveNueva) {
        if (usuario == null || usuario.getId() == null || usuario.getId().isBlank())
            throw error(VALIDATION, "Debe indicar un usuario");
        if (claveActual == null || claveActual.isEmpty())
            throw error(AUTH, "La clave actual es incorrecta");
        if (claveNueva == null || claveNueva.isBlank())
            throw error(VALIDATION, "La clave nueva es obligatoria");
        if (claveNueva.length() > MAX_CLAVE)
            throw error(VALIDATION, "La clave nueva no puede superar " + MAX_CLAVE + " caracteres");
        String id = usuario.getId(); // la copia recibida solo identifica; no se modifica
        String nuevoHash = PasswordHasher.hash(claveNueva);
        transaccion(c -> {
            UsuarioDao usuarios = new UsuarioDao(c);
            UsuarioDao.Credencial actual = usuarios.buscarCredencialParaActualizar(id)
                    .orElseThrow(() -> error(NOT_FOUND, "El usuario ya no existe"));
            if (!PasswordHasher.verify(claveActual, actual.hash()))
                throw error(AUTH, "La clave actual es incorrecta");
            usuarios.actualizarClave(id, nuevoHash);
            return null;
        });
    }


    @Override
    public ReservaExtraccion extraerReserva(String frase) {
        if (frase == null || frase.isBlank())
            throw error(VALIDATION, "Debe escribir una frase para extraer la reserva");
        List<Categoria> categorias = getCategorias();
        if (categorias.isEmpty())
            throw error(VALIDATION, "No hay categorías registradas para interpretar la frase");
        String nombres = categorias.stream()
                .map(Categoria::getDescripcion)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .reduce((primera, siguiente) -> primera + "\n" + siguiente)
                .orElse("");
        ReservaExtraccion resultado;
        try {
            String geminiApiKey = geminiApiKey();
            OpenAiChatModel modelo = OpenAiChatModel.builder()
                    .baseUrl("https://generativelanguage.googleapis.com/v1beta/openai")
                    .apiKey(geminiApiKey)
                    .modelName("gemini-3.7-flash")
                    .build();
            ReservaExtractorService extractor = AiServices.create(ReservaExtractorService.class, modelo);
            resultado = extractor.extraer(frase.trim(), nombres, LocalDate.now().toString());
        } catch (RuntimeException e) {
            if (e instanceof ServiceException serviceException) throw serviceException;
            LOG.log(Level.WARNING, "Falló la extracción de la reserva con IA", e);
            throw error(INTERNAL, "No se pudo interpretar la frase con el servicio de IA");
        }
        if (resultado == null) throw error(VALIDATION, "La IA no devolvió información de la reserva");
        return resultado;
    }

    private static String geminiApiKey() {
        String variable = System.getenv("GEMINI_API_KEY");
        if (variable != null && !variable.isBlank()) return variable.trim();
        Properties properties = new Properties();
        try (InputStream entrada = Service.class.getResourceAsStream("/ai.properties")) {
            if (entrada != null) properties.load(entrada);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo leer ai.properties", e);
        }
        String local = properties.getProperty("gemini_api_key");
        if (local != null && !local.isBlank()) return local.trim();
        throw error(INTERNAL,
                "Falta configurar GEMINI_API_KEY o gemini_api_key en ai.properties");
    }


    @Override
    public List<Funcionario> buscarFuncionarios(String id, String nombre) {
        String filtroId = normalizar(id);
        String filtroNombre = normalizar(nombre);
        return lectura(c -> new FuncionarioDao(c).listar()).stream()
                .filter(f -> filtroId.isEmpty() || normalizar(f.getId()).contains(filtroId))
                .filter(f -> filtroNombre.isEmpty() || normalizar(f.getNombre()).contains(filtroNombre))
                .toList(); // el DAO ya los entrega ordenados por ID
    }

    @Override
    public Funcionario guardarFuncionario(Funcionario original, String id, String nombre, String telefono) {
        validarFuncionario(id, nombre, telefono);
        String idLimpio = id.trim();
        String nombreLimpio = nombre.trim();
        String telefonoLimpio = telefono.trim();
        if (original == null) {

            String hashInicial = PasswordHasher.hash(idLimpio);
            return transaccion(c -> {
                UsuarioDao usuarios = new UsuarioDao(c);
                if (usuarios.existe(idLimpio))
                    throw error(CONFLICT, "Ya existe un usuario con el ID " + idLimpio);
                usuarios.insertar(idLimpio, hashInicial, Rol.FUNCIONARIO);
                FuncionarioDao funcionarios = new FuncionarioDao(c);
                funcionarios.insertar(idLimpio, nombreLimpio, telefonoLimpio);
                return funcionarios.buscar(idLimpio).orElseThrow();
            });
        }
        if (!idLimpio.equals(original.getId()))
            throw error(VALIDATION, "El ID de un funcionario existente no se puede modificar");
        return transaccion(c -> {
            FuncionarioDao funcionarios = new FuncionarioDao(c);
            funcionarios.buscarParaActualizar(idLimpio)
                    .orElseThrow(() -> error(NOT_FOUND, "El funcionario ya no existe"));
            funcionarios.actualizar(idLimpio, nombreLimpio, telefonoLimpio);
            return funcionarios.buscar(idLimpio).orElseThrow(() -> error(NOT_FOUND, "El funcionario ya no existe"));
        });
    }

    @Override
    public void borrarFuncionario(Funcionario funcionario) {
        if (funcionario == null || funcionario.getId() == null)
            throw error(VALIDATION, "Debe seleccionar un funcionario");
        String id = funcionario.getId();
        transaccion(c -> {
            FuncionarioDao funcionarios = new FuncionarioDao(c);
            funcionarios.buscarParaActualizar(id)
                    .orElseThrow(() -> error(NOT_FOUND, "El funcionario ya no existe"));
            if (funcionarios.tieneReservas(id))
                throw error(CONFLICT, "No se puede borrar porque el funcionario tiene reservas registradas");
            funcionarios.borrar(id);
            new UsuarioDao(c).borrar(id);
            return null;
        });
    }

    private static void validarFuncionario(String id, String nombre, String telefono) {
        validarId(id);
        if (nombre == null || nombre.isBlank()) throw error(VALIDATION, "El nombre es obligatorio");
        if (telefono == null || telefono.isBlank()) throw error(VALIDATION, "El teléfono es obligatorio");
        if (nombre.trim().length() > MAX_TEXTO)
            throw error(VALIDATION, "El nombre no puede superar " + MAX_TEXTO + " caracteres");
        if (telefono.trim().length() > MAX_TELEFONO)
            throw error(VALIDATION, "El teléfono no puede superar " + MAX_TELEFONO + " caracteres");
        if (!telefono.trim().matches("[0-9+() -]+"))
            throw error(VALIDATION, "El teléfono contiene caracteres inválidos");
    }


    @Override
    public List<Categoria> buscarCategorias(String descripcion) {
        String filtro = normalizar(descripcion);
        return getCategorias().stream()
                .filter(c -> filtro.isEmpty() || normalizar(c.getDescripcion()).contains(filtro))
                .toList();
    }

    @Override
    public Categoria guardarCategoria(Categoria original, String descripcion) {
        String descripcionLimpia = validarDescripcion(descripcion);
        if (original == null) {
            return transaccion(c -> {
                // El ID sale de la tabla secuencia, en la MISMA transacción que la inserción.
                String id = String.format("CAT-%06d", new SecuenciaDao(c).siguiente("categoria"));
                CategoriaDao categorias = new CategoriaDao(c);
                categorias.insertar(id, descripcionLimpia);
                return categorias.buscar(id).orElseThrow();
            });
        }
        String idOriginal = original.getId();
        if (idOriginal == null || idOriginal.isBlank())
            throw error(VALIDATION, "Debe seleccionar una categoría");
        return transaccion(c -> {
            CategoriaDao categorias = new CategoriaDao(c);
            categorias.actualizar(idOriginal, descripcionLimpia);
            return categorias.buscar(idOriginal).orElseThrow(() -> error(NOT_FOUND, "La categoría ya no existe"));
        });
    }

    @Override
    public void borrarCategoria(Categoria categoria) {
        if (categoria == null || categoria.getId() == null)
            throw error(VALIDATION, "Debe seleccionar una categoría");
        String id = categoria.getId();
        transaccion(c -> {
            CategoriaDao categorias = new CategoriaDao(c);
            categorias.buscar(id).orElseThrow(() -> error(NOT_FOUND, "La categoría ya no existe"));
            if (categorias.enUso(id))
                throw error(CONFLICT, "No se puede borrar: la categoría está siendo utilizada por al menos un recurso");
            categorias.borrar(id);
            return null;
        });
    }


    @Override
    public List<Recurso> buscarRecursos(Categoria categoria, String descripcion) {
        String filtro = normalizar(descripcion);
        return getRecursos().stream()
                .filter(r -> categoria == null || mismaCategoria(categoria, r.getCategoria()))
                .filter(r -> filtro.isEmpty() || normalizar(r.getDescripcion()).contains(filtro))
                .toList();
    }

    @Override
    public Recurso guardarRecurso(Recurso original, String id, Categoria categoria, String descripcion) {
        validarId(id);
        if (categoria == null || categoria.getId() == null)
            throw error(VALIDATION, "Debe seleccionar una categoría");
        String descripcionLimpia = validarDescripcion(descripcion);
        String idLimpio = id.trim();
        String categoriaId = categoria.getId();
        if (original != null && !idLimpio.equals(original.getId()))
            throw error(VALIDATION, "El ID de un recurso existente no se puede modificar");
        return transaccion(c -> {
            new CategoriaDao(c).buscar(categoriaId)
                    .orElseThrow(() -> error(NOT_FOUND, "La categoría seleccionada ya no existe"));
            RecursoDao recursos = new RecursoDao(c);
            boolean existe = recursos.buscar(idLimpio).isPresent();
            if (original == null) {
                if (existe) throw error(CONFLICT, "Ya existe un recurso con el ID " + idLimpio);
                recursos.insertar(idLimpio, categoriaId, descripcionLimpia);
            } else {
                if (!existe) throw error(NOT_FOUND, "El recurso ya no existe");
                recursos.actualizar(idLimpio, categoriaId, descripcionLimpia);
            }
            return recursos.buscar(idLimpio).orElseThrow(() -> error(NOT_FOUND, "El recurso ya no existe"));
        });
    }

    @Override
    public void borrarRecurso(Recurso recurso) {
        if (recurso == null || recurso.getId() == null)
            throw error(VALIDATION, "Debe seleccionar un recurso");
        String id = recurso.getId();
        transaccion(c -> {
            RecursoDao recursos = new RecursoDao(c);
            recursos.buscar(id).orElseThrow(() -> error(NOT_FOUND, "El recurso ya no existe"));
            if (recursos.enUso(id))
                throw error(CONFLICT, "No se puede borrar: el recurso está asignado a una reserva");
            recursos.borrar(id);
            return null;
        });
    }


    @Override
    public List<Funcionario> getFuncionarios() {
        return lectura(c -> new FuncionarioDao(c).listar());
    }

    @Override
    public List<Categoria> getCategorias() {
        return lectura(c -> new CategoriaDao(c).listar());
    }

    @Override
    public List<Recurso> getRecursos() {
        return lectura(c -> new RecursoDao(c).listar());
    }


    @Override
    public Reserva reservar(Funcionario funcionario, String actividad, LocalDate fecha, LocalTime horaInicio,
                            LocalTime horaFin, List<Categoria> categorias) {
        LocalTime inicio = horaInicio == null ? null : horaInicio.withNano(0);
        LocalTime fin = horaFin == null ? null : horaFin.withNano(0);
        validarReserva(funcionario, actividad, fecha, inicio, fin, categorias);
        String funcionarioId = funcionario.getId();
        String actividadLimpia = actividad.trim();
        List<String> categoriaIds = categorias.stream().map(Categoria::getId).toList();

        return transaccion(Connection.TRANSACTION_READ_COMMITTED, c -> {
            if (new FuncionarioDao(c).buscar(funcionarioId).isEmpty())
                throw error(NOT_FOUND, "El funcionario no está registrado");
            CategoriaDao categoriasDao = new CategoriaDao(c);
            List<Categoria> solicitadas = new ArrayList<>();
            for (String categoriaId : categoriaIds) {
                solicitadas.add(categoriasDao.buscar(categoriaId)
                        .orElseThrow(() -> error(VALIDATION, "La selección contiene una categoría no registrada")));
            }
            ReservaDao reservas = new ReservaDao(c);
            List<Recurso> candidatos = reservas.bloquearRecursosDeCategorias(categoriaIds);
            Set<String> ocupados = reservas.recursosOcupados(fecha, inicio, fin,
                    candidatos.stream().map(Recurso::getId).toList());
            List<Recurso> asignados = new ArrayList<>();
            List<String> faltantes = new ArrayList<>();
            for (Categoria solicitada : solicitadas) {
                Optional<Recurso> libre = candidatos.stream()
                        .filter(r -> mismaCategoria(solicitada, r.getCategoria()))
                        .filter(r -> !ocupados.contains(r.getId()))
                        .findFirst();
                if (libre.isPresent()) asignados.add(libre.get());
                else faltantes.add(solicitada.getDescripcion());
            }
            if (!faltantes.isEmpty())
                throw error(CONFLICT, "No hay recursos disponibles para: " + String.join(", ", faltantes));
            String id = String.format("RES-%06d", new SecuenciaDao(c).siguiente("reserva"));
            reservas.insertar(id, funcionarioId, actividadLimpia, fecha, inicio, fin);
            for (Recurso recurso : asignados) reservas.asignarRecurso(id, recurso.getId());
            return reservas.buscar(id).orElseThrow();
        });
    }

    @Override
    public List<Reserva> reservasDe(Funcionario funcionario) {
        if (funcionario == null || funcionario.getId() == null) return List.of();
        String id = funcionario.getId();
        return lectura(c -> new ReservaDao(c).listarDe(id));
    }

    @Override
    public List<Reserva> actividadesSemana(LocalDate fechaReferencia) {
        if (fechaReferencia == null) throw error(VALIDATION, "Debe indicar una fecha de referencia");
        LocalDate lunes = fechaReferencia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate domingo = lunes.plusDays(6);
        return lectura(c -> new ReservaDao(c).listarActivasEntre(lunes, domingo));
    }

    @Override
    public List<Reserva> getReservas() {
        return lectura(c -> new ReservaDao(c).listar());
    }

    @Override
    public void cancelarReserva(Reserva reserva, Funcionario funcionario) {
        if (reserva == null || reserva.getId() == null) throw error(VALIDATION, "Debe seleccionar una reserva");
        String idReserva = reserva.getId();
        String idFuncionario = funcionario == null ? null : funcionario.getId();
        transaccion(c -> {
            ReservaDao reservas = new ReservaDao(c);
            // Todo se decide con lo guardado en MySQL, nunca con los datos de la copia recibida.
            Reserva guardada = reservas.buscarParaActualizar(idReserva)
                    .orElseThrow(() -> error(NOT_FOUND, "La reserva ya no existe"));
            if (idFuncionario == null || guardada.getFuncionario() == null
                    || !idFuncionario.equals(guardada.getFuncionario().getId()))
                throw error(FORBIDDEN, "La reserva no pertenece al funcionario autenticado");
            if (guardada.getEstado() != EstadoReserva.ACTIVA)
                throw error(CONFLICT, "La reserva ya está cancelada");
            if (guardada.getFecha() == null || !guardada.getFecha().isAfter(LocalDate.now()))
                throw error(VALIDATION, "Solamente se pueden cancelar reservas futuras");
            reservas.cancelar(idReserva); // cambia el estado: la reserva no se elimina
            return null;
        });
    }

    private static void validarReserva(Funcionario funcionario, String actividad, LocalDate fecha,
                                       LocalTime inicio, LocalTime fin, List<Categoria> categorias) {
        if (funcionario == null || funcionario.getId() == null || funcionario.getId().isBlank())
            throw error(VALIDATION, "Debe ingresar como funcionario");
        if (actividad == null || actividad.isBlank()) throw error(VALIDATION, "La actividad es obligatoria");
        if (actividad.trim().length() > MAX_TEXTO)
            throw error(VALIDATION, "La actividad no puede superar " + MAX_TEXTO + " caracteres");
        if (fecha == null) throw error(VALIDATION, "La fecha es obligatoria");
        if (fecha.isBefore(LocalDate.now())) throw error(VALIDATION, "La fecha no puede estar en el pasado");
        if (inicio == null || fin == null) throw error(VALIDATION, "Debe indicar el horario");
        if (!fin.isAfter(inicio)) throw error(VALIDATION, "La hora final debe ser posterior a la inicial");
        if (fecha.equals(LocalDate.now()) && !inicio.isAfter(LocalTime.now()))
            throw error(VALIDATION, "La hora inicial debe estar en el futuro");
        if (categorias == null || categorias.isEmpty())
            throw error(VALIDATION, "Debe seleccionar al menos una categoría");
        if (categorias.stream().anyMatch(c -> c == null || c.getId() == null))
            throw error(VALIDATION, "La selección contiene una categoría inválida");
        if (categorias.stream().map(Categoria::getId).distinct().count() != categorias.size())
            throw error(VALIDATION, "No debe repetir categorías");
    }


    @Override
    public List<List<String>> calendarizarRecursos(LocalDate fecha, List<Recurso> recursos, List<LocalTime> horas) {
        if (fecha == null || recursos == null || horas == null)
            throw error(VALIDATION, "Debe indicar la fecha, los recursos y las horas");
        if (recursos.stream().anyMatch(r -> r == null || r.getId() == null) || horas.stream().anyMatch(Objects::isNull))
            throw error(VALIDATION, "Los recursos y las horas no pueden ser nulos");
        List<String> ids = recursos.stream().map(Recurso::getId).distinct().toList();
        // Una sola consulta con todas las ocupaciones del día; la matriz se arma en memoria.
        List<ReservaDao.Ocupacion> ocupaciones = ids.isEmpty() ? List.of()
                : lectura(c -> new ReservaDao(c).ocupaciones(fecha, ids));
        List<List<String>> matriz = new ArrayList<>();
        for (LocalTime hora : horas) {
            List<String> fila = new ArrayList<>();
            for (Recurso recurso : recursos) {
                fila.add(ocupaciones.stream()
                        .filter(o -> o.recursoId().equals(recurso.getId())
                                && !hora.isBefore(o.inicio()) && hora.isBefore(o.fin()))
                        .findFirst()
                        .map(o -> o.actividad() + " - " + o.funcionario())
                        .orElse(""));
            }
            matriz.add(fila);
        }
        return matriz;
    }

    @Override
    public Map<String, Integer> estadisticasRecursos(LocalDate desde, LocalDate hasta) {
        validarPeriodo(desde, hasta);
        Map<String, Integer> porCategoria = lectura(c -> new ReservaDao(c).contarRecursosPorCategoria(desde, hasta));
        return porCategoria.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (primero, segundo) -> primero, LinkedHashMap::new));
    }

    @Override
    public Map<String, Integer> estadisticasActividades(LocalDate desde, LocalDate hasta) {
        validarPeriodo(desde, hasta);
        return lectura(c -> new ReservaDao(c).contarReservasPorSemana(desde, hasta));
    }

    private static void validarPeriodo(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) throw error(VALIDATION, "Debe indicar las fechas desde y hasta");
        if (hasta.isBefore(desde))
            throw error(VALIDATION, "La fecha hasta no puede ser anterior a la fecha desde");
    }


    private static void validarId(String id) {
        if (id == null || id.isBlank()) throw error(VALIDATION, "El ID es obligatorio");
        String limpio = id.trim();
        if (limpio.length() > MAX_ID)
            throw error(VALIDATION, "El ID no puede superar " + MAX_ID + " caracteres");
        if (!limpio.matches("[A-Za-z0-9_-]+"))
            throw error(VALIDATION, "El ID solo puede contener letras, números, guion y guion bajo");
    }

    private static String validarDescripcion(String descripcion) {
        if (descripcion == null || descripcion.isBlank()) throw error(VALIDATION, "La descripción es obligatoria");
        String limpia = descripcion.trim();
        if (limpia.length() > MAX_TEXTO)
            throw error(VALIDATION, "La descripción no puede superar " + MAX_TEXTO + " caracteres");
        return limpia;
    }

    private static boolean mismaCategoria(Categoria primera, Categoria segunda) {
        return primera != null && segunda != null && primera.getId() != null
                && primera.getId().equals(segunda.getId());
    }

    private static String normalizar(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase();
    }

    private static ServiceException error(String codigo, String mensaje) {
        return new ServiceException(codigo, mensaje);
    }

    private <T> T transaccion(Database.Work<T> trabajo) {
        try {
            return db.transaction(trabajo);
        } catch (SQLException e) {
            throw traducir(e);
        }
    }

    private <T> T transaccion(int aislamiento, Database.Work<T> trabajo) {
        try {
            return db.transaction(aislamiento, trabajo);
        } catch (SQLException e) {
            throw traducir(e);
        }
    }

    private <T> T lectura(Database.Work<T> trabajo) {
        try {
            return db.read(trabajo);
        } catch (SQLException e) {
            throw traducir(e);
        }
    }

    private static ServiceException traducir(SQLException e) {
        return switch (e.getErrorCode()) {
            case 1062 -> error(CONFLICT, "Ya existe un registro con ese ID");
            case 1451 -> error(CONFLICT, "No se puede borrar: el registro está siendo utilizado");
            case 1452 -> error(NOT_FOUND, "Un dato relacionado ya no existe");
            case 1406 -> error(VALIDATION, "Un dato excede la longitud permitida");
            case 1205, 1213 -> error(CONFLICT, "Otra operación está usando los mismos datos; intente de nuevo");
            default -> {
                LOG.log(Level.SEVERE, "Error de base de datos (código " + e.getErrorCode()
                        + ", estado " + e.getSQLState() + ")", e);
                yield error(INTERNAL, "Error al acceder a la base de datos");
            }
        };
    }
}
