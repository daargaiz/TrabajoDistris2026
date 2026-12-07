package bingo.cliente;

import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketException;

final class ReceptorUdp implements Runnable, Closeable {

    private static final int TAM_BUFFER = 1024;
    private final DatagramSocket socket;

    ReceptorUdp(int puerto) throws SocketException {
        socket = new DatagramSocket(puerto);
    }

    int puerto() {
        return socket.getLocalPort();
    }

    public void run() {
        byte[] datos = new byte[TAM_BUFFER];

        try {
            while (!socket.isClosed()) {
                DatagramPacket paquete = new DatagramPacket(datos, datos.length);
                socket.receive(paquete);

                String mensaje = new String(datos, 0, paquete.getLength());
                mostrarBola(mensaje);
            }
        } catch (IOException e) {
            if (!socket.isClosed()) {
                System.err.println("Error al recibir por UDP: " + e.getMessage());
            }
        }
    }

    private static void mostrarBola(String mensaje) {
        String prefijo = "BOLA ";
        if (!mensaje.startsWith(prefijo)) {
            return;
        }

        try {
            int numero = Integer.parseInt(mensaje.substring(prefijo.length()));
            if (numero >= 1 && numero <= 90) {
                System.out.println("\nBola: " + numero);
            }
        } catch (NumberFormatException e) {
            // Si no es un número de bola, ignoramos el aviso.
        }
    }

    public void close() {
        socket.close();
    }
}
