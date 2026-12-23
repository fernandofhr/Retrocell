package br.com.retrocell;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;
import android.text.format.DateFormat;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** O celular antigo. */
public final class RetroActivity extends Activity implements Aparelho.Comandos {
    /** O VigiaService consulta para saber se o aparelho já está na tela. */
    static boolean visivel;
    @SuppressLint("StaticFieldLeak") // limpa no onDestroy
    private static RetroActivity aberta;

    private enum Tela { INICIO, MENU, LIGAR, CONTATOS, SMS_MENU, SMS_PARA, SMS_ESCREVER, CALCULADORA, COBRA, SAIR }

    private static final Set<String> EMERGENCIA =
            new HashSet<>(Arrays.asList("190", "191", "192", "193", "199", "112", "911"));

    private final Calculadora calculadora = new Calculadora();
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private static final Saida saida = new Saida();
    private static long ultimaPassada;
    private final Cobrinha jogo = new Cobrinha(new Random());
    private final Escrita digitacao = new Escrita();

    private Config config;
    private RaizView raiz;
    private VisorView visor;
    private Aparelho aparelho;

    private Tela tela = Tela.INICIO;
    private Tela depoisDoContato = Tela.LIGAR;
    private int selecionado, ultimoDoMenu;
    private String numero = "", nomeDestino = "", status = "";
    private boolean contatosPeloMenu;
    private int partesPendentes;
    private List<String> apps = new ArrayList<>();
    private List<VisorView.Item> menu = new ArrayList<>();
    private List<Mensagens.Contato> contatos = Collections.emptyList();
    private boolean carregando;
    private int pedido;

    private final Runnable aCadaSegundo = new Runnable() {
        @Override
        public void run() {
            if (config.ativoAte() == 0) {
                sair(config.suspenso() ? null : "O RetroCell terminou. Seu celular voltou ao normal.");
                return;
            }
            mostrar();
            relogio.postDelayed(this, 1000);
        }
    };

    private final Runnable passoDoJogo = new Runnable() {
        @Override
        public void run() {
            if (tela != Tela.COBRA || !jogo.rodando) return;
            jogo.passo();
            if (jogo.pontos > config.recorde()) config.recorde(jogo.pontos);
            mostrar();
            relogio.postDelayed(this, jogo.intervalo());
        }
    };

