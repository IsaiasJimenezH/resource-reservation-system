package proyecto.server;

import proyecto.protocol.Connect;
import proyecto.protocol.Connected;
import proyecto.protocol.Operation;
import proyecto.protocol.Request;
import proyecto.protocol.ReservaCreada;
import proyecto.protocol.Response;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;

/**
 * Un cliente "a mano" para probar el servidor: habla el protocolo directamente por sockets,
 * sin usar el SocketTransport del frontend. Así probamos el servidor por separado.
 */
final class ClienteDePrueba implements AutoCloseable {

    private static final int ESPERA_MS = 5_000;

    /** Un socket con sus dos streams ya preparados (con el filtro de seguridad instalado). */
    static final class Canal implements AutoCloseable {
        private final Socket socket;
        private final ObjectOutputStream salida;
        private final ObjectInputStream entrada;

        private Canal(Socket socket, ObjectOutputStream salida, ObjectInputStream entrada) {
            this.socket = socket;
            this.salida = salida;
            this.entrada = entrada;
        }

        static Canal abrir(int puerto) throws IOException {
            Socket socket = new Socket("127.0.0.1", puerto);
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(ESPERA_MS);
            ObjectOutputStream salida = new ObjectOutputStream(socket.getOutputStream());
            salida.flush();
            ObjectInputStream entrada = new ObjectInputStream(socket.getInputStream());
            ProtocolFilter.apply(entrada);
            return new Canal(socket, salida, entrada);
        }

        void enviar(Object objeto) throws IOException {
            salida.reset();
            salida.writeObject(objeto);
            salida.flush();
        }

        /** Espera hasta 5 segundos; si no llega nada, lanza SocketTimeoutException. */
        Object recibir() throws IOException, ClassNotFoundException {
            socket.setSoTimeout(ESPERA_MS);
            return entrada.readObject();
        }

        /** Espera hasta "ms" milisegundos; devuelve null si no llegó nada. */
        Object recibirSiLlega(int ms) throws IOException, ClassNotFoundException {
            socket.setSoTimeout(ms);
            try {
                return entrada.readObject();
            } catch (SocketTimeoutException nadaLlego) {
                return null;
            }
        }

        /** true si el servidor cerró este socket (en vez de contestar o quedarse callado). */
        boolean elServidorLoCerro() {
            try {
                socket.setSoTimeout(ESPERA_MS);
                entrada.readObject();
                return false;                        // llegó un objeto: no estaba cerrado
            } catch (SocketTimeoutException sigueAbierto) {
                return false;
            } catch (IOException cerrado) {
                return true;                         // fin de conexión
            } catch (ClassNotFoundException raro) {
                return false;
            }
        }

        @Override
        public void close() {
            try { socket.close(); } catch (IOException ignorado) { }
        }
    }

    private final int puerto;
    private final Canal sync;
    private final String sid;
    private Canal alertas;

    private ClienteDePrueba(int puerto, Canal sync, String sid) {
        this.puerto = puerto;
        this.sync = sync;
        this.sid = sid;
    }

    /** Abre el canal de preguntas (SYNC) y hace el saludo. */
    static ClienteDePrueba conectar(int puerto) throws Exception {
        Canal sync = Canal.abrir(puerto);
        sync.enviar(Connect.sync());
        Connected saludo = (Connected) sync.recibir();
        if (saludo.error() != null) throw new IllegalStateException("El servidor rechazó el saludo SYNC");
        return new ClienteDePrueba(puerto, sync, saludo.sid());
    }

    String sid() { return sid; }

    Canal sync() { return sync; }

    Canal alertas() { return alertas; }

    Response llamar(Request peticion) throws Exception {
        sync.enviar(peticion);
        return (Response) sync.recibir();
    }

    Response login(String id, String clave) throws Exception {
        return llamar(new Request(Operation.LOGIN, id, clave));
    }

    /** Abre el canal de alertas (ASYNC) con el sid de esta sesión y devuelve lo que contestó el servidor. */
    Connected unirAlertas() throws Exception {
        alertas = Canal.abrir(puerto);
        alertas.enviar(Connect.async(sid));
        return (Connected) alertas.recibir();
    }

    /** Intenta abrir un canal de alertas con un sid cualquiera y devuelve la respuesta del servidor. */
    static Connected intentarUnirAlertas(int puerto, String sid) throws Exception {
        try (Canal canal = Canal.abrir(puerto)) {
            canal.enviar(Connect.async(sid));
            return (Connected) canal.recibir();
        }
    }

    /** Espera una alerta hasta 5 segundos; null si no llegó ninguna. */
    ReservaCreada esperarAlerta() throws Exception {
        return (ReservaCreada) alertas.recibirSiLlega(ESPERA_MS);
    }

    /** true si en "ms" milisegundos no llegó ninguna alerta. */
    boolean noLlegaNingunaAlerta(int ms) throws Exception {
        return alertas.recibirSiLlega(ms) == null;
    }

    @Override
    public void close() {
        sync.close();
        if (alertas != null) alertas.close();
    }
}