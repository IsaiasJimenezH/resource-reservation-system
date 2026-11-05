package proyecto.backend;

import proyecto.data.Database;
import proyecto.logic.CrearAdministrador;
import proyecto.logic.ReservaService;
import proyecto.logic.Service;
import proyecto.server.Server;

/** Arranca el backend: un servidor sin interfaz gráfica que escucha en un puerto. */
public class BackendApplication {

    public static void main(String[] args) {
        // Puerto configurable: java -Dbackend.port=6000 ...   (por defecto 5050)
        int puerto = Integer.getInteger("backend.port", 5050);
        try {
            Server server = new Server(puerto, crearService());
            // Al cerrar el programa (Ctrl+C o botón Stop) se cierran los sockets ordenadamente.
            Runtime.getRuntime().addShutdownHook(new Thread(server::close, "backend-cierre"));
            server.start();
            System.out.println("Backend escuchando en el puerto " + server.getPort());
        } catch (Exception e) {
            System.err.println("No se pudo iniciar el backend en el puerto " + puerto + ": " + e.getMessage());
            System.exit(1);
        }
    }

    /** Único lugar donde se construye el servicio remoto respaldado por MySQL. */
    private static ReservaService crearService() throws Exception {
        Database db = Database.fromProperties();
        CrearAdministrador.asegurarPredeterminado(db);
        return new Service(db);
    }
}
