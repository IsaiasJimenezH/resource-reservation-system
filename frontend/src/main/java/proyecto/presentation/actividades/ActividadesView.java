package proyecto.presentation.actividades;

import java.beans.PropertyChangeListener;
import java.time.LocalDate;
import javax.swing.JButton;

interface ActividadesView extends PropertyChangeListener {
    void setController(Controller controller);
    LocalDate getFechaReferencia();
    void setOcupado(boolean ocupado);
    void mostrarError(String mensaje);
    void mostrarMensaje(String mensaje);
    JButton getCargarFld();
    JButton getImprimirFld();
}
