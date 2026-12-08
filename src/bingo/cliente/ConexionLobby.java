package bingo.cliente;

import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

public final class ConexionLobby implements Closeable {
    private static final int ESPERA_MS = 3000;
    private final ConexionTcp conexion;
    private final List<String> salas;
    private final String host;

    private ConexionLobby(ConexionTcp conexion, List<String> salas, String host) {
        this.conexion = conexion;
        this.salas = salas;
        this.host = host;
    }

    public static ConexionLobby abrir(String host, int puerto, String alias) throws IOException {
        ConexionTcp conexion = new ConexionTcp(host, puerto, ESPERA_MS);
        try {
            String respuesta = conexion.enviar("HOLA " + alias);
            if (!respuesta.equals("OK " + alias)) {
                throw new IOException("Alias rechazado: " + respuesta);
            }
            List<String> salas = leerSalas(conexion.enviar("SALAS"));
            return new ConexionLobby(conexion, salas, host);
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

    public ReceptorSalaUdp abrirAvisos(String idSala) throws IOException {
        DatagramSocket socket;
        InetAddress servidor;
        try {
            servidor = InetAddress.getByName(host);
            socket = new DatagramSocket(0);
        } catch (IOException e) {
            return null;
        }

        boolean registrado = false;
        try {
            String[] partes = enviar("UDP " + socket.getLocalPort() + " SECUENCIA").split(" ");
            if (partes.length != 4 || !partes[0].equals("OK") || !partes[1].equals("UDP")
                    || !partes[2].equals(idSala)) {
                return null;
            }
            long partida = Long.parseLong(partes[3]);
            if (partida <= 0) {
                return null;
            }
            ReceptorSalaUdp receptor = new ReceptorSalaUdp(socket, servidor, idSala, partida);
            registrado = true;
            return receptor;
        } catch (NumberFormatException e) {
            return null;
        } finally {
            if (!registrado) {
                socket.close();
            }
        }
    }

    public List<Integer> consultarBolas() throws IOException {
        String[] partes = enviar("BOLAS").split(" ");
        try {
            if (partes.length < 2 || !partes[0].equals("BOLAS")) {
                throw new IOException("No se pudo leer el historial de bolas.");
            }
            return leerBolas(partes, 1);
        } catch (IOException e) {
            cerrarTrasError(conexion, e);
            throw e;
        }
    }

    static List<Integer> leerBolas(String[] partes, int posicionCantidad) throws IOException {
        try {
            int cantidad = Integer.parseInt(partes[posicionCantidad]);
            if (cantidad < 0 || cantidad > 90 || cantidad != partes.length - posicionCantidad - 1) {
                throw new IOException("La cantidad de bolas no coincide con el historial.");
            }
            List<Integer> bolas = new ArrayList<>();
            for (int i = posicionCantidad + 1; i < partes.length; i++) {
                int numero = Integer.parseInt(partes[i]);
                if (numero < 1 || numero > 90 || bolas.contains(numero)) {
                    throw new IOException("El historial contiene una bola inválida.");
                }
                bolas.add(numero);
            }
            return List.copyOf(bolas);
        } catch (NumberFormatException e) {
            throw new IOException("El historial contiene datos incorrectos.", e);
        }
    }

    public Inventario consultarCartones() throws IOException {
        String[] partes = enviar("CARTONES").split(" ");
        try {
            return leerInventario(partes);
        } catch (IOException e) {
            cerrarTrasError(conexion, e);
            throw e;
        }
    }

    private static Inventario leerInventario(String[] partes) throws IOException {
        if (partes.length < 4 || !partes[0].equals("CARTONES") || !partes[2].equals("SALDO")) {
            throw new IOException("No se pudo leer el inventario de cartones.");
        }
        try {
            int cantidad = Integer.parseInt(partes[1]);
            int saldo = Integer.parseInt(partes[3]);
            if (cantidad != partes.length - 4 || saldo < 0) {
                throw new IOException("El inventario no tiene la cantidad o el saldo esperados.");
            }
            List<Carton> cartones = new ArrayList<>();
            for (int i = 4; i < partes.length; i++) {
                cartones.add(leerCarton(partes[i]));
            }
            return new Inventario(saldo, List.copyOf(cartones));
        } catch (NumberFormatException e) {
            throw new IOException("El inventario contiene datos incorrectos.", e);
        }
    }

    public String cantar(boolean bingo, int idCarton) throws IOException {
        return enviar((bingo ? "BINGO " : "LINEA ") + idCarton);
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

        try {
            int saldo = Integer.parseInt(partes[3]);
            if (saldo < 0) {
                throw new IOException("Saldo no válido en la compra.");
            }
            Carton carton = leerCarton(partes[5]);
            return new Compra(null, saldo, carton.id(), carton.numeros());
        } catch (NumberFormatException e) {
            throw new IOException("El servidor devolvió datos de compra incorrectos.", e);
        }
    }

    private static Carton leerCarton(String datos) throws IOException {
        String[] carton = datos.split(":", 2);
        if (carton.length != 2) {
            throw new IOException("El servidor no devolvió un cartón válido.");
        }

        String[] filas = carton[1].split("/", -1);
        int[][] numeros = new int[3][9];
        if (filas.length != numeros.length) {
            throw new IOException("El cartón no tiene tres filas.");
        }

        try {
            int idCarton = Integer.parseInt(carton[0]);
            if (idCarton <= 0) {
                throw new IOException("ID de cartón no válido.");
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
            return new Carton(idCarton, numeros);
        } catch (NumberFormatException e) {
            throw new IOException("El servidor devolvió un cartón con datos incorrectos.", e);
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

    public record Inventario(int saldo, List<Carton> cartones) {}

    public record Carton(int id, int[][] numeros) {}
}
