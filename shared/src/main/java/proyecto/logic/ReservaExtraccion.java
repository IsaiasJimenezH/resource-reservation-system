package proyecto.logic;

import java.util.ArrayList;
import java.util.List;

/** Respuesta estructurada devuelta por el modelo de IA. */
public class ReservaExtraccion implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private String actividad;
    private String fecha;
    private String horaInicio;
    private String horaFinal;
    private List<String> categoriasRecurso;

    public ReservaExtraccion() {
        categoriasRecurso = new ArrayList<>();
    }

    public String getActividad() { return actividad; }
    public void setActividad(String actividad) { this.actividad = actividad; }
    public String getFecha() { return fecha; }
    public void setFecha(String fecha) { this.fecha = fecha; }
    public String getHoraInicio() { return horaInicio; }
    public void setHoraInicio(String horaInicio) { this.horaInicio = horaInicio; }
    public String getHoraFinal() { return horaFinal; }
    public void setHoraFinal(String horaFinal) { this.horaFinal = horaFinal; }
    public List<String> getCategoriasRecurso() { return categoriasRecurso; }
    public void setCategoriasRecurso(List<String> categoriasRecurso) {
        this.categoriasRecurso = categoriasRecurso == null ? new ArrayList<>() : categoriasRecurso;
    }
}
