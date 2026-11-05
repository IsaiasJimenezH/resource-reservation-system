package proyecto.presentation.login;

import proyecto.logic.ReservaService;
import proyecto.logic.Sesion;
import proyecto.logic.Usuario;

import javax.swing.SwingWorker;
import java.util.concurrent.ExecutionException;

public class Controller {
    private final Model model;
    private final LoginView view;
    private final ReservaService service;
    private SwingWorker<Usuario, Void> ingreso;
    private boolean cerrado;

    public Controller(Model model, View view, ReservaService service) {
        this(model, (LoginView) view, service);
    }

    Controller(Model model, LoginView view, ReservaService service) {
        this.model = model;
        this.view = view;
        this.service = service;
        view.setController(this);
    }

    public void mostrar() {
        view.setVisible(true);
    }

    public void login() {
        if (cerrado || ingreso != null) return;
        String id = view.getId();
        String clave = view.getClave();
        if (id.isBlank() || clave.isBlank()) {
            view.mostrarError("Debe indicar el ID y la clave");
            return;
        }
        view.setOcupado(true);
        ingreso = new SwingWorker<>() {
            @Override protected Usuario doInBackground() throws Exception {
                Usuario usuario = service.login(id, clave);
                if (usuario == null) throw new IllegalStateException("El servidor no devolvió un usuario");
                return usuario;
            }

            @Override protected void done() {
                if (cerrado || isCancelled()) return;
                ingreso = null;
                view.setOcupado(false);
                try {
                    Usuario usuario = get();
                    model.setCurrent(usuario);
                    Sesion.iniciar(usuario);
                    cerrado = true;
                    view.dispose();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    fallo("Se interrumpió el ingreso");
                } catch (ExecutionException exception) {
                    String mensaje = exception.getCause().getMessage();
                    fallo(mensaje == null ? "No se pudo iniciar sesión" : mensaje);
                }
            }
        };
        ingreso.execute();
    }

    private void fallo(String mensaje) {
        Sesion.cerrar();
        view.limpiarClave();
        view.mostrarError(mensaje);
    }

    public void cancelar() {
        if (cerrado) return;
        cerrado = true;
        if (ingreso != null) ingreso.cancel(true);
        Sesion.cerrar();
        view.dispose();
    }

    public void cambiarClave() {
        if (cerrado || ingreso != null) return;
        String[] datos = view.solicitarCambioClave();
        if (datos == null) {
            return;
        }

        String id = datos[0].trim();
        String claveActual = datos[1];
        String claveNueva = datos[2];
        String confirmacion = datos[3];

        if (id.isBlank() || claveActual.isBlank()) {
            view.mostrarError("Debe indicar el ID y la clave actual");
            return;
        }
        if (claveNueva.isBlank()) {
            view.mostrarError("La clave nueva es obligatoria");
            return;
        }
        if (!claveNueva.equals(confirmacion)) {
            view.mostrarError("La confirmación no coincide con la clave nueva");
            return;
        }
        view.setOcupado(true);
        ingreso = new SwingWorker<>() {
            private boolean autenticado;

            @Override protected Usuario doInBackground() throws Exception {
                Usuario usuario = service.login(id, claveActual);
                autenticado = true;
                if (usuario == null) throw new IllegalStateException("El servidor no devolvió un usuario");
                if (isCancelled()) return null;
                service.changePassword(usuario, claveActual, claveNueva);
                return usuario;
            }

            @Override protected void done() {
                if (cerrado || isCancelled()) return;
                try {
                    Usuario usuario = get();
                    view.limpiarClave();
                    view.mostrarMensaje("La clave se cambió correctamente. Se abrirá el sistema con esta sesión.");
                    model.setCurrent(usuario);
                    Sesion.iniciar(usuario);
                    cerrado = true;
                    view.dispose();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    terminarConError("Se interrumpió el cambio de clave");
                } catch (ExecutionException exception) {
                    String mensaje = exception.getCause().getMessage();
                    if (mensaje == null) mensaje = "No se pudo cambiar la clave";
                    if (autenticado) {
                        terminarConError(mensaje);
                    } else {
                        ingreso = null;
                        view.setOcupado(false);
                        fallo(mensaje);
                    }
                }
            }

            private void terminarConError(String mensaje) {
                // Application cierra el proxy al terminar el diálogo sin sesión.
                view.mostrarError(mensaje + "\nSe cerrará la conexión. Abra la aplicación de nuevo."
                        + "\nSi se perdió la respuesta, el cambio podría haberse aplicado.");
                cancelar();
            }
        };
        ingreso.execute();
    }

}
