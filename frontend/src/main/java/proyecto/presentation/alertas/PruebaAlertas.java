package proyecto.presentation.alertas;

import proyecto.logic.*;
import proyecto.protocol.ReservaCreada;
import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.*;
import java.util.List;
import java.util.UUID;

/** Demostración manual aislada: no conecta al backend ni modifica datos. */
public class PruebaAlertas {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel"); }
            catch (Exception ignored) { }
            Model model = new Model();
            View view = new View();
            Controller controller = new Controller(model, view, "YO");
            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Reservas (demo)", new JLabel("Cambie de pestaña: las alertas siguen visibles."));
            tabs.addTab("Calendario (demo)", new JLabel("Contenido de prueba, sin conexión al servidor."));
            JButton recibir = new JButton("Simular reserva de otro usuario");
            recibir.addActionListener(e -> {
                Funcionario otro = new Funcionario("OTRO", "Usuario de prueba", "00000000");
                Categoria sala = new Categoria("CAT-DEMO", "Sala");
                Reserva reserva = new Reserva("RES-DEMO", otro, "Reunión de prueba",
                        LocalDate.now().plusDays(1), LocalTime.of(8, 0), LocalTime.of(9, 0),
                        List.of(new Recurso("R-DEMO", sala, "Sala de reuniones")), EstadoReserva.ACTIVA);
                // Simula la llamada desde el hilo de comunicación.
                new Thread(() -> controller.accept(new ReservaCreada(UUID.randomUUID(), reserva)),
                        "evento-demo").start();
            });
            JPanel contenido = new JPanel(new BorderLayout());
            contenido.add(tabs, BorderLayout.CENTER);
            contenido.add(view.getPanel(), BorderLayout.EAST);
            contenido.add(recibir, BorderLayout.SOUTH);
            JFrame window = new JFrame("Alertas - demostración sin servidor");
            window.setContentPane(contenido);
            window.setSize(1000, 600);
            window.setLocationRelativeTo(null);
            window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            window.addWindowListener(new WindowAdapter() {
                @Override public void windowClosed(WindowEvent event) { controller.close(); }
            });
            window.setVisible(true);
        });
    }
}
