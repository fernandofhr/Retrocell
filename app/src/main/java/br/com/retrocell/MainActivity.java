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
import android.os.PowerManager;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;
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
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** A única tela de configuração. */
public final class MainActivity extends Activity {
    private static final int TINTA = 0xFF14202E, SUAVE = 0xFF3B4B5C, AZUL = 0xFF27405E,
            FUNDO = 0xFFDCE5EC, LARANJA = 0xFFF4743B, BRANCO = 0xFFFFFFFF;
    private static final int CHEIO = ViewGroup.LayoutParams.MATCH_PARENT, JUSTO = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final int PEDIDO_BATERIA = 7, PEDIDO_SILENCIO = 8;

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
    /** Pedido de "Começar agora" em andamento, ou 0. */
    private int minutosAgora;
    private boolean querSilencio;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        config = new Config(this);
        normal = getResources().getFont(R.font.rubik_regular);
        media = getResources().getFont(R.font.rubik_medium);
        negrito = getResources().getFont(R.font.rubik_bold);
        habilitando = b != null && b.getBoolean("habilitando");
        minutosAgora = b == null ? 0 : b.getInt("minutosAgora");

        ScrollView rolagem = new ScrollView(this);
        rolagem.setFillViewport(true);
        rolagem.setBackgroundColor(FUNDO);
        conteudo = new LinearLayout(this);
        conteudo.setOrientation(LinearLayout.VERTICAL);
        rolagem.addView(conteudo);
        rolagem.setOnApplyWindowInsetsListener((v, i) -> {
            rolagem.setPadding(0, margem(i, true), 0, 0); // o conteúdo não passa por baixo da barra de status
            conteudo.setPadding(dp(24), dp(24), dp(24), margem(i, false) + dp(24));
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
        b.putInt("minutosAgora", minutosAgora);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visivel = true;
        boolean vigia = VigiaService.permissoesOk(this);
        if (habilitando && vigia) {
            habilitando = false;
            desenhar();
            ligarVigia(); // segue para os pedidos opcionais
            return;
        }
        if (querSilencio) {
            querSilencio = false;
            config.silenciar(Silencio.pode(this));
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

        List<Programa> programas = config.programas();
        for (int i = 0; i < programas.size(); i++) porPrograma(programas, i);
        if (programas.size() < Programa.MAXIMO) {
            por(ligacao("+ Adicionar outro horário", v -> {
                List<Programa> lista = config.programas();
                lista.add(new Programa(0b1000001, 14 * 60, 18 * 60));
                config.programas(lista);
                mudou();
            }), 8);
        }

        List<String> apps = appsInstalados();
        por(titulo("Aplicativos liberados", apps.size() + " de " + Config.MAX_APPS), 26);
        LinearLayout vagas = new LinearLayout(this);
        for (int i = 0; i < Config.MAX_APPS; i++) {
            vagas.addView(vaga(i < apps.size() ? apps.get(i) : null), metade(i == 0 ? 0 : 10));
        }
        por(vagas, 12);
        por(texto("Ligação, SMS, câmera, galeria, calculadora e cobrinha já vêm liberados.", 14, normal, SUAVE), 10);

        por(titulo("Extras", ""), 26);
        boolean silencio = config.silenciar() && Silencio.pode(this);
        por(chave("Notificar só os aplicativos liberados",
                "Os outros não tocam e não mostram nada no período. Ligações e alarmes sempre passam.",
                silencio, this::trocarSilencio), 10);
        if (silencio && !apps.isEmpty()) {
            if (config.excecoesFeitas()) {
                por(ligacao("Rever as exceções do celular", v -> explicarExcecoes()), 0);
            } else {
                TextView falta = texto("Falta um passo: dizer ao celular quais aplicativos podem notificar. "
                        + "Toque aqui.", 15, media, TINTA);
                falta.setPadding(dp(16), dp(14), dp(16), dp(14));
                falta.setBackground(toque(0xFFF6D9A8, 14));
                clicavel(falta, v -> explicarExcecoes());
                por(falta, 8);
            }
        }
        por(chave("Som das teclas", "Toque de teclado antigo. Não toca com o celular no silencioso.",
                config.somDasTeclas(), v -> {
                    config.somDasTeclas(v);
                    desenhar();
                }), 8);
        if (vigia && !bateriaLiberada()) {
            TextView b = texto("A economia de bateria pode fechar o RetroCell no meio do período. Toque para liberar.",
                    15, media, TINTA);
            b.setPadding(dp(16), dp(14), dp(16), dp(14));
            b.setBackground(toque(0xFFF6D9A8, 14));
            clicavel(b, v -> pedirBateria());
            por(b, 8);
        }
        porSemana();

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
        TextView agora = texto("Começar agora", 18, negrito, AZUL);
        agora.setGravity(Gravity.CENTER);
        agora.setMinHeight(dp(60));
        GradientDrawable borda = caixa(FUNDO, 16);
        borda.setStroke(dp(2), AZUL);
        agora.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), borda, null));
        clicavel(agora, v -> comecarAgora());
        por(agora, 12);
    }

    private void porPrograma(List<Programa> programas, int indice) {
        Programa p = programas.get(indice);
        String nome = programas.size() == 1 ? "Horário" : "Horário " + (indice + 1);
        por(titulo(nome, resumoDias(p.dias)), 26);
        LinearLayout horas = new LinearLayout(this);
        horas.addView(horario("Começa", p.inicio, v -> gravar(indice, p.dias, v, p.fim)), metade(0));
        horas.addView(horario("Termina", p.fim, v -> gravar(indice, p.dias, p.inicio, v)), metade(12));
        por(horas, 12);
        por(dias(p.dias, v -> gravar(indice, v, p.inicio, p.fim)), 12);
        if (programas.size() > 1) {
            por(ligacao("Remover " + nome.toLowerCase(Locale.ROOT), v -> {
                List<Programa> lista = config.programas();
                lista.remove(indice);
                config.programas(lista);
                mudou();
            }), 4);
        }
    }

    private void gravar(int indice, int dias, int inicio, int fim) {
        List<Programa> lista = config.programas();
        lista.set(indice, new Programa(dias, inicio, fim));
        config.programas(lista);
        mudou();
    }

    private void porSemana() {
        int[] semana = config.historico().semana(LocalDate.now());
        if (semana[0] == 0 && semana[1] == 0) return;
        por(titulo("Últimos 7 dias", ""), 26);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        l.setBackground(caixa(BRANCO, 14));
        l.addView(texto(Agenda.duracao(semana[0] * 60_000L), 30, negrito, TINTA));
        l.addView(texto("no modo retrô", 15, normal, SUAVE));
        TextView s = texto(semana[1] == 0 ? "Nenhuma saída de emergência"
                : semana[1] == 1 ? "1 saída de emergência" : semana[1] + " saídas de emergência", 15, media, TINTA);
        s.setPadding(0, dp(8), 0, 0);
        l.addView(s);
        por(l, 12);
    }

    private View ligacao(String nome, View.OnClickListener acao) {
        TextView t = texto(nome, 16, media, AZUL);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(48));
        clicavel(t, acao);
        return t;
    }

    private View chave(String nome, String detalhe, boolean ligada, Consumer<Boolean> aoTrocar) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(16), dp(12), dp(12), dp(12));
        l.setBackground(toque(BRANCO, 14));
        LinearLayout nomes = new LinearLayout(this);
        nomes.setOrientation(LinearLayout.VERTICAL);
        nomes.addView(texto(nome, 16, media, TINTA));
        nomes.addView(texto(detalhe, 14, normal, SUAVE));
        l.addView(nomes, new LinearLayout.LayoutParams(0, JUSTO, 1));
        Switch s = new Switch(this);
        s.setChecked(ligada);
        s.setContentDescription(nome);
        s.setOnCheckedChangeListener((v, sim) -> aoTrocar.accept(sim));
        l.addView(s);
        l.setOnClickListener(v -> s.toggle());
        return l;
    }

    private void trocarSilencio(boolean sim) {
        if (sim && !Silencio.pode(this)) {
            querSilencio = true;
            avisar("Procure RetroCell na lista e permita");
            abrir(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
            return;
        }
        config.silenciar(sim);
        desenhar();
    }

    private void explicarExcecoes() {
        List<String> pacotes = appsInstalados();
        pacotes.add(getSystemService(TelecomManager.class).getDefaultDialerPackage());
        pacotes.add(Telephony.Sms.getDefaultSmsPackage(this));
        Set<String> nomes = new LinkedHashSet<>();
        for (String p : pacotes) {
            CharSequence nome = p == null ? null : Regras.nome(this, p);
            if (nome != null) nomes.add(nome.toString());
        }
        new AlertDialog.Builder(this)
                .setTitle("Quem pode notificar")
                .setMessage("Só o celular pode dar essa permissão. Faça uma vez:\n\n"
                        + "1. Toque em Abrir. Nas exceções do Não perturbe, procure \"Notificações de apps\" ou \"Apps\".\n"
                        + "2. Adicione: " + String.join(", ", nomes) + ".\n"
                        + "3. Volte aqui e toque em \"Já adicionei\".\n\n"
                        + "Depois disso, só eles notificam. Se faltar algum, os avisos dele ficam escondidos até o fim do período.")
                .setPositiveButton("Abrir", (d, w) -> abrir(Silencio.excecoes()))
                .setNegativeButton("Já adicionei", (d, w) -> {
                    config.excecoesFeitas(true);
                    desenhar();
                })
                .setNeutralButton("Agora não", (d, w) -> {
                    config.excecoesFeitas(false);
                    desenhar();
                })
                .show();
    }

    private boolean bateriaLiberada() {
        return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
    }

    private void pedirBateria() {
        config.marcarPedidoDeBateria();
        abrir(pedidoDeBateria());
    }

    private Intent pedidoDeBateria() {
        return new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.fromParts("package", getPackageName(), null));
    }

    private void comecarAgora() {
        int[] minutos = {30, 60, 120, 240};
        new AlertDialog.Builder(this)
                .setTitle("Começar agora por")
                .setItems(new CharSequence[]{"30 minutos", "1 hora", "2 horas", "4 horas"}, (d, i) -> {
                    minutosAgora = minutos[i];
                    pedirPermissoes();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private View situacao(boolean vigia) {
        ZonedDateTime p = config.proximoInicio();
        String quando = p == null ? "em breve" : Agenda.DIAS[Agenda.indice(p.toLocalDate())] + ", "
                + String.format(Locale.ROOT, "%02d:%02d", p.getHour(), p.getMinute());
        TextView t = texto(vigia ? "Habilitado. Começa " + quando + "."
                : "Uma permissão foi desligada e o RetroCell não funciona sem ela. Toque aqui para ligar de novo.",
                16, media, BRANCO);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.setBackground(toque(vigia ? AZUL : 0xFFA63A2E, 14));
        if (!vigia) clicavel(t, v -> explicarPermissao());
        return t;
    }

    private static String resumoDias(int dias) {
        int n = Integer.bitCount(dias);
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

    private View horario(String rotulo, int valor, IntConsumer gravar) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(12), dp(14), dp(14));
        l.setBackground(caixa(BRANCO, 14));
        l.addView(texto(rotulo, 15, normal, SUAVE));
        TextView h = texto(Agenda.hora(valor), 34, negrito, TINTA);
        h.setContentDescription(rotulo + " às " + Agenda.hora(valor) + ". Toque para escolher a hora.");
        clicavel(h, v -> new TimePickerDialog(this,
                (d, hora, min) -> gravar.accept(hora * 60 + min), valor / 60, valor % 60, true).show());
        l.addView(h);
        LinearLayout botoes = new LinearLayout(this);
        botoes.addView(passo("−", rotulo + ": 30 minutos antes", v -> gravar.accept((valor + 1410) % 1440)), metade(0));
        botoes.addView(passo("+", rotulo + ": 30 minutos depois", v -> gravar.accept((valor + 30) % 1440)), metade(8));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(CHEIO, JUSTO);
        p.topMargin = dp(8);
        l.addView(botoes, p);
        return l;
    }

    /** Mudança com o RetroCell habilitado pode fazer o período começar agora mesmo. */
    private void mudou() {
        if (VigiaService.permissoesOk(this) && config.ativoAte() > 0) {
            VigiaService.sincronizar(this);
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

    private View dias(int marcados, IntConsumer gravar) {
        LinearLayout l = new LinearLayout(this);
        for (int i = 0; i < 7; i++) {
            int dia = i;
            boolean sim = Agenda.diaMarcado(marcados, i);
            TextView t = texto(Agenda.DIAS[i].substring(0, 1).toUpperCase(Locale.ROOT), 16, negrito, sim ? BRANCO : SUAVE);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(48));
            t.setContentDescription(Agenda.DIAS[i] + (sim ? ", marcado" : ", desmarcado"));
            t.setBackground(toque(sim ? AZUL : BRANCO, 12));
            clicavel(t, v -> {
                int novo = marcados ^ (1 << dia);
                if (novo == 0) {
                    avisar("Deixe pelo menos um dia marcado");
                    return;
                }
                gravar.accept(novo);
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
            TextView mais = texto("+", 30, media, AZUL);
            mais.setGravity(Gravity.CENTER);
            l.addView(mais);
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
        ZonedDateTime fim = Agenda.fimAtual(ZonedDateTime.now(), config.programas());
        String texto = (fim != null
                ? "O celular antigo começa agora e vai até " + Agenda.hora(fim.getHour() * 60 + fim.getMinute()) + "."
                : "Nos dias e horários marcados, só vai funcionar o que está liberado.")
                + "\n\nNesse período não dá para mudar a configuração."
                + "\n\nEm uma emergência, passe o dedo 10 vezes na parte de baixo da tela para sair.";
        new AlertDialog.Builder(this)
                .setTitle("Habilitar o RetroCell?")
                .setMessage(texto)
                .setPositiveButton("Habilitar", (d, w) -> {
                    minutosAgora = 0;
                    pedirPermissoes();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void pedirPermissoes() {
        List<String> faltam = new ArrayList<>();
        for (String p : new String[]{Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS,
                Manifest.permission.READ_CONTACTS}) {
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
        if (config.silenciar() && !Silencio.pode(this) && !config.pediuSilencio()) {
            config.marcarPedidoDeSilencio();
            explicarSilencio();
            return;
        }
        if (!bateriaLiberada() && !config.pediuBateria()) {
            config.marcarPedidoDeBateria();
            try {
                startActivityForResult(pedidoDeBateria(), PEDIDO_BATERIA);
                return;
            } catch (ActivityNotFoundException ignorado) {
                // sem essa tela no aparelho, segue sem a exceção
            }
        }
        guardarModo();
        mudou();
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent dados) {
        super.onActivityResult(codigo, resultado, dados);
        // qualquer que seja a resposta; o onResume, logo depois, abre o aparelho se já for a hora
        if (codigo == PEDIDO_BATERIA) guardarModo();
        if (codigo == PEDIDO_SILENCIO) ligarVigia();
    }

    private void explicarSilencio() {
        new AlertDialog.Builder(this)
                .setTitle("Notificar só os liberados")
                .setMessage("Durante o modo retrô, o RetroCell pode esconder as notificações dos outros aplicativos. "
                        + "Ligações e alarmes sempre passam.\n\n"
                        + "Na próxima tela, procure RetroCell, permita e volte. É opcional.")
                .setCancelable(false)
                .setPositiveButton("Permitir", (d, w) -> {
                    try {
                        startActivityForResult(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), PEDIDO_SILENCIO);
                    } catch (ActivityNotFoundException e) {
                        ligarVigia();
                    }
                })
                .setNegativeButton("Pular", (d, w) -> ligarVigia())
                .show();
    }

    private void guardarModo() {
        if (minutosAgora > 0) config.comecarAgora(minutosAgora);
        else config.habilitado(true);
        minutosAgora = 0;
        VigiaService.sincronizar(this);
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
