package proyecto.logic;

/** Error controlado de negocio, sesión o transporte; nunca se envía un Throwable por red. */
public class ServiceException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final String codigo;
    public ServiceException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }
    public String getCodigo() { return codigo; }
}
