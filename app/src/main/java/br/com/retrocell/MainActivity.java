package br.com.retrocell;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** A única tela de configuração. */
public final class MainActivity extends Activity {
    private static final int TINTA = 0xFF14202E, SUAVE = 0xFF3B4B5C, AZUL = 0xFF27405E,
            FUNDO = 0xFFDCE5EC, LARANJA = 0xFFF4743B, BRANCO = 0xFFFFFFFF;
    private static final int CHEIO = ViewGroup.LayoutParams.MATCH_PARENT, JUSTO = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final class App {
        String pacote, nome, motivo;
        Drawable icone;
    }

    /** O VigiaService consulta para saber se a configuração está aberta. */
    static boolean visivel;

    private Config config;
    private Typeface normal, media, negrito;
    private LinearLayout conteudo;
    /** A pessoa apertou "Habilitar" e foi até as configurações ligar as permissões. */
    private boolean habilitando;
    private AlertDialog pergunta;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        config = new Config(this);
        normal = getResources().getFont(R.font.rubik_regular);
        media = getResources().getFont(R.font.rubik_medium);
        negrito = getResources().getFont(R.font.rubik_bold);
        habilitando = b != null && b.getBoolean("habilitando");

        ScrollView rolagem = new ScrollView(this);
        rolagem.setFillViewport(true);
        rolagem.setBackgroundColor(FUNDO);
        conteudo = new LinearLayout(this);
        conteudo.setOrientation(LinearLayout.VERTICAL);
        rolagem.addView(conteudo);
        rolagem.setOnApplyWindowInsetsListener((v, i) -> {
            conteudo.setPadding(dp(24), margem(i, true) + dp(24), dp(24), margem(i, false) + dp(24));
            return i;
        });
        setContentView(rolagem);
    }

    @SuppressWarnings("deprecation")
    private static int margem(WindowInsets i, boolean topo) {
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            return topo ? s.top : s.bottom;
        }
        return topo ? i.getSystemWindowInsetTop() : i.getSystemWindowInsetBottom();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putBoolean("habilitando", habilitando);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visivel = true;
        boolean vigia = VigiaService.permissoesOk(this);
        if (habilitando && vigia) {
            habilitando = false;
            config.habilitado(true);
        }
        VigiaService.sincronizar(this);
        if (vigia && config.ativoAte() > 0) {
            startActivity(new Intent(this, RetroActivity.class));
            finish();
            return;
        }
        desenhar();
        if (habilitando) explicarPermissao();
    }

    @Override
    protected void onPause() {
        visivel = false;
        super.onPause();
    }

    // ---------- tela ----------

    private void desenhar() {
        conteudo.removeAllViews();
        boolean ligado = config.habilitado(), vigia = VigiaService.permissoesOk(this);

        por(texto("RetroCell", 36, negrito, TINTA), 0);
        por(texto("Seu celular vira um celular antigo no horário que você escolher.", 16, normal, SUAVE), 4);
        if (ligado) por(situacao(vigia), 16);

        por(titulo("Horário", resumoDias()), 26);
        LinearLayout horas = new LinearLayout(this);
        horas.addView(horario("Começa", true), metade(0));
        horas.addView(horario("Termina", false), metade(12));
        por(horas, 12);
        por(dias(), 12);

        List<String> apps = appsInstalados();
        por(titulo("Aplicativos liberados", apps.size() + " de " + Config.MAX_APPS), 26);
        LinearLayout vagas = new LinearLayout(this);
        for (int i = 0; i < Config.MAX_APPS; i++) {
            vagas.addView(vaga(i < apps.size() ? apps.get(i) : null), metade(i == 0 ? 0 : 10));
        }
        por(vagas, 12);
        por(texto("Ligação, SMS, câmera e cobrinha já vêm liberados.", 14, normal, SUAVE), 10);

        View espaco = new View(this);
        conteudo.addView(espaco, new LinearLayout.LayoutParams(CHEIO, 0, 1));

        TextView botao = texto(ligado ? "Desabilitar RetroCell" : "Habilitar RetroCell", 24, negrito, ligado ? BRANCO : TINTA);
        botao.setGravity(Gravity.CENTER);
        botao.setMinHeight(dp(100));
        botao.setPadding(dp(12), dp(12), dp(12), dp(12));
        botao.setBackground(toque(ligado ? AZUL : LARANJA, 20));
        clicavel(botao, v -> {
            if (ligado) {
                config.habilitado(false);
                VigiaService.sincronizar(this);
                desenhar();
            } else {
                confirmar();
            }
        });
        por(botao, 26);
    }

    private View situacao(boolean vigia) {
        ZonedDateTime p = config.proximoInicio();
        String quando = p == null ? "" : Agenda.DIAS[Agenda.indice(p.toLocalDate())] + ", "
                + String.format(Locale.ROOT, "%02d:%02d", p.getHour(), p.getMinute());
        TextView t = texto(vigia ? "Habilitado. Começa " + quando + "."
                : "Uma permissão foi desligada e o RetroCell não funciona sem ela. Toque aqui para ligar de novo.",
                16, media, BRANCO);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.setBackground(toque(vigia ? AZUL : 0xFFA63A2E, 14));
        if (!vigia) clicavel(t, v -> explicarPermissao());
        return t;
    }

    private String resumoDias() {
        int n = Integer.bitCount(config.dias());
        return n == 7 ? "Todos os dias" : n + (n == 1 ? " dia" : " dias") + " por semana";
    }

    private View titulo(String esq, String dir) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = texto(esq, 18, negrito, TINTA);
        t.setAccessibilityHeading(true);
        l.addView(t, new LinearLayout.LayoutParams(0, JUSTO, 1));
        l.addView(texto(dir, 15, normal, SUAVE));
        return l;
    }

    private View horario(String rotulo, boolean inicio) {
        int valor = inicio ? config.inicio() : config.fim();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(12), dp(14), dp(14));
        l.setBackground(caixa(BRANCO, 14));
        l.addView(texto(rotulo, 15, normal, SUAVE));
        TextView h = texto(Agenda.hora(valor), 34, negrito, TINTA);
        h.setContentDescription(rotulo + " às " + Agenda.hora(valor) + ". Toque para escolher a hora.");
        clicavel(h, v -> new TimePickerDialog(this,
                (d, hora, min) -> gravarHora(inicio, hora * 60 + min), valor / 60, valor % 60, true).show());
        l.addView(h);
        LinearLayout botoes = new LinearLayout(this);
        botoes.addView(passo("−", rotulo + ": 30 minutos antes", v -> gravarHora(inicio, valor - 30)), metade(0));
        botoes.addView(passo("+", rotulo + ": 30 minutos depois", v -> gravarHora(inicio, valor + 30)), metade(8));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(CHEIO, JUSTO);
        p.topMargin = dp(8);
        l.addView(botoes, p);
        return l;
    }

    private void gravarHora(boolean inicio, int minutos) {
        int v = (minutos + 1440) % 1440;
        if (inicio) config.inicio(v);
        else config.fim(v);
        mudou();
    }

    /** Mudança com o RetroCell habilitado pode fazer o período começar agora mesmo. */
    private void mudou() {
        if (config.habilitado() && VigiaService.permissoesOk(this) && config.ativoAte() > 0) {
            startActivity(new Intent(this, RetroActivity.class));
            finish();
        } else {
            desenhar();
        }
    }

    private View passo(String sinal, String descricao, View.OnClickListener acao) {
        TextView t = texto(sinal, 24, media, TINTA);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setContentDescription(descricao);
        t.setBackground(toque(FUNDO, 10));
        clicavel(t, acao);
        return t;
    }

    private View dias() {
        LinearLayout l = new LinearLayout(this);
        for (int i = 0; i < 7; i++) {
            int dia = i;
            boolean sim = Agenda.diaMarcado(config.dias(), i);
            TextView t = texto(Agenda.DIAS[i].substring(0, 1).toUpperCase(Locale.ROOT), 16, negrito, sim ? BRANCO : SUAVE);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(48));
            t.setContentDescription(Agenda.DIAS[i] + (sim ? ", marcado" : ", desmarcado"));
            t.setBackground(toque(sim ? AZUL : BRANCO, 12));
            clicavel(t, v -> {
                int novo = config.dias() ^ (1 << dia);
                if (novo == 0) {
                    avisar("Deixe pelo menos um dia marcado");
                    return;
                }
                config.dias(novo);
                mudou();
            });
            l.addView(t, metade(i == 0 ? 0 : 6));
        }
        return l;
    }

    private View vaga(String pacote) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setMinimumHeight(dp(104));
        l.setPadding(dp(6), dp(10), dp(6), dp(10));
        CharSequence nome = pacote == null ? "Escolher" : Regras.nome(this, pacote);
        if (pacote == null) {
            GradientDrawable g = caixa(FUNDO, 14);
            g.setStroke(dp(2), 0xFF5B6C7D, dp(6), dp(4));
            l.setBackground(g);
            l.addView(texto("+", 30, media, AZUL));
        } else {
            l.setBackground(toque(BRANCO, 14));
            ImageView i = new ImageView(this);
            i.setImageDrawable(icone(pacote));
            l.addView(i, new LinearLayout.LayoutParams(dp(40), dp(40)));
        }
        TextView t = texto(nome == null ? "" : nome.toString(), 14, media, TINTA);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(0, dp(8), 0, 0);
        l.addView(t);
        clicavel(l, v -> escolherApps());
        return l;
    }

    private List<String> appsInstalados() {
        List<String> ok = new ArrayList<>();
        for (String p : config.apps()) if (Regras.nome(this, p) != null) ok.add(p);
        return ok;
    }

    private Drawable icone(String pacote) {
        try {
            return getPackageManager().getApplicationIcon(pacote);
        } catch (PackageManager.NameNotFoundException e) {
            return getPackageManager().getDefaultActivityIcon();
        }
    }

    // ---------- escolha dos aplicativos ----------

    private void escolherApps() {
        Dialog d = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(BRANCO);
        l.setOnApplyWindowInsetsListener((v, i) -> {
            l.setPadding(dp(24), margem(i, true) + dp(20), dp(24), margem(i, false) + dp(20));
            return i;
        });

        List<String> escolhidos = appsInstalados();
        l.addView(texto("Escolha até " + Config.MAX_APPS, 24, negrito, TINTA));
        TextView contagem = texto("Carregando seus aplicativos...", 15, normal, SUAVE);
        l.addView(contagem);
        ListView lista = new ListView(this);
        lista.setDivider(null);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(CHEIO, 0, 1);
        p.topMargin = dp(12);
        l.addView(lista, p);
        TextView pronto = texto("Pronto", 18, negrito, BRANCO);
        pronto.setGravity(Gravity.CENTER);
        pronto.setMinHeight(dp(60));
        pronto.setBackground(toque(AZUL, 14));
        clicavel(pronto, v -> d.dismiss());
        l.addView(pronto, new LinearLayout.LayoutParams(CHEIO, JUSTO));
        d.setContentView(l);
        d.setOnDismissListener(x -> {
            config.apps(escolhidos);
            if (!isFinishing()) desenhar();
        });
        d.show();

        new Thread(() -> {
            List<App> apps = listar();
            runOnUiThread(() -> {
                if (!d.isShowing()) return;
                contagem.setText(contagem(escolhidos.size()));
                AdaptadorApps a = new AdaptadorApps(apps, escolhidos);
                lista.setAdapter(a);
                lista.setOnItemClickListener((pai, v, i, id) -> {
                    App app = apps.get(i);
                    if (app.motivo != null) avisar(app.nome + " não pode: " + app.motivo.toLowerCase(Locale.ROOT));
                    else if (escolhidos.remove(app.pacote)) { /* desmarcou */ }
                    else if (escolhidos.size() >= Config.MAX_APPS) avisar("Você já escolheu 3. Desmarque um para trocar.");
                    else escolhidos.add(app.pacote);
                    contagem.setText(contagem(escolhidos.size()));
                    a.notifyDataSetChanged();
                });
            });
        }).start();
    }

    private static String contagem(int n) {
        return n + " de " + Config.MAX_APPS + ". Redes sociais ficam bloqueadas, menos o WhatsApp.";
    }

    /** Liberáveis primeiro (WhatsApp no topo), bloqueados no fim. */
    private List<App> listar() {
        PackageManager pm = getPackageManager();
        Regras regras = new Regras(getApplicationContext());
        List<App> lista = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(launcher, 0)) {
            String pacote = r.activityInfo.packageName;
            if (pacote.equals(getPackageName()) || !vistos.add(pacote)) continue;
            App a = new App();
            a.pacote = pacote;
            a.nome = r.activityInfo.applicationInfo.loadLabel(pm).toString();
            a.icone = r.activityInfo.applicationInfo.loadIcon(pm);
            a.motivo = regras.motivoBloqueio(pacote);
            lista.add(a);
        }
        Collator ordem = Collator.getInstance(new Locale("pt", "BR"));
        lista.sort((x, y) -> {
            int px = peso(x), py = peso(y);
            return px != py ? px - py : ordem.compare(x.nome, y.nome);
        });
        return lista;
    }

    private static int peso(App a) {
        return a.motivo != null ? 2 : a.pacote.startsWith("com.whatsapp") ? 0 : 1;
    }

    private final class AdaptadorApps extends BaseAdapter {
        private final List<App> apps;
        private final List<String> escolhidos;

        AdaptadorApps(List<App> apps, List<String> escolhidos) {
            this.apps = apps;
            this.escolhidos = escolhidos;
        }

        @Override public int getCount() { return apps.size(); }
        @Override public Object getItem(int i) { return apps.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View velha, ViewGroup pai) {
            App a = apps.get(i);
            LinearLayout l = new LinearLayout(MainActivity.this);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setMinimumHeight(dp(60));
            ImageView img = new ImageView(MainActivity.this);
            img.setImageDrawable(a.icone);
            img.setAlpha(a.motivo == null ? 1f : .4f);
            l.addView(img, new LinearLayout.LayoutParams(dp(36), dp(36)));
            LinearLayout nomes = new LinearLayout(MainActivity.this);
            nomes.setOrientation(LinearLayout.VERTICAL);
            nomes.setPadding(dp(14), 0, dp(8), 0);
            nomes.addView(texto(a.nome, 16, media, a.motivo == null ? TINTA : 0xFF5F6D7B));
            if (a.motivo != null) nomes.addView(texto(a.motivo, 14, normal, 0xFF5F6D7B));
            l.addView(nomes, new LinearLayout.LayoutParams(0, JUSTO, 1));
            if (a.motivo == null) {
                CheckBox c = new CheckBox(MainActivity.this);
                c.setChecked(escolhidos.contains(a.pacote));
                c.setClickable(false);
                c.setFocusable(false);
                l.addView(c);
            }
            return l;
        }
    }

    // ---------- habilitar ----------

    private void confirmar() {
        ZonedDateTime agora = ZonedDateTime.now();
        boolean ja = Agenda.fimAtual(agora, config.dias(), config.inicio(), config.fim()) != null;
        String texto = (ja ? "O celular antigo começa agora e vai até " + Agenda.hora(config.fim()) + "."
                : "Nos dias marcados, das " + Agenda.hora(config.inicio()) + " às " + Agenda.hora(config.fim())
                + ", só vai funcionar o que está liberado.")
                + "\n\nNesse período não dá para mudar a configuração."
                + "\n\nEm uma emergência, passe o dedo 10 vezes na parte de baixo da tela para sair.";
        new AlertDialog.Builder(this)
                .setTitle("Habilitar o RetroCell?")
                .setMessage(texto)
                .setPositiveButton("Habilitar", (d, w) -> pedirPermissoes())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void pedirPermissoes() {
        List<String> faltam = new ArrayList<>();
        for (String p : new String[]{Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.SEND_SMS,
                Manifest.permission.READ_CONTACTS, Manifest.permission.CAMERA}) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) faltam.add(p);
        }
        if (faltam.isEmpty()) ligarVigia();
        else requestPermissions(faltam.toArray(new String[0]), 1);
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] permissoes, int[] respostas) {
        super.onRequestPermissionsResult(codigo, permissoes, respostas);
        // quem negar alguma continua: a função pede de novo quando for usada
        if (respostas.length > 0) ligarVigia();
    }

    private void ligarVigia() {
        if (!VigiaService.permissoesOk(this)) {
            explicarPermissao();
            return;
        }
        config.habilitado(true);
        VigiaService.sincronizar(this);
        mudou();
    }

    /** Pede uma permissão especial por vez. Volta aqui pelo onResume até as duas estarem ligadas. */
    private void explicarPermissao() {
        if (pergunta != null && pergunta.isShowing()) return;
        boolean uso = !VigiaService.podeVerUso(this);
        String passo = uso
                ? "O RetroCell precisa saber qual aplicativo foi aberto, para fechar os que não estão liberados.\n\n"
                + "Na próxima tela, procure RetroCell e ligue o acesso ao uso."
                : "O RetroCell precisa poder aparecer por cima dos outros aplicativos, para voltar ao celular antigo.\n\n"
                + "Na próxima tela, ligue a permissão do RetroCell.";
        pergunta = new AlertDialog.Builder(this)
                .setTitle(uso ? "Permissão 1 de 2" : "Permissão 2 de 2")
                .setMessage(passo + "\n\nEle não lê o que está na tela, não guarda e não envia nenhum dado.\n\n"
                        + "Se o Android não deixar ligar, toque em \"Está bloqueado\".")
                .setPositiveButton("Continuar", (d, w) -> {
                    habilitando = true;
                    abrir(uso ? new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                            : new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.fromParts("package", getPackageName(), null)));
                })
                .setNeutralButton("Está bloqueado", (d, w) -> {
                    habilitando = true;
                    Toast.makeText(this, "Toque nos três pontinhos e em \"Permitir configurações restritas\". Depois volte aqui.",
                            Toast.LENGTH_LONG).show();
                    abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", getPackageName(), null)));
                })
                .setNegativeButton("Agora não", (d, w) -> habilitando = false)
                .setOnCancelListener(d -> habilitando = false)
                .show();
    }

    private void abrir(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            avisar("Abra as configurações do Android e procure o RetroCell");
        }
    }

    // ---------- peças ----------

    private void avisar(String t) {
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show();
    }

    private void por(View v, int margem) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(CHEIO, JUSTO);
        p.topMargin = dp(margem);
        conteudo.addView(v, p);
    }

    private LinearLayout.LayoutParams metade(int margem) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, JUSTO, 1);
        p.leftMargin = dp(margem);
        return p;
    }

    private TextView texto(String s, float tamanho, Typeface fonte, int cor) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(tamanho);
        t.setTypeface(fonte);
        t.setTextColor(cor);
        return t;
    }

    private static void clicavel(View v, View.OnClickListener acao) {
        v.setOnClickListener(acao);
        v.setFocusable(true);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View h, android.view.accessibility.AccessibilityNodeInfo i) {
                super.onInitializeAccessibilityNodeInfo(h, i);
                i.setClassName("android.widget.Button");
            }
        });
    }

    private GradientDrawable caixa(int cor, int raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(raio));
        return g;
    }

    private Drawable toque(int cor, int raio) {
        return new RippleDrawable(ColorStateList.valueOf(0x33000000), caixa(cor, raio), null);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
