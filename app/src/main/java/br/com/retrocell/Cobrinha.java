package br.com.retrocell;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/** O jogo. As bordas dão a volta; bater em si mesma termina a partida. */
final class Cobrinha {
    static final int COLUNAS = 20;
    static final int LINHAS = 14;

    final Deque<int[]> corpo = new ArrayDeque<>();
    int[] comida;
    int pontos;
    boolean rodando;
    boolean fim;

    private final Random sorte;
    private int dx, dy, ultimoDx, ultimoDy;

    Cobrinha(Random sorte) {
        this.sorte = sorte;
        reiniciar();
    }

    void reiniciar() {
        corpo.clear();
        for (int x = 5; x <= 9; x++) corpo.addFirst(new int[]{x, 7});
        dx = ultimoDx = 1;
        dy = ultimoDy = 0;
        pontos = 0;
        rodando = false;
        fim = false;
        novaComida();
    }

    void alternar() {
        if (fim) reiniciar();
        rodando = !rodando;
    }

    void virar(int x, int y) {
        if (fim || (x == -ultimoDx && y == -ultimoDy)) return;
        dx = x;
        dy = y;
        rodando = true;
    }

    void passo() {
        if (!rodando) return;
        ultimoDx = dx;
        ultimoDy = dy;
        int[] cabeca = corpo.peekFirst();
        int x = (cabeca[0] + dx + COLUNAS) % COLUNAS;
        int y = (cabeca[1] + dy + LINHAS) % LINHAS;
        boolean comeu = x == comida[0] && y == comida[1];
        int[] rabo = comeu ? null : corpo.removeLast();
        if (ocupa(x, y)) {
            if (rabo != null) corpo.addLast(rabo);
            fim = true;
            rodando = false;
            return;
        }
        corpo.addFirst(new int[]{x, y});
        if (comeu) {
            pontos += 10;
            novaComida();
        }
    }

    /** Fica mais rápida conforme pontua. */
    long intervalo() {
        return Math.max(80, 190 - pontos / 2);
    }

    private boolean ocupa(int x, int y) {
        for (int[] p : corpo) if (p[0] == x && p[1] == y) return true;
        return false;
    }

    private void novaComida() {
        if (corpo.size() >= COLUNAS * LINHAS) {
            fim = true;
            rodando = false;
            return;
        }
        int x, y;
        do {
            x = sorte.nextInt(COLUNAS);
            y = sorte.nextInt(LINHAS);
        } while (ocupa(x, y));
        comida = new int[]{x, y};
    }
}
