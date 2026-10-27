package proyecto.presentation.calendarizacion;

import proyecto.logic.Categoria;
import java.awt.event.ActionListener;
import java.beans.PropertyChangeListener;
import java.time.LocalDate;
import javax.swing.JButton;

interface CalendarizacionView extends PropertyChangeListener {
    void setController(ActionListener controller);
    LocalDate getFecha();
    Categoria getCategoriaSeleccionada();
    void setOcupado(boolean ocupado);
    void mostrarError(String mensaje);
    void mostrarMensaje(String mensaje);
    JButton getCargarButton();
    JButton getImprimirButton();
}
