package proyecto.presentation.recursos;

import proyecto.logic.Categoria;
import proyecto.logic.Recurso;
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
    private boolean categoriasCargadas;

    private <T> void ejecutar(Callable<T> tarea, Consumer<T> publicar, boolean escritura) {
        if (ocupado) return;
        var usuario = Sesion.getUsuario();
        ocupado = true;
        view.setOcupado(true);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return tarea.call(); }
            @Override protected void done() {
                if (Sesion.getUsuario() != usuario) return;
                try { publicar.accept(get()); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    view.mostrarError("Operación interrumpida. Consulte los datos antes de repetirla.");
                } catch (ExecutionException e) {
                    view.mostrarError("No se pudo completar la operación: " + e.getCause().getMessage()
                            + (escritura ? "\nBusque de nuevo antes de repetirla." : ""));
                } finally { ocupado = false; view.setOcupado(false); }
            }
        }.execute();
    }

    private record Datos(List<Categoria> categorias, List<Recurso> recursos) { }

    public Controller(Model model, View view, ReservaService service) {
        this.model = model;
        this.view = view;
        this.service = service;
        model.addPropertyChangeListener(view);
        view.setController(this);
        buscar();
    }

    private void buscar() {
        Categoria categoria = view.getCategoriaFiltro();
        String descripcion = view.getDescripcionFiltro();
        ejecutar(() -> new Datos(List.copyOf(service.buscarCategorias("")),
                List.copyOf(service.buscarRecursos(categoria, descripcion))), datos -> {
            model.setCategories(datos.categorias());
            model.setList(datos.recursos());
            categoriasCargadas = true;
        }, false);
    }

    private void guardar() {
        if (!categoriasCargadas) { view.mostrarError("Pulse Buscar para cargar las categorías primero"); return; }
        Recurso seleccionado = view.getSeleccionado();
        String id = view.getId(), descripcion = view.getDescripcion();
        Categoria categoria = view.getCategoria();
        ejecutar(() -> service.guardarRecurso(seleccionado, id, categoria, descripcion), guardado -> {
            view.limpiarFiltros();
            model.setCurrent(null);
            view.mostrarMensaje("Recurso guardado correctamente");
            javax.swing.SwingUtilities.invokeLater(this::buscar);
        }, true);
    }

    private void borrar() {
        Recurso seleccionado = view.getSeleccionado();
        if (seleccionado == null) {
            view.mostrarError("Debe seleccionar un recurso");
            return;
        }
        int respuesta = JOptionPane.showConfirmDialog(view.getPanel(),
                "¿Desea borrar el recurso \"" + seleccionado.getDescripcion() + "\"?",
                "Confirmar", JOptionPane.YES_NO_OPTION);
        if (respuesta != JOptionPane.YES_OPTION) return;
        ejecutar(() -> {
            service.borrarRecurso(seleccionado);
            return null;
        }, resultado -> {
            model.setCurrent(null);
            view.mostrarMensaje("Recurso borrado correctamente");
            javax.swing.SwingUtilities.invokeLater(this::buscar);
        }, true);
    }

    private void limpiar() {
        view.limpiarFiltros();
        model.setCurrent(null);
        buscar();
    }

    private void imprimir() {
        List<Recurso> recursos = List.copyOf(model.getList());
        ejecutar(() -> {
            Path archivo = PdfReportes.recursos(recursos, Path.of("reportes", "recursos.pdf"));
            PdfReportes.abrir(archivo);
            return archivo;
        }, archivo -> view.mostrarMensaje("Reporte generado en: " + archivo.toAbsolutePath()), false);
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        if (ocupado) return;
        Object source = event.getSource();
        if (source == view.getBuscarFld()) buscar();
        else if (source == view.getGuardarFld()) guardar();
        else if (source == view.getBorrarFld()) borrar();
        else if (source == view.getLimpiarFld()) limpiar();
        else if (source == view.getImprimirFld()) imprimir();
        else buscar();
    }
}
