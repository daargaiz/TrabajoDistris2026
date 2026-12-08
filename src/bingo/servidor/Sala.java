package bingo.servidor;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ThreadLocalRandom;

final class Sala {  
    private static final int SALDO_INICIAL = 10;
    private static final int PRECIO_CARTON = 2;
    private static final int PREMIO_LINEA = 3;
    private static final int PREMIO_BINGO = 10;
    private static final int ULTIMA_BOLA = 90;
    private static final int ESPERA_SOLO_MS = 30_000;
    private static final int ESPERA_CON_DOS_MS = 10_000;
    private static final int ENTRE_BOLAS_MS = 3_000;
    private static final int VENTANA_CANTOS_MS = 3_000;

    private final String id;
    private final Map<String, Jugador> jugadores = new LinkedHashMap<>();
    private final Set<Integer> bolas = new LinkedHashSet<>();   // El conjunto evita repetir bolas y conserva el orden en que salieron.
    private final Map<String, Canto> cantosLinea = new TreeMap<>();
    private final Map<String, Canto> cantosBingo = new TreeMap<>();
    private List<Premio> premiosLinea = List.of();
    private List<Premio> premiosBingo = List.of();
    private int siguienteCarton = 1;
    private long partida = 1;
    private Fase fase = Fase.ESPERANDO;
    private boolean sorteoAutomatico;
    private long arranqueEn;
    private long siguienteBolaEn;
    private long resolverEn;

    Sala(String id) {
        this.id = id;
    }

    String id() {
        return id;
    }

    synchronized boolean entrar(String alias, Saldo saldo) {
        if (jugadores.containsKey(alias)) {
            return false;
        }
        jugadores.put(alias, new Jugador(saldo));
        return true;
    }

    synchronized void salir(String alias) {
        if (jugadores.remove(alias) == null) {
            return;
        }
        if (jugadores.isEmpty() || (!hayCartones() && fase == Fase.CUENTA_ATRAS)) {
            if (resolverEn != 0) {
                resolverCantos(System.currentTimeMillis());
            }
            reiniciarPartida();
        } else if (fase == Fase.JUGANDO && !hayCartones()) {
            if (resolverEn != 0) {
                resolverCantos(System.currentTimeMillis());
            }
            terminarPartida();
        }
    }

    synchronized Estado estado() {
        avanzarFase(System.currentTimeMillis());
        return new Estado(fase, List.copyOf(jugadores.keySet()));
    }

    synchronized Ronda ronda(String alias) {
        long ahora = System.currentTimeMillis();
        avanzarFase(ahora);
        int segundos = fase == Fase.CUENTA_ATRAS ? (int) ((arranqueEn - ahora + 999) / 1000) : 0;
        return new Ronda(partida, fase, segundos, jugadores.get(alias).saldo.creditos(),
                premiosLinea, premiosBingo, List.copyOf(bolas));
    }

    synchronized List<Integer> bolas() {
        return List.copyOf(bolas);
    }

    synchronized long registrarDestinoUdp(String alias, InetSocketAddress direccion, boolean conSecuencia) {
        jugadores.get(alias).destinoUdp = new DestinoUdp(direccion, conSecuencia);
        return partida;
    }

    synchronized ResultadoInicio iniciarSorteo() {
        long ahora = System.currentTimeMillis();
        avanzarFase(ahora);
        if (fase == Fase.FINALIZADA) {
            return ResultadoInicio.PARTIDA_TERMINADA;
        }
        if (resolverEn != 0) {
            return ResultadoInicio.CANTOS_EN_CURSO;
        }
        if (sorteoAutomatico) {
            return ResultadoInicio.SORTEO_ACTIVO;
        }
        if (!hayCartones()) {
            return ResultadoInicio.SIN_CARTONES;
        }

        arrancarSorteo(ahora);
        return ResultadoInicio.INICIADO;
    }

    private void arrancarSorteo(long ahora) {
        fase = Fase.JUGANDO;
        sorteoAutomatico = true;
        siguienteBolaEn = ahora + ENTRE_BOLAS_MS;
    }

    private void avanzarFase(long ahora) {
        if (fase == Fase.CUENTA_ATRAS && ahora >= arranqueEn) {
            arrancarSorteo(ahora);
        }
        if (resolverEn != 0 && ahora >= resolverEn) {
            resolverCantos(ahora);
        }
    }

    synchronized RegistroBola sacarBolaAutomatica() {
        long ahora = System.currentTimeMillis();
        avanzarFase(ahora);
        if (!sorteoAutomatico || resolverEn != 0 || ahora < siguienteBolaEn) {
            return null;
        }

        List<Integer> disponibles = new ArrayList<>();
        for (int numero = 1; numero <= ULTIMA_BOLA; numero++) {
            if (!bolas.contains(numero)) {
                disponibles.add(numero);
            }
        }

        int indice = ThreadLocalRandom.current().nextInt(disponibles.size());
        siguienteBolaEn = ahora + ENTRE_BOLAS_MS;
        return guardarBola(disponibles.get(indice), ahora);
    }

