package bingo.cliente;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;

final class ConexionTcp implements Closeable {
    private final Socket cliente;
    private final BufferedReader entrada;
    private final BufferedWriter salida;

    ConexionTcp(String host, int puerto) throws IOException {
        this(host, puerto, 0);
    }

    ConexionTcp(String host, int puerto, int esperaMs) throws IOException {
        cliente = new Socket();
        try {
            cliente.connect(new InetSocketAddress(host, puerto), esperaMs);
            cliente.setSoTimeout(esperaMs);
            entrada = new BufferedReader(new InputStreamReader(cliente.getInputStream()));
            salida = new BufferedWriter(new OutputStreamWriter(cliente.getOutputStream()));
        } catch (IOException e) {
            cliente.close();
            System.err.println("Error de conexión: " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }

    String enviar(String comando) throws IOException {      // Cada petición ocupa una línea y el servidor devuelve una línea de respuesta.
        salida.write(comando);
        salida.newLine();
        salida.flush();

        String respuesta = entrada.readLine();
        if (respuesta == null) {
            throw new EOFException("El servidor cerró la conexión.");
        }
        return respuesta;
    }

    public void close() throws IOException {
        cliente.close();
    }
}
