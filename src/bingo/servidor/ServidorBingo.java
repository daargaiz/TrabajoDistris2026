package bingo.servidor;

import java.io.IOException;
import java.net.*;
import java.net.ServerSocket;
import java.net.Socket;

public final class ServidorBingo {
    private static final String HOST = "127.0.0.1";
    private static final int PUERTO = 5050;

    public static void main(String[] args) {
        try (ServerSocket servidor = new ServerSocket(PUERTO, 1, InetAddress.getByName(HOST))) {
            System.out.printf("Servidor Bingo escuchando en %s:%d%n", HOST, PUERTO);

            while (true) {
                Socket cliente = servidor.accept();
                try (cliente) {
                    new SesionCliente(cliente).atender();
                } catch (IOException e) {
                    System.err.println("Sesión interrumpida: " + e.getMessage());
                }
            }


        } catch (IOException e) {
            System.err.println("Error del servidor: " + e.getMessage());
        }
    }
}
