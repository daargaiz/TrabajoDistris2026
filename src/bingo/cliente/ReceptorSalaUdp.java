package bingo.cliente;

import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.BiConsumer;

public final class ReceptorSalaUdp implements Closeable {
    private final DatagramSocket socket;
    private final InetAddress servidor;
    private final String sala;
    private final long primeraPartida;

    ReceptorSalaUdp(DatagramSocket socket, InetAddress servidor, String sala, long partida) {
        this.socket = socket;
        this.servidor = servidor;
        this.sala = sala;
        this.primeraPartida = partida;
    }

    public void iniciar(BiConsumer<Long, List<Integer>> recibirHistorial) {
        Thread hilo = new Thread(() -> escuchar(recibirHistorial), "bolas-swing-" + sala);
        hilo.setDaemon(true);
        hilo.start();
    }

    private void escuchar(BiConsumer<Long, List<Integer>> recibirHistorial) {
        byte[] datos = new byte[1024];
        try {
            while (!socket.isClosed()) {
                DatagramPacket paquete = new DatagramPacket(datos, datos.length);
                socket.receive(paquete);
                if (!servidor.equals(paquete.getAddress())) {
                    continue;
                }
                String mensaje = new String(datos, 0, paquete.getLength(), StandardCharsets.UTF_8);
                Aviso aviso = leerAviso(mensaje);
                if (aviso != null) {
                    recibirHistorial.accept(aviso.partida(), aviso.bolas());
                }
            }
        } catch (IOException e) {
            // Si el socket se cierra, la recuperación por TCP no depende de este hilo.
        } finally {
            socket.close();
        }
    }

    private Aviso leerAviso(String mensaje) {
        String[] partes = mensaje.split(" ");
        if (partes.length < 5 || !partes[0].equals("BOLAS") || !partes[1].equals(sala)) {
            return null;
        }
        try {
            long partida = Long.parseLong(partes[2]);
            if (partida < primeraPartida) {
                return null;
            }
            return new Aviso(partida, ConexionLobby.leerBolas(partes, 3));
        } catch (IOException | NumberFormatException e) {
            return null;
        }
    }

    @Override
    public void close() {
        socket.close();
    }

    private record Aviso(long partida, List<Integer> bolas) {}
}
