package proyecto.presentation.alertas;

import proyecto.protocol.ReservaCreada;
import javax.swing.SwingUtilities;
import java.util.Objects;
import java.util.function.Consumer;

/** Receptor listo para addReservaListener. No llama al backend al descartar. */
public class Controller implements Consumer<ReservaCreada>, AutoCloseable {
    private final Model model;
    private final String usuarioId;
    private boolean cerrado; // Solo se consulta/modifica en EDT.

    public Controller(Model model, String usuarioId) {
        this.model = Objects.requireNonNull(model);
        this.usuarioId = Objects.requireNonNull(usuarioId);
    }

    public Controller(Model model, View view, String usuarioId) {
        this(model, usuarioId);
        view.setController(this);
        model.addPropertyChangeListener(view);
        view.actualizar(model);
    }

    @Override public void accept(ReservaCreada alerta) {
        Objects.requireNonNull(alerta);
        enEdt(() -> {
            if (cerrado) return;
            var autor = alerta.reserva().getFuncionario();
            if (autor == null || autor.getId() == null || usuarioId.equals(autor.getId())) return;
            model.agregar(alerta);
        });
    }

    public void descartar(ReservaCreada alerta) {
        enEdt(() -> { if (!cerrado) model.descartar(alerta.eventId()); });
    }

    @Override public void close() {
        enEdt(() -> {
            cerrado = true;
            model.limpiar();
        });
    }

    private static void enEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) task.run();
        else SwingUtilities.invokeLater(task);
    }
}
