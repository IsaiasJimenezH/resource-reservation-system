package proyecto.presentation.alertas;

import org.junit.jupiter.api.Test;
import proyecto.logic.*;
import proyecto.protocol.ReservaCreada;
import javax.swing.SwingUtilities;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class AlertasTest {
    private ReservaCreada evento(String autor) {
        Reserva reserva = new Reserva();
        reserva.setFuncionario(new Funcionario(autor, "Compañero", "0000"));
        reserva.setActividad("Reunión");
        return new ReservaCreada(UUID.randomUUID(), reserva);
    }

    @Test void descartarEsLocalYNoReviveDuplicados() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Model model = new Model();
            var evento = evento("OTRO");
            model.agregar(evento);
            model.agregar(evento);
            assertEquals(1, model.getList().size());
            model.descartar(evento.eventId());
            model.agregar(evento);
            assertTrue(model.getList().isEmpty());
            assertEquals(EstadoReserva.ACTIVA, evento.reserva().getEstado());
            model.limpiar();
            model.agregar(evento);
            assertEquals(1, model.getList().size());
        });
    }

    @Test void recientesPrimeroYListaProtegida() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Model model = new Model();
            var primero = evento("A");
            var segundo = evento("B");
            model.agregar(primero);
            model.agregar(segundo);
            assertEquals(segundo, model.getList().get(0));
            assertThrows(UnsupportedOperationException.class, () -> model.getList().clear());
        });
    }

    @Test void eventosDeFondoLleganAlEdtYNoMuestraPropios() throws Exception {
        Model model = new Model();
        Controller controller = new Controller(model, "YO");
        AtomicBoolean notificadoEnEdt = new AtomicBoolean();
        model.addPropertyChangeListener(e -> notificadoEnEdt.set(SwingUtilities.isEventDispatchThread()));
        Thread hilo = new Thread(() -> {
            controller.accept(evento("YO"));
            controller.accept(evento("OTRO"));
        });
        hilo.start(); hilo.join();
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(1, model.getList().size());
            assertTrue(notificadoEnEdt.get());
        });
        controller.close();
        controller.accept(evento("TARDE"));
        SwingUtilities.invokeAndWait(() -> assertTrue(model.getList().isEmpty()));
    }

    @Test void tablaTieneActividadEIconosNoEditables() {
        var evento = evento("OTRO");
        TableModel table = new TableModel(java.util.List.of(evento));
        assertEquals(3, table.getColumnCount());
        assertEquals("Compañero - Reunión", table.getValueAt(0, TableModel.ACTIVIDAD));
        assertNotNull(table.getValueAt(0, TableModel.VER));
        assertNotNull(table.getValueAt(0, TableModel.DESCARTAR));
        assertFalse(table.isCellEditable(0, TableModel.ACTIVIDAD));
    }
}
