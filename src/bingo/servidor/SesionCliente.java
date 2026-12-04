package bingo.servidor;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

final class SesionCliente {
    private final Socket cliente;

    SesionCliente(Socket cliente) {
        this.cliente = cliente;
    }

    void atender() throws IOException {
        BufferedReader entrada = new BufferedReader(
                new InputStreamReader(cliente.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter salida = new BufferedWriter(
                new OutputStreamWriter(cliente.getOutputStream(), StandardCharsets.UTF_8));

        String linea;
        while ((linea = entrada.readLine()) != null) {
            salida.write(linea);
            salida.write('\n');
            salida.flush();
        }
    }
}
