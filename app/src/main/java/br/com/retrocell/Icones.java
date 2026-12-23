package br.com.retrocell;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Ícones de pontinhos, 9 por 9. */
final class Icones {
    static final String FONE = ".##....../####...../####...../.##....../.###...../..###..##/...######/....#####/......##.";
    static final String DESLIGAR = "........./........./..#####../.#######./#########/###...###/###...###/........./.........";
    static final String CARTA = "........./#########/##.....##/#.#...#.#/#..#.#..#/#...#...#/#.......#/#########/.........";
    static final String CAMERA = "........./..###..../#########/#...#...#/#..#.#..#/#.#...#.#/#..#.#..#/#########/.........";
    static final String GALERIA = "#########/#.......#/#.##....#/#.##..#.#/#...###.#/#.#####.#/#.......#/#########/.........";
    static final String CONTATOS = "........./...###.../...###.../...###.../........./.#######./#########/#########/.........";
    static final String CALCULADORA = ".#######./.#.....#./.#######./.#.#.#.#./.#######./.#.#.#.#./.#######./.#.#...#./.#######.";
    static final String COBRA = "........./.######../.#....#../.#....#../.#..###../.#......./.#######./.......#./...####..";
    static final String CADEADO = "..#####../..#...#../..#...#../#########/#########/####.####/####.####/#########/.........";

    private Icones() {}

    static void desenhar(Canvas c, String desenho, float x, float y, float lado, Paint p) {
        float q = lado / 9f;
        for (int i = 0; i < desenho.length(); i++) {
            if (desenho.charAt(i) != '#') continue;
            int col = i % 10, lin = i / 10;
            // a pequena sobra evita linhas claras entre os pontos
            c.drawRect(x + col * q, y + lin * q, x + (col + 1) * q + .5f, y + (lin + 1) * q + .5f, p);
        }
    }
}
