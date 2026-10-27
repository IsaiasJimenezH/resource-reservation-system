package proyecto.presentation.actividades;

import proyecto.logic.ReservaService;
import proyecto.logic.Reserva;
import proyecto.logic.Sesion;
import proyecto.logic.Usuario;
import javax.swing.SwingWorker;
import java.util.List;
import java.util.concurrent.ExecutionException;
import proyecto.presentation.PdfReportes;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.nio.file.Path;
import java.time.LocalDate;

public class Controller implements ActionListener {
    private final Model model;
    private final ActividadesView view;
    private final ReservaService service;
    private boolean cargando;

    public Controller(Model model, View view, ReservaService service) {
        this(model, (ActividadesView) view, service);
    }

    Controller(Model model, ActividadesView view, ReservaService service) {
        this.model = model;
        this.view = view;
        this.service = service;
        model.addPropertyChangeListener(view);
        view.setController(this);
        cargar();
    }

    public void cargar() {
        if (cargando) return;
        final LocalDate fecha;
        try {
            fecha = view.getFechaReferencia();
        } catch (Exception exception) {
            view.mostrarError(exception.getMessage());
            return;
        }
        Usuario usuario = Sesion.getUsuario();
        cargando = true;
        view.setOcupado(true);
        new SwingWorker<List<Reserva>, Void>() {
            @Override protected List<Reserva> doInBackground() throws Exception {
                return List.copyOf(service.actividadesSemana(fecha));
            }

            @Override protected void done() {
                cargando = false;
                if (Sesion.getUsuario() != usuario) return;
                view.setOcupado(false);
                try {
                    List<Reserva> reservas = get();
                    model.setFecha(fecha);
                    model.setList(reservas);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    view.mostrarError("Se interrumpió la carga de actividades");
                } catch (ExecutionException exception) {
                    String mensaje = exception.getCause().getMessage();
                    view.mostrarError(mensaje == null ? "No se pudieron cargar las actividades" : mensaje);
                }
            }
        }.execute();
    }

    private void imprimir() {
        if (cargando) return;
        try {
            Path archivo = PdfReportes.actividades(model.getList(), model.getFecha(),
                    Path.of("reportes", "actividades-semana.pdf"));
            PdfReportes.abrir(archivo);
            view.mostrarMensaje("Reporte generado correctamente en:\n" + archivo.toAbsolutePath());
        } catch (Exception exception) {
            view.mostrarError("No se pudo generar el reporte: " + exception.getMessage());
        }
    }

    @Override protected Path doInBackground() throws Exception {
                return reporte.generarYAbrir(reservas, fecha);
            }

            @Override protected void done() {
                cargando = false;
                if (Sesion.getUsuario() != usuario) return;
                view.setOcupado(false);
                try {
                    Path archivo = get();
                    view.mostrarMensaje("Reporte generado correctamente en:\n" + archivo.toAbsolutePath());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    view.mostrarError("Se interrumpió la generación del reporte");
                } catch (ExecutionException exception) {
                    String mensaje = exception.getCause().getMessage();
                    view.mostrarError("No se pudo generar o abrir el reporte: "
                            + (mensaje == null ? "Error inesperado" : mensaje));
                }
            }
        }.execute();
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        if (event.getSource() == view.getCargarFld()) cargar();
        else if (event.getSource() == view.getImprimirFld()) imprimir();
    }
}
