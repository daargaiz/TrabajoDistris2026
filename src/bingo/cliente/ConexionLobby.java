package bingo.cliente;

import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class ConexionLobby implements Closeable {
    private static final int ESPERA_MS = 3000;
    private final ConexionTcp conexion;
    private final List<String> salas;

    private ConexionLobby(ConexionTcp conexion, List<String> salas) {
        this.conexion = conexion;
        this.salas = salas;
    }

    public static ConexionLobby abrir(String host, int puerto, String alias) throws IOException {
        ConexionTcp conexion = new ConexionTcp(host, puerto, ESPERA_MS);
        try {
            String respuesta = conexion.enviar("HOLA " + alias);
            if (!respuesta.equals("OK " + alias)) {
                throw new IOException("Alias rechazado: " + respuesta);
            }
            List<String> salas = leerSalas(conexion.enviar("SALAS"));
            return new ConexionLobby(conexion, salas);
        } catch (IOException e) {
            cerrarTrasError(conexion, e);
            throw e;
        }
    }

    private static List<String> leerSalas(String respuesta) throws IOException {
        String[] partes = respuesta.split(" ");
        if (partes.length < 3 || !partes[0].equals("SALAS")
                || !partes[1].equals(Integer.toString(partes.length - 2))) {
            throw new IOException("No se pudo leer la lista de salas: " + respuesta);
        }

        List<String> ids = new ArrayList<>();
        for (int i = 2; i < partes.length; i++) {
            ids.add(partes[i]);
        }
        return List.copyOf(ids);
    }

    public List<String> salas() {
        return salas;
    }

    public String entrarSala(String id) throws IOException {
        return enviar("ENTRAR " + id);
    }

    public String salirSala() throws IOException {
        return enviar("SALIR_SALA");
    }

    private String enviar(String orden) throws IOException {
        try {
            return conexion.enviar(orden);
        } catch (IOException e) {
            cerrarTrasError(conexion, e);
            throw e;
        }
    }

    private static void cerrarTrasError(ConexionTcp conexion, IOException error) {
        try {
            conexion.close();
        } catch (IOException e) {
            error.addSuppressed(e);
        }
    }

    @Override
    public void close() throws IOException {
        conexion.close();
    }
}
