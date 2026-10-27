package proyecto.presentation.calendarizacion;

import proyecto.logic.Categoria;
import proyecto.logic.Recurso;
import proyecto.logic.ReservaService;
import proyecto.logic.Sesion;
import proyecto.logic.Usuario;
import javax.swing.SwingWorker;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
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
    private final CalendarizacionView view;
    private final ReservaService service;
    private final Reporte reporte;
    private boolean ocupado;
    private boolean categoriasCargadas;
    private LocalDate fechaCargada;
    private Categoria categoriaCargada;

    private static final List<LocalTime> HORAS = generarHoras();

    interface Reporte {
        Path generarYAbrir(LocalDate fecha, Categoria categoria, List<Recurso> recursos,
                           List<LocalTime> horas, List<List<String>> matriz) throws Exception;
    }

    public Controller(Model model, View view, ReservaService service) {
        this(model, (CalendarizacionView) view, service);
    }

    Controller(Model model, CalendarizacionView view, ReservaService service) {
        this(model, view, service, (fecha, categoria, recursos, horas, matriz) -> {
            Path archivo = PdfReportes.calendarizacion(fecha, categoria, recursos, horas, matriz,
                    Path.of("reportes", "calendarizacion.pdf"));
            PdfReportes.abrir(archivo);
            return archivo;
        });
    }

    Controller(Model model, CalendarizacionView view, ReservaService service, Reporte reporte) {
        this.model = model;
        this.view = view;
        this.service = service;
        this.reporte = reporte;
        model.addPropertyChangeListener(view);
        view.setController(this);
        cargarCategorias();
    }

    private void cargarCategorias() {
        ejecutar(() -> List.copyOf(service.getCategorias()), categorias -> {
            model.setCategorias(categorias);
            categoriasCargadas = true;
        });
    }

    private <T> void ejecutar(Callable<T> consulta, Consumer<T> publicar) {
        ejecutar(consulta, publicar, "No se pudo cargar la calendarización");
    }

    private <T> void ejecutar(Callable<T> consulta, Consumer<T> publicar, String error) {
        if (ocupado) return;
        Usuario usuario = Sesion.getUsuario();
        ocupado = true;
        view.setOcupado(true);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return consulta.call(); }
            @Override protected void done() {
                ocupado = false;
                if (Sesion.getUsuario() != usuario) return;
                view.setOcupado(false);
                try { publicar.accept(get()); }
                catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    view.mostrarError("Se interrumpió la operación de calendarización");
                } catch (ExecutionException exception) {
                    String mensaje = exception.getCause().getMessage();
                    view.mostrarError(mensaje == null ? error : error + ": " + mensaje);
                }
            }
        }.execute();
    }

    private record Resultado(List<Recurso> recursos, List<List<String>> matriz) { }

    private static List<LocalTime> generarHoras() {
        List<LocalTime> lista = new ArrayList<>();
        for (int hora = 6; hora <= 22; hora++) lista.add(LocalTime.of(hora, 0));
        return lista;
    }

    void cargar() {
        if (ocupado) return;
        if (!categoriasCargadas) { cargarCategorias(); return; }
        try {
            LocalDate fecha = view.getFecha();
            Categoria categoria = view.getCategoriaSeleccionada();
            if (fecha == null) throw new Exception("Debe seleccionar una fecha");
            if (categoria == null) throw new Exception("Debe seleccionar una categoría");

            ejecutar(() -> {
                List<Recurso> recursos = List.copyOf(service.buscarRecursos(categoria, ""));
                List<List<String>> matriz = service.calendarizarRecursos(fecha, recursos, HORAS)
                        .stream().map(List::copyOf).toList();
                return new Resultado(recursos, matriz);
            }, resultado -> {
                fechaCargada = fecha;
                categoriaCargada = categoria;
                model.setMatriz(resultado.recursos(), HORAS, resultado.matriz());
            });
        } catch (Exception exception) {
            view.mostrarError(exception.getMessage());
        }
    }

    void imprimir() {
        if (ocupado) return;
        try {
            if (model.getRecursos().isEmpty())
                throw new Exception("Primero debe cargar la calendarización");
            LocalDate fecha = fechaCargada;
            Categoria categoria = categoriaCargada;
            List<Recurso> recursos = List.copyOf(model.getRecursos());
            List<LocalTime> horas = List.copyOf(model.getHoras());
            List<List<String>> matriz = model.getMatriz().stream().map(List::copyOf).toList();
            ejecutar(() -> reporte.generarYAbrir(fecha, categoria, recursos, horas, matriz),
                    archivo -> view.mostrarMensaje("Reporte generado en: " + archivo.toAbsolutePath()),
                    "No se pudo generar o abrir el reporte");
        } catch (Exception exception) {
            view.mostrarError("No se pudo generar el reporte: " + exception.getMessage());
        }
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        if (event.getSource() == view.getCargarButton()) cargar();
        else if (event.getSource() == view.getImprimirButton()) imprimir();
    }
}
