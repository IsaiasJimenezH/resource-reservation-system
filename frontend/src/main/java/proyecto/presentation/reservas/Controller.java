package proyecto.presentation.reservas;

import proyecto.logic.Funcionario;
import proyecto.logic.Reserva;
import proyecto.logic.ReservaExtraccion;
import proyecto.logic.ReservaService;
import javax.swing.SwingWorker;
import java.util.concurrent.ExecutionException;
import proyecto.logic.Categoria;
import proyecto.logic.Sesion;
import proyecto.logic.Usuario;
import proyecto.presentation.PdfReportes;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class Controller implements ActionListener {
    private final Model model;
    private final View view;
    private final ReservaService service;
    private Funcionario funcionario;
    private boolean cargando;

    public Controller(Model model, View view, ReservaService service) throws Exception {
        this.model = model;
        this.view = view;
        this.service = service;
        if (Sesion.getUsuario() == null) throw new Exception("No hay una sesión activa");
        model.addPropertyChangeListener(view);
        view.setController(this);
        cargar();
    }

    private Funcionario obtenerFuncionarioAutenticado(Usuario usuario) throws Exception {
        if (usuario == null) throw new Exception("No hay una sesión activa");
        return service.getFuncionarios().stream()
                .filter(item -> item.getId().equals(usuario.getId()))
                .findFirst()
                .orElseThrow(() -> new Exception("El usuario autenticado no es funcionario"));
    }

    private void cargar() {
        if (cargando) return;
        Usuario usuario = Sesion.getUsuario();
        cargando = true;
        view.setCargando(true);
        new SwingWorker<DatosIniciales, Void>() {
            @Override protected DatosIniciales doInBackground() throws Exception {
                Funcionario actual = obtenerFuncionarioAutenticado(usuario);
                return new DatosIniciales(actual, List.copyOf(service.getCategorias()),
                        List.copyOf(service.reservasDe(actual)));
            }
            @Override protected void done() {
                cargando = false;
                if (Sesion.getUsuario() != usuario) return;
                view.setCargando(false);
                try {
                    DatosIniciales datos = get();
                    funcionario = datos.funcionario();
                    model.setCategories(datos.categorias());
                    model.setList(datos.reservas());
                    view.getReservarFld().setText("Reservar");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    falloCarga("Se interrumpió la carga");
                } catch (ExecutionException e) {
                    falloCarga(e.getCause().getMessage());
                }
            }
        }.execute();
    }

    private record DatosIniciales(Funcionario funcionario, List<Categoria> categorias, List<Reserva> reservas) { }

    private void falloCarga(String mensaje) {
        view.getReservarFld().setText("Reintentar carga");
        view.mostrarError("No se pudieron cargar las reservas: " + mensaje
                + "\nPulse Reintentar carga para volver a consultar.");
    }

    private void reservar() {
        try {
            String actividad = view.getActividad();
            LocalDate fecha = view.getFecha();
            LocalTime inicio = view.getHoraInicio(), fin = view.getHoraFin();
            List<Categoria> categorias = List.copyOf(view.getCategoriasSeleccionadas());
            if (actividad.isBlank() || fecha == null || inicio == null || fin == null
                    || !inicio.isBefore(fin) || categorias.isEmpty()) {
                view.mostrarError("Complete la actividad, fecha, horario válido y categorías");
                return;
            }
            ejecutarCambio(() -> service.reservar(funcionario, actividad, fecha, inicio, fin, categorias), true);
        } catch (Exception exception) {
            view.mostrarError(exception.getMessage());
        }
    }

    private void cancelar() {
        Reserva reserva = view.getReservaSeleccionada();
        if (reserva == null) {
            view.mostrarError("Debe seleccionar una reserva");
            return;
        }
        int respuesta = javax.swing.JOptionPane.showConfirmDialog(
                view.getPanel(), "¿Desea cancelar la reserva " + reserva.getId() + "?",
                "Confirmar", javax.swing.JOptionPane.YES_NO_OPTION);
        if (respuesta != javax.swing.JOptionPane.YES_OPTION) return;

        ejecutarCambio(() -> { service.cancelarReserva(reserva, funcionario); return reserva; }, false);
    }

    private void ejecutarCambio(java.util.concurrent.Callable<Reserva> operacion, boolean creando) {
        if (cargando) return;
        Usuario usuario = Sesion.getUsuario();
        cargando = true;
        view.setCargando(true);
        new SwingWorker<Reserva, Void>() {
            @Override protected Reserva doInBackground() throws Exception { return operacion.call(); }
            @Override protected void done() {
                cargando = false;
                if (Sesion.getUsuario() != usuario) return;
                view.setCargando(false);
                try {
                    Reserva resultado = get();
                    if (creando) { model.setCurrent(resultado); view.limpiar(); }
                    view.mostrarMensaje(creando ? "Reserva guardada correctamente" : "Reserva cancelada correctamente");
                    // La escritura ya fue confirmada; refrescar es una operación separada.
                    funcionario = null;
                    cargar();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    resultadoIncierto("Se interrumpió la operación");
                } catch (ExecutionException e) {
                    resultadoIncierto(e.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void resultadoIncierto(String mensaje) {
        funcionario = null;
        view.getReservarFld().setText("Reintentar carga");
        view.mostrarError("No se pudo confirmar la operación: " + mensaje
                + "\nRecargue y revise sus reservas antes de repetirla.");
    }

    private void imprimir() {
        List<Reserva> reservas = List.copyOf(model.getList());
        ejecutarConsulta(() -> {
            Path archivo = PdfReportes.reservas(
                    reservas, Path.of("reportes", "reservas.pdf"));
            PdfReportes.abrir(archivo);
            return archivo;
        }, archivo -> view.mostrarMensaje("Reporte generado correctamente en " + archivo.toAbsolutePath()),
                "No se pudo generar o abrir el reporte");
    }

    private void extraer() {
        String frase = view.getFrase();
        if (frase == null || frase.isBlank()) {
            view.mostrarError("Escriba una frase antes de extraer la reserva");
            return;
        }
        ejecutarConsulta(() -> service.extraerReserva(frase), this::aplicarExtraccion,
                "No se pudo extraer la reserva");
    }

    private <T> void ejecutarConsulta(java.util.concurrent.Callable<T> tarea,
                                     java.util.function.Consumer<T> publicar, String error) {
        if (cargando) return;
        Usuario usuario = Sesion.getUsuario();
        cargando = true;
        view.setCargando(true);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return tarea.call(); }
            @Override protected void done() {
                cargando = false;
                if (Sesion.getUsuario() != usuario) return;
                view.setCargando(false);
                try { publicar.accept(get()); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    view.mostrarError(error + ": operación interrumpida");
                } catch (ExecutionException e) {
                    view.mostrarError(error + ": " + e.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void aplicarExtraccion(ReservaExtraccion resultado) {
        try {
            if (resultado == null || resultado.getActividad() == null || resultado.getFecha() == null
                    || resultado.getHoraInicio() == null || resultado.getHoraFinal() == null)
                throw new Exception("La frase no contiene actividad, fecha y horario completos");
            if (resultado.getCategoriasRecurso() == null)
                throw new Exception("La respuesta no contiene categorías");

            List<proyecto.logic.Categoria> seleccionadas = new ArrayList<>();
            for (String descripcion : resultado.getCategoriasRecurso()) {
                model.getCategories().stream()
                        .filter(c -> c.getDescripcion().equalsIgnoreCase(descripcion))
                        .findFirst().ifPresent(seleccionadas::add);
            }
            if (seleccionadas.isEmpty())
                throw new Exception("La IA no identificó ninguna categoría registrada");

            view.cargarExtraccion(resultado.getActividad(), LocalDate.parse(resultado.getFecha()),
                    LocalTime.parse(resultado.getHoraInicio()), LocalTime.parse(resultado.getHoraFinal()),
                    seleccionadas);
            view.mostrarMensaje("Información extraída correctamente. Revísela antes de reservar");
        } catch (Exception exception) {
            view.mostrarError("No se pudo extraer la reserva: " + exception.getMessage());
        }
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        if (cargando) return;
        if (funcionario == null) {
            if (event.getSource() == view.getReservarFld()) cargar();
            else view.mostrarError("Primero debe completar la carga de reservas");
            return;
        }
        if (event.getSource() == view.getReservarFld()) reservar();
        else if (event.getSource() == view.getCancelarReservaFld()) cancelar();
        else if (event.getSource() == view.getLimpiarFld()) view.limpiar();
        else if (event.getSource() == view.getImprimirFld()) imprimir();
        else if (event.getSource() == view.getExtraerFld()) extraer();
    }
}