    synchronized RegistroBola registrarBola(int numero) {
        if (numero < 1 || numero > ULTIMA_BOLA) {
            return rechazarBola(ResultadoBola.FUERA_DE_RANGO, numero);
        }
        long ahora = System.currentTimeMillis();
        avanzarFase(ahora);
        if (fase == Fase.FINALIZADA) {
            return rechazarBola(ResultadoBola.PARTIDA_TERMINADA, numero);
        }
        if (resolverEn != 0) {
            return rechazarBola(ResultadoBola.CANTOS_EN_CURSO, numero);
        }
        if (sorteoAutomatico) {
            return rechazarBola(ResultadoBola.SORTEO_ACTIVO, numero);
        }
        if (bolas.isEmpty() && !hayCartones()) {
            return rechazarBola(ResultadoBola.SIN_CARTONES, numero);
        }
        if (bolas.contains(numero)) {
            return rechazarBola(ResultadoBola.REPETIDA, numero);
        }

        fase = Fase.JUGANDO;
        return guardarBola(numero, ahora);
    }

    private RegistroBola rechazarBola(ResultadoBola resultado, int numero) {
        return new RegistroBola(resultado, numero, id, partida, List.of(), List.of());
    }

    private RegistroBola guardarBola(int numero, long ahora) {
        bolas.add(numero);
        if (bolas.size() == ULTIMA_BOLA) {
            // También se pueden cantar los premios tras la última bola.
            resolverEn = ahora + VENTANA_CANTOS_MS;
        }

        List<DestinoUdp> destinos = new ArrayList<>();
        for (Jugador jugador : jugadores.values()) {
            if (jugador.destinoUdp != null) {
                destinos.add(jugador.destinoUdp);
            }
        }
        return new RegistroBola(ResultadoBola.REGISTRADA, numero, id, partida,
                List.copyOf(bolas), List.copyOf(destinos));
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
        long ahora = System.currentTimeMillis();
        avanzarFase(ahora);
        Jugador jugador = jugadores.get(alias);
        if (fase == Fase.FINALIZADA) {
            return new Compra(ResultadoCompra.PARTIDA_TERMINADA, null, jugador.saldo.creditos());
        }
        if (fase == Fase.JUGANDO) {
            return new Compra(ResultadoCompra.PARTIDA_EN_CURSO, null, jugador.saldo.creditos());
        }
        if (!jugador.saldo.descontar(PRECIO_CARTON)) {
            return new Compra(ResultadoCompra.SIN_SALDO, null, jugador.saldo.creditos());
        }
        Carton carton = Carton.generar(siguienteCarton++);
        jugador.cartones.add(carton);
        empezarCuentaAtras(ahora);
        return new Compra(ResultadoCompra.COMPRADA, carton, jugador.saldo.creditos());
    }

    private void empezarCuentaAtras(long ahora) {
        long compradores = jugadores.values().stream().filter(jugador -> !jugador.cartones.isEmpty()).count();
        long limite = ahora + (compradores >= 2 ? ESPERA_CON_DOS_MS : ESPERA_SOLO_MS);
        if (fase != Fase.CUENTA_ATRAS || limite < arranqueEn) {
            fase = Fase.CUENTA_ATRAS;
            arranqueEn = limite;
        }
    }

    synchronized Inventario inventario(String alias) {
        avanzarFase(System.currentTimeMillis());
        Jugador jugador = jugadores.get(alias);
        return new Inventario(jugador.saldo.creditos(), List.copyOf(jugador.cartones));
    }

    synchronized ResultadoCanto cantar(String alias, int idCarton, boolean esBingo) {
        long ahora = System.currentTimeMillis();
        avanzarFase(ahora);
        if (fase == Fase.FINALIZADA) {
            return ResultadoCanto.PARTIDA_TERMINADA;
        }
        if (fase != Fase.JUGANDO || bolas.isEmpty()) {
            return ResultadoCanto.PARTIDA_NO_INICIADA;
        }
        if (!esBingo && !premiosLinea.isEmpty()) {
            return ResultadoCanto.LINEA_YA_RESUELTA;
        }

        Jugador jugador = jugadores.get(alias);
        for (Carton carton : jugador.cartones) {
            if (carton.id() != idCarton) {
                continue;
            }
            int[] turnos = new int[ULTIMA_BOLA + 1];
            int siguienteTurno = 1;
            for (int bola : bolas) {
                turnos[bola] = siguienteTurno++;
            }
            int turno = carton.turnoEnQueCompleta(turnos, esBingo);
            if (turno == 0) {
                return ResultadoCanto.INCOMPLETO;
            }
            Map<String, Canto> cantos = esBingo ? cantosBingo : cantosLinea;
            Canto anterior = cantos.get(alias);
            if (anterior == null || turno < anterior.turno()) {
                cantos.put(alias, new Canto(jugador.saldo, turno));
            }
            if (resolverEn == 0) {      // El primer canto válido abre un plazo de tres segundos para recoger otros cantos.
                resolverEn = ahora + VENTANA_CANTOS_MS;
            }
            return ResultadoCanto.VALIDO;
        }
        return ResultadoCanto.CARTON_NO_PROPIO;
    }