    private final BroadcastReceiver envio = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (getResultCode() != RESULT_OK) {
                partesPendentes = 0;
                status = "Não foi enviada. Verifique o sinal e o crédito.";
            } else if (partesPendentes > 0 && --partesPendentes == 0) {
                status = "Mensagem enviada!";
            }
            mostrar();
        }
    };

    // ---------- montagem ----------

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        config = new Config(this);
        aberta = this;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        IntentFilter f = new IntentFilter(Mensagens.ACAO_ENVIADO);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(envio, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(envio, f);

        View fundo = new View(this);
        fundo.setBackgroundColor(Aparelho.FUNDO);
        setContentView(fundo);
        raiz = new RaizView(this, this::passadaDeDedo);
        Escudo.registrar(raiz);
        // monta quando o tamanho real da tela é conhecido
        raiz.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            if (r - l != or - ol || bt - t != ob - ot) raiz.post(this::montar);
        });
    }

    private void montar() {
        raiz.removeAllViews();
        int topo = Aparelho.alturaDaBarra(this);
        float largura = raiz.getWidth(), altura = raiz.getHeight() - topo;
        if (largura <= 0 || altura <= 0) return;
        aparelho = new Aparelho(this, raiz, topo, this);
        visor = aparelho.visor;
        carregarMenu();
        ir(tela);
    }

    /** Ao desbloquear o celular, o que aparece é o relógio. Um SMS pela metade continua aberto. */
    static void mostrarRelogio() {
        if (aberta != null && aberta.visor != null && aberta.tela != Tela.SMS_ESCREVER) aberta.ir(Tela.INICIO);
    }

    // ---------- vida da tela ----------

    @Override
    protected void onResume() {
        super.onResume();
        visivel = true;
        Escudo.chegou();
        // sem a camada fixa, o aparelho fica na própria janela da atividade
        if (!Escudo.mostrar(this) && raiz.getParent() == null) setContentView(raiz);
        esconderBarras();
        if (visor != null) carregarMenu();
        relogio.removeCallbacks(aCadaSegundo);
        aCadaSegundo.run();
    }

    @Override
    public void startActivity(Intent i) {
        Escudo.liberar();
        super.startActivity(i);
    }

    private void pedir(String[] permissoes, int codigo) {
        Escudo.liberar();
        requestPermissions(permissoes, codigo);
    }

    @Override
    protected void onPause() {
        visivel = false;
        relogio.removeCallbacksAndMessages(null);
        jogo.rodando = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(envio);
        Escudo.esquecer(raiz);
        if (aberta == this) aberta = null;
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) esconderBarras();
    }

    @SuppressWarnings("deprecation")
    private void esconderBarras() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getDecorView().getWindowInsetsController();
            if (c == null) return;
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsets.Type.systemBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        voltar();
    }

    private void sair(String mensagem) {
        relogio.removeCallbacksAndMessages(null);
        Escudo.esconder();
        if (mensagem != null) Toast.makeText(getApplicationContext(), mensagem, Toast.LENGTH_LONG).show();
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finishAndRemoveTask();
    }

    // ---------- saída de emergência ----------

    /**
     * Conta uma passada.
     * Devolve true quando foi a última e o celular deve ser liberado.
     */
    static boolean contarPassada(Context c) {
        long agora = SystemClock.elapsedRealtime();
        if (agora - ultimaPassada < 150) return false;
        ultimaPassada = agora;
        if (!saida.passada(agora)) return false;
        new Config(c).saidaDeEmergencia();
        Escudo.esconder();
        Toast.makeText(c.getApplicationContext(), "Saída de emergência. O RetroCell volta no próximo horário.",
                Toast.LENGTH_LONG).show();
        return true;
    }

    private void passadaDeDedo() {
        if (contarPassada(this)) {
            sair(null);
            return;
        }
        esconderBarras();
        if (saida.contagem(SystemClock.elapsedRealtime()) > 0) jogo.rodando = false;
        mostrar();
    }

    // ---------- navegação ----------

    private void carregarMenu() {
        apps = new ArrayList<>();
        menu = new ArrayList<>();
        menu.add(new VisorView.Item("Ligação", "", Icones.FONE, null));
        menu.add(new VisorView.Item("Contatos", "", Icones.CONTATOS, null));
        menu.add(new VisorView.Item("SMS", "", Icones.CARTA, null));
        menu.add(new VisorView.Item("Câmera", "", Icones.CAMERA, null));
        menu.add(new VisorView.Item("Galeria", "", Icones.GALERIA, null));
        menu.add(new VisorView.Item("Calculadora", "", Icones.CALCULADORA, null));
        menu.add(new VisorView.Item("Cobrinha", "", Icones.COBRA, null));
        for (String pacote : config.apps()) {
            CharSequence nome = Regras.nome(this, pacote);
            if (nome == null) continue; // foi desinstalado
            try {
                Drawable d = getPackageManager().getApplicationIcon(pacote).mutate();
                menu.add(new VisorView.Item(nome.toString(), "", null, d));
                apps.add(pacote);
            } catch (PackageManager.NameNotFoundException ignorado) {
                // desinstalado entre uma consulta e outra
            }
        }
        menu.add(new VisorView.Item("Sair", "", Icones.CADEADO, null));
    }

    private void ir(Tela nova) {
        if (tela == Tela.COBRA) jogo.rodando = false;
        if (nova != tela) {
            if (tela == Tela.MENU) ultimoDoMenu = selecionado;
            selecionado = nova == Tela.MENU && tela != Tela.INICIO ? ultimoDoMenu : 0;
            status = "";
            pedido++;
            carregando = false;
        }
        tela = nova;
        mostrar();
    }

    @Override
    public void voltar() {
        switch (tela) {
            case SMS_PARA: ir(Tela.SMS_MENU); break;
            case SMS_ESCREVER: ir(Tela.SMS_PARA); break;
            case CONTATOS: ir(contatosPeloMenu ? Tela.MENU : depoisDoContato); break;
            case INICIO:
            case MENU: ir(Tela.INICIO); break;
            default: ir(Tela.MENU); break;
        }
    }

    @Override
    public void ok() {
        switch (tela) {
            case INICIO: ir(Tela.MENU); break;
            case MENU: abrirDoMenu(); break;
            case LIGAR: ligar(numero); break;
            case CONTATOS: escolherContato(); break;
            case SMS_MENU:
                if (selecionado == 0) novaMensagem();
                else abrirRecebidas();
                break;
            case SMS_PARA:
                if (!numero.isEmpty()) {
                    nomeDestino = numero;
                    ir(Tela.SMS_ESCREVER);
                }
                break;
            case SMS_ESCREVER: enviarSms(); break;
            case CALCULADORA:
                calculadora.igual();
                mostrar();
                break;
            case COBRA:
                jogo.alternar();
                iniciarJogo();
                break;
            default: ir(Tela.INICIO); break;
        }
    }

    private void abrirDoMenu() {
        int i = selecionado;
        if (i == 0) {
            numero = "";
            ir(Tela.LIGAR);
        } else if (i == 1) {
            abrirContatos(true);
        } else if (i == 2) {
            ir(Tela.SMS_MENU);
        } else if (i == 3) {
            abrirAplicativo(Regras.camera(this));
        } else if (i == 4) {
            abrirAplicativo(Regras.galeria(this));
        } else if (i == 5) {
            ir(Tela.CALCULADORA);
        } else if (i == 6) {
            if (jogo.fim) jogo.reiniciar();
            ir(Tela.COBRA);
        } else if (i - 7 < apps.size()) {
            abrirAplicativo(apps.get(i - 7));
        } else {
            ir(Tela.SAIR);
        }
    }

    private void abrirAplicativo(String pacote) {
        Intent abrir = pacote == null ? null : getPackageManager().getLaunchIntentForPackage(pacote);
        if (abrir != null) {
            startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            status = "Não encontrado";
            mostrar();
        }
    }

    @Override
    public void mover(int x, int y) {
        switch (tela) {
            case INICIO:
                if (y > 0) abrirContatos(true);
                else ir(Tela.MENU);
                return;
            case MENU: {
                int novo = selecionado + x + y * 3;
                if (novo >= 0 && novo < menu.size()) selecionado = novo;
                break;
            }
            case CONTATOS:
                rolar(y, contatos.size());
                break;
            case SMS_MENU:
                rolar(y, 2);
                break;
            case LIGAR:
            case SMS_PARA:
                if (y > 0) {
                    abrirContatos(false);
                    return;
                }
                if (x == 0 || tela != Tela.LIGAR) return;
                config.vivaVoz(!config.vivaVoz());
                break;
            case CALCULADORA:
                calculadora.operacao(y < 0 ? '+' : y > 0 ? '-' : x > 0 ? 'x' : '/');
                break;
            case COBRA:
                boolean parado = !jogo.rodando;
                jogo.virar(x, y);
                if (parado) iniciarJogo();
                break;
            default:
                return;
        }
        mostrar();
    }

    private void rolar(int y, int total) {
        if (total > 0) selecionado = Math.max(0, Math.min(total - 1, selecionado + y));
    }

    private void iniciarJogo() {
        relogio.removeCallbacks(passoDoJogo);
        if (jogo.rodando) relogio.postDelayed(passoDoJogo, jogo.intervalo());
        mostrar();
    }

    @Override
    public void tecla(char k) {
        if (config.somDasTeclas()) SomDasTeclas.tocar(k);
        int d = k >= '0' && k <= '9' ? k - '0' : -1;
        switch (tela) {
            case INICIO:
            case MENU:
                if (d < 0) return;
                numero = String.valueOf(k);
                ir(Tela.LIGAR);
                return;
            case LIGAR:
            case SMS_PARA:
                if (numero.length() < 20) numero += k;
                break;
            case SMS_ESCREVER:
                status = "";
                digitacao.letra(k);
                break;
            case CALCULADORA:
                if (d >= 0) calculadora.digito(d);
                else if (k == '*') calculadora.virgula();
                else calculadora.porcento();
                break;
            case CONTATOS:
                if (d >= 2) pularParaLetra(d);
                break;
            case COBRA:
                if (k == '2') mover(0, -1);
                if (k == '8') mover(0, 1);
                if (k == '4') mover(-1, 0);
                if (k == '6') mover(1, 0);
                return;
            default:
                return;
        }
        mostrar();
    }

    @Override
    public boolean seguraZero() {
        if (tela != Tela.LIGAR && tela != Tela.SMS_PARA) return false;
        if (numero.isEmpty()) numero = "+";
        mostrar();
        return true;
    }

    @Override
    public void trocarCaixa() {
        digitacao.maiuscula = !digitacao.maiuscula;
        mostrar();
    }

    @Override
    public void apagar() {
        if (tela == Tela.LIGAR || tela == Tela.SMS_PARA) {
            if (!numero.isEmpty()) numero = numero.substring(0, numero.length() - 1);
        } else if (tela == Tela.SMS_ESCREVER) {
            status = "";
            digitacao.apagar();
        } else if (tela == Tela.CALCULADORA) {
            calculadora.apagar();
        }
        mostrar();
    }

    @Override
    public void item(int indice) {
        selecionado = indice;
        ok();
    }

    @Override
    public void toqueEsquerda() {
        ok();
    }

    @Override
    public void toqueDireita() {
        if (tela == Tela.INICIO) verde();
        else voltar();
    }

    @Override
    public void toqueCorpo() {
        if (tela == Tela.INICIO || tela == Tela.COBRA) ok();
    }

    @Override
    public void arrastar(int x, int y) {
        if (tela == Tela.COBRA) mover(x, y);
        else if (tela == Tela.CONTATOS) mover(0, -y);
    }

    private VisorView.Acao conta(String nome, char op) {
        return new VisorView.Acao(nome, () -> {
            if (op == ',') calculadora.virgula();
            else if (op == '%') calculadora.porcento();
            else calculadora.operacao(op);
            mostrar();
        });
    }

    @Override
    public void vermelho() {
        ir(Tela.INICIO);
    }

    @Override
    public void verde() {
        if (emChamada()) abrirTelefone();
        else if (tela == Tela.LIGAR) ligar(numero);
        else if (tela == Tela.CONTATOS && selecionado < contatos.size()) ligar(contatos.get(selecionado).numero);
        else {
            numero = "";
            ir(Tela.LIGAR);
        }
    }

    // ---------- ligação e contatos ----------

    private void ligar(String destino) {
        if (destino.isEmpty()) return;
        numero = destino;
        Uri tel = Uri.fromParts("tel", destino, null);
        // o Android não deixa discar emergência direto: abre o telefone com o número pronto
        boolean direto = !emergencia(destino);
        if (direto && !Mensagens.pode(this, Manifest.permission.CALL_PHONE)) {
            pedir(new String[]{Manifest.permission.CALL_PHONE}, 1);
            return;
        }
        try {
            startActivity(new Intent(direto ? Intent.ACTION_CALL : Intent.ACTION_DIAL, tel)
                    .putExtra(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, config.vivaVoz())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            status = "Este aparelho não faz ligações";
            mostrar();
        }
    }

    private boolean emChamada() {
        return getSystemService(AudioManager.class).getMode() == AudioManager.MODE_IN_CALL;
    }

    /** O telefone do celular mostra a chamada em andamento. */
    private void abrirTelefone() {
        abrirAplicativo(getSystemService(TelecomManager.class).getDefaultDialerPackage());
    }

    private boolean emergencia(String n) {
        if (EMERGENCIA.contains(n)) return true;
        TelephonyManager t = getSystemService(TelephonyManager.class);
        try {
            return t != null && t.isEmergencyNumber(n);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void abrirContatos(boolean peloMenu) {
        contatosPeloMenu = peloMenu;
        if (!Mensagens.pode(this, Manifest.permission.READ_CONTACTS)) {
            pedir(new String[]{Manifest.permission.READ_CONTACTS}, 2);
            return;
        }
        depoisDoContato = tela == Tela.SMS_PARA ? Tela.SMS_PARA : Tela.LIGAR;
        ir(Tela.CONTATOS);
        contatos = Collections.emptyList();
        carregando = true;
        int meu = ++pedido;
        new Thread(() -> {
            List<Mensagens.Contato> lista = Mensagens.contatos(getApplicationContext());
            runOnUiThread(() -> {
                if (meu != pedido) return;
                contatos = lista;
                carregando = false;
                mostrar();
            });
        }).start();
        mostrar();
    }

    private void escolherContato() {
        if (selecionado >= contatos.size()) return;
        Mensagens.Contato c = contatos.get(selecionado);
        numero = c.numero;
        if (depoisDoContato == Tela.SMS_PARA) {
            nomeDestino = c.nome;
            ir(Tela.SMS_ESCREVER);
        } else {
            ligar(c.numero);
        }
    }

    private void pularParaLetra(int digito) {
        for (int n = 1; n <= contatos.size(); n++) {
            int i = (selecionado + n) % contatos.size();
            String nome = contatos.get(i).nome;
            if (!nome.isEmpty() && Escrita.letraNaTecla(nome.charAt(0), digito)) {
                boolean mesmaLetra = Character.toLowerCase(nome.charAt(0))
                        == Character.toLowerCase(contatos.get(selecionado).nome.charAt(0));
                if (mesmaLetra) continue;
                selecionado = i;
                return;
            }
        }
    }

    // ---------- SMS ----------

    /** As mensagens recebidas abrem no aplicativo de SMS do celular, que fica sempre liberado. */
    private void abrirRecebidas() {
        String pacote = Telephony.Sms.getDefaultSmsPackage(this);
        Intent abrir = pacote == null ? null : getPackageManager().getLaunchIntentForPackage(pacote);
        if (abrir != null) startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        else Toast.makeText(this, "Nenhum aplicativo de SMS encontrado", Toast.LENGTH_SHORT).show();
    }

    /** Sem permissão para enviar direto, o texto segue pronto para o aplicativo de SMS do celular. */
    private void enviarPeloAplicativo() {
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", numero, null))
                .putExtra("sms_body", digitacao.texto.toString().trim())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            digitacao.limpar();
        } catch (ActivityNotFoundException e) {
            status = "Nenhum aplicativo de SMS encontrado";
        }
    }

    private void novaMensagem() {
        numero = "";
        nomeDestino = "";
        digitacao.limpar();
        ir(Tela.SMS_PARA);
    }

    private void enviarSms() {
        String texto = digitacao.texto.toString().trim();
        if (texto.isEmpty() || partesPendentes > 0) return;
        if (!Mensagens.pode(this, Manifest.permission.SEND_SMS)) {
            pedir(new String[]{Manifest.permission.SEND_SMS}, 4);
            return;
        }
        try {
            partesPendentes = Mensagens.enviar(this, numero, texto);
            digitacao.limpar();
            status = "Enviando...";
        } catch (RuntimeException e) {
            partesPendentes = 0;
            status = "Não foi possível enviar para este número";
        }
        mostrar();
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] permissoes, int[] respostas) {
        super.onRequestPermissionsResult(codigo, permissoes, respostas);
        if (respostas.length == 0) return;
        boolean sim = respostas[0] == PackageManager.PERMISSION_GRANTED;
        if (codigo == 4) {
            if (sim) enviarSms();
            else enviarPeloAplicativo();
        } else if (!sim) {
            status = "Sem permissão para esta função";
        } else if (codigo == 1) {
            ligar(numero);
        } else if (codigo == 2) {
            abrirContatos(contatosPeloMenu);
        }
        mostrar();
    }

    // ---------- desenho ----------

    private void mostrar() {
        if (visor == null) return;
        visor.limpar();
        visor.selecionado = selecionado;
        visor.hora = DateFormat.getTimeFormat(this).format(new Date());
        int faltam = saida.contagem(SystemClock.elapsedRealtime());
        aparelho.escrever(tela == Tela.SMS_ESCREVER, digitacao.maiuscula);
        if (faltam > 0) {
            visor.titulo = "Saindo do RetroCell em";
            visor.corpoCentralizado = true;
            visor.grande = String.valueOf(faltam);
            visor.corpo = faltam == 1 ? "Passe o dedo só mais 1 vez" : "Passe o dedo mais " + faltam + " vezes";
            visor.invalidate();
            return;
        }
        visor.dicaDir = "Voltar";
        switch (tela) {
            case INICIO:
                visor.corpoCentralizado = true;
                visor.grande = visor.hora;
                visor.tamanhoGrande = visor.hora.length() > 5 ? 56 : 88;
                visor.corpo = new SimpleDateFormat("EEEE, d 'de' MMMM", new Locale("pt", "BR")).format(new Date());
                visor.hora = "";
                visor.dicaEsq = "OK Menu";
                visor.dicaDir = emChamada() ? "Ver chamada" : "";
                break;
            case MENU:
                visor.titulo = status.isEmpty() ? "Menu" : status;
                visor.itens = menu;
                visor.emGrade = true;
                visor.dicaEsq = "OK Abrir";
                break;
            case LIGAR:
                visor.titulo = "Ligação";
                visor.corpoCentralizado = true;
                visor.grande = numero.isEmpty() ? "_" : numero;
                visor.corpo = !status.isEmpty() ? status : numero.isEmpty() ? "Digite o número" : "";
                visor.acoes.add(new VisorView.Acao("Contatos", () -> mover(0, 1)));
                visor.acoes.add(new VisorView.Acao(config.vivaVoz() ? "Viva-voz: sim" : "Viva-voz: não", () -> mover(1, 0)));
                visor.dicaEsq = "OK Ligar";
                break;
            case CONTATOS:
                visor.titulo = "Contatos";
                if (contatos.isEmpty()) {
                    centro(carregando ? "Carregando..." : "Nenhum contato");
                } else {
                    visor.itens = new ArrayList<>();
                    for (Mensagens.Contato c : contatos) visor.itens.add(new VisorView.Item(c.nome, c.numero, null, null));
                    visor.dicaEsq = depoisDoContato == Tela.SMS_PARA ? "OK Escolher" : "OK Ligar";
                }
                break;
            case SMS_MENU:
                visor.titulo = "SMS";
                visor.itens = new ArrayList<>();
                visor.itens.add(new VisorView.Item("Escrever mensagem", "", Icones.CARTA, null));
                visor.itens.add(new VisorView.Item("Ver recebidas", "", Icones.CARTA, null));
                visor.dicaEsq = "OK Abrir";
                break;
            case SMS_PARA:
                visor.titulo = "SMS";
                visor.corpoCentralizado = true;
                visor.grande = numero.isEmpty() ? "_" : numero;
                visor.corpo = "Para quem?";
                visor.acoes.add(new VisorView.Acao("Contatos", () -> mover(0, 1)));
                visor.dicaEsq = "OK Continuar";
                break;
            case SMS_ESCREVER:
                visor.titulo = "SMS";
                visor.cabecalho = "Para: " + nomeDestino;
                visor.contador = String.valueOf(digitacao.texto.length());
                visor.corpo = digitacao.texto + "_";
                visor.rodape = status;
                visor.dicaDir = "";
                break;
            case CALCULADORA:
                visor.titulo = "Calculadora";
                visor.corpoCentralizado = true;
                visor.grande = calculadora.visor();
                visor.tamanhoGrande = visor.grande.length() > 11 ? 28 : 42;
                visor.corpo = calculadora.conta();
                visor.acoes.add(conta("+", '+'));
                visor.acoes.add(conta("−", '-'));
                visor.acoes.add(conta("×", 'x'));
                visor.acoes.add(conta("÷", '/'));
                visor.acoes.add(conta(",", ','));
                visor.acoes.add(conta("%", '%'));
                visor.dicaEsq = "OK =";
                break;
            case COBRA:
                visor.titulo = "Pontos " + jogo.pontos + "   Recorde " + config.recorde();
                visor.jogo = jogo;
                visor.dicaEsq = jogo.fim ? "Fim! OK Jogar" : jogo.rodando ? "OK Pausar" : "OK Jogar";
                break;
            case SAIR:
                visor.titulo = "Sair";
                visor.tamanhoGrande = visor.hora.length() > 5 ? 44 : 60;
                visor.corpoCentralizado = true;
                visor.grande = visor.hora;
                visor.hora = "";
                visor.corpo = "Seu celular volta ao normal às " + config.horaDoFim() + ".";
                visor.rodape = "Emergência? Passe o dedo 10 vezes na parte de baixo da tela.";
                break;
        }
        visor.invalidate();
    }

    private void centro(String t) {
        visor.corpoCentralizado = true;
        visor.corpo = t;
    }
}
