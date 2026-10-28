package proyecto.presentation.categorias;

import proyecto.logic.Categoria;
import proyecto.logic.ReservaService;
import proyecto.logic.Sesion;
import javax.swing.SwingWorker;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import proyecto.presentation.PdfReportes;

import javax.swing.JOptionPane;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.nio.file.Path;

public class Controller implements ActionListener {
    private final Model model;
    private final View view;
    private final ReservaService service;
    private boolean ocupado;

    private <T> void ejecutar(Callable<T> tarea, Consumer<T> publicar, boolean escritura) {
        if (ocupado) return;
        var usuario = Sesion.getUsuario();
        ocupado = true;
        view.setOcupado(true);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return tarea.call(); }
            @Override protected void done() {
                ocupado = false;
                if (Sesion.getUsuario() != usuario) return;
                view.setOcupado(false);
                try { publicar.accept(get()); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    view.mostrarError("Operación interrumpida. Consulte los datos antes de repetirla.");
                } catch (ExecutionException e) {
                    view.mostrarError("No se pudo completar la operación: " + e.getCause().getMessage()
                            + (escritura ? "\nBusque de nuevo para comprobar el resultado antes de repetirla." : ""));
                }
            }
        }.execute();
    }

    public Controller(Model model, View view, ReservaService service) {
        this.model = model;
        this.view = view;
        this.service = service;
        model.addPropertyChangeListener(view);
        view.setController(this);
        buscar();
    }

    private void buscar() {
        String filtro = view.getBuscarDescripcion();
        ejecutar(() -> List.copyOf(service.buscarCategorias(filtro)), model::setList, false);
    }

    private void guardar() {
        Categoria seleccionada = view.getSeleccionado();
        String descripcion = view.getDescripcion();
        if (descripcion == null || descripcion.isBlank()) {
            view.mostrarError("La descripción es obligatoria"); return;
        }
        ejecutar(() -> service.guardarCategoria(seleccionada, descripcion), guardada -> {
            view.limpiarFiltros();
            model.setCurrent(null);
            view.mostrarMensaje("Categoría guardada correctamente");
            buscar();
        }, true);
    }

    private void borrar() {
        Categoria seleccionada = view.getSeleccionado();
        if (seleccionada == null) { view.mostrarError("Debe seleccionar una categoría"); return; }
        int respuesta = JOptionPane.showConfirmDialog(view.getPanel(),
                "¿Desea borrar la categoría \"" + seleccionada.getDescripcion() + "\"?",
                "Confirmar", JOptionPane.YES_NO_OPTION);
        if (respuesta != JOptionPane.YES_OPTION) return;
        ejecutar(() -> {
            service.borrarCategoria(seleccionada);
            return null;
        }, resultado -> {
            model.setCurrent(null);
            view.mostrarMensaje("Categoría borrada correctamente");
            buscar();
        }, true);
    }

    private void limpiar() {
        view.limpiarFiltros();
        model.setCurrent(null);
        buscar();
    }

    private void imprimir() {
        List<Categoria> categorias = List.copyOf(model.getList());
        ejecutar(() -> {
            Path archivo = PdfReportes.categorias(categorias, Path.of("reportes", "categorias.pdf"));
            PdfReportes.abrir(archivo);
            return archivo;
        }, archivo -> view.mostrarMensaje("Reporte generado en: " + archivo.toAbsolutePath()), false);
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        if (ocupado) return;
        Object source = event.getSource();
        if (source == view.getBuscarButton()) buscar();
        else if (source == view.getImprimirButton()) imprimir();
        else if (source == view.getGuardarButton()) guardar();
        else if (source == view.getBorrarButton()) borrar();
        else if (source == view.getLimpiarButton()) limpiar();
        else buscar();
    }
}
