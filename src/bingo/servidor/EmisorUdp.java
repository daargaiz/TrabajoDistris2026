package bingo.servidor;

import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;

final class EmisorUdp implements Closeable {
    private final DatagramSocket socket;

    EmisorUdp() throws SocketException {
        socket = new DatagramSocket();
    }

    void enviarBola(Sala.RegistroBola registro) {
        byte[] avisoBasico = ("BOLA " + registro.numero()).getBytes(StandardCharsets.UTF_8);
        byte[] avisoNumerado = crearAvisoNumerado(registro);
        for (Sala.DestinoUdp destino : registro.destinos()) {   // Enviamos la bola a los jugadores de esa sala en el formato que pidió cada cliente.
            byte[] datos = destino.conSecuencia() ? avisoNumerado : avisoBasico;
            DatagramPacket paquete = new DatagramPacket(datos, datos.length, destino.direccion());
            try {
                socket.send(paquete);
            } catch (IOException e) {
                System.err.println("Error al avisar de la bola por UDP: " + e.getMessage());
            }
        }
    }

    private static byte[] crearAvisoNumerado(Sala.RegistroBola registro) {  // Cada aviso lleva el historial completo para que el siguiente pueda recuperar una bola perdida.
        StringBuilder mensaje = new StringBuilder("BOLAS ")
                .append(registro.sala()).append(' ')
                .append(registro.partida()).append(' ')
                .append(registro.bolas().size());
        for (int numero : registro.bolas()) {
            mensaje.append(' ').append(numero);
        }
        return mensaje.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        socket.close();
    }
}
