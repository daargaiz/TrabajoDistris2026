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

    public void run() {
        byte[] datos = new byte[TAM_BUFFER];

        try {
            while (!socket.isClosed()) {
                DatagramPacket paquete = new DatagramPacket(datos, datos.length);
                socket.receive(paquete);

                String mensaje = new String(datos, 0, paquete.getLength());
                System.out.println(mensaje);
            }
        } catch (IOException e) {
            if (!socket.isClosed()) {
                System.err.println("Error al recibir por UDP: " + e.getMessage());
            }
        }
    }

    public void close() {
        socket.close();
    }
}
