package bingo.servidor;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

final class Sala {
    private static final int SALDO_INICIAL = 10;
    private static final int PRECIO_CARTON = 2;
    private static final int ULTIMA_BOLA = 90;

    private final String id;
    private final Map<String, Jugador> jugadores = new LinkedHashMap<>();
    private final Set<Integer> bolas = new LinkedHashSet<>();
    private int siguienteCarton = 1;
    private boolean sorteoAutomatico;

    Sala(String id) {
        this.id = id;
    }

    String id() {
        return id;
    }

    synchronized boolean entrar(String alias) {
        if (jugadores.containsKey(alias)) {
            return false;
        }
        jugadores.put(alias, new Jugador());
        return true;
    }

    synchronized void salir(String alias) {
        jugadores.remove(alias);
        if (jugadores.isEmpty()) {
            bolas.clear();
            sorteoAutomatico = false;
        }
    }

    synchronized Estado estado() {
        return new Estado(partidaEnCurso(), List.copyOf(jugadores.keySet()));
    }

    private boolean partidaEnCurso() {
        return sorteoAutomatico || !bolas.isEmpty();
    }

    synchronized List<Integer> bolas() {
        return List.copyOf(bolas);
    }

    synchronized void registrarDestinoUdp(String alias, InetSocketAddress destino) {
        jugadores.get(alias).destinoUdp = destino;
    }

    synchronized ResultadoInicio iniciarSorteo() {
        if (sorteoAutomatico) {
            return ResultadoInicio.SORTEO_ACTIVO;
        }
        if (bolas.size() == ULTIMA_BOLA) {
            return ResultadoInicio.SIN_BOLAS;
        }
        if (!hayCartones()) {
            return ResultadoInicio.SIN_CARTONES;
        }

        sorteoAutomatico = true;
        return ResultadoInicio.INICIADO;
    }

    synchronized RegistroBola sacarBolaAutomatica() {
        if (!sorteoAutomatico) {
            return null;
        }

        List<Integer> disponibles = new ArrayList<>();
        for (int numero = 1; numero <= ULTIMA_BOLA; numero++) {
            if (!bolas.contains(numero)) {
                disponibles.add(numero);
            }
        }

        int indice = ThreadLocalRandom.current().nextInt(disponibles.size());
        return guardarBola(disponibles.get(indice));
    }

    synchronized RegistroBola registrarBola(int numero) {
        if (numero < 1 || numero > ULTIMA_BOLA) {
            return new RegistroBola(ResultadoBola.FUERA_DE_RANGO, numero, List.of());
        }
        if (sorteoAutomatico) {
            return new RegistroBola(ResultadoBola.SORTEO_ACTIVO, numero, List.of());
        }
        if (bolas.isEmpty() && !hayCartones()) {
            return new RegistroBola(ResultadoBola.SIN_CARTONES, numero, List.of());
        }
        if (bolas.contains(numero)) {
            return new RegistroBola(ResultadoBola.REPETIDA, numero, List.of());
        }

        return guardarBola(numero);
    }

    private RegistroBola guardarBola(int numero) {
        bolas.add(numero);
        if (bolas.size() == ULTIMA_BOLA) {
            sorteoAutomatico = false;
        }

        List<InetSocketAddress> destinos = new ArrayList<>();
        for (Jugador jugador : jugadores.values()) {
            if (jugador.destinoUdp != null) {
                destinos.add(jugador.destinoUdp);
            }
        }
        return new RegistroBola(ResultadoBola.REGISTRADA, numero, List.copyOf(destinos));
    }

    private boolean hayCartones() {
        for (Jugador jugador : jugadores.values()) {
            if (!jugador.cartones.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    synchronized Compra comprar(String alias) {
        Jugador jugador = jugadores.get(alias);
        if (partidaEnCurso()) {
            return new Compra(ResultadoCompra.PARTIDA_EN_CURSO, null, jugador.saldo);
        }
        if (jugador.saldo < PRECIO_CARTON) {
            return new Compra(ResultadoCompra.SIN_SALDO, null, jugador.saldo);
        }

        Carton carton = Carton.generar(siguienteCarton);
        jugador.cartones.add(carton);
        jugador.saldo -= PRECIO_CARTON;
        siguienteCarton++;
        return new Compra(ResultadoCompra.COMPRADA, carton, jugador.saldo);
    }

    synchronized Inventario inventario(String alias) {
        Jugador jugador = jugadores.get(alias);
        return new Inventario(jugador.saldo, List.copyOf(jugador.cartones));
    }

    synchronized ResultadoCanto validarCanto(String alias, int idCarton, boolean esBingo) {
        if (!partidaEnCurso()) {
            return ResultadoCanto.PARTIDA_NO_INICIADA;
        }

        Jugador jugador = jugadores.get(alias);
        for (Carton carton : jugador.cartones) {
            if (carton.id() == idCarton) {
                boolean completo = esBingo ? carton.tieneBingo(bolas) : carton.tieneLinea(bolas);
                return completo ? ResultadoCanto.VALIDO : ResultadoCanto.INCOMPLETO;
            }
        }
        return ResultadoCanto.CARTON_NO_PROPIO;
    }

    enum ResultadoInicio {
        INICIADO, SORTEO_ACTIVO, SIN_CARTONES, SIN_BOLAS
    }

    enum ResultadoBola {
        REGISTRADA, FUERA_DE_RANGO, REPETIDA, SIN_CARTONES, SORTEO_ACTIVO
    }

    enum ResultadoCompra {
        COMPRADA, SIN_SALDO, PARTIDA_EN_CURSO
    }

    enum ResultadoCanto {
        VALIDO, PARTIDA_NO_INICIADA, CARTON_NO_PROPIO, INCOMPLETO
    }

    record Estado(boolean jugando, List<String> jugadores) {}

    record RegistroBola(ResultadoBola resultado, int numero, List<InetSocketAddress> destinos) {}

    record Compra(ResultadoCompra resultado, Carton carton, int saldo) {}

    record Inventario(int saldo, List<Carton> cartones) {}

    private static final class Jugador {
        private int saldo = SALDO_INICIAL;
        private final List<Carton> cartones = new ArrayList<>();
        private InetSocketAddress destinoUdp;
    }
}
