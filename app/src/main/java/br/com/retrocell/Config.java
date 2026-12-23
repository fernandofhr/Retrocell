package br.com.retrocell;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.Instant;
import java.time.LocalDate;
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

    // ---------- escolhas ----------

    List<Programa> programas() {
        String texto = p.getString("programas", null);
        if (texto != null) return Programa.ler(texto);
        // até a versão 0.8 havia um horário só
        List<Programa> lista = new ArrayList<>();
        lista.add(new Programa(p.getInt("dias", 0b0111110), p.getInt("inicio", 19 * 60), p.getInt("fim", 7 * 60)));
        return lista;
    }

    void programas(List<Programa> lista) { p.edit().putString("programas", Programa.gravar(lista)).apply(); }

    List<String> apps() {
        List<String> lista = new ArrayList<>();
        for (String s : p.getString("apps", "").split(",")) if (!s.isEmpty()) lista.add(s);
        return lista;
    }

    void apps(List<String> lista) { 
        // aplicativo novo ainda não está nas exceções do celular
        if (!apps().containsAll(lista)) excecoesFeitas(false);
        p.edit().putString("apps", String.join(",", lista)).apply();
    }

    boolean vivaVoz() { return p.getBoolean("vivaVoz", false); }
    void vivaVoz(boolean v) { p.edit().putBoolean("vivaVoz", v).apply(); }

    boolean silenciar() { return p.getBoolean("silenciar", true); }
    void silenciar(boolean v) { p.edit().putBoolean("silenciar", v).apply(); }

    boolean somDasTeclas() { return p.getBoolean("somDasTeclas", false); }
    void somDasTeclas(boolean v) { p.edit().putBoolean("somDasTeclas", v).apply(); }

    /** A pessoa já pôs os aplicativos liberados nas exceções do "Não perturbe" do celular? */
    boolean excecoesFeitas() { return p.getBoolean("excecoesFeitas", false); }
    void excecoesFeitas(boolean v) { p.edit().putBoolean("excecoesFeitas", v).apply(); }

    boolean pediuSilencio() { return p.getBoolean("pediuSilencio", false); }
    void marcarPedidoDeSilencio() { p.edit().putBoolean("pediuSilencio", true).apply(); }

    boolean pediuBateria() { return p.getBoolean("pediuBateria", false); }
    void marcarPedidoDeBateria() { p.edit().putBoolean("pediuBateria", true).apply(); }

    int recorde() { return p.getInt("recorde", 0); }
    void recorde(int v) { p.edit().putInt("recorde", v).apply(); }

    // ---------- modo retrô ----------

    boolean habilitado() { return p.getBoolean("habilitado", false); }

    void habilitado(boolean v) {
        p.edit().putBoolean("habilitado", v).remove("suspensoAte").remove("agoraAte").apply();
    }

    /** Começa já, sem mexer nos horários marcados. */
    void comecarAgora(int minutos) {
        p.edit().putLong("agoraAte", System.currentTimeMillis() + minutos * 60_000L).apply();
    }

    /** O vigia precisa estar ligado? */
    boolean vigiar() {
        return habilitado() || p.getLong("agoraAte", 0) > System.currentTimeMillis();
    }

    /** Momento em que o modo retrô atual termina, ou 0 se o celular deve ficar normal. */
    long ativoAte() {
        long agora = System.currentTimeMillis(), manual = p.getLong("agoraAte", 0);
        return Math.max(manual > agora ? manual : 0, marcadoAte(agora));
    }

    private long marcadoAte(long agora) {
        if (!habilitado() || agora < p.getLong("suspensoAte", 0)) return 0;
        ZonedDateTime f = Agenda.fimAtual(Instant.ofEpochMilli(agora).atZone(ZoneId.systemDefault()), programas());
        return f == null ? 0 : f.toInstant().toEpochMilli();
    }

    /** Hora em que o modo atual termina, ex.: "07:00". */
    String horaDoFim() {
        ZonedDateTime f = Instant.ofEpochMilli(ativoAte()).atZone(ZoneId.systemDefault());
        return Agenda.hora(f.getHour() * 60 + f.getMinute());
    }

    boolean suspenso() {
        return System.currentTimeMillis() < p.getLong("suspensoAte", 0);
    }

    /** Saída de emergência: libera o celular até o fim do período atual. */
    void saidaDeEmergencia() {
        if (ativoAte() == 0) return;
        terminou();
        Historico h = historico();
        h.saida(LocalDate.now());
        SharedPreferences.Editor e = p.edit().putString("historico", h.gravar()).remove("agoraAte");
        long marcado = marcadoAte(System.currentTimeMillis());
        if (marcado > 0) e.putLong("suspensoAte", marcado);
        e.apply();
    }

    /** Próximo começo marcado, ou null. */
    ZonedDateTime proximoInicio() {
        if (!habilitado()) return null;
        ZonedDateTime desde = ZonedDateTime.now();
        long suspenso = p.getLong("suspensoAte", 0);
        if (suspenso > desde.toInstant().toEpochMilli()) {
            desde = Instant.ofEpochMilli(suspenso).atZone(ZoneId.systemDefault());
        }
        return Agenda.proximoInicio(desde, programas());
    }

    // ---------- histórico ----------

    Historico historico() {
        return Historico.ler(p.getString("historico", ""));
    }

    /** O vigia avisa que o período está valendo. */
    void valendo(long ate) {
        SharedPreferences.Editor e = p.edit();
        if (p.getLong("sessaoInicio", 0) == 0) e.putLong("sessaoInicio", System.currentTimeMillis());
        else if (p.getLong("sessaoFim", 0) == ate) return;
        e.putLong("sessaoFim", ate).apply();
    }

    /** Fecha a conta do período, se havia um aberto. */
    void terminou() {
        long de = p.getLong("sessaoInicio", 0);
        if (de == 0) return;
        Historico h = historico();
        h.periodo(de, Math.min(System.currentTimeMillis(), p.getLong("sessaoFim", 0)), ZoneId.systemDefault());
        p.edit().putString("historico", h.gravar()).remove("sessaoInicio").remove("sessaoFim").apply();
    }

    // ---------- "Não perturbe" ----------

    /** Regras do "Não perturbe" que a pessoa tinha antes, ou null se o RetroCell não mexeu nelas. */
    String regrasAntigas() { return p.getString("naoPerturbe", null); }

    void regrasAntigas(String v) {
        if (v == null) p.edit().remove("naoPerturbe").apply();
        else p.edit().putString("naoPerturbe", v).apply();
    }
}
