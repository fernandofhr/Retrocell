package br.com.retrocell;

import java.util.ArrayList;
import java.util.List;

/** Um horário: dias da semana em que começa, hora de começar e de terminar (em minutos). */
final class Programa {
    static final int MAXIMO = 4;

    final int dias, inicio, fim;

    Programa(int dias, int inicio, int fim) {
        this.dias = dias;
        this.inicio = inicio;
        this.fim = fim;
    }

    static String gravar(List<Programa> lista) {
        StringBuilder s = new StringBuilder();
        for (Programa p : lista) {
            if (s.length() > 0) s.append(';');
            s.append(p.dias).append(',').append(p.inicio).append(',').append(p.fim);
        }
        return s.toString();
    }

    static List<Programa> ler(String texto) {
        List<Programa> lista = new ArrayList<>();
        for (String parte : texto.split(";")) {
            String[] n = parte.split(",");
            if (n.length != 3) continue;
            lista.add(new Programa(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2])));
        }
        return lista;
    }
}
