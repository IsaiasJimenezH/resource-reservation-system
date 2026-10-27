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
    private boolean ocupado;
    private boolean categoriasCargadas;
    private LocalDate fechaCargada;
    private Categoria categoriaCargada;

    private static final List<LocalTime> HORAS = generarHoras();

    public Controller(Model model, View view, ReservaService service) {
        this(model, (CalendarizacionView) view, service);
    }

    Controller(Model model, CalendarizacionView view, ReservaService service) {
        this.model = model;
        this.view = view;
        this.service = service;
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
                    view.mostrarError("Se interrumpió la carga de calendarización");
                } catch (ExecutionException exception) {
                    String mensaje = exception.getCause().getMessage();
                    view.mostrarError(mensaje == null ? "No se pudo cargar la calendarización" : mensaje);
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

    private void imprimir() {
        if (ocupado) return;
        try {
            if (model.getRecursos().isEmpty())
                throw new Exception("Primero debe cargar la calendarización");
            Path archivo = PdfReportes.calendarizacion(
                    fechaCargada, categoriaCargada,
                    model.getRecursos(), model.getHoras(), model.getMatriz(),
                    Path.of("reportes", "calendarizacion.pdf"));
            PdfReportes.abrir(archivo);
            view.mostrarMensaje("Reporte generado en: " + archivo);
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
