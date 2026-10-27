package proyecto.presentation;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;

/** Composición común: alertas fuera de las pestañas para ambos roles. */
public final class MainPanel extends JPanel {
    public MainPanel(JTabbedPane tabs, JPanel alertas) {
        super(new BorderLayout(8, 0));
        add(tabs, BorderLayout.CENTER);
        add(alertas, BorderLayout.EAST);
    }
}
