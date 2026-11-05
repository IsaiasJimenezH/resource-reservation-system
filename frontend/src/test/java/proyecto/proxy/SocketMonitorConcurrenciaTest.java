
package proyecto.proxy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import proyecto.logic.Reserva;
import proyecto.protocol.ReservaCreada;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class SocketMonitorConcurrenciaTest {

    @Test
    void unListenerBloqueadoNoImpideQuitarListeners()
            throws Exception {

        try (
                ServerSocket servidor = new ServerSocket(0);

                Socket cliente = new Socket(
                        "127.0.0.1",
                        servidor.getLocalPort()
                );

                Socket remoto = servidor.accept()
        ) {
            ObjectOutputStream out =
                    new ObjectOutputStream(
                            remoto.getOutputStream()
                    );

            out.flush();

            ObjectInputStream in =
                    new ObjectInputStream(
                            cliente.getInputStream()
                    );

            SocketMonitor monitor = new SocketMonitor(
                    cliente,
                    in,
                    () -> {}
            );

            CountDownLatch iniciado = new CountDownLatch(1);
            CountDownLatch liberar = new CountDownLatch(1);

            Consumer<ReservaCreada> lento = evento -> {
                iniciado.countDown();

                try {
                    liberar.await(3, TimeUnit.SECONDS);

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };

            try {
                monitor.addReservaListener(lento);
                monitor.start();

                Reserva reserva = new Reserva();
                reserva.setId("R-TEST");
                reserva.setActividad("Prueba de concurrencia");

                ReservaCreada evento = new ReservaCreada(
                        UUID.randomUUID(),
                        reserva
                );

                out.writeObject(evento);
                out.flush();

                assertTrue(
                        iniciado.await(2, TimeUnit.SECONDS),
                        "El listener no comenzó"
                );

                CountDownLatch retirado =
                        new CountDownLatch(1);

                Thread hilo = new Thread(() -> {
                    monitor.removeReservaListener(lento);
                    retirado.countDown();
                });

                hilo.start();

                assertTrue(
                        retirado.await(1, TimeUnit.SECONDS),
                        "El listener bloqueó el acceso al lock"
                );

            } finally {
                liberar.countDown();
                monitor.close();
            }
        }
    }
}
