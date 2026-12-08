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
    private String alias;
    private Sala sala;

    SesionCliente(Socket cliente, Map<String, Sala> salas) {
        this.cliente = cliente;
        this.salas = salas;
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
                    responder(salida, "ADIOS");
                    return;
                }
                responder(salida, procesar(linea));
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
        if (nuevoAlias.isEmpty() || nuevoAlias.codePoints().anyMatch(Character::isWhitespace)) {
            return "ERROR ALIAS_INVALIDO";
        }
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
        if (!elegida.entrar(alias)) {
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
                new InetSocketAddress(cliente.getInetAddress(), puerto), conSecuencia);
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
        String fase = estado.jugando() ? "JUGANDO" : "ESPERANDO";
        List<String> jugadores = estado.jugadores();
        return "ESTADO " + fase + " SALA " + sala.id() + " JUGADORES " + jugadores.size()
                + " " + String.join(" ", jugadores);
    }

    private String consultarBolas() {
        if (sala == null) {
            return "ERROR NO_EN_SALA";
        }
        List<Integer> bolas = sala.bolas();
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
        Sala.ResultadoCanto resultado = sala.validarCanto(alias, idCarton, esBingo);
        return switch (resultado) {
            case VALIDO -> "OK " + comando + " " + idCarton;
            case PARTIDA_NO_INICIADA -> "ERROR PARTIDA_NO_INICIADA";
            case CARTON_NO_PROPIO -> "ERROR CARTON_NO_PROPIO";
            case INCOMPLETO -> "ERROR CANTO_INCOMPLETO";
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

    private void dejarSala() {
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
