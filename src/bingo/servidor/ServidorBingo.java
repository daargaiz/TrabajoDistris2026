package bingo.servidor;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class ServidorBingo {

    private static final String HOST = "127.0.0.1";
    private static final int PUERTO = 5050;
    private static final int SALAS_INICIALES = 2;
    private static final int HILOS_CLIENTE = 8;
    private static final int REVISION_SALAS_MS = 200;

    public static void main(String[] args) {
        int cantidad = leerCantidadSalas(args);
        if (cantidad < 1) {
            System.err.println("Uso: ServidorBingo [cantidad positiva de salas]");
            return;
        }
        RegistroJugadores jugadores;
        try {
            jugadores = new RegistroJugadores(Path.of("jugadores.xml"));    // Recuperamos los saldos guardados antes de aceptar conexiones.
        } catch (IOException e) {
            System.err.println("Error al cargar los jugadores: " + e.getMessage());
            return;
        }

        Map<String, Sala> salas = crearSalas(cantidad);
        try (ExecutorService pool = Executors.newFixedThreadPool(HILOS_CLIENTE);
             ServerSocket servidor = new ServerSocket(PUERTO, HILOS_CLIENTE, InetAddress.getByName(HOST));
             EmisorUdp emisor = new EmisorUdp();
             ScheduledExecutorService reloj = Executors.newScheduledThreadPool(salas.size())) {
            System.out.printf("Servidor Bingo escuchando en %s:%d%n", HOST, PUERTO);
            System.out.println("Salas disponibles: " + String.join(", ", salas.keySet()));
            System.out.println("Sorteo manual: un número solo o BOLA [sala] <numero>.");
            System.out.println("La primera compra inicia la cuenta atrás. INICIAR [sala] permite saltarla.");
            System.out.println("Después de terminar: NUEVA [sala] abre otra ronda.");
            for (Sala sala : salas.values()) {
                reloj.scheduleWithFixedDelay(() -> sortearBola(sala, emisor),   // El reloj revisa cada sala por separado y saca una bola cuando le toca.
                        REVISION_SALAS_MS, REVISION_SALAS_MS, TimeUnit.MILLISECONDS);
            }

            reloj.scheduleWithFixedDelay(() -> guardarJugadores(jugadores), 1, 1, TimeUnit.SECONDS);    // Guardamos también los premios que se resuelven sin que el jugador envíe otra petición.

            Thread consola = new Thread(() -> leerConsola(salas, emisor), "consola-servidor");
            consola.setDaemon(true);
            consola.start();

            while (true) {
                try {
                    Socket cliente = servidor.accept();
                    // El hilo de la sesión cierra este socket al terminar.
                    pool.execute(() -> atenderCliente(cliente, salas, jugadores));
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

    private static int leerCantidadSalas(String[] args) {
        if (args.length == 0) {
            return SALAS_INICIALES;
        }
        if (args.length != 1) {
            return 0;
        }
        try {
            return Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Map<String, Sala> crearSalas(int cantidad) {
        Map<String, Sala> salas = new LinkedHashMap<>();
        for (int numero = 0; numero < cantidad; numero++) {
            String id = Integer.toString(numero + 1);
            salas.put(id, new Sala(id));
        }
        return Collections.unmodifiableMap(salas);
    }

    private static void leerConsola(Map<String, Sala> salas, EmisorUdp emisor) {
        BufferedReader entrada = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));
        try {
            String linea;
            while ((linea = entrada.readLine()) != null) {
                if (!linea.isBlank()) {
                    procesarOrden(linea.strip(), salas, emisor);
                }
            }
        } catch (IOException e) {
            System.err.println("Error leyendo la consola: " + e.getMessage());
        }
    }

    private static void procesarOrden(String linea, Map<String, Sala> salas, EmisorUdp emisor) {
        String[] partes = linea.split("\\s+");
        if (partes[0].equals("INICIAR") || partes[0].equals("NUEVA")) {
            if (partes.length > 2) {
                System.out.println("ERROR USO: " + partes[0] + " [sala]");
                return;
            }
            String idSala = partes.length == 2 ? partes[1] : "1";
            Sala sala = buscarSala(salas, idSala);
            if (sala != null) {
                if (partes[0].equals("INICIAR")) {
                    iniciarSorteo(sala);
                } else {
                    String resultado = sala.nuevaPartida() ? "OK NUEVA" : "ERROR PARTIDA_NO_TERMINADA";
                    System.out.println(resultado + " SALA " + sala.id());
                }
            }
            return;
        }

        String idSala = "1";
        String textoNumero = linea;
        if (partes[0].equals("BOLA")) {
            if (partes.length == 2) {
                textoNumero = partes[1];
            } else if (partes.length == 3) {
                idSala = partes[1];
                textoNumero = partes[2];
            } else {
                System.out.println("ERROR USO: BOLA [sala] <numero>");
                return;
            }
        }

        int numero;
        try {
            numero = Integer.parseInt(textoNumero);
        } catch (NumberFormatException e) {
            System.out.println("ERROR USO: escribe un número, por ejemplo 78 o BOLA 78.");
            return;
        }

        Sala sala = buscarSala(salas, idSala);
        if (sala != null) {
            responderBola(sala.registrarBola(numero), emisor);
        }
    }

    private static Sala buscarSala(Map<String, Sala> salas, String id) {
        Sala sala = salas.get(id);
        if (sala == null) {
            System.out.println("ERROR SALA_NO_EXISTE " + id);
        }
        return sala;
    }

    private static void iniciarSorteo(Sala sala) {
        String contexto = " SALA " + sala.id();
        switch (sala.iniciarSorteo()) {
            case INICIADO -> System.out.println("OK INICIAR" + contexto);
            case SORTEO_ACTIVO -> System.out.println("ERROR SORTEO_ACTIVO" + contexto);
            case SIN_CARTONES -> System.out.println("ERROR SIN_CARTONES" + contexto);
            case CANTOS_EN_CURSO -> System.out.println("ERROR CANTOS_EN_CURSO" + contexto);
            case PARTIDA_TERMINADA -> System.out.println("ERROR PARTIDA_TERMINADA" + contexto);
        }
    }

    private static void sortearBola(Sala sala, EmisorUdp emisor) {
        Sala.RegistroBola registro = sala.sacarBolaAutomatica();
        if (registro != null) {
            responderBola(registro, emisor);
        }
    }

    private static void responderBola(Sala.RegistroBola registro, EmisorUdp emisor) {
        String contexto = " SALA " + registro.sala();
        switch (registro.resultado()) {
            case REGISTRADA -> {
                System.out.println("OK BOLA " + registro.numero() + contexto);
                emisor.enviarBola(registro);
            }
            case FUERA_DE_RANGO -> System.out.println("ERROR BOLA_FUERA_DE_RANGO" + contexto);
            case REPETIDA -> System.out.println("ERROR BOLA_REPETIDA" + contexto);
            case SIN_CARTONES -> System.out.println("ERROR SIN_CARTONES" + contexto);
            case SORTEO_ACTIVO -> System.out.println("ERROR SORTEO_ACTIVO" + contexto);
            case CANTOS_EN_CURSO -> System.out.println("ERROR CANTOS_EN_CURSO" + contexto);
            case PARTIDA_TERMINADA -> System.out.println("ERROR PARTIDA_TERMINADA" + contexto);
        }
    }

    private static void guardarJugadores(RegistroJugadores jugadores) {
        try {
            jugadores.guardarCambios();
        } catch (IOException e) {
            System.err.println("Error al guardar los jugadores: " + e.getMessage());
        }
    }

    private static void atenderCliente(Socket cliente, Map<String, Sala> salas, RegistroJugadores jugadores) {
        try (cliente) {
            new SesionCliente(cliente, salas, jugadores).atender();
        } catch (IOException e) {
            System.err.println("Sesión interrumpida: " + e.getMessage());
        }
    }
}
