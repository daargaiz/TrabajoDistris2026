package bingo.servidor;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class SesionCliente {
    private final Socket cliente;
    private final Sala sala;
    private String alias;
    private boolean enSala;

    SesionCliente(Socket cliente, Sala sala) {
        this.cliente = cliente;
        this.sala = sala;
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
        String argumento = partes.length == 2 ? partes[1] : "";

        return switch (partes[0]) {
            case "HOLA" -> identificar(argumento);
            case "ENTRAR" -> entrar(argumento);
            case "ESTADO" -> argumento.isEmpty() ? consultarEstado() : "ERROR COMANDO";
            default -> "ERROR COMANDO";
        };
    }

    private String identificar(String nuevoAlias) {
        if (enSala) {
            return "ERROR YA_EN_SALA";
        }
        if (nuevoAlias.isEmpty() || nuevoAlias.codePoints().anyMatch(Character::isWhitespace)) {
            return "ERROR ALIAS_INVALIDO";
        }
        alias = nuevoAlias;
        return "OK " + alias;
    }

    private String entrar(String idSala) {
        if (alias == null) {
            return "ERROR FALTA_ALIAS";
        }
        if (!sala.id().equals(idSala)) {
            return "ERROR SALA_NO_EXISTE";
        }
        if (enSala) {
            return "ERROR YA_EN_SALA";
        }
        if (!sala.entrar(alias)) {
            return "ERROR ALIAS_OCUPADO";
        }
        enSala = true;
        return "OK SALA " + sala.id();
    }

    private String consultarEstado() {
        if (!enSala) {
            return "ERROR NO_EN_SALA";
        }
        List<String> jugadores = sala.jugadores();
        return "ESTADO ESPERANDO SALA " + sala.id() + " JUGADORES " + jugadores.size()
                + " " + String.join(" ", jugadores);
    }

    private void dejarSala() {
        if (enSala) {
            sala.salir(alias);
            enSala = false;
        }
    }

    private static void responder(BufferedWriter salida, String respuesta) throws IOException {
        salida.write(respuesta);
        salida.write('\n');
        salida.flush();
    }
}
