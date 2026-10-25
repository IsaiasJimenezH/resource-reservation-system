package proyecto.presentation.alertas;

import proyecto.presentation.AbstractModel;
import proyecto.protocol.ReservaCreada;
import java.util.*;

/** Estado local de una sesión. Se modifica únicamente desde el EDT de Swing. */
public class Model extends AbstractModel {
    public static final String LIST = "list";
    private final List<ReservaCreada> list = new ArrayList<>();
    private final Set<UUID> recibidas = new HashSet<>();

    public List<ReservaCreada> getList() { return List.copyOf(list); }

    public void agregar(ReservaCreada alerta) {
        Objects.requireNonNull(alerta);
        if (!recibidas.add(alerta.eventId())) return;
        list.add(0, alerta);
        firePropertyChange(LIST);
    }

    public void descartar(UUID eventId) {
        // Conservar el ID recibido: una retransmisión no revive una alerta descartada.
        if (list.removeIf(a -> a.eventId().equals(eventId))) firePropertyChange(LIST);
    }

    public void limpiar() {
        list.clear();
        recibidas.clear();
        firePropertyChange(LIST);
    }
}
