package bingo.servidor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Sala {
    private static final int SALDO_INICIAL = 10;
    private static final int PRECIO_CARTON = 2;

    private final String id;
    private final Map<String, Jugador> jugadores = new LinkedHashMap<>();
    private int siguienteCarton = 1;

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
    }

    synchronized List<String> jugadores() {
        return List.copyOf(jugadores.keySet());
    }

    // La sesión ya ha entrado en la sala. Si no tiene saldo, no cambia nada.
    synchronized Compra comprar(String alias) {
        Jugador jugador = jugadores.get(alias);
        if (jugador.saldo < PRECIO_CARTON) {
            return null;
        }

        Carton carton = Carton.generar(siguienteCarton);
        jugador.cartones.add(carton);
        jugador.saldo -= PRECIO_CARTON;
        siguienteCarton++;
        return new Compra(carton, jugador.saldo);
    }

    synchronized Inventario inventario(String alias) {
        Jugador jugador = jugadores.get(alias);
        return new Inventario(jugador.saldo, List.copyOf(jugador.cartones));
    }

    record Compra(Carton carton, int saldo) {}

    record Inventario(int saldo, List<Carton> cartones) {}

    private static final class Jugador {
        private int saldo = SALDO_INICIAL;
        private final List<Carton> cartones = new ArrayList<>();
    }
}
