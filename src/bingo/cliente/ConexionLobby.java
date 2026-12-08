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

    public Compra comprarCarton() throws IOException {
        String respuesta = enviar("COMPRAR");
        if (respuesta.startsWith("ERROR ")) {
            return new Compra(respuesta, 0, 0, null);
        }

        try {
            return leerCompra(respuesta);
        } catch (IOException e) {
            cerrarTrasError(conexion, e);
            throw e;
        }
    }

    private static Compra leerCompra(String respuesta) throws IOException {
        String[] partes = respuesta.split(" ", 6);
        if (partes.length != 6 || !partes[0].equals("OK") || !partes[1].equals("COMPRA")
                || !partes[2].equals("SALDO") || !partes[4].equals("CARTON")) {
            throw new IOException("No se pudo leer la respuesta de compra.");
        }

        String[] carton = partes[5].split(":", 2);
        if (carton.length != 2) {
            throw new IOException("El servidor no devolvió un cartón válido.");
        }

        String[] filas = carton[1].split("/", -1);
        int[][] numeros = new int[3][9];
        if (filas.length != numeros.length) {
            throw new IOException("El cartón no tiene tres filas.");
        }

        try {
            int saldo = Integer.parseInt(partes[3]);
            int idCarton = Integer.parseInt(carton[0]);
            if (saldo < 0 || idCarton <= 0) {
                throw new IOException("Saldo o ID no válido en la compra.");
            }
            for (int fila = 0; fila < numeros.length; fila++) {
                String[] casillas = filas[fila].split(",", -1);
                if (casillas.length != numeros[fila].length) {
                    throw new IOException("Una fila del cartón no tiene nueve casillas.");
                }
                for (int columna = 0; columna < casillas.length; columna++) {
                    int numero = Integer.parseInt(casillas[columna]);
                    if (numero < 0 || numero > 90) {
                        throw new IOException("Hay un número de cartón fuera de rango.");
                    }
                    numeros[fila][columna] = numero;
                }
            }
            return new Compra(null, saldo, idCarton, numeros);
        } catch (NumberFormatException e) {
            throw new IOException("El servidor devolvió datos de compra incorrectos.", e);
        }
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

    public record Compra(String error, int saldo, int idCarton, int[][] numeros) {}
}
