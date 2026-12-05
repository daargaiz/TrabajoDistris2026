package bingo.servidor;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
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
            System.out.println("Sorteo manual: escribe BOLA <numero> en esta consola.");
            Thread consola = new Thread(() -> leerConsola(sala), "bolas-manuales");
            consola.setDaemon(true);
            consola.start();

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


    private static void leerConsola(Sala sala) {
        BufferedReader entrada = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));
        try {
            String linea;
            while ((linea = entrada.readLine()) != null) {
                if (!linea.isBlank()) {
                    procesarOrdenBola(linea.strip(), sala);
                }
            }
        } catch (IOException e) {
            System.err.println("Error leyendo la consola: " + e.getMessage());
        }
    }

    private static void procesarOrdenBola(String linea, Sala sala) {
        String[] partes = linea.split("\\s+", 2);
        if (partes.length != 2 || !partes[0].equals("BOLA")) {
            System.out.println("ERROR USO: BOLA <numero>");
            return;
        }

        int numero;
        try {
            numero = Integer.parseInt(partes[1]);
        } catch (NumberFormatException e) {
            System.out.println("ERROR USO: BOLA <numero>");
            return;
        }

        switch (sala.registrarBola(numero)) {
            case REGISTRADA -> System.out.println("OK BOLA " + numero);
            case FUERA_DE_RANGO -> System.out.println("ERROR BOLA_FUERA_DE_RANGO");
            case REPETIDA -> System.out.println("ERROR BOLA_REPETIDA");
            case SIN_CARTONES -> System.out.println("ERROR SIN_CARTONES");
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
