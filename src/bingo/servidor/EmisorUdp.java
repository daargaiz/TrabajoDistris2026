package bingo.servidor;

import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class EmisorUdp implements Closeable {
    private final DatagramSocket socket;

    EmisorUdp() throws SocketException {
        socket = new DatagramSocket();
    }

    void enviarBola(int numero, List<InetSocketAddress> destinos) {
        byte[] datos = ("BOLA " + numero).getBytes(StandardCharsets.UTF_8);
        for (InetSocketAddress destino : destinos) {
            DatagramPacket paquete = new DatagramPacket(datos, datos.length, destino);
            try {
                socket.send(paquete);
            } catch (IOException e) {
                System.err.println("Error al avisar de la bola por UDP: " + e.getMessage());
            }
        }
    }

    @Override
    public void close() {
        socket.close();
    }
}
