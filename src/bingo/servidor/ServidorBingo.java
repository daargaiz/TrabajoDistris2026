package bingo.servidor;

import java.io.IOException;
import java.net.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ServidorBingo {

    private static final String HOST = "127.0.0.1";
    private static final int PUERTO = 5050;
    private static final int HILOS_CLIENTE = 2;

    public static void main(String[] args) {
        Sala sala = new Sala("1");
        try (ExecutorService pool = Executors.newFixedThreadPool(HILOS_CLIENTE);
             ServerSocket servidor = new ServerSocket(PUERTO, 1, InetAddress.getByName(HOST))) {
            System.out.printf("Servidor Bingo escuchando en %s:%d%n", HOST, PUERTO);

            while (true) {
                try {
                    Socket cliente = servidor.accept();
                    // El hilo de la sesión cierra este socket al terminar.
                    pool.execute(() -> atenderCliente(cliente, sala));
                } catch (IOException e2) {
                    System.err.println("Error del cliente: " + e2.getMessage());
                    e2.printStackTrace();
                }

            }


        } catch (IOException e) {
            System.err.println("Error del servidor: " + e.getMessage());
            e.printStackTrace();
        }
    }


    private static void atenderCliente(Socket cliente, Sala sala) {
        try (cliente) {
            new SesionCliente(cliente, sala).atender();
        } catch (IOException e) {
            System.err.println("Sesión interrumpida: " + e.getMessage());
        }
    }
}
