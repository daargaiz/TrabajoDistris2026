package bingo.servidor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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

    private static void rellenarColumna(int columna, boolean[][] ocupadas, int[][] numeros) {   // Cada columna tiene su propio rango de números y los coloca ordenados de arriba abajo.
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

    // Los turnos van de 1 a 90. Un 0 significa que la bola todavía no ha salido.
    // Para línea buscamos la primera fila que se completó. Para bingo esperamos a que estén completas las tres.
    int turnoEnQueCompleta(int[] turnos, boolean bingo) {
        int completo = bingo ? 0 : Integer.MAX_VALUE;
        for (int fila = 0; fila < FILAS; fila++) {
            int turno = turnoDeFila(fila, turnos);
            if (bingo) {
                if (turno == 0) {
                    return 0;
                }
                completo = Math.max(completo, turno);
            } else if (turno > 0) {
                completo = Math.min(completo, turno);
            }
        }
        return completo == Integer.MAX_VALUE ? 0 : completo;
    }

    private int turnoDeFila(int fila, int[] turnos) {
        int ultimoTurno = 0;
        for (int columna = 0; columna < COLUMNAS; columna++) {
            int numero = numeros[fila][columna];
            if (numero != 0) {
                if (turnos[numero] == 0) {
                    return 0;
                }
                ultimoTurno = Math.max(ultimoTurno, turnos[numero]);
            }
        }
        return ultimoTurno;
    }
}
