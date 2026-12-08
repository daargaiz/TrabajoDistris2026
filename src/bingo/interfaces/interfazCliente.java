package bingo.interfaces;

import bingo.cliente.ConexionLobby;
import javax.swing.*;
import java.awt.*;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public class interfazCliente {
    private static final String HOST = "127.0.0.1";
    private static final int PUERTO = 5050;

    private final CardLayout vistas = new CardLayout();
    private final JPanel contenido = new JPanel(vistas);
    private final JTextField campoAlias = new JTextField(16);
    private final JLabel jugador = new JLabel();
    private final JLabel tituloSala = new JLabel();
    private final JLabel saldoSala = new JLabel("Saldo: —");
    private final JPanel espacioCarton = new JPanel(new BorderLayout());
    private final JLabel avisoEntrada = new JLabel();
    private final JLabel avisoSalas = new JLabel();
    private final JLabel avisoSala = new JLabel();
    private final JComboBox<String> listaSalas = new JComboBox<>();
    private final JButton botonEntrar = new JButton("Entrar");
    private final JButton botonElegirSala = new JButton("Entrar en sala");
    private final JButton botonVolver = new JButton("Volver");
    private final JButton botonVolverASalas = new JButton("Volver a salas");
    private final JButton botonComprar = new JButton("Comprar cartón");
    private ConexionLobby conexion;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new interfazCliente().crearVentana());
    }

    private void crearVentana() {
        JFrame ventana = new JFrame("Bingo");
        ventana.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        ventana.setSize(640, 320);
        ventana.setLocationRelativeTo(null);
        ventana.setContentPane(crearContenido());
        ventana.setVisible(true);
    }

    private JPanel crearContenido() {
        JPanel entrada = new JPanel();

        entrada.add(new JLabel("Alias:"));
        entrada.add(campoAlias);
        entrada.add(botonEntrar);
        entrada.add(avisoEntrada);

        contenido.add(entrada, "entrada");
        contenido.add(crearPanelSalas(), "salas");
        contenido.add(crearPanelSala(), "sala");

        botonEntrar.addActionListener(evento -> conectar());
        campoAlias.addActionListener(evento -> botonEntrar.doClick());

        return contenido;
    }

    private JPanel crearPanelSalas() {
        JPanel salas = new JPanel(new BorderLayout(8, 8));
        salas.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel cabecera = new JPanel(new GridLayout(0, 1));
        cabecera.add(new JLabel("Salas disponibles"));
        cabecera.add(jugador);
        salas.add(cabecera, BorderLayout.NORTH);

        JPanel opciones = new JPanel(new FlowLayout(FlowLayout.LEFT));
        botonElegirSala.addActionListener(evento -> entrarEnSala());
        botonVolver.addActionListener(evento -> desconectar());
        opciones.add(new JLabel("Sala:"));
        opciones.add(listaSalas);
        opciones.add(botonElegirSala);
        opciones.add(botonVolver);
        salas.add(opciones, BorderLayout.CENTER);
        salas.add(avisoSalas, BorderLayout.SOUTH);

        return salas;
    }

    private JPanel crearPanelSala() {
        JPanel sala = new JPanel(new BorderLayout(8, 8));
        sala.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel cabecera = new JPanel(new GridLayout(0, 1));
        cabecera.add(tituloSala);
        JPanel datosSala = new JPanel(new GridLayout(1, 3));
        datosSala.add(new JLabel("Estado: —"));
        datosSala.add(saldoSala);
        datosSala.add(new JLabel("Última bola: —"));
        cabecera.add(datosSala);
        sala.add(cabecera, BorderLayout.NORTH);

        sala.add(espacioCarton, BorderLayout.CENTER);
        reiniciarCompra();

        JPanel pie = new JPanel(new BorderLayout());
        JPanel resumen = new JPanel(new GridLayout(0, 1));
        resumen.add(new JLabel("Historial de bolas: —"));
        resumen.add(new JLabel("Resultado de la ronda: —"));
        resumen.add(avisoSala);
        pie.add(resumen, BorderLayout.NORTH);

        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton cantarLinea = new JButton("Cantar línea");
        JButton cantarBingo = new JButton("Cantar bingo");
        cantarLinea.setEnabled(false);
        cantarBingo.setEnabled(false);
        botonComprar.addActionListener(evento -> comprarCarton());
        botonVolverASalas.addActionListener(evento -> salirDeSala());
        acciones.add(botonComprar);
        acciones.add(cantarLinea);
        acciones.add(cantarBingo);
        acciones.add(botonVolverASalas);
        pie.add(acciones, BorderLayout.SOUTH);
        sala.add(pie, BorderLayout.SOUTH);

        return sala;
    }

    private void conectar() {
        String alias = campoAlias.getText().strip();
        if (alias.isEmpty()) {
            avisoEntrada.setText("Escribe un alias.");
            return;
        }

        consultar(avisoEntrada, () -> ConexionLobby.abrir(HOST, PUERTO, alias), nuevaConexion -> {
            conexion = nuevaConexion;
            jugador.setText("Jugador: " + alias);
            listaSalas.removeAllItems();
            for (String id : conexion.salas()) {
                listaSalas.addItem(id);
            }
            vistas.show(contenido, "salas");
        });
    }

    private void entrarEnSala() {
        String id = (String) listaSalas.getSelectedItem();
        if (id == null) {
            return;
        }

        consultar(avisoSalas, () -> conexion.entrarSala(id), respuesta -> {
            if (respuesta.equals("OK SALA " + id)) {
                tituloSala.setText("Sala " + id);
                reiniciarCompra();
                vistas.show(contenido, "sala");
            } else {
                avisoSalas.setText(respuesta);
            }
        });
    }

    private void salirDeSala() {
        consultar(avisoSala, () -> conexion.salirSala(), respuesta -> {
            if (respuesta.equals("OK SALIR_SALA")) {
                vistas.show(contenido, "salas");
            } else {
                avisoSala.setText(respuesta);
            }
        });
    }

    private void comprarCarton() {
        consultar(avisoSala, () -> conexion.comprarCarton(), this::mostrarCompra);
    }

    private void mostrarCompra(ConexionLobby.Compra compra) {
        if (compra.error() != null) {
            switch (compra.error()) {
                case "ERROR SIN_SALDO": {
                    avisoSala.setText("No tienes saldo suficiente.");
                    break;
                }
                case "ERROR PARTIDA_EN_CURSO": {
                    avisoSala.setText("La partida ya ha empezado: no se pueden comprar cartones.");
                    break;
                }
                default: {
                    avisoSala.setText(compra.error());
                    break;
                }
            }
            return;
        }

        saldoSala.setText("Saldo: " + compra.saldo() + " créditos");
        cambiarCarton(crearCarton(compra.numeros()), "Cartón " + compra.idCarton());
        avisoSala.setText("Cartón comprado.");
    }

    private void reiniciarCompra() {
        saldoSala.setText("Saldo: —");
        avisoSala.setText("");
        cambiarCarton(crearCartonDeEjemplo(), "Cartón de ejemplo");
    }

    private void cambiarCarton(JPanel carton, String titulo) {
        carton.setBorder(BorderFactory.createTitledBorder(titulo));
        espacioCarton.removeAll();
        espacioCarton.add(carton, BorderLayout.CENTER);
        espacioCarton.revalidate();
        espacioCarton.repaint();
    }

    private void desconectar() {
        consultar(avisoSalas, () -> {
            conexion.close();
            return null;
        }, resultado -> {
            conexion = null;
            vistas.show(contenido, "entrada");
        });
    }

    private <T> void consultar(JLabel aviso, Callable<T> peticion, Consumer<T> mostrar) {
        habilitarControles(false);
        aviso.setText("Consultando al servidor…");
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return peticion.call();
            }

            @Override
            protected void done() {
                try {
                    T respuesta = get();
                    aviso.setText("");
                    mostrar.accept(respuesta);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    aviso.setText("Consulta interrumpida.");
                } catch (ExecutionException e) {
                    conexion = null;
                    aviso.setText("");
                    avisoEntrada.setText("Error: " + e.getCause().getMessage());
                    vistas.show(contenido, "entrada");
                } finally {
                    habilitarControles(true);
                }
            }
        }.execute();
    }

    private void habilitarControles(boolean habilitados) {
        campoAlias.setEnabled(habilitados);
        botonEntrar.setEnabled(habilitados);
        listaSalas.setEnabled(habilitados);
        botonElegirSala.setEnabled(habilitados);
        botonVolver.setEnabled(habilitados);
        botonVolverASalas.setEnabled(habilitados);
        botonComprar.setEnabled(habilitados);
    }

    private static JPanel crearCartonDeEjemplo() {
        int[][] numeros = {
                {4, 12,  0, 34,  0, 56,  0,  0, 82},
                {0, 17, 23,  0, 45,  0, 67, 74,  0},
                {8,  0, 29,  0, 49,  0, 68,  0, 88}
        };
        return crearCarton(numeros);
    }

    private static JPanel crearCarton(int[][] numeros) {
        JPanel carton = new JPanel(new GridLayout(numeros.length, numeros[0].length, 4, 4));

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
