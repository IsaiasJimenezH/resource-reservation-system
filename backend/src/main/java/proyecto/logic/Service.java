package proyecto.logic;

import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.service.AiServices;
import proyecto.data.CategoriaDao;
import proyecto.data.Database;
import proyecto.data.FuncionarioDao;
import proyecto.data.RecursoDao;
import proyecto.data.SecuenciaDao;
import proyecto.data.UsuarioDao;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;


public class Service implements ReservaService {
    private static final Logger LOG = Logger.getLogger(Service.class.getName());

    private static final String VALIDATION = "VALIDATION";
    private static final String NOT_FOUND = "NOT_FOUND";
    private static final String CONFLICT = "CONFLICT";
    private static final String AUTH = "AUTH";
    private static final String INTERNAL = "INTERNAL";
    private static final String NOT_IMPLEMENTED = "NOT_IMPLEMENTED";

    private static final String CREDENCIALES_INCORRECTAS = "ID o clave incorrectos";
    private static final int MAX_ID = 64;
    private static final int MAX_TEXTO = 255;
    private static final int MAX_TELEFONO = 30;
    private static final int MAX_CLAVE = 128;

    private final Database db;

    public Service(Database db) {
        this.db = Objects.requireNonNull(db, "db");
    }


    public Service() {
        this(Database.fromProperties());
    }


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
            OpenAiChatModel modelo = OpenAiChatModel.builder()
                    .baseUrl("http://langchain4j.dev/demo/openai/v1")
                    .apiKey("demo")
                    .modelName("gpt-4o-mini")
                    .build();
            ReservaExtractorService extractor = AiServices.create(ReservaExtractorService.class, modelo);
            resultado = extractor.extraer(frase.trim(), nombres, LocalDate.now().toString());
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Falló la extracción de la reserva con IA", e);
            throw error(INTERNAL, "No se pudo interpretar la frase con el servicio de IA");
        }
        if (resultado == null) throw error(VALIDATION, "La IA no devolvió información de la reserva");
        return resultado;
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
            // Como en el Proyecto 1, la clave inicial de un funcionario nuevo es su ID (guardada con hash).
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
            new UsuarioDao(c).borrar(id); // sale también su usuario, en la misma transacción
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
        throw pendiente("reservar");
    }

    @Override
    public List<Reserva> reservasDe(Funcionario funcionario) {
        throw pendiente("reservasDe");
    }

    @Override
    public List<Reserva> actividadesSemana(LocalDate fechaReferencia) {
        throw pendiente("actividadesSemana");
    }

    @Override
    public Map<String, Integer> estadisticasRecursos(LocalDate desde, LocalDate hasta) {
        throw pendiente("estadisticasRecursos");
    }

    @Override
    public Map<String, Integer> estadisticasActividades(LocalDate desde, LocalDate hasta) {
        throw pendiente("estadisticasActividades");
    }

    @Override
    public void cancelarReserva(Reserva reserva, Funcionario funcionario) {
        throw pendiente("cancelarReserva");
    }

    @Override
    public List<Reserva> getReservas() {
        throw pendiente("getReservas");
    }

    @Override
    public List<List<String>> calendarizarRecursos(LocalDate fecha, List<Recurso> recursos, List<LocalTime> horas) {
        throw pendiente("calendarizarRecursos");
    }

    private static ServiceException pendiente(String operacion) {
        return error(NOT_IMPLEMENTED, operacion + " todavía no está implementada con MySQL");
    }



    private static void validarId(String id) {
        if (id == null || id.isBlank()) throw error(VALIDATION, "El ID es obligatorio");
        String limpio = id.trim();
        if (limpio.length() > MAX_ID)
            throw error(VALIDATION, "El ID no puede superar " + MAX_ID + " caracteres");
        if (!limpio.matches("[A-Za-z0-9_-]+"))
            throw error(VALIDATION, "El ID solo puede contener letras, números, guion y guion bajo");
    }

    /** @return la descripción sin espacios sobrantes */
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