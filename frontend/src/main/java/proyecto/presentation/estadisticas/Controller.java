package proyecto.presentation.estadisticas;

import proyecto.logic.ReservaService;
import proyecto.logic.Sesion;
import javax.swing.SwingWorker;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.ExecutionException;
import proyecto.presentation.PdfReportes;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.nio.file.Path;
import java.time.LocalDate;

public class Controller implements ActionListener {
    private final Model model;
    private final View view;
    private final ReservaService service;
    private final boolean[] cargando = new boolean[2];

    public Controller(Model model, View view, ReservaService service) {
        this.model = model;
        this.view = view;
        this.service = service;
        model.addPropertyChangeListener(view);
        view.setController(this);
        cargarRecursos();
        cargarActividades();
    }

    private void cargarRecursos() {
        cargar(true);
    }

    private void cargarActividades() {
        cargar(false);
    }

    private void cargar(boolean recursos) {
        int indice = recursos ? 0 : 1;
        if (cargando[indice]) return;
        LocalDate desde = recursos ? view.getRecursosDesde() : view.getActividadesDesde();
        LocalDate hasta = recursos ? view.getRecursosHasta() : view.getActividadesHasta();
        if (desde == null || hasta == null || desde.isAfter(hasta)) {
            view.mostrarError("Indique un rango de fechas válido");
            return;
        }
        var usuario = Sesion.getUsuario();
        cargando[indice] = true;
        view.setCargando(recursos, true);
        new SwingWorker<Map<String, Integer>, Void>() {
            @Override protected Map<String, Integer> doInBackground() throws Exception {
                return new LinkedHashMap<>(recursos ? service.estadisticasRecursos(desde, hasta)
                        : service.estadisticasActividades(desde, hasta));
            }
            @Override protected void done() {
                cargando[indice] = false;
                if (Sesion.getUsuario() != usuario) return;
                view.setCargando(recursos, false);
                try {
                    var datos = get();
                    if (recursos) model.setRecursos(desde, hasta, datos);
                    else model.setActividades(desde, hasta, datos);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    view.mostrarError("Se interrumpió la consulta de estadísticas");
                } catch (ExecutionException e) {
                    view.mostrarError("No se pudieron cargar las estadísticas: " + e.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void imprimirRecursos() {
        if (cargando[0]) return;
        try {
            Path archivo = PdfReportes.estadisticas("Estadísticas de recursos",
                    model.getRecursosDesde(), model.getRecursosHasta(), "Categoría",
                    model.getRecursos(), Path.of("reportes", "estadisticas-recursos.pdf"));
            PdfReportes.abrir(archivo);
            view.mostrarMensaje("Reporte generado en: " + archivo);
        } catch (Exception e) {
            view.mostrarError("No se pudo generar el PDF: " + e.getMessage());
        }
    }

    private void imprimirActividades() {
        if (cargando[1]) return;
        try {
            Path archivo = PdfReportes.estadisticas("Estadísticas de actividades",
                    model.getActividadesDesde(), model.getActividadesHasta(), "Semana",
                    model.getActividades(), Path.of("reportes", "estadisticas-actividades.pdf"));
            PdfReportes.abrir(archivo);
            view.mostrarMensaje("Reporte generado en: " + archivo);
        } catch (Exception e) {
            view.mostrarError("No se pudo generar el PDF: " + e.getMessage());
        }
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        Object source = event.getSource();
        if (source == view.getCargarRecursosFld()) cargarRecursos();
        else if (source == view.getImprimirRecursosFld()) imprimirRecursos();
        else if (source == view.getCargarActividadesFld()) cargarActividades();
        else if (source == view.getImprimirActividadesFld()) imprimirActividades();
    }
}
