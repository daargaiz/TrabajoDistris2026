package bingo.interfaces;

import javax.swing.*;
import java.awt.*;

public class interfazCliente {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> crearVentana());

    }

    private static void crearVentana() {
        JFrame ventana = new JFrame("Bingo");
        ventana.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        ventana.setSize(640, 320);
        ventana.setLocationRelativeTo(null);
        ventana.setContentPane(crearContenido());
        ventana.setVisible(true);
    }

    private static JPanel crearContenido() {
        // probando cositas
        CardLayout vistas = new CardLayout();
        JPanel contenido = new JPanel(vistas);

        JPanel entrada = new JPanel();
        JTextField campoAlias = new JTextField(16);
        JButton botonEntrar = new JButton("Entrar");
        JLabel aviso = new JLabel("");

        entrada.add(new JLabel("Alias:"));
        entrada.add(campoAlias);
        entrada.add(botonEntrar);
        entrada.add(aviso);

        JLabel jugador = new JLabel();
        contenido.add(entrada, "entrada");
        contenido.add(crearPanelSalas(vistas, contenido, jugador), "salas");
        contenido.add(crearPanelSala(vistas, contenido), "sala");

        botonEntrar.addActionListener(evento -> {
            String alias = campoAlias.getText().strip();
            if (alias.isEmpty()) {
                aviso.setText("Escribe un alias.");
                return;
            }
            aviso.setText("");
            jugador.setText("Jugador: " + alias);
            vistas.show(contenido, "salas");
        });
        campoAlias.addActionListener(evento -> botonEntrar.doClick());

        return contenido;
    }

    private static JPanel crearPanelSalas(CardLayout vistas, JPanel contenido, JLabel jugador) {
        JPanel salas = new JPanel(new BorderLayout(8, 8));
        salas.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel cabecera = new JPanel(new GridLayout(0, 1));
        cabecera.add(new JLabel("Salas · Maqueta sin conexión"));
        cabecera.add(jugador);
        salas.add(cabecera, BorderLayout.NORTH);

        JPanel opciones = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton salaUno = new JButton("Entrar en sala 1");
        salaUno.addActionListener(evento -> vistas.show(contenido, "sala"));
        JButton volver = new JButton("Volver");
        volver.addActionListener(evento -> vistas.show(contenido, "entrada"));
        opciones.add(salaUno);
        opciones.add(volver);
        salas.add(opciones, BorderLayout.CENTER);

        return salas;
    }

    private static JPanel crearPanelSala(CardLayout vistas, JPanel contenido) {
        JPanel sala = new JPanel(new BorderLayout(8, 8));
        sala.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel cabecera = new JPanel(new GridLayout(0, 1));
        cabecera.add(new JLabel("Sala 1 · Maqueta sin conexión"));
        cabecera.add(new JLabel("Estado: —    Saldo: —    Última bola: —"));
        sala.add(cabecera, BorderLayout.NORTH);

        JPanel carton = crearCartonDeEjemplo();
        carton.setBorder(BorderFactory.createTitledBorder("Cartón de ejemplo"));
        sala.add(carton, BorderLayout.CENTER);

        JPanel pie = new JPanel(new BorderLayout());
        JPanel resumen = new JPanel(new GridLayout(0, 1));
        resumen.add(new JLabel("Historial de bolas: —"));
        resumen.add(new JLabel("Resultado de la ronda: —"));
        pie.add(resumen, BorderLayout.NORTH);

        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton comprar = new JButton("Comprar cartón");
        JButton cantarLinea = new JButton("Cantar línea");
        JButton cantarBingo = new JButton("Cantar bingo");
        JButton volver = new JButton("Volver a salas");
        comprar.setEnabled(false);
        cantarLinea.setEnabled(false);
        cantarBingo.setEnabled(false);
        volver.addActionListener(evento -> vistas.show(contenido, "salas"));
        acciones.add(comprar);
        acciones.add(cantarLinea);
        acciones.add(cantarBingo);
        acciones.add(volver);
        pie.add(acciones, BorderLayout.SOUTH);
        sala.add(pie, BorderLayout.SOUTH);

        return sala;
    }

    private static JPanel crearCartonDeEjemplo() {
        int[][] numeros = {
                {4, 12,  0, 34,  0, 56,  0,  0, 82},
                {0, 17, 23,  0, 45,  0, 67, 74,  0},
                {8,  0, 29,  0, 49,  0, 68,  0, 88}
        };

        JPanel carton = new JPanel(new GridLayout(3, 9, 4, 4));

        for (int[] fila : numeros) {
            for (int numero : fila) {
                String texto = "";
                if (numero != 0) {
                    texto = Integer.toString(numero);
                }

                JLabel casilla = new JLabel(texto, SwingConstants.CENTER);
                casilla.setBorder(BorderFactory.createLineBorder(Color.GRAY));
                carton.add(casilla);
            }
        }

        return carton;
    }
}
