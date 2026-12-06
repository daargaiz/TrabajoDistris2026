package bingo.cliente;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public final class ClienteBingo {

    private static final int PUERTO = 5050;
    private static final String HOST = "127.0.0.1";

    public static void main(String[] args) {

        try (Scanner teclado = new Scanner(System.in);
             Socket cliente = new Socket(HOST, PUERTO)) {
            BufferedReader entrada = new BufferedReader(
                    new InputStreamReader(cliente.getInputStream()));
            BufferedWriter salida = new BufferedWriter(
                    new OutputStreamWriter(cliente.getOutputStream()));

            System.out.print("Introduzca su alias: ");
            if (!teclado.hasNextLine()) {
                return;
            }

            String alias = teclado.nextLine().strip();
            String respuesta = enviar("HOLA " + alias, entrada, salida);
            System.out.println(respuesta);
            if (!respuesta.startsWith("OK ")) {
                return;
            }

            respuesta = enviar("ENTRAR 1", entrada, salida);
            System.out.println(respuesta);
            if (!respuesta.equals("OK SALA 1")) {
                return;
            }

            menu(teclado, entrada, salida);
            System.out.println(enviar("SALIR", entrada, salida));
        } catch (IOException e) {
            System.err.println("Error de conexión: " + e.getMessage());
            e.printStackTrace();
        }

    }

    private static void menu(Scanner teclado, BufferedReader entrada, BufferedWriter salida) throws IOException {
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
                System.out.println(enviar("COMPRAR", entrada, salida));
            } else {
                System.out.println("Opción no válida.");
            }
        }
    }

    private static String enviar(String comando, BufferedReader entrada, BufferedWriter salida) throws IOException {
        salida.write(comando);
        salida.newLine();
        salida.flush();

        String respuesta = entrada.readLine();
        if (respuesta == null) {
            throw new EOFException("El servidor cerró la conexión.");
        }
        return respuesta;
    }
}
