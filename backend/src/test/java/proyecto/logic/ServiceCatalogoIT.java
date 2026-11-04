package proyecto.logic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import proyecto.data.BaseMySql;
import proyecto.data.UsuarioDao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


class ServiceCatalogoIT extends BaseMySql {
    private Service service() {
        return new Service(db);
    }

    private void crearAdmin(String id, String clave) throws SQLException {
        db.transaction(c -> {
            new UsuarioDao(c).insertar(id, PasswordHasher.hash(clave), Rol.ADMINISTRADOR);
            return null;
        });
    }

    private static void assertCodigo(String esperado, Executable accion) {
        ServiceException error = assertThrows(ServiceException.class, accion);
        assertEquals(esperado, error.getCodigo(), error.getMessage());
    }

    private static List<String> ids(List<?> lista) {
        return lista.stream().map(o -> switch (o) {
            case Categoria c -> c.getId();
            case Recurso r -> r.getId();
            case Funcionario f -> f.getId();
            default -> throw new IllegalArgumentException();
        }).toList();
    }


    @Test
    void ingresaComoAdministradorYComoFuncionarioNuevo() throws Exception {
        crearAdmin("111", "claveAdmin");
        Service s = service();
        Usuario admin = s.login("111", "claveAdmin");
        assertEquals(Rol.ADMINISTRADOR, admin.getRol());
        assertFalse(admin instanceof Funcionario);
        assertNull(admin.getClave(), "el Service nunca devuelve la clave ni su hash");

        s.guardarFuncionario(null, "222", "Ana Mora", "8888-0000");
        Funcionario funcionario = assertInstanceOf(Funcionario.class, s.login("222", "222"));
        assertEquals("Ana Mora", funcionario.getNombre());
        assertEquals(Rol.FUNCIONARIO, funcionario.getRol());
        assertNull(funcionario.getClave());
    }

    @Test
    void rechazaCredencialesInvalidasConElMismoMensaje() throws Exception {
        crearAdmin("111", "claveAdmin");
        Service s = service();
        ServiceException claveErrada = assertThrows(ServiceException.class, () -> s.login("111", "incorrecta"));
        ServiceException noExiste = assertThrows(ServiceException.class, () -> s.login("fantasma", "incorrecta"));
        assertEquals("AUTH", claveErrada.getCodigo());
        assertEquals("AUTH", noExiste.getCodigo());
        assertEquals(claveErrada.getMessage(), noExiste.getMessage(), "no debe revelar si el ID existe");
        assertCodigo("VALIDATION", () -> s.login("", "x"));
    }