    private void resolverCantos(long ahora) {
        if (!cantosLinea.isEmpty()) {
            premiosLinea = repartir(cantosLinea, PREMIO_LINEA);
        }
        if (!cantosBingo.isEmpty()) {
            premiosBingo = repartir(cantosBingo, PREMIO_BINGO);
        }
        cantosLinea.clear();
        cantosBingo.clear();
        resolverEn = 0;
        if (!premiosBingo.isEmpty() || bolas.size() == ULTIMA_BOLA) {
            terminarPartida();
        } else {
            siguienteBolaEn = ahora + ENTRE_BOLAS_MS;
        }
    }

    private static List<Premio> repartir(Map<String, Canto> cantos, int bote) {
        // Gana quien completó el cartón en el turno más temprano. Si varios lo completaron en ese turno, se reparten el premio.     
        int turnoGanador = cantos.values().stream().mapToInt(Canto::turno).min().orElseThrow();
        List<String> ganadores = new ArrayList<>();
        for (String alias : cantos.keySet()) {
            if (cantos.get(alias).turno() == turnoGanador) {
                ganadores.add(alias);
            }
        }

        List<Premio> premios = new ArrayList<>();
        
        // El mapa está ordenado por alias: el sobrante no depende del orden de llegada.
        for (int i = 0; i < ganadores.size(); i++) {
            String alias = ganadores.get(i);
            int creditos = bote / ganadores.size() + (i < bote % ganadores.size() ? 1 : 0);
            cantos.get(alias).saldo().abonar(creditos);
            premios.add(new Premio(alias, creditos));
        }
        return List.copyOf(premios);
    }

    private void terminarPartida() {
        fase = Fase.FINALIZADA;
        sorteoAutomatico = false;
    }

    synchronized boolean nuevaPartida() {
        avanzarFase(System.currentTimeMillis());
        if (fase != Fase.FINALIZADA) {
            return false;
        }
        reiniciarPartida();
        return true;
    }

    private void reiniciarPartida() {
        partida++;
        fase = Fase.ESPERANDO;
        sorteoAutomatico = false;
        resolverEn = 0;
        bolas.clear();
        cantosLinea.clear();
        cantosBingo.clear();
        premiosLinea = List.of();
        premiosBingo = List.of();
        for (Jugador jugador : jugadores.values()) {
            jugador.cartones.clear();
        }
    }

    enum Fase {
        ESPERANDO, CUENTA_ATRAS, JUGANDO, FINALIZADA
    }

    enum ResultadoInicio {
        INICIADO, SORTEO_ACTIVO, SIN_CARTONES, CANTOS_EN_CURSO, PARTIDA_TERMINADA
    }

    enum ResultadoBola {
        REGISTRADA, FUERA_DE_RANGO, REPETIDA, SIN_CARTONES, SORTEO_ACTIVO, CANTOS_EN_CURSO, PARTIDA_TERMINADA
    }

    enum ResultadoCompra {
        COMPRADA, SIN_SALDO, PARTIDA_EN_CURSO, PARTIDA_TERMINADA
    }

    enum ResultadoCanto {
        VALIDO, PARTIDA_NO_INICIADA, CARTON_NO_PROPIO, INCOMPLETO, LINEA_YA_RESUELTA, PARTIDA_TERMINADA
    }

    record Estado(Fase fase, List<String> jugadores) {}

    record Ronda(long partida, Fase fase, int segundos, int saldo, List<Premio> linea, List<Premio> bingo,
                 List<Integer> bolas) {}

    record Premio(String alias, int creditos) {}

    private record Canto(Saldo saldo, int turno) {}

    record DestinoUdp(InetSocketAddress direccion, boolean conSecuencia) {}

    record RegistroBola(ResultadoBola resultado, int numero, String sala, long partida,
                        List<Integer> bolas, List<DestinoUdp> destinos) {}

    record Compra(ResultadoCompra resultado, Carton carton, int saldo) {}

    record Inventario(int saldo, List<Carton> cartones) {}

    static final class Saldo {
        private int creditos;

        Saldo() {
            this(SALDO_INICIAL);
        }

        Saldo(int creditos) {
            this.creditos = creditos;
        }

        synchronized int creditos() {
            return creditos;
        }

        synchronized boolean descontar(int importe) {
            if (creditos < importe) {
                return false;
            }
            creditos -= importe;
            return true;
        }

        synchronized void abonar(int importe) {
            creditos += importe;
        }
    }

    private static final class Jugador {
        private final Saldo saldo;
        private final List<Carton> cartones = new ArrayList<>();
        private DestinoUdp destinoUdp;

        private Jugador(Saldo saldo) {
            this.saldo = saldo;
        }
    }
}
