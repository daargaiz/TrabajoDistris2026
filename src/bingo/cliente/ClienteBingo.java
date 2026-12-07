package bingo.cliente;

import java.io.IOException;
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

            menu(teclado, conexion);
            System.out.println(conexion.enviar("SALIR"));

        } catch (IOException e) {
            System.err.println("Error de conexión: " + e.getMessage());
            e.printStackTrace();
        }

    }

    private static void menu(Scanner teclado, ConexionTcp conexion) throws IOException {
        while (true) {
            System.out.println("1. Comprar un cartón");
            System.out.println("0. Salir");
            System.out.print("Seleccione que quiere hacer: ");

            if (!teclado.hasNextLine()) {
                return;
            }

            String opcion = teclado.nextLine().strip();
            if (opcion.equals("0")) {
                return;
            }

            if (opcion.equals("1")) {
                System.out.println(conexion.enviar("COMPRAR"));
            } else {
                System.out.println("Opción no válida.");
            }
        }
    }
}
