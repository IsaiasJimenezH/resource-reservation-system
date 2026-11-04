package proyecto.data;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SecuenciaDaoIT extends BaseMySql {
    @Test
    void entregaNumerosConsecutivosYSecuenciasIndependientes() throws Exception {
        List<Long> categorias = db.transaction(c -> {
            SecuenciaDao dao = new SecuenciaDao(c);
            return List.of(dao.siguiente("categoria"), dao.siguiente("categoria"), dao.siguiente("categoria"));
        });
        assertEquals(List.of(1L, 2L, 3L), categorias);
        assertEquals(4L, (long) db.transaction(c -> new SecuenciaDao(c).siguiente("categoria")));
        assertEquals(1L, (long) db.transaction(c -> new SecuenciaDao(c).siguiente("reserva")));
    }

    @Test
    void siLaTransaccionFallaElNumeroSeDevuelve() throws Exception {
        assertThrows(IllegalStateException.class, () -> db.transaction(c -> {
            assertEquals(1L, new SecuenciaDao(c).siguiente("reserva"));
            throw new IllegalStateException("la reserva falló después de pedir el ID");
        }));
        assertEquals(1L, (long) db.transaction(c -> new SecuenciaDao(c).siguiente("reserva")),
                "el ROLLBACK debe devolver el número: no quedan huecos");
    }

    @Test
    void exigeUnaTransaccionAbierta() throws Exception {
        try (Connection c = db.getConnection()) { // autocommit activado: NO es una transacción
            assertThrows(IllegalStateException.class, () -> new SecuenciaDao(c).siguiente("categoria"));
        }
    }

    @Test
    void unaSecuenciaInexistenteSeRechaza() {
        assertThrows(IllegalStateException.class, () -> db.transaction(c -> new SecuenciaDao(c).siguiente("otra")));
    }

    @Test
    void ochoHilosAlMismoTiempoNuncaRecibenElMismoNumero() throws Exception {
        int hilos = 8, porHilo = 5;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        List<Long> obtenidos = Collections.synchronizedList(new ArrayList<>());
        try {
            List<Future<?>> tareas = new ArrayList<>();
            for (int h = 0; h < hilos; h++) {
                tareas.add(pool.submit(() -> {
                    salida.await();
                    for (int i = 0; i < porHilo; i++) {
                        obtenidos.add(db.transaction(c -> new SecuenciaDao(c).siguiente("reserva")));
                    }
                    return null;
                }));
            }
            salida.countDown(); // todos arrancan a la vez
            for (Future<?> tarea : tareas) tarea.get(60, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        List<Long> ordenados = obtenidos.stream().sorted().toList();
        assertEquals(LongStream.rangeClosed(1, (long) hilos * porHilo).boxed().toList(), ordenados,
                "deben ser exactamente 1..40, sin repetidos ni huecos");
        assertEquals(hilos * porHilo + 1L, (long) db.transaction(c -> new SecuenciaDao(c).siguiente("reserva")));
    }
}