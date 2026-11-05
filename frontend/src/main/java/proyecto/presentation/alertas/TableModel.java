package proyecto.presentation.alertas;

import proyecto.protocol.ReservaCreada;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.util.List;

public class TableModel extends AbstractTableModel {
    public static final int ACTIVIDAD = 0, VER = 1, DESCARTAR = 2;
    private final List<ReservaCreada> list;
    private final Icon ver = icono("detalles.png");
    private final Icon descartar = icono("descartar.png");

    public TableModel(List<ReservaCreada> list) { this.list = List.copyOf(list); }
    public ReservaCreada getRowAt(int row) { return list.get(row); }
    public int getRowCount() { return list.size(); }
    public int getColumnCount() { return 3; }
    public String getColumnName(int column) {
        return switch (column) { case ACTIVIDAD -> "Actividad"; case VER -> "Ver"; default -> "Desc."; };
    }
    public Class<?> getColumnClass(int column) { return column == ACTIVIDAD ? String.class : Icon.class; }
    public boolean isCellEditable(int row, int column) { return false; }
    public Object getValueAt(int row, int column) {
        if (column == VER) return ver;
        if (column == DESCARTAR) return descartar;
        var reserva = list.get(row).reserva();
        String nombre = reserva.getFuncionario() == null ? "" : reserva.getFuncionario().getNombre();
        return (nombre == null || nombre.isBlank() ? "" : nombre + " - ") + reserva.getActividad();
    }
    private static Icon icono(String archivo) {
        var url = TableModel.class.getResource("/proyecto/presentation/icons/" + archivo);
        return url == null ? null : new ImageIcon(url);
    }
}
