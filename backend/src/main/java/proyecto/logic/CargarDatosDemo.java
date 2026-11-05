package proyecto.logic;


public final class CargarDatosDemo {
    private CargarDatosDemo() { }


    public static boolean cargar(Service service) {
        if (!service.getCategorias().isEmpty() || !service.getRecursos().isEmpty()) return false;
        Categoria sala = service.guardarCategoria(null, "Sala de reuniones");
        Categoria laptop = service.guardarCategoria(null, "Laptop");
        Categoria proyector = service.guardarCategoria(null, "Proyector");
        service.guardarRecurso(null, "SALA-01", sala, "Sala 1 primer piso");
        service.guardarRecurso(null, "SALA-02", sala, "Sala 2 segundo piso");
        service.guardarRecurso(null, "LAP-01", laptop, "Laptop Windows 1");
        service.guardarRecurso(null, "LAP-02", laptop, "Laptop Windows 2");
        service.guardarRecurso(null, "LAP-03", laptop, "Laptop Mac 1");
        service.guardarRecurso(null, "PROY-01", proyector, "Proyector portátil");
        return true;
    }

    public static void main(String[] args) {
        try {
            if (cargar(new Service())) System.out.println("Datos de demostración cargados (3 categorías, 6 recursos).");
            else System.out.println("La base ya tiene categorías o recursos: no se cargó nada.");
        } catch (ServiceException | IllegalStateException e) {
            System.err.println("No se cargaron los datos: " + e.getMessage());
            System.exit(1);
        }
    }
}