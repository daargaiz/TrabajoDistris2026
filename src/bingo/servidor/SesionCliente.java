package bingo.servidor;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

final class SesionCliente {
    private final Socket cliente;
    private final Map<String, Sala> salas;
    private final RegistroJugadores jugadores;
    private Sala.Saldo saldo;
    private String alias;
    private Sala sala;

    SesionCliente(Socket cliente, Map<String, Sala> salas, RegistroJugadores jugadores) {
        this.cliente = cliente;
        this.salas = salas;
        this.jugadores = jugadores;
    }

    void atender() throws IOException {
        BufferedReader entrada = new BufferedReader(
                new InputStreamReader(cliente.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter salida = new BufferedWriter(
                new OutputStreamWriter(cliente.getOutputStream(), StandardCharsets.UTF_8));

        try {
            String linea;
            while ((linea = entrada.readLine()) != null) {
                linea = linea.strip();
                if (linea.equals("SALIR")) {
                    dejarSala();
                    jugadores.guardarCambios();
                    responder(salida, "ADIOS");
                    return;
                }
                String respuesta = procesar(linea);
                jugadores.guardarCambios();     // Guardamos los cambios de saldo antes de enviar la respuesta al cliente.
                responder(salida, respuesta);
            }
        } finally {
            dejarSala();
        }
    }

    private String procesar(String linea) {
        String[] partes = linea.split("\\s+", 2);
        String comando = partes[0];
        String argumento = partes.length == 2 ? partes[1] : "";

        if (comando.equals("HOLA")) {
            return identificar(argumento);
        }
        if (comando.equals("ENTRAR")) {
            return entrar(argumento);
        }
        if (comando.equals("UDP")) {
            return registrarUdp(argumento);
        }
        if (comando.equals("LINEA") || comando.equals("BINGO")) {
            return cantar(comando, argumento);
        }
        if (!argumento.isEmpty()) {
            return "ERROR COMANDO";
        }

        return switch (comando) {
            case "SALAS" -> listarSalas();
            case "SALIR_SALA" -> salirSala();
            case "ESTADO" -> consultarEstado();
            case "RONDA" -> consultarRonda();
            case "BOLAS" -> consultarBolas();
            case "COMPRAR" -> comprarCarton();
            case "CARTONES" -> consultarCartones();
            default -> "ERROR COMANDO";
        };
    }

    private String identificar(String nuevoAlias) {
        if (sala != null) {
            return "ERROR YA_EN_SALA";
        }
        if (!RegistroJugadores.aliasValido(nuevoAlias)) {
            return "ERROR ALIAS_INVALIDO";
        }
        saldo = jugadores.obtenerSaldo(nuevoAlias);     // El alias identifica el saldo que se recupera al volver a conectarse.
        alias = nuevoAlias;
        return "OK " + alias;
    }

    private String listarSalas() {
        if (alias == null) {
            return "ERROR FALTA_ALIAS";
        }
        return "SALAS " + salas.size() + " " + String.join(" ", salas.keySet());
    }

    private String entrar(String idSala) {
        if (alias == null) {
            return "ERROR FALTA_ALIAS";
        }
        Sala elegida = salas.get(idSala);
        if (elegida == null) {
            return "ERROR SALA_NO_EXISTE";
        }
        if (sala != null) {
            return "ERROR YA_EN_SALA";
        }
        if (!elegida.entrar(alias, saldo)) {
            return "ERROR ALIAS_OCUPADO";
        }
        sala = elegida;
        return "OK SALA " + sala.id();
    }

    private String salirSala() {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }
        dejarSala();
        return "OK SALIR_SALA";
    }

    private String registrarUdp(String argumento) {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }

        String[] partes = argumento.split("\\s+", 2);
        boolean conSecuencia = partes.length == 2;
        if (conSecuencia && !partes[1].equals("SECUENCIA")) {
            return "ERROR PUERTO_UDP_INVALIDO";
        }

        int puerto;
        try {
            puerto = Integer.parseInt(partes[0]);
        } catch (NumberFormatException e) {
            return "ERROR PUERTO_UDP_INVALIDO";
        }
        if (puerto < 1 || puerto > 65535) {
            return "ERROR PUERTO_UDP_INVALIDO";
        }

        long partida = sala.registrarDestinoUdp(alias,
                new InetSocketAddress(cliente.getInetAddress(), puerto), conSecuencia);     // Usamos la IP de la conexión TCP y el puerto UDP indicado por el cliente.
        if (conSecuencia) {
            return "OK UDP " + sala.id() + " " + partida;
        }
        return "OK UDP";
    }

