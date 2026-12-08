package bingo.cliente;

import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class ReceptorUdp implements Runnable, Closeable {

    private static final int TAM_BUFFER = 1024;
    private final DatagramSocket socket;
    private final InetAddress servidor;
    private final String sala;
    private long partida;
    private int cantidadBolas;

    ReceptorUdp(String host, String sala) throws IOException {
        this.servidor = InetAddress.getByName(host);
        this.sala = sala;
        socket = new DatagramSocket(0);
    }

    boolean registrar(ConexionTcp conexion) throws IOException {    // Comunicamos por TCP en qué puerto UDP queremos recibir los avisos numerados.
        String[] respuesta = conexion.enviar("UDP " + socket.getLocalPort() + " SECUENCIA").split(" ");
        if (respuesta.length != 4 || !respuesta[0].equals("OK") || !respuesta[1].equals("UDP")
                || !respuesta[2].equals(sala)) {
            return false;
        }

        try {
            partida = Long.parseLong(respuesta[3]);
            return partida > 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override
    public void run() {
        byte[] datos = new byte[TAM_BUFFER];

        try {
            while (!socket.isClosed()) {
                DatagramPacket paquete = new DatagramPacket(datos, datos.length);
                socket.receive(paquete);

                if (servidor.equals(paquete.getAddress())) {    // Procesamos el paquete si viene de la dirección del servidor.
                    mostrarAviso(new String(datos, 0, paquete.getLength(), StandardCharsets.UTF_8));
                }
            }
        } catch (IOException e) {
            if (!socket.isClosed()) {
                System.err.println("Error al recibir por UDP: " + e.getMessage());
            }
        }
    }

    private void mostrarAviso(String mensaje) {
        String[] partes = mensaje.split(" ");
        if (partes.length < 5 || !partes[0].equals("BOLAS") || !partes[1].equals(sala)) {
            return;
        }

        try {
            long partidaAviso = Long.parseLong(partes[2]);
            List<Integer> bolas = ConexionLobby.leerBolas(partes, 3);
            if (partidaAviso < partida || (partidaAviso == partida && bolas.size() <= cantidadBolas)) { // Dentro de una partida, el historial más largo es el más reciente.
                return;                                                                                 //  Una partida nueva empieza su propio recuento.
            }

            partida = partidaAviso;
            cantidadBolas = bolas.size();
            System.out.println("\nBola: " + bolas.getLast() + " | Historial: " + bolas);
        } catch (IOException e) {
            
        } catch (NumberFormatException e2){

        }
    }

    @Override
    public void close() {
        socket.close();
    }
}
