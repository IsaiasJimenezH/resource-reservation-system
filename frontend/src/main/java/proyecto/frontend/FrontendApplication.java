package proyecto.frontend;

import javax.swing.SwingUtilities;

public class FrontendApplication {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() ->
                System.out.println("Frontend de reservas listo para iniciar."));
    }
}
