package bingo.cliente;

import java.io.IOException;
import java.util.List;
import java.util.Scanner;
import java.util.StringJoiner;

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
        
            while (true) {  // Usamos la misma conexión TCP y el mismo alias al cambiar de sala.
                String sala = elegirSala(teclado, conexion);
                if (sala == null || !menuConAvisosUdp(teclado, conexion, sala)) {
                    break;
                }
            }
            System.out.println(conexion.enviar("SALIR"));

        } catch (IOException e) {
            System.err.println("Error de conexión: " + e.getMessage());
            e.printStackTrace();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

    }

    private static String elegirSala(Scanner teclado, ConexionTcp conexion) throws IOException {
        String respuesta = conexion.enviar("SALAS");
        String[] partes = respuesta.split(" ");

        if (partes.length < 3 || !partes[0].equals("SALAS") || !partes[1].equals(Integer.toString(partes.length - 2))) {
            throw new IOException("No se pudo leer la lista de salas: " + respuesta);
        }

        List<String> salas = List.of(partes).subList(2, partes.length);

        while (true) {
            System.out.println("Salas disponibles: " + String.join(", ", salas));
            System.out.print("Elige una sala o escribe 0 para salir: ");

            if (!teclado.hasNextLine()) {
                return null;
            }

            String sala = teclado.nextLine().strip();

            if (sala.equals("0")) {
                return null;
            }

            if (!salas.contains(sala)) {
                System.out.println("La sala " + sala + " no está disponible. Elige una de las salas de la lista.");
                continue;
            }

            respuesta = conexion.enviar("ENTRAR " + sala);

            if (respuesta.equals("OK SALA " + sala)) {
                System.out.println(respuesta);
                return sala;
            }

            switch (respuesta) {
                case "ERROR ALIAS_OCUPADO": {
                    System.out.println("Ese alias ya está en uso en esa sala. Elige otra sala.");
                    break;
                }
                case "ERROR SALA_NO_EXISTE": {
                    System.out.println("Esa sala no está disponible. Elige otra sala.");
                    break;
                }
                default: {
                    throw new IOException("No se pudo entrar en la sala: " + respuesta);
                }
            }            
        }

    }

    private static boolean menuConAvisosUdp(Scanner teclado, ConexionTcp conexion, String sala)
            throws IOException, InterruptedException {
        ReceptorUdp receptor;

        try {
            receptor = new ReceptorUdp(HOST, sala);
        } catch (IOException e) {
            System.out.println("Avisos UDP no disponibles. Usa la opción 4.");
            return menu(teclado, conexion);
        }

        Thread hilo = new Thread(receptor, "avisos-udp");

        try (receptor) {
            if (receptor.registrar(conexion)) {
                hilo.start();
            } else {
                System.out.println("Avisos UDP no disponibles. Usa la opción 4.");
            }

            return menu(teclado, conexion);
        } finally {
            hilo.join();    // Esperamos a que termine el receptor UDP de la sala anterior antes de volver al selector.
        }
    }

    private static boolean menu(Scanner teclado, ConexionTcp conexion) throws IOException {
        while (true) {
            System.out.println("1. Comprar un cartón");
            System.out.println("2. Ver mis cartones");
            System.out.println("3. Ver estado y resultado de la sala");
            System.out.println("4. Ver bolas");
            System.out.println("5. Cantar línea");
            System.out.println("6. Cantar bingo");
            System.out.println("7. Volver a salas");
            System.out.println("0. Salir");
            System.out.print("Seleccione que quiere hacer: ");

            if (!teclado.hasNextLine()) {
                return false;
            }

            String opcion = teclado.nextLine().strip();
            switch (opcion) {
                case "0": {
                    return false;
                }
                case "1": {
                    System.out.println(conexion.enviar("COMPRAR"));
                    break;
                }
                case "2": {
                    mostrarCartones(conexion.enviar("CARTONES"));
                    break;
                }
                case "3": {     // ESTADO da los jugadores de la sala y RONDA da el saldo y los premios oficiales.
                    String estado = conexion.enviar("ESTADO");
                    ConexionLobby.Ronda ronda = ConexionLobby.leerRonda(conexion.enviar("RONDA").split(" "));
                    mostrarEstado(estado, ronda);
                    break;
                }
                case "4": {
                    String bolas = conexion.enviar("BOLAS");
                    mostrarBolas(bolas);
                    break;
                }
                case "5": {
                    cantar(teclado, conexion, "LINEA");
                    break;
                }
                case "6": {
                    cantar(teclado, conexion, "BINGO");
                    break;
                }
                case "7": {
                    String respuesta = conexion.enviar("SALIR_SALA");
                    if (respuesta.equals("OK SALIR_SALA")) {
                        return true;
                    }
                    System.out.println("No se pudo salir de la sala: " + respuesta);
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

    private static void mostrarEstado(String respuesta, ConexionLobby.Ronda ronda) {
        // ESTADO <fase> SALA <id> JUGADORES <cantidad> [alias...]
        String[] partes = respuesta.split(" ", 7);
        if (partes.length < 6 || !partes[0].equals("ESTADO")
                || !partes[2].equals("SALA") || !partes[4].equals("JUGADORES")) {
            System.out.println(respuesta);
            return;
        }

        System.out.println("Sala: " + partes[3]);
        System.out.println("Ronda: " + ronda.partida());
        System.out.println("Estado: " + ronda.fase());
        String lineaJugadores = "Jugadores: " + partes[5];
        if (partes.length == 7 && !partes[6].isEmpty()) {
            lineaJugadores += " (" + partes[6].replace(" ", ", ") + ")";
        }
        System.out.println(lineaJugadores);
        System.out.println("Saldo: " + ronda.saldo() + " créditos");

        boolean finalizada = ronda.fase() == ConexionLobby.Fase.FINALIZADA;
        mostrarPremios("Línea", ronda.linea(), finalizada);
        mostrarPremios("Bingo", ronda.bingo(), finalizada);
    }

    private static void mostrarPremios(String tipo, List<ConexionLobby.Premio> premios, boolean finalizada) {
        StringJoiner ganadores = new StringJoiner(", ").setEmptyValue(finalizada ? "sin ganador" : "pendiente");
        for (ConexionLobby.Premio premio : premios) {
            ganadores.add(premio.alias() + " (+" + premio.creditos() + " créditos)");
        }
        System.out.println(tipo + ": " + ganadores);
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

    private static void cantar(Scanner teclado, ConexionTcp conexion, String comando) throws IOException {
        System.out.print("ID del cartón (puedes verlo en la opción 2): ");

        if (!teclado.hasNextLine()) {
            return;
        }

        int idCarton;
        try {
            idCarton = Integer.parseInt(teclado.nextLine().strip());
        } catch (NumberFormatException e) {
            System.out.println("El ID del cartón no es un entero.");
            return;
        }

        if (idCarton <= 0) {
            System.out.println("El ID del cartón no es positivo.");
            return;
        }

        String respuesta = conexion.enviar(comando + " " + idCarton);
        boolean esBingo = comando.equals("BINGO");
        if (respuesta.equals("OK " + comando + " " + idCarton)) {
            String canto = esBingo ? "Bingo válido" : "Línea válida";
            System.out.println(canto + " en el cartón " + idCarton + ". Consulta el premio en la opción 3.");
            return;
        }

        switch (respuesta) {
            case "ERROR PARTIDA_NO_INICIADA": {
                System.out.println("La partida todavía no ha empezado.");
                break;
            }
            case "ERROR CARTON_NO_PROPIO": {
                System.out.println("El cartón con ese ID no es tuyo.");
                break;
            }
            case "ERROR CANTO_INCOMPLETO": {
                if (esBingo) {
                    System.out.println("Aún no puedes cantar bingo: falta completar el cartón.");
                } else {
                    System.out.println("Aún no puedes cantar línea.");
                }
                break;
            }
            default: {
                System.out.println(respuesta);
                break;
            }
        }
    }

}
