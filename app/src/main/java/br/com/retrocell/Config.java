package br.com.retrocell;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** Tudo o que a pessoa configurou, salvo somente neste aparelho. */
final class Config {
    static final int MAX_APPS = 3;

    private final SharedPreferences p;

    Config(Context c) {
        p = c.getSharedPreferences("retrocell", Context.MODE_PRIVATE);
    }

    int inicio() { return p.getInt("inicio", 19 * 60); }
    int fim() { return p.getInt("fim", 7 * 60); }
    int dias() { return p.getInt("dias", 0b0111110); }
    boolean habilitado() { return p.getBoolean("habilitado", false); }

    boolean vivaVoz() { return p.getBoolean("vivaVoz", false); }
    void vivaVoz(boolean v) { p.edit().putBoolean("vivaVoz", v).apply(); }

    void inicio(int v) { p.edit().putInt("inicio", v).apply(); }
    void fim(int v) { p.edit().putInt("fim", v).apply(); }
    void dias(int v) { p.edit().putInt("dias", v).apply(); }

    void habilitado(boolean v) {
        p.edit().putBoolean("habilitado", v).remove("suspensoAte").apply();
    }

    List<String> apps() {
        List<String> lista = new ArrayList<>();
        for (String s : p.getString("apps", "").split(",")) if (!s.isEmpty()) lista.add(s);
        return lista;
    }

    void apps(List<String> lista) { p.edit().putString("apps", String.join(",", lista)).apply(); }

    /** Momento em que o modo retrô atual termina, ou 0 se o celular deve ficar normal. */
    long ativoAte() {
        if (!habilitado()) return 0;
        ZonedDateTime agora = ZonedDateTime.now();
        if (agora.toInstant().toEpochMilli() < p.getLong("suspensoAte", 0)) return 0;
        ZonedDateTime f = Agenda.fimAtual(agora, dias(), inicio(), fim());
        return f == null ? 0 : f.toInstant().toEpochMilli();
    }

    boolean suspenso() {
        return System.currentTimeMillis() < p.getLong("suspensoAte", 0);
    }

    /** Saída de emergência: libera o celular até o fim do período atual. */
    void suspenderPeriodoAtual() {
        long ate = ativoAte();
        if (ate > 0) p.edit().putLong("suspensoAte", ate).apply();
    }

    ZonedDateTime proximoInicio() {
        ZonedDateTime desde = ZonedDateTime.now();
        long suspenso = p.getLong("suspensoAte", 0);
        if (suspenso > desde.toInstant().toEpochMilli()) {
            desde = Instant.ofEpochMilli(suspenso).atZone(ZoneId.systemDefault());
        }
        return Agenda.proximoInicio(desde, dias(), inicio());
    }
}
