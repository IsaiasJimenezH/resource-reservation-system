package proyecto.presentation.login;

/** Contrato de la vista para probar el controlador sin abrir ventanas. */
interface LoginView {
    void setController(Controller controller);
    void setVisible(boolean visible);
    void dispose();
    String getId();
    String getClave();
    void setId(String id);
    void limpiarClave();
    String[] solicitarCambioClave();
    void mostrarError(String mensaje);
    void mostrarMensaje(String mensaje);
    void setOcupado(boolean ocupado);
}
