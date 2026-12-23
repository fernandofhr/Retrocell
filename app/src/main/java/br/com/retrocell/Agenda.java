package br.com.retrocell;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;

/** Contas de horário. O dia marcado é o dia em que o modo retrô COMEÇA. */
final class Agenda {
    static final String[] DIAS = {"domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"};

    private Agenda() {}

    static boolean diaMarcado(int dias, int dia) {
        return (dias & (1 << dia)) != 0;
    }

    /** 0 = domingo ... 6 = sábado. */
    static int indice(LocalDate data) {
        return data.getDayOfWeek().getValue() % 7;
    }

    /** Fim do período que está valendo agora, ou null se não há nenhum. */
    static ZonedDateTime fimAtual(ZonedDateTime agora, int dias, int inicio, int fim) {
        ZonedDateTime maior = null;
        for (int atras = 0; atras <= 1; atras++) {
            LocalDate data = agora.toLocalDate().minusDays(atras);
            if (!diaMarcado(dias, indice(data))) continue;
            ZonedDateTime comeca = em(data, inicio, agora);
            ZonedDateTime termina = em(fim > inicio ? data : data.plusDays(1), fim, agora);
            if (!agora.isBefore(comeca) && agora.isBefore(termina)
                    && (maior == null || termina.isAfter(maior))) {
                maior = termina;
            }
        }
        return maior;
    }

    /** Próximo início a partir de "desde", ou null se nenhum dia está marcado. */
    static ZonedDateTime proximoInicio(ZonedDateTime desde, int dias, int inicio) {
        for (int d = 0; d <= 7; d++) {
            LocalDate data = desde.toLocalDate().plusDays(d);
            ZonedDateTime comeca = em(data, inicio, desde);
            if (diaMarcado(dias, indice(data)) && !comeca.isBefore(desde)) return comeca;
        }
        return null;
    }

    /** O fim mais distante entre os horários que estão valendo, ou null. */
    static ZonedDateTime fimAtual(ZonedDateTime agora, List<Programa> programas) {
        ZonedDateTime maior = null;
        for (Programa p : programas) {
            ZonedDateTime f = fimAtual(agora, p.dias, p.inicio, p.fim);
            if (f != null && (maior == null || f.isAfter(maior))) maior = f;
        }
        return maior;
    }

    static ZonedDateTime proximoInicio(ZonedDateTime desde, List<Programa> programas) {
        ZonedDateTime menor = null;
        for (Programa p : programas) {
            ZonedDateTime i = proximoInicio(desde, p.dias, p.inicio);
            if (i != null && (menor == null || i.isBefore(menor))) menor = i;
        }
        return menor;
    }

    private static ZonedDateTime em(LocalDate data, int minutos, ZonedDateTime base) {
        return data.atTime(minutos / 60, minutos % 60).atZone(base.getZone());
    }

    static String hora(int minutos) {
        return dois(minutos / 60) + ":" + dois(minutos % 60);
    }

    private static String dois(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    /** Ex.: "9h 13min". Arredonda para cima, para nunca mostrar zero antes do fim. */
    static String duracao(long millis) {
        long min = Math.max(0, (millis + 59_999) / 60_000);
        if (min < 60) return min + "min";
        return (min / 60) + "h" + (min % 60 == 0 ? "" : " " + (min % 60) + "min");
    }
}
