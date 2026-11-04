package proyecto.server;

import proyecto.logic.ReservaService;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Un ReservaService "de mentira" para las pruebas: no usa archivos ni bases de datos.
 * Se le dice qué responder a cada método con cuando("nombreDelMetodo", argumentos -> respuesta).
 * Si el código llama a un método que no se configuró, lanza un error claro.
 * También recuerda con qué argumentos lo llamaron.
 */
final class ServicioFalso {

    /** Lo que hace un método del servicio falso. Puede lanzar excepciones, como el Service real. */
    @FunctionalInterface
    interface Respuesta {
        Object ejecutar(Object[] argumentos) throws Exception;
    }

    private final Map<String, Respuesta> respuestas = new ConcurrentHashMap<>();
    private final Map<String, List<Object[]>> llamadas = new ConcurrentHashMap<>();
    private final ReservaService servicio;

    ServicioFalso() {
        this.servicio = (ReservaService) Proxy.newProxyInstance(
                ReservaService.class.getClassLoader(),
                new Class<?>[]{ReservaService.class},
                (proxy, metodo, argumentos) -> atender(proxy, metodo, argumentos));
    }

    ServicioFalso cuando(String metodo, Respuesta respuesta) {
        respuestas.put(metodo, respuesta);
        return this;
    }

    /** El servicio listo para entregárselo al código que se está probando. */
    ReservaService servicio() {
        return servicio;
    }

    int llamadasA(String metodo) {
        return llamadas.getOrDefault(metodo, List.of()).size();
    }

    /** Los argumentos de la última llamada a ese método (null si nunca se llamó). */
    Object[] ultimaLlamadaA(String metodo) {
        List<Object[]> lista = llamadas.get(metodo);
        return lista == null || lista.isEmpty() ? null : lista.get(lista.size() - 1);
    }

    private Object atender(Object proxy, Method metodo, Object[] argumentos) throws Exception {
        if (metodo.getDeclaringClass() == Object.class) {
            return switch (metodo.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == argumentos[0];
                default -> "ServicioFalso";
            };
        }
        Object[] recibidos = argumentos == null ? new Object[0] : argumentos;
        llamadas.computeIfAbsent(metodo.getName(), nombre -> new CopyOnWriteArrayList<>()).add(recibidos);
        Respuesta respuesta = respuestas.get(metodo.getName());
        if (respuesta == null) {
            throw new UnsupportedOperationException("El servicio falso no esperaba la llamada a " + metodo.getName());
        }
        return respuesta.ejecutar(recibidos);
    }
}