package proyecto.logic;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlID;
import jakarta.xml.bind.annotation.XmlSeeAlso;

@XmlAccessorType(XmlAccessType.FIELD)
@XmlSeeAlso(Funcionario.class)
public class Usuario implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    @XmlID
    private String id;
    private String clave;
    private Rol rol;

    /** La clave permanece disponible para la compatibilidad XML del backend,
     * pero nunca sale dentro de entidades por ObjectOutputStream.
     * Login y cambio de clave envían sus claves como argumentos explícitos.
     */
    private void writeObject(java.io.ObjectOutputStream out) throws java.io.IOException {
        java.io.ObjectOutputStream.PutField fields = out.putFields();
        fields.put("id", id);
        fields.put("rol", rol);
        fields.put("clave", (String) null);
        out.writeFields();
    }

    public Usuario() {
    }

    public Usuario(String id, String clave, Rol rol) {
        this.id = id;
        this.clave = clave;
        this.rol = rol;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getClave() {
        return clave;
    }

    public void setClave(String clave) {
        this.clave = clave;
    }

    public Rol getRol() {
        return rol;
    }

    public void setRol(Rol rol) {
        this.rol = rol;
    }
}