    private String consultarEstado() {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }
        Sala.Estado estado = sala.estado();
        List<String> jugadores = estado.jugadores();
        return "ESTADO " + estado.fase() + " SALA " + sala.id() + " JUGADORES " + jugadores.size()
                + " " + String.join(" ", jugadores);
    }

    private String consultarRonda() {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }
        Sala.Ronda ronda = sala.ronda(alias);
        // RONDA <id> <fase> <segundos> SALDO <saldo> LINEA <n> [alias créditos] BINGO ... BOLAS ...
        StringBuilder respuesta = new StringBuilder("RONDA ").append(ronda.partida()).append(' ')
                .append(ronda.fase()).append(' ').append(ronda.segundos()).append(" SALDO ").append(ronda.saldo());
        anexarPremios(respuesta, "LINEA", ronda.linea());
        anexarPremios(respuesta, "BINGO", ronda.bingo());
        return respuesta.append(' ').append(representarBolas(ronda.bolas())).toString();
    }

    private static void anexarPremios(StringBuilder respuesta, String tipo, List<Sala.Premio> premios) {
        respuesta.append(' ').append(tipo).append(' ').append(premios.size());
        for (Sala.Premio premio : premios) {
            respuesta.append(' ').append(premio.alias()).append(' ').append(premio.creditos());
        }
    }

    private String consultarBolas() {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }
        return representarBolas(sala.bolas());
    }

    private static String representarBolas(List<Integer> bolas) {
        StringBuilder respuesta = new StringBuilder("BOLAS ").append(bolas.size());
        for (int numero : bolas) {
            respuesta.append(' ').append(numero);
        }
        return respuesta.toString();
    }

    private String comprarCarton() {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }
        Sala.Compra compra = sala.comprar(alias);
        return switch (compra.resultado()) {
            case COMPRADA -> "OK COMPRA SALDO " + compra.saldo() + " CARTON " + representar(compra.carton());
            case SIN_SALDO -> "ERROR SIN_SALDO";
            case PARTIDA_EN_CURSO -> "ERROR PARTIDA_EN_CURSO";
            case PARTIDA_TERMINADA -> "ERROR PARTIDA_TERMINADA";
        };
    }

    private String consultarCartones() {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }
        Sala.Inventario inventario = sala.inventario(alias);
        StringBuilder respuesta = new StringBuilder("CARTONES ")
                .append(inventario.cartones().size()).append(" SALDO ").append(inventario.saldo());
        for (Carton carton : inventario.cartones()) {
            respuesta.append(' ').append(representar(carton));
        }
        return respuesta.toString();
    }

    private String cantar(String comando, String argumento) {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }

        int idCarton;
        try {
            idCarton = Integer.parseInt(argumento);
        } catch (NumberFormatException e) {
            return "ERROR CARTON_INVALIDO";
        }
        if (idCarton <= 0) {
            return "ERROR CARTON_INVALIDO";
        }

        boolean esBingo = comando.equals("BINGO");
        Sala.ResultadoCanto resultado = sala.cantar(alias, idCarton, esBingo);
        return switch (resultado) {
            case VALIDO -> "OK " + comando + " " + idCarton;
            case PARTIDA_NO_INICIADA -> "ERROR PARTIDA_NO_INICIADA";
            case CARTON_NO_PROPIO -> "ERROR CARTON_NO_PROPIO";
            case INCOMPLETO -> "ERROR CANTO_INCOMPLETO";
            case LINEA_YA_RESUELTA -> "ERROR LINEA_YA_RESUELTA";
            case PARTIDA_TERMINADA -> "ERROR PARTIDA_TERMINADA";
        };
    }

    private static String representar(Carton carton) {
        StringBuilder valores = new StringBuilder().append(carton.id()).append(':');
        for (int fila = 0; fila < Carton.FILAS; fila++) {
            if (fila > 0) {
                valores.append('/');
            }
            for (int columna = 0; columna < Carton.COLUMNAS; columna++) {
                if (columna > 0) {
                    valores.append(',');
                }
                valores.append(carton.numero(fila, columna));
            }
        }
        return valores.toString();
    }

    private void dejarSala() {      // La misma limpieza sirve al cambiar de sala, al salir y al perder la conexión.
        if (sala != null) {
            sala.salir(alias);
            sala = null;
        }
    }

    private static void responder(BufferedWriter salida, String respuesta) throws IOException {
        salida.write(respuesta);
        salida.write('\n');
        salida.flush();

    }
}
