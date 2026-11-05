package proyecto;

import proyecto.logic.Rol;
import proyecto.presentation.MainPanel;
import proyecto.presentation.alertas.Subscription;
import proyecto.proxy.ServiceProxy;
import proyecto.logic.Sesion;
import proyecto.logic.Usuario;

import javax.swing.JFrame;
import javax.swing.ImageIcon;
import javax.swing.JOptionPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import java.awt.Dimension;
import java.net.URL;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class Application {
    // Una única conexión lógica durante login y uso de la ventana principal.
    private static final ServiceProxy service = new ServiceProxy();
    private static proyecto.presentation.alertas.View alertasView;
    private static proyecto.presentation.alertas.Controller alertasController;
    private static Subscription alertasSubscription;
    private static boolean cerrando;
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel"); }
            catch (Exception ignored) { }
            if (doLogin()) doRun();
            else cerrarSesion();
        });
    }

    private static boolean doLogin() {
        try {
            proyecto.presentation.login.Model model = new proyecto.presentation.login.Model();
            proyecto.presentation.login.View view = new proyecto.presentation.login.View();
            proyecto.presentation.login.Controller controller =
                    new proyecto.presentation.login.Controller(model, view, service);
            controller.mostrar();
            return Sesion.isLoggedIn();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, "No se pudieron cargar los datos: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private static void doRun() {
        Usuario usuario = Sesion.getUsuario();
        try {
            var model = new proyecto.presentation.alertas.Model();
            alertasView = new proyecto.presentation.alertas.View();
            alertasController = new proyecto.presentation.alertas.Controller(model, alertasView, usuario.getId());
            // Registrar antes de cargar las pestañas para no perder eventos durante su creación.
            alertasSubscription = new Subscription(service, alertasController);
        } catch (RuntimeException error) {
            cerrarSesion();
            JOptionPane.showMessageDialog(null, "No se pudieron iniciar las alertas: " + error.getMessage(),
                    "Conexión de alertas", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (usuario.getRol() == Rol.FUNCIONARIO) {
            mostrarReservas(usuario);
            return;
        }
        mostrarAdministracion(usuario);
    }

    private static void mostrarAdministracion(Usuario usuario) {
        try {
            proyecto.presentation.funcionarios.Model funcionariosModel = new proyecto.presentation.funcionarios.Model();
            proyecto.presentation.funcionarios.View funcionariosView = new proyecto.presentation.funcionarios.View();
            new proyecto.presentation.funcionarios.Controller(funcionariosModel, funcionariosView, service);

            proyecto.presentation.categorias.Model categoriasModel = new proyecto.presentation.categorias.Model();
            proyecto.presentation.categorias.View categoriasView = new proyecto.presentation.categorias.View();
            new proyecto.presentation.categorias.Controller(categoriasModel, categoriasView, service);

            proyecto.presentation.recursos.Model recursosModel = new proyecto.presentation.recursos.Model();
            proyecto.presentation.recursos.View recursosView = new proyecto.presentation.recursos.View();
            new proyecto.presentation.recursos.Controller(recursosModel, recursosView, service);

            proyecto.presentation.calendarizacion.Model calendarizacionModel = new proyecto.presentation.calendarizacion.Model();
            proyecto.presentation.calendarizacion.View calendarizacionView = new proyecto.presentation.calendarizacion.View();
            new proyecto.presentation.calendarizacion.Controller(calendarizacionModel, calendarizacionView, service);

            proyecto.presentation.actividades.Model actividadesModel = new proyecto.presentation.actividades.Model();
            proyecto.presentation.actividades.View actividadesView = new proyecto.presentation.actividades.View();
            new proyecto.presentation.actividades.Controller(actividadesModel, actividadesView, service);

            proyecto.presentation.estadisticas.Model estadisticasModel = new proyecto.presentation.estadisticas.Model();
            proyecto.presentation.estadisticas.View estadisticasView = new proyecto.presentation.estadisticas.View();
            new proyecto.presentation.estadisticas.Controller(estadisticasModel, estadisticasView, service);

            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Funcionarios", icono("funcionarios.png"), funcionariosView.getPanel());
            tabs.addTab("Categorías", icono("categorias.png"), categoriasView.getPanel());
            tabs.addTab("Recursos", icono("recursos.png"), recursosView.getPanel());
            tabs.addTab("Calendarización", icono("calendarizacion.png"), calendarizacionView.getPanel());
            tabs.addTab("Actividades", icono("actividades.png"), actividadesView.getPanel());
            tabs.addTab("Estadísticas", icono("statistics.png"), estadisticasView.getPanel());

            JFrame window = new JFrame("SISTEMA DE RESERVAS - " + usuario.getId() + " (ADMINISTRADOR)");
            aplicarIconoVentana(window);
            configurarVentana(window, tabs);
            window.pack();
            window.setSize(Math.max(window.getWidth(), 1180), Math.max(window.getHeight(), 700));
            window.setLocationRelativeTo(null);
            window.setVisible(true);
        } catch (Exception e) {
            cerrarSesion();
            JOptionPane.showMessageDialog(null, "No se pudo abrir Funcionarios: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void mostrarReservas(Usuario usuario) {
        try {
            proyecto.presentation.reservas.Model model = new proyecto.presentation.reservas.Model();
            proyecto.presentation.reservas.View view = new proyecto.presentation.reservas.View();
            new proyecto.presentation.reservas.Controller(model, view, service);

            proyecto.presentation.calendarizacion.Model modelCalendarizacion =
                    new proyecto.presentation.calendarizacion.Model();
            proyecto.presentation.calendarizacion.View viewCalendarizacion =
                    new proyecto.presentation.calendarizacion.View();
            new proyecto.presentation.calendarizacion.Controller(modelCalendarizacion, viewCalendarizacion, service);

            proyecto.presentation.actividades.Model modelActividades =
                    new proyecto.presentation.actividades.Model();
            proyecto.presentation.actividades.View viewActividades =
                    new proyecto.presentation.actividades.View();
            new proyecto.presentation.actividades.Controller(modelActividades, viewActividades, service);

            proyecto.presentation.estadisticas.Model modelEstadisticas =
                    new proyecto.presentation.estadisticas.Model();
            proyecto.presentation.estadisticas.View viewEstadisticas =
                    new proyecto.presentation.estadisticas.View();
            new proyecto.presentation.estadisticas.Controller(modelEstadisticas, viewEstadisticas, service);

            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Reservas", icono("reservas.png"), view.getPanel());
            tabs.addTab("Calendarización", icono("calendarizacion.png"), viewCalendarizacion.getPanel());
            tabs.addTab("Actividades", icono("actividades.png"), viewActividades.getPanel());
            tabs.addTab("Estadísticas", icono("statistics.png"), viewEstadisticas.getPanel());

            JFrame window = new JFrame("SISTEMA DE RESERVAS - " + usuario.getId() + " (FUNCIONARIO)");
            aplicarIconoVentana(window);
            configurarVentana(window, tabs);
            window.pack();
            window.setMinimumSize(new Dimension(1250, 650));
            window.setLocationRelativeTo(null);
            window.setVisible(true);
        } catch (Exception e) {
            cerrarSesion();
            JOptionPane.showMessageDialog(null, "No se pudo abrir Reservas: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void configurarVentana(JFrame window, JTabbedPane tabs) {
        window.setContentPane(new MainPanel(tabs, alertasView.getPanel()));
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) { cerrarSesion(); }
            @Override public void windowClosed(WindowEvent event) { cerrarSesion(); }
        });
    }

    private static void cerrarSesion() {
        if (cerrando) return; // Todos los puntos de entrada se ejecutan en el EDT.
        cerrando = true;
        if (alertasController != null) alertasController.close();
        Sesion.cerrar();
        // Cerrar la red puede bloquear; nunca hacerlo en el hilo de la interfaz.
        new Thread(() -> {
            try {
                if (alertasSubscription != null) alertasSubscription.close();
            } catch (RuntimeException error) {
                System.err.println("No se pudo retirar el receptor de alertas: " + error.getClass().getSimpleName());
            } finally {
                try { service.close(); }
                catch (RuntimeException error) {
                    System.err.println("No se pudo cerrar la conexión: " + error.getClass().getSimpleName());
                }
            }
        }, "cerrar-sesion").start();
    }

    private static ImageIcon icono(String archivo) {
        URL recurso = Application.class.getResource("/proyecto/presentation/icons/" + archivo);
        return recurso == null ? null : new ImageIcon(recurso);
    }

    private static void aplicarIconoVentana(JFrame window) {
        ImageIcon icono = icono("icon.png");
        if (icono != null) {
            window.setIconImage(icono.getImage());
        }
    }
}
