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
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class ServidorBingo {

    private static final String HOST = "127.0.0.1";
    private static final int PUERTO = 5050;
    private static final int HILOS_CLIENTE = 2;
    private static final int SEGUNDOS_ENTRE_BOLAS = 3;

    public static void main(String[] args) {
        Sala sala = new Sala("1");
        try (ExecutorService pool = Executors.newFixedThreadPool(HILOS_CLIENTE);
             ServerSocket servidor = new ServerSocket(PUERTO, 1, InetAddress.getByName(HOST));
             EmisorUdp emisor = new EmisorUdp();
             ScheduledExecutorService reloj = Executors.newSingleThreadScheduledExecutor()) {
            System.out.printf("Servidor Bingo escuchando en %s:%d%n", HOST, PUERTO);
            System.out.println("Sorteo manual: escribe un número del 1 al 90, por ejemplo 78 o BOLA 78.");
            System.out.println("Sorteo automático: escribe INICIAR después de comprar un cartón.");
            reloj.scheduleWithFixedDelay(() -> sortearBola(sala, emisor),
                    SEGUNDOS_ENTRE_BOLAS, SEGUNDOS_ENTRE_BOLAS, TimeUnit.SECONDS);

            Thread consola = new Thread(() -> leerConsola(sala, emisor), "consola-servidor");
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


    private static void leerConsola(Sala sala, EmisorUdp emisor) {
        BufferedReader entrada = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));
        try {
            String linea;
            while ((linea = entrada.readLine()) != null) {
                if (!linea.isBlank()) {
                    procesarOrden(linea.strip(), sala, emisor);
                }
            }
        } catch (IOException e) {
            System.err.println("Error leyendo la consola: " + e.getMessage());
        }
    }

    private static void procesarOrden(String linea, Sala sala, EmisorUdp emisor) {
        if (linea.equals("INICIAR")) {
            switch (sala.iniciarSorteo()) {
                case INICIADO -> System.out.println("OK INICIAR");
                case SORTEO_ACTIVO -> System.out.println("ERROR SORTEO_ACTIVO");
                case SIN_CARTONES -> System.out.println("ERROR SIN_CARTONES");
                case SIN_BOLAS -> System.out.println("ERROR SIN_BOLAS");
            }
            return;
        }

        String[] partes = linea.split("\\s+", 2);
        String textoNumero = linea;
        if (partes.length == 2 && partes[0].equals("BOLA")) {
            textoNumero = partes[1];
        }

        int numero;
        try {
            numero = Integer.parseInt(textoNumero);
        } catch (NumberFormatException e) {
            System.out.println("ERROR USO: escribe un número, por ejemplo 78 o BOLA 78.");
            return;
        }

        responderBola(sala.registrarBola(numero), emisor);
    }

    private static void sortearBola(Sala sala, EmisorUdp emisor) {
        Sala.RegistroBola registro = sala.sacarBolaAutomatica();
        if (registro != null) {
            responderBola(registro, emisor);
        }
    }

    private static void responderBola(Sala.RegistroBola registro, EmisorUdp emisor) {
        switch (registro.resultado()) {
            case REGISTRADA -> {
                System.out.println("OK BOLA " + registro.numero());
                emisor.enviarBola(registro.numero(), registro.destinos());
            }
            case FUERA_DE_RANGO -> System.out.println("ERROR BOLA_FUERA_DE_RANGO");
            case REPETIDA -> System.out.println("ERROR BOLA_REPETIDA");
            case SIN_CARTONES -> System.out.println("ERROR SIN_CARTONES");
            case SORTEO_ACTIVO -> System.out.println("ERROR SORTEO_ACTIVO");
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
