package bingo.cliente;

import java.io.IOException;
import java.net.SocketException;
import java.util.Scanner;

public final class ClienteBingo {

    private static final int PUERTO = 5050;
    private static final String HOST = "127.0.0.1";

    public static void main(String[] args) {

        try (Scanner teclado = new Scanner(System.in);
             ConexionTcp conexion = new ConexionTcp(HOST, PUERTO)) {

            System.out.print("Introduzca su alias: ");
            if (!teclado.hasNextLine()) {
                return;
            }

            String alias = teclado.nextLine().strip();
            String respuesta = conexion.enviar("HOLA " + alias);
            System.out.println(respuesta);
            if (!respuesta.startsWith("OK ")) {
                return;
            }

            respuesta = conexion.enviar("ENTRAR 1");
            System.out.println(respuesta);
            if (!respuesta.equals("OK SALA 1")) {
                return;
            }

            menuConAvisosUdp(teclado, conexion);
            System.out.println(conexion.enviar("SALIR"));

        } catch (IOException e) {
            System.err.println("Error de conexión: " + e.getMessage());
            e.printStackTrace();
        }

    }

    private static void menuConAvisosUdp(Scanner teclado, ConexionTcp conexion) throws IOException {
        ReceptorUdp receptor;
        try {
            receptor = new ReceptorUdp(0);
        } catch (SocketException e) {
            System.out.println("Avisos UDP no disponibles. Usa la opción 4.");
            menu(teclado, conexion);
            return;
        }

        try (receptor) {
            String respuesta = conexion.enviar("UDP " + receptor.puerto());
            if (respuesta.equals("OK UDP")) {
                Thread hilo = new Thread(receptor, "avisos-udp");
                hilo.start();
            } else {
                System.out.println("Avisos UDP no disponibles. Usa la opción 4.");
            }
            menu(teclado, conexion);
        }
    }

    private static void menu(Scanner teclado, ConexionTcp conexion) throws IOException {
        while (true) {
            System.out.println("1. Comprar un cartón");
            System.out.println("2. Ver mis cartones");
            System.out.println("3. Ver estado de la sala");
            System.out.println("4. Ver bolas");
            System.out.println("0. Salir");
            System.out.print("Seleccione que quiere hacer: ");

            if (!teclado.hasNextLine()) {
                return;
            }

            String opcion = teclado.nextLine().strip();
            switch (opcion) {
                case "0": {
                    return;
                }
                case "1": {
                    System.out.println(conexion.enviar("COMPRAR"));
                    break;
                }
                case "2": {
                    mostrarCartones(conexion.enviar("CARTONES"));
                    break;
                }
                case "3": {
                    String estado = conexion.enviar("ESTADO");
                    mostrarEstado(estado);
                    break;
                }
                case "4": {
                    String bolas = conexion.enviar("BOLAS");
                    mostrarBolas(bolas);
                    break;
                }
                default: {
                    System.out.println("Opción no válida.");
                    break;
                }
            }
        }
    }

    private static void mostrarCartones(String respuesta) {
        // CARTONES <cantidad> SALDO <saldo> seguido de los cartones.
        String[] partes = respuesta.split(" ");
        if (partes.length < 4 || !partes[0].equals("CARTONES") || !partes[2].equals("SALDO")) {
            System.out.println(respuesta);
            return;
        }

        System.out.println("Saldo: " + partes[3] + " créditos");
        if (partes.length == 4) {
            System.out.println("Todavía no tienes cartones.");
            return;
        }

        for (int i = 4; i < partes.length; i++) {
            mostrarCarton(partes[i]);
        }
    }

    private static void mostrarCarton(String datos) {
        String[] partes = datos.split(":", 2);
        if (partes.length != 2) {
            System.out.println(datos);
            return;
        }

        System.out.println("Cartón " + partes[0] + ":");
        String[] filas = partes[1].split("/");
        for (String fila : filas) {
            String[] casillas = fila.split(",");
            for (String casilla : casillas) {
                if (casilla.equals("0")) {
                    casilla = "-";
                }
                System.out.printf("%3s", casilla);
            }
            System.out.println();
        }
    }

    private static void mostrarEstado(String respuesta) {
        // ESTADO <fase> SALA <id> JUGADORES <cantidad> [alias...]
        String[] partes = respuesta.split(" ", 7);
        if (partes.length < 6 || !partes[0].equals("ESTADO")
                || !partes[2].equals("SALA") || !partes[4].equals("JUGADORES")) {
            System.out.println(respuesta);
            return;
        }

        System.out.println("Sala: " + partes[3]);
        System.out.println("Estado: " + partes[1]);
        String lineaJugadores = "Jugadores: " + partes[5];
        if (partes.length == 7 && !partes[6].isEmpty()) {
            lineaJugadores += " (" + partes[6].replace(" ", ", ") + ")";
        }
        System.out.println(lineaJugadores);
    }

    private static void mostrarBolas(String respuesta) {
        if (respuesta.equals("BOLAS 0")) {
            System.out.println("No ha salido ninguna bola aún.");
            return;
        }

        String[] partes = respuesta.split(" ", 3);
        if (partes.length != 3 || !partes[0].equals("BOLAS")) {
            System.out.println(respuesta);
            return;
        }

        System.out.println("Bolas (" + partes[1] + " bolas en total): " + partes[2].replace(" ", ", "));
    }
}