    @Test
    void laClaveSeGuardaConHashYNuncaEnTextoPlano() throws Exception {
        service().guardarFuncionario(null, "222", "Ana Mora", "8888-0000");
        String guardada = db.read(c -> {
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT clave FROM usuario WHERE id = '222'")) {
                rs.next();
                return rs.getString(1);
            }
        });
        assertNotEquals("222", guardada);
        assertTrue(guardada.startsWith("pbkdf2_sha256$"));
        assertTrue(PasswordHasher.verify("222", guardada));
    }

    @Test
    void cambiaLaClaveYSeConservaEntreInstanciasDeService() throws Exception {
        crearAdmin("111", "111");
        Service a = service();
        a.changePassword(a.login("111", "111"), "111", "nueva");
        Service b = service(); // otra instancia: demuestra que está en MySQL y no en memoria
        assertEquals("111", b.login("111", "nueva").getId());
        assertCodigo("AUTH", () -> b.login("111", "111"));
    }

    @Test
    void cambiarLaClaveExigeLaActualYSoloUsaElIdDeLaCopia() throws Exception {
        crearAdmin("111", "111");
        Service s = service();
        Usuario copia = new Usuario("111", null, Rol.ADMINISTRADOR);
        assertCodigo("AUTH", () -> s.changePassword(copia, "incorrecta", "nueva"));
        assertNotNull(s.login("111", "111"), "una clave actual errada no cambia nada");
        s.changePassword(copia, "111", "nueva");
        assertNull(copia.getClave(), "la copia recibida no se modifica");
        assertNotNull(s.login("111", "nueva"));
        assertCodigo("NOT_FOUND", () -> s.changePassword(new Usuario("fantasma", null, Rol.FUNCIONARIO), "x", "y"));
    }



    @Test
    void creaBuscaModificaYBorraFuncionarioConPersistencia() throws Exception {
        Service s = service();
        Funcionario creado = s.guardarFuncionario(null, "333", "María Pérez", "8888-9999");
        assertEquals("333", s.buscarFuncionarios("33", "maría").get(0).getId());
        assertEquals("María Pérez", service().getFuncionarios().get(0).getNombre(), "las tildes deben volver iguales");
        s.guardarFuncionario(creado, "333", "María Sol Pérez", "2222-3333");
        assertEquals("María Sol Pérez", service().buscarFuncionarios("333", "").get(0).getNombre());
        s.borrarFuncionario(creado);
        assertEquals(0, s.buscarFuncionarios("333", "").size());
        assertCodigo("AUTH", () -> s.login("333", "333")); // su usuario también se borró
    }

    @Test
    void modificaYBorraFuncionarioPorIdUsandoUnaCopia() throws Exception {
        Service s = service();
        s.guardarFuncionario(null, "333", "Ana", "88889999");
        Funcionario copia = new Funcionario("333", "Nombre viejo", "0000");
        s.guardarFuncionario(copia, "333", "Nombre nuevo", "22223333");
        assertEquals("Nombre nuevo", service().buscarFuncionarios("333", "").get(0).getNombre());
        s.borrarFuncionario(copia);
        assertTrue(service().buscarFuncionarios("333", "").isEmpty());
    }

    @Test
    void rechazaIdRepetidoYDatosInvalidos() throws Exception {
        crearAdmin("111", "x");
        Service s = service();
        s.guardarFuncionario(null, "222", "Ana", "88889999");
        assertCodigo("CONFLICT", () -> s.guardarFuncionario(null, "222", "Otro", "88889999"));
        assertCodigo("CONFLICT", () -> s.guardarFuncionario(null, "111", "Impostor", "88889999"));
        assertCodigo("VALIDATION", () -> s.guardarFuncionario(null, "333", "", "teléfono"));
        assertEquals(1, s.getFuncionarios().size());
    }

    @Test
    void unFuncionarioInexistenteNoSeModificaNiSeBorra() throws Exception {
        Service s = service();
        Funcionario fantasma = new Funcionario("999", "Fantasma", "1111");
        assertCodigo("NOT_FOUND", () -> s.guardarFuncionario(fantasma, "999", "Nuevo", "8888"));
        assertCodigo("NOT_FOUND", () -> s.borrarFuncionario(fantasma));
    }

    @Test
    void unFuncionarioConReservasNoSePuedeBorrar() throws Exception {
        Service s = service();
        Funcionario f = s.guardarFuncionario(null, "333", "Ana", "88889999");
        db.transaction(c -> {
            crearReserva(c, "RES-000001", "333");
            return null;
        });
        assertCodigo("CONFLICT", () -> s.borrarFuncionario(f));
        assertEquals(1, s.buscarFuncionarios("333", "").size());
        assertNotNull(s.login("333", "333"), "no debe quedar borrado a medias (solo el usuario)");
    }


    @Test
    void asignaIdsConsecutivosYPersisteCategorias() throws Exception {
        Service s = service();
        Categoria sala = s.guardarCategoria(null, "  Sala  ");
        Categoria laptop = s.guardarCategoria(null, "Laptop");
        assertEquals("CAT-000001", sala.getId());
        assertEquals("CAT-000002", laptop.getId());
        assertEquals("Sala", sala.getDescripcion(), "se guardan sin espacios sobrantes");
        assertEquals(List.of("CAT-000002"), ids(s.buscarCategorias("LAP")));
        s.guardarCategoria(sala, "Sala grande");
        assertEquals("Sala grande", service().getCategorias().get(0).getDescripcion());
    }

    @Test
    void modificaYBorraCategoriaPorIdUsandoUnaCopia() throws Exception {
        Service s = service();
        Categoria original = s.guardarCategoria(null, "Sala");
        Categoria copia = new Categoria(original.getId(), "Descripción vieja");
        s.guardarCategoria(copia, "Sala nueva");
        assertEquals("Sala nueva", service().getCategorias().get(0).getDescripcion());
        s.borrarCategoria(copia);
        assertTrue(service().getCategorias().isEmpty());
        assertCodigo("NOT_FOUND", () -> s.borrarCategoria(copia));
        assertCodigo("NOT_FOUND", () -> s.guardarCategoria(copia, "Ya no existe"));
    }

    @Test
    void unaCategoriaConRecursosNoSePuedeBorrar() throws Exception {
        Service s = service();
        Categoria sala = s.guardarCategoria(null, "Sala");
        Recurso recurso = s.guardarRecurso(null, "REC-001", sala, "Sala 1");
        assertCodigo("CONFLICT", () -> s.borrarCategoria(sala));
        s.borrarRecurso(recurso);
        s.borrarCategoria(sala);
        assertTrue(s.getCategorias().isEmpty());
    }


    @Test
    void creaBuscaModificaYPersisteRecursos() throws Exception {
        Service s = service();
        Categoria categoria = s.guardarCategoria(null, "Equipo portátil");
        Recurso creado = s.guardarRecurso(null, "REC-001", categoria, "Laptop Windows");
        assertEquals("REC-001", s.buscarRecursos(categoria, "wind").get(0).getId());
        assertEquals("Equipo portátil", creado.getCategoria().getDescripcion());
        s.guardarRecurso(creado, "REC-001", categoria, "Laptop Windows 11");
        assertEquals("Laptop Windows 11", service().buscarRecursos(null, "windows 11").get(0).getDescripcion());
    }

    @Test
    void buscarRecursosFiltraPorCategoria() throws Exception {
        Service s = service();
        Categoria sala = s.guardarCategoria(null, "Sala");
        Categoria laptop = s.guardarCategoria(null, "Laptop");
        s.guardarRecurso(null, "R-SALA", sala, "Sala 1");
        s.guardarRecurso(null, "R-LAP", laptop, "Laptop 1");
        assertEquals(List.of("R-LAP"), ids(s.buscarRecursos(laptop, "")));
        assertEquals(List.of("R-LAP", "R-SALA"), ids(s.buscarRecursos(null, "")));
    }

    @Test
    void rechazaRecursoRepetidoYPermiteBorrarlo() throws Exception {
        Service s = service();
        Categoria categoria = s.guardarCategoria(null, "Sala");
        Recurso recurso = s.guardarRecurso(null, "REC-001", categoria, "Sala de juntas");
        assertCodigo("CONFLICT", () -> s.guardarRecurso(null, "REC-001", categoria, "Duplicado"));
        s.borrarRecurso(recurso);
        assertEquals(0, s.buscarRecursos(null, "").size());
    }

    @Test
    void recursoConCategoriaInexistenteSeRechaza() throws Exception {
        Service s = service();
        Categoria ajena = new Categoria("CAT-999999", "Ajena");
        assertCodigo("NOT_FOUND", () -> s.guardarRecurso(null, "R1", ajena, "Sala"));
        assertTrue(s.getRecursos().isEmpty());
    }

    @Test
    void modificaYBorraRecursoPorIdUsandoCopias() throws Exception {
        Service s = service();
        Categoria original = s.guardarCategoria(null, "Sala");
        Categoria copia = new Categoria(original.getId(), "Descripción vieja");
        s.guardarRecurso(null, "R1", copia, "Recurso");
        s.guardarRecurso(new Recurso("R1", copia, "Viejo"), "R1", copia, "Actualizado");
        assertEquals("Actualizado", service().getRecursos().get(0).getDescripcion());
        assertEquals("Sala", service().getRecursos().get(0).getCategoria().getDescripcion(),
                "la categoría sale de MySQL, no de la copia recibida");
        s.borrarRecurso(new Recurso("R1", copia, "Copia"));
        assertTrue(service().getRecursos().isEmpty());
    }

    @Test
    void unRecursoAsignadoAUnaReservaNoSePuedeBorrar() throws Exception {
        Service s = service();
        Categoria sala = s.guardarCategoria(null, "Sala");
        Recurso recurso = s.guardarRecurso(null, "R1", sala, "Sala 1");
        s.guardarFuncionario(null, "333", "Ana", "88889999");
        db.transaction(c -> {
            crearReserva(c, "RES-000001", "333");
            ejecutar(c, "INSERT INTO reserva_recurso (reserva_id, recurso_id) VALUES (?, ?)", "RES-000001", "R1");
            return null;
        });
        assertCodigo("CONFLICT", () -> s.borrarRecurso(recurso));
        assertEquals(1, s.getRecursos().size());
    }


    @Test
    void extraerReservaSinCategoriasEsUnErrorDeValidacion() {
        assertCodigo("VALIDATION", () -> service().extraerReserva("reunión mañana"));
    }

    @Test
    void lasOperacionesDeReservasTodaviaNoEstanImplementadas() {
        assertCodigo("NOT_IMPLEMENTED", () -> service().getReservas());
    }


    @Test
    void ochoClientesCreanCategoriasAlMismoTiempoSinRepetirIds() throws Exception {
        Service compartido = service(); // UNA instancia usada por todos los hilos: debe ser thread-safe
        int hilos = 8, porHilo = 3;
        List<String> obtenidos = Collections.synchronizedList(new ArrayList<>());
        ejecutarEnParalelo(hilos, () -> {
            for (int i = 0; i < porHilo; i++) obtenidos.add(compartido.guardarCategoria(null, "Cat").getId());
            return null;
        });
        List<String> esperados = new ArrayList<>();
        for (int n = 1; n <= hilos * porHilo; n++) esperados.add(String.format("CAT-%06d", n));
        assertEquals(esperados, obtenidos.stream().sorted().toList());
        assertEquals(hilos * porHilo, compartido.getCategorias().size());
    }

    @Test
    void dosClientesCreanElMismoFuncionarioYSoloUnoLoLogra() throws Exception {
        Service compartido = service();
        List<String> resultados = Collections.synchronizedList(new ArrayList<>());
        ejecutarEnParalelo(6, () -> {
            try {
                compartido.guardarFuncionario(null, "dup", "Duplicado", "8888-0000");
                resultados.add("OK");
            } catch (ServiceException e) {
                resultados.add(e.getCodigo());
            }
            return null;
        });
        assertEquals(1, resultados.stream().filter("OK"::equals).count(), resultados.toString());
        assertEquals(5, resultados.stream().filter("CONFLICT"::equals).count(), resultados.toString());
        assertEquals(1, compartido.getFuncionarios().size());
    }

    private static void ejecutarEnParalelo(int hilos, java.util.concurrent.Callable<Object> tarea) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<Object>> futuros = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                futuros.add(pool.submit(() -> {
                    salida.await();
                    return tarea.call();
                }));
            }
            salida.countDown();
            for (Future<Object> futuro : futuros) futuro.get(120, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }
}