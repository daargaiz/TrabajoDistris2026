package bingo.servidor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

final class Carton {
    static final int FILAS = 3;
    static final int COLUMNAS = 9;
    private static final int NUMEROS_POR_FILA = 5;

    private final int id;
    private final int[][] numeros;

    private Carton(int id, int[][] numeros) {
        this.id = id;
        this.numeros = numeros;
    }

    static Carton generar(int id) {
        boolean[][] ocupadas = generarPosiciones();
        // Las casillas vacías se quedan a 0.
        int[][] numeros = new int[FILAS][COLUMNAS];
        for (int columna = 0; columna < COLUMNAS; columna++) {
            rellenarColumna(columna, ocupadas, numeros);
        }
        return new Carton(id, numeros);
    }

    private static void rellenarColumna(int columna, boolean[][] ocupadas, int[][] numeros) {
        int cantidad = 0;
        for (int fila = 0; fila < FILAS; fila++) {
            if (ocupadas[fila][columna]) {
                cantidad++;
            }
        }

        int minimo = columna * 10;
        int maximo = minimo + 9;
        if (columna == 0) {
            minimo = 1;
        }
        if (columna == COLUMNAS - 1) {
            maximo = 90;
        }

        List<Integer> disponibles = new ArrayList<>();
        for (int numero = minimo; numero <= maximo; numero++) {
            disponibles.add(numero);
        }
        Collections.shuffle(disponibles);

        List<Integer> elegidos = disponibles.subList(0, cantidad);
        Collections.sort(elegidos);
        int siguiente = 0;
        for (int fila = 0; fila < FILAS; fila++) {
            if (ocupadas[fila][columna]) {
                numeros[fila][columna] = elegidos.get(siguiente);
                siguiente++;
            }
        }
    }

    private static boolean[][] generarPosiciones() {
        boolean[][] ocupadas = new boolean[FILAS][COLUMNAS];
        List<Integer> columnas = new ArrayList<>();
        for (int columna = 0; columna < COLUMNAS; columna++) {
            columnas.add(columna);
        }

        // Repartir primero las nueve columnas asegura que ninguna quede vacía.
        Collections.shuffle(columnas);
        for (int i = 0; i < COLUMNAS; i++) {
            ocupadas[i % FILAS][columnas.get(i)] = true;
        }

        // Ahora cada fila tiene tres números; se completan cinco al azar.
        for (int fila = 0; fila < FILAS; fila++) {
            Collections.shuffle(columnas);
            int marcadas = COLUMNAS / FILAS;
            for (int columna : columnas) {
                if (ocupadas[fila][columna]) {
                    continue;
                }
                ocupadas[fila][columna] = true;
                marcadas++;
                if (marcadas == NUMEROS_POR_FILA) {
                    break;
                }
            }
        }
        return ocupadas;
    }

    int id() {
        return id;
    }

    int numero(int fila, int columna) {
        return numeros[fila][columna];
    }

    boolean tieneLinea(Set<Integer> bolasSacadas) {
        for (int fila = 0; fila < FILAS; fila++) {
            if (filaCompleta(fila, bolasSacadas)) {
                return true;
            }
        }
        return false;
    }

    boolean tieneBingo(Set<Integer> bolasSacadas) {
        for (int fila = 0; fila < FILAS; fila++) {
            if (!filaCompleta(fila, bolasSacadas)) {
                return false;
            }
        }
        return true;
    }

    private boolean filaCompleta(int fila, Set<Integer> bolasSacadas) {
        for (int columna = 0; columna < COLUMNAS; columna++) {
            int numero = numeros[fila][columna];
            if (numero != 0 && !bolasSacadas.contains(numero)) {
                return false;
            }
        }
        return true;
    }
}
