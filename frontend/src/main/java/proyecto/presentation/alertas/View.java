package proyecto.presentation.alertas;

import proyecto.protocol.ReservaCreada;
import javax.swing.*;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.stream.Collectors;

public class View implements PropertyChangeListener {
    private JPanel panel;
    private JTable alertasFld;
    private JLabel estadoFld;
    private Controller controller;

    public View() {
        alertasFld.setRowHeight(36);
        alertasFld.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        alertasFld.getTableHeader().setReorderingAllowed(false);
        alertasFld.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (!SwingUtilities.isLeftMouseButton(event) || event.getClickCount() != 1) return;
                int row = alertasFld.rowAtPoint(event.getPoint());
                int column = alertasFld.columnAtPoint(event.getPoint());
                if (row < 0 || column < 0 || controller == null) return;
                TableModel table = (TableModel) alertasFld.getModel();
                ReservaCreada alerta = table.getRowAt(alertasFld.convertRowIndexToModel(row));
                column = alertasFld.convertColumnIndexToModel(column);
                if (column == TableModel.VER) mostrarDetalle(alerta);
                if (column == TableModel.DESCARTAR && JOptionPane.showConfirmDialog(panel,
                        "¿Desea descartar esta alerta?\nLa reserva no se cancelará.",
                        "Descartar alerta", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
                    controller.descartar(alerta);
            }
        });
    }

    public void setController(Controller controller) { this.controller = controller; }
    public JPanel getPanel() { return panel; }

    public void actualizar(Model model) {
        alertasFld.setModel(new TableModel(model.getList()));
        alertasFld.getColumnModel().getColumn(0).setPreferredWidth(240);
        for (int column = 1; column < 3; column++) {
            alertasFld.getColumnModel().getColumn(column).setMinWidth(42);
            alertasFld.getColumnModel().getColumn(column).setMaxWidth(48);
        }
        estadoFld.setText(model.getList().isEmpty() ? "Sin alertas en esta sesión"
                : model.getList().size() + " alerta(s) en esta sesión");
    }

    @Override public void propertyChange(PropertyChangeEvent event) {
        if (Model.LIST.equals(event.getPropertyName())) actualizar((Model) event.getSource());
    }

    private void mostrarDetalle(ReservaCreada alerta) {
        var r = alerta.reserva();
        String recursos = r.getRecursos() == null ? "" : r.getRecursos().stream()
                .map(recurso -> recurso.getDescripcion() + " [" + recurso.getId() + "]")
                .collect(Collectors.joining("\n"));
        // Texto plano: datos del servidor no se interpretan como HTML.
        JTextArea detalle = new JTextArea("Actividad: " + r.getActividad()
                + "\nEncargado: " + r.getFuncionario().getNombre()
                + "\nFecha: " + r.getFecha()
                + "\nDesde: " + r.getHoraInicio() + "\nHasta: " + r.getHoraFin()
                + "\n\nRecursos:\n" + recursos);
        detalle.setEditable(false);
        detalle.setLineWrap(true);
        detalle.setWrapStyleWord(true);
        detalle.setCaretPosition(0);
        JScrollPane scroll = new JScrollPane(detalle);
        scroll.setPreferredSize(new Dimension(400, 250));
        JOptionPane.showMessageDialog(panel, scroll, "Detalle de reserva", JOptionPane.INFORMATION_MESSAGE);
    }
}
