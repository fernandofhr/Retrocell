package br.com.retrocell;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.TreeMap;

/** Minutos no modo retrô e saídas de emergência, por dia. Guarda os últimos 60 dias. */
final class Historico {
    private static final int GUARDAR = 60;
    private final TreeMap<Long, int[]> dias = new TreeMap<>();

    static Historico ler(String texto) {
        Historico h = new Historico();
        for (String parte : texto.split(";")) {
            String[] n = parte.split(",");
            if (n.length == 3) h.dias.put(Long.parseLong(n[0]), new int[]{Integer.parseInt(n[1]), Integer.parseInt(n[2])});
        }
        return h;
    }

    String gravar() {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<Long, int[]> e : dias.entrySet()) {
            if (s.length() > 0) s.append(';');
            s.append(e.getKey()).append(',').append(e.getValue()[0]).append(',').append(e.getValue()[1]);
        }
        return s.toString();
    }

    /** Soma um período, dividindo entre os dias quando passa da meia-noite. */
    void periodo(long de, long ate, ZoneId zona) {
        while (de < ate) {
            LocalDate dia = Instant.ofEpochMilli(de).atZone(zona).toLocalDate();
            long corte = Math.min(ate, dia.plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli());
            doDia(dia)[0] += (int) Math.round((corte - de) / 60_000.0);
            de = corte;
        }
        limpar();
    }

    void saida(LocalDate dia) {
        doDia(dia)[1]++;
        limpar();
    }

    /** {minutos, saídas} dos últimos 7 dias, contando hoje. */
    int[] semana(LocalDate hoje) {
        int[] soma = new int[2];
        for (int[] d : dias.subMap(hoje.toEpochDay() - 6, true, hoje.toEpochDay(), true).values()) {
            soma[0] += d[0];
            soma[1] += d[1];
        }
        return soma;
    }

    private int[] doDia(LocalDate dia) {
        return dias.computeIfAbsent(dia.toEpochDay(), k -> new int[2]);
    }

    private void limpar() {
        if (!dias.isEmpty()) dias.headMap(dias.lastKey() - GUARDAR).clear();
    }
}
