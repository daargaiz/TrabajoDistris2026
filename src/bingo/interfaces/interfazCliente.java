package bingo.interfaces;

import bingo.cliente.ConexionLobby;
import bingo.cliente.ReceptorSalaUdp;
import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public class interfazCliente {
    private static final String HOST = "127.0.0.1";
    private static final int PUERTO = 5050;
    private static final int ESPERA_AVISOS_MS = 5000;

    private final CardLayout vistas = new CardLayout();
    private final JPanel contenido = new JPanel(vistas);
    private final JTextField campoAlias = new JTextField(16);
    private final JLabel jugador = new JLabel();
    private final JLabel tituloSala = new JLabel();
    private final JLabel saldoSala = new JLabel("Saldo: —");
    private final JLabel ultimaBola = new JLabel("—", SwingConstants.CENTER);
    private final JPanel espacioCarton = new JPanel(new BorderLayout());
    private final JLabel avisoEntrada = new JLabel();
    private final JLabel avisoSalas = new JLabel();
    private final JLabel avisoSala = new JLabel();
    private final JComboBox<String> listaSalas = new JComboBox<>();
    private final JComboBox<Integer> selectorCartones = new JComboBox<>();
    private final Map<Integer, JPanel> cartones = new LinkedHashMap<>();
    private final JButton botonEntrar = new JButton("Entrar");
    private final JButton botonElegirSala = new JButton("Entrar en sala");
    private final JButton botonVolver = new JButton("Volver");
    private final JButton botonVolverASalas = new JButton("Volver a salas");
    private final JButton botonComprar = new JButton("Comprar cartón");
    private final JButton botonHistorialBolas = new JButton("Historial de bolas");
    private final JButton botonLinea = new JButton("Cantar línea");
    private final JButton botonBingo = new JButton("Cantar bingo");
    private final Timer revisarAvisos = new Timer(ESPERA_AVISOS_MS, evento -> recuperarBolas());
    private ConexionLobby conexion;
    private ReceptorSalaUdp receptorBolas;
    private List<Integer> bolasSala = List.of();
    private boolean peticionEnCurso;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new interfazCliente().crearVentana());
    }

    private void crearVentana() {
        JFrame ventana = new JFrame("Bingo");
        ventana.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        ventana.setSize(680, 400);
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
        JPanel datosSala = new JPanel(new GridLayout(1, 2));
        datosSala.add(new JLabel("Estado: —"));
        datosSala.add(saldoSala);
        cabecera.add(datosSala);
        sala.add(cabecera, BorderLayout.NORTH);

        sala.add(espacioCarton, BorderLayout.CENTER);
        reiniciarVistaSala();

        JPanel pie = new JPanel(new BorderLayout(0, 4));
        JPanel resumen = new JPanel(new BorderLayout());
        ultimaBola.setBorder(BorderFactory.createTitledBorder("Última bola"));
        ultimaBola.setFont(ultimaBola.getFont().deriveFont(Font.BOLD, 24f));
        resumen.add(ultimaBola, BorderLayout.CENTER);
        JPanel mensajes = new JPanel(new GridLayout(0, 1));
        mensajes.add(new JLabel("Resultado de la ronda: pendiente del servidor"));
        mensajes.add(avisoSala);
        resumen.add(mensajes, BorderLayout.SOUTH);
        pie.add(resumen, BorderLayout.NORTH);

        JPanel acciones = new JPanel(new GridLayout(0, 1));
        JPanel filaCartones = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JPanel filaCantos = new JPanel(new FlowLayout(FlowLayout.LEFT));
        botonComprar.addActionListener(evento -> comprarCarton());
        botonHistorialBolas.addActionListener(evento -> consultar(avisoSala, () -> conexion.consultarBolas(), bolas -> {
            actualizarBolas(bolas);
            SwingUtilities.invokeLater(this::mostrarHistorialBolas);
        }));
        botonLinea.addActionListener(evento -> cantar(false));
        botonBingo.addActionListener(evento -> cantar(true));
        botonVolverASalas.addActionListener(evento -> salirDeSala());
        selectorCartones.addActionListener(evento -> {
            mostrarCartonSeleccionado();
            habilitarCantos(!peticionEnCurso);
        });
        filaCartones.add(botonComprar);
        filaCartones.add(new JLabel("Cartón:"));
        filaCartones.add(selectorCartones);
        filaCartones.add(botonHistorialBolas);
        filaCantos.add(botonLinea);
        filaCantos.add(botonBingo);
        filaCantos.add(botonVolverASalas);
        acciones.add(filaCartones);
        acciones.add(filaCantos);
        habilitarCantos(true);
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

        consultar(avisoSalas, () -> cargarSala(id), datos -> {
            if (datos.inventario() == null) {
                avisoSalas.setText(datos.respuesta());
                return;
            }
            tituloSala.setText("Sala " + id);
            reiniciarVistaSala();
            saldoSala.setText("Saldo: " + datos.inventario().saldo() + " créditos");
            for (ConexionLobby.Carton carton : datos.inventario().cartones()) {
                agregarCarton(carton.id(), carton.numeros());
            }
            actualizarBolas(datos.bolas());
            vistas.show(contenido, "sala");
            iniciarAvisos(datos.avisos());
        });
    }

    private DatosSala cargarSala(String id) throws IOException {
        String respuesta = conexion.entrarSala(id);
        if (!respuesta.equals("OK SALA " + id)) {
            return new DatosSala(respuesta, null, List.of(), null);
        }
        ConexionLobby.Inventario inventario = conexion.consultarCartones();
        ReceptorSalaUdp avisos = conexion.abrirAvisos(id);
        try {
            return new DatosSala(respuesta, inventario, conexion.consultarBolas(), avisos);
        } catch (IOException e) {
            if (avisos != null) {
                avisos.close();
            }
            throw e;
        }
    }

    private void salirDeSala() {
        consultar(avisoSala, () -> conexion.salirSala(), respuesta -> {
            if (respuesta.equals("OK SALIR_SALA")) {
                reiniciarVistaSala();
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
        agregarCarton(compra.idCarton(), compra.numeros());
        selectorCartones.setSelectedItem(compra.idCarton());
        avisoSala.setText("Cartón comprado.");
    }

    private void agregarCarton(int id, int[][] numeros) {
        if (!cartones.containsKey(id)) {
            cartones.put(id, crearCarton(numeros, true));
            selectorCartones.addItem(id);
        }
    }

    private void mostrarCartonSeleccionado() {
        Integer id = (Integer) selectorCartones.getSelectedItem();
        JPanel carton = cartones.get(id);
        if (carton == null) {
            cambiarCarton(crearCartonDeEjemplo(), "Cartón de ejemplo");
        } else {
            cambiarCarton(carton, "Cartón " + id);
        }
    }

    private void actualizarBolas(List<Integer> bolas) {
        if (bolas.size() < bolasSala.size() || bolas.equals(bolasSala)) {
            return;
        }
        bolasSala = bolas;
        ultimaBola.setText(Integer.toString(bolas.getLast()));
    }

    private void mostrarHistorialBolas() {
        StringJoiner numeros = new StringJoiner(", ").setEmptyValue("Aún no han salido bolas.");
        for (int bola : bolasSala) {
            numeros.add(Integer.toString(bola));
        }
        JTextArea historial = new JTextArea(numeros.toString(), 5, 32);
        historial.setEditable(false);
        historial.setLineWrap(true);
        historial.setWrapStyleWord(true);
        historial.setCaretPosition(0);
        JOptionPane.showMessageDialog(contenido, new JScrollPane(historial), "Historial de bolas", JOptionPane.PLAIN_MESSAGE);
    }

    private void iniciarAvisos(ReceptorSalaUdp nuevo) {
        receptorBolas = nuevo;
        revisarAvisos.restart();
        if (nuevo == null) {
            avisoSala.setText("UDP no disponible: consultando las bolas por TCP.");
            return;
        }
        nuevo.iniciar(bolas -> SwingUtilities.invokeLater(() -> {
            if (receptorBolas == nuevo && bolas.size() > bolasSala.size()) {
                actualizarBolas(bolas);
                revisarAvisos.restart();
            }
        }));
    }

    private void recuperarBolas() {
        if (revisarAvisos.isRunning() && conexion != null) {
            consultar(null, () -> conexion.consultarBolas(), this::actualizarBolas);
        }
    }

    private void detenerAvisos() {
        revisarAvisos.stop();
        if (receptorBolas != null) {
            receptorBolas.close();
            receptorBolas = null;
        }
    }

    private void cantar(boolean bingo) {
        Integer id = (Integer) selectorCartones.getSelectedItem();
        if (id == null) {
            return;
        }
        consultar(avisoSala, () -> conexion.cantar(bingo, id), respuesta -> mostrarCanto(bingo, id, respuesta));
    }

    private void mostrarCanto(boolean bingo, int id, String respuesta) {
        String comando = bingo ? "BINGO" : "LINEA";
        if (respuesta.equals("OK " + comando + " " + id)) {
            String canto = bingo ? "Bingo válido" : "Línea válida";
            avisoSala.setText(canto + " en el cartón " + id + ".");
            return;
        }
        switch (respuesta) {
            case "ERROR PARTIDA_NO_INICIADA": {
                avisoSala.setText("La partida todavía no ha empezado.");
                break;
            }
            case "ERROR CANTO_INCOMPLETO": {
                avisoSala.setText(bingo ? "Aún no está completo el cartón." : "Aún no hay una fila completa.");
                break;
            }
            case "ERROR CARTON_NO_PROPIO": {
                avisoSala.setText("Ese cartón no es tuyo.");
                break;
            }
            default: {
                avisoSala.setText(respuesta);
                break;
            }
        }
    }

    private void reiniciarVistaSala() {
        detenerAvisos();
        bolasSala = List.of();
        ultimaBola.setText("—");
        cartones.clear();
        selectorCartones.removeAllItems();
        saldoSala.setText("Saldo: —");
        avisoSala.setText("");
        mostrarCartonSeleccionado();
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
        if (peticionEnCurso) {
            return;
        }
        peticionEnCurso = true;
        habilitarControles(false);
        if (aviso != null) {
            aviso.setText("Consultando al servidor…");
        }
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return peticion.call();
            }

            @Override
            protected void done() {
                try {
                    T respuesta = get();
                    if (aviso != null) {
                        aviso.setText("");
                    }
                    mostrar.accept(respuesta);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    if (aviso != null) {
                        aviso.setText("Consulta interrumpida.");
                    }
                } catch (ExecutionException e) {
                    conexion = null;
                    if (aviso != null) {
                        aviso.setText("");
                    }
                    reiniciarVistaSala();
                    avisoEntrada.setText("Error: " + e.getCause().getMessage());
                    vistas.show(contenido, "entrada");
                } finally {
                    peticionEnCurso = false;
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
        botonHistorialBolas.setEnabled(habilitados);
        habilitarCantos(habilitados);
    }

    private void habilitarCantos(boolean habilitados) {
        boolean hayCarton = habilitados && selectorCartones.getSelectedItem() != null;
        selectorCartones.setEnabled(hayCarton);
        botonLinea.setEnabled(hayCarton);
        botonBingo.setEnabled(hayCarton);
    }

    private static JPanel crearCartonDeEjemplo() {
        int[][] numeros = {
                {4, 12,  0, 34,  0, 56,  0,  0, 82},
                {0, 17, 23,  0, 45,  0, 67, 74,  0},
                {8,  0, 29,  0, 49,  0, 68,  0, 88}
        };
        return crearCarton(numeros, false);
    }

    private static JPanel crearCarton(int[][] numeros, boolean sePuedeMarcar) {
        JPanel carton = new JPanel(new GridLayout(numeros.length, numeros[0].length, 4, 4));

        for (int[] fila : numeros) {
            for (int numero : fila) {
                String texto = numero == 0 ? "" : Integer.toString(numero);
                if (numero != 0 && sePuedeMarcar) {
                    JToggleButton casilla = new JToggleButton(texto);
                    casilla.setMargin(new Insets(0, 0, 0, 0));
                    casilla.setToolTipText("Pulsa para tachar o destachar");
                    casilla.addItemListener(evento -> {
                        if (casilla.isSelected()) {
                            casilla.setText("<html><strike>" + texto + "</strike></html>");
                        } else {
                            casilla.setText(texto);
                        }
                    });
                    carton.add(casilla);
                } else {
                    JLabel casilla = new JLabel(texto, SwingConstants.CENTER);
                    casilla.setBorder(BorderFactory.createLineBorder(Color.GRAY));
                    carton.add(casilla);
                }
            }
        }

        return carton;
    }

    private record DatosSala(String respuesta, ConexionLobby.Inventario inventario, List<Integer> bolas,
                             ReceptorSalaUdp avisos) {}
}
