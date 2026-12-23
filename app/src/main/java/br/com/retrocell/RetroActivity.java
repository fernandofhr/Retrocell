package br.com.retrocell;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Telephony;
import android.telephony.TelephonyManager;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** O celular antigo. */
public final class RetroActivity extends Activity implements Aparelho.Comandos {
    /** O VigiaService consulta para saber se o aparelho já está na tela. */
    static boolean visivel;

    private enum Tela { INICIO, LIGAR, CONTATOS, SMS_MENU, SMS_PARA, SMS_ESCREVER, CAMERA, COBRA, SAIR }

    private static final Set<String> EMERGENCIA =
            new HashSet<>(Arrays.asList("190", "191", "192", "193", "199", "112", "911"));

    private final Handler relogio = new Handler(Looper.getMainLooper());
    /** Compartilhada com a Cortina: a contagem continua mesmo se o gesto tirar o aparelho da frente. */
    private static final Saida saida = new Saida();
    private static long ultimaPassada;
    private final Cobrinha jogo = new Cobrinha(new Random());
    private final TecladoAntigo digitacao = new TecladoAntigo(480);

    private Config config;
    private float u;
    private FrameLayout raiz, moldura;
    /** Saída legítima: um aplicativo liberado, uma ligação ou um pedido de permissão. */
    private boolean saidaPermitida;
    private VisorView visor;
    private View faixa;
    private CameraAntiga camera;

    private Tela tela = Tela.INICIO;
    private Tela depoisDoContato = Tela.LIGAR;
    private int selecionado;
    private String numero = "", nomeDestino = "", status = "", avisoCamera = "";
    private String destinoDaLigacao = "";
    private boolean pediuTela;
    private int partesPendentes;
    private List<String> apps = new ArrayList<>();
    private List<VisorView.Item> menu = new ArrayList<>();
    private List<Mensagens.Contato> contatos = Collections.emptyList();
    private boolean carregando;
    private int pedido;

    private float toqueX, toqueY;
    private boolean toqueNaFaixa;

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
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

        IntentFilter f = new IntentFilter(Mensagens.ACAO_ENVIADO);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(envio, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(envio, f);

        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Aparelho.FUNDO);
        setContentView(raiz);
        // monta quando o tamanho real da tela é conhecido
        raiz.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            if (r - l != or - ol || bt - t != ob - ot) raiz.post(this::montar);
        });
    }

    private void montar() {
        fecharCamera();
        raiz.removeAllViews();
        WindowInsets margens = raiz.getRootWindowInsets();
        int topo = margens != null && margens.getDisplayCutout() != null
                ? margens.getDisplayCutout().getSafeInsetTop() : 0;
        float largura = raiz.getWidth(), altura = raiz.getHeight() - topo;
        if (largura <= 0 || altura <= 0) return;
        Aparelho a = new Aparelho(this, raiz, topo, this);
        u = a.u;
        moldura = a.moldura;
        visor = a.visor;
        faixa = a.faixa;
        carregarMenu();
        ir(tela);
    }

    // ---------- vida da tela ----------

    @Override
    protected void onResume() {
        super.onResume();
        visivel = true;
        saidaPermitida = false;
        Cortina.aparelhoNaFrente();
        esconderBarras();
        if (visor != null) {
            carregarMenu();
            // sem permissão, só pede de novo quando a pessoa apertar OK
            if (tela == Tela.CAMERA && Mensagens.pode(this, Manifest.permission.CAMERA)) abrirCamera();
        }
        relogio.removeCallbacks(aCadaSegundo);
        aCadaSegundo.run();
    }

    /** Gesto de início ou de recentes: o aparelho não sai da frente. */
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (saidaPermitida || config.ativoAte() == 0) return;
        // sem foco, a cortina de notificações está aberta: pode ser um aplicativo liberado,
        // e o VigiaService decide. Com uma chamada chegando, a tela é do telefone.
        int audio = getSystemService(AudioManager.class).getMode();
        if (!hasWindowFocus() || audio != AudioManager.MODE_NORMAL) return;
        visivel = false;
        fotografarTela();
        if (contarPassada(this, 900)) return;
        Cortina.fechar(this);
    }

    private void fotografarTela() {
        if (raiz == null || raiz.getWidth() == 0 || visor == null) return;
        try {
            Bitmap b = Bitmap.createBitmap(raiz.getWidth(), raiz.getHeight(), Bitmap.Config.RGB_565);
            raiz.draw(new Canvas(b));
            Cortina.imagem = b;
        } catch (OutOfMemoryError | RuntimeException ignorado) {
            // a cortina fica lisa, só com a cor do aparelho
        }
    }

    @Override
    public void startActivity(Intent i) {
        saidaPermitida = true;
        super.startActivity(i);
    }

    private void pedir(String[] permissoes, int codigo) {
        saidaPermitida = true;
        requestPermissions(permissoes, codigo);
    }

    @Override
    protected void onPause() {
        visivel = false;
        relogio.removeCallbacksAndMessages(null);
        jogo.rodando = false;
        fecharCamera();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(envio);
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
        Cortina.abrir();
        if (mensagem != null) Toast.makeText(getApplicationContext(), mensagem, Toast.LENGTH_LONG).show();
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finishAndRemoveTask();
    }

    // ---------- saída de emergência ----------

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                toqueX = e.getX();
                toqueY = e.getY();
                toqueNaFaixa = faixa != null && toqueY >= topoNaTela(faixa) - 10 * u;
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: // o sistema toma para si o gesto que começa na borda
                double andou = Math.hypot(e.getX() - toqueX, e.getY() - toqueY);
                if (toqueNaFaixa && andou > 32 * u) passadaDeDedo();
                toqueNaFaixa = false;
                break;
            default:
                break;
        }
        return super.dispatchTouchEvent(e);
    }

    private static int topoNaTela(View v) {
        int[] p = new int[2];
        v.getLocationInWindow(p);
        return p[1];
    }

    /**
     * Conta uma passada, venha ela do toque na faixa, do gesto de início ou da cortina.
     * O mesmo movimento pode chegar por dois caminhos, por isso o intervalo mínimo.
     * Devolve true quando foi a última e o celular deve ser liberado.
     */
    static boolean contarPassada(Context c, long intervaloMinimo) {
        long agora = SystemClock.elapsedRealtime();
        if (agora - ultimaPassada < intervaloMinimo) return false;
        ultimaPassada = agora;
        if (!saida.passada(agora)) return false;
        new Config(c).suspenderPeriodoAtual();
        Cortina.abrir();
        Toast.makeText(c.getApplicationContext(), "Saída de emergência. O RetroCell volta no próximo horário.",
                Toast.LENGTH_LONG).show();
        return true;
    }

    static int contagemDaSaida() {
        return saida.contagem(SystemClock.elapsedRealtime());
    }

    private void passadaDeDedo() {
        if (contarPassada(this, 150)) {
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
        menu.add(new VisorView.Item("SMS", "", Icones.CARTA, null));
        menu.add(new VisorView.Item("Câmera", "", Icones.CAMERA, null));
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
        if (tela == Tela.CAMERA) fecharCamera();
        if (nova != tela) {
            selecionado = 0;
            status = "";
            pedido++;
            carregando = false;
        }
        tela = nova;
        if (nova == Tela.CAMERA) abrirCamera();
        mostrar();
    }

    @Override
    public void voltar() {
        switch (tela) {
            case SMS_PARA: ir(Tela.SMS_MENU); break;
            case SMS_ESCREVER: ir(Tela.SMS_PARA); break;
            case CONTATOS: ir(depoisDoContato); break;
            default: ir(Tela.INICIO); break;
        }
    }

    @Override
    public void ok() {
        switch (tela) {
            case INICIO: abrirDoMenu(); break;
            case LIGAR: ligar(numero, numero); break;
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
            case CAMERA:
                if (camera == null) abrirCamera();
                else {
                    avisoCamera = "";
                    camera.fotografar();
                }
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
            ir(Tela.SMS_MENU);
        } else if (i == 2) {
            avisoCamera = "";
            ir(Tela.CAMERA);
        } else if (i == 3) {
            if (jogo.fim) jogo.reiniciar();
            ir(Tela.COBRA);
        } else if (i - 4 < apps.size()) {
            Intent abrir = getPackageManager().getLaunchIntentForPackage(apps.get(i - 4));
            if (abrir != null) startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            ir(Tela.SAIR);
        }
    }

    @Override
    public void mover(int x, int y) {
        switch (tela) {
            case INICIO: {
                int novo = selecionado + x + y * 2;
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
                if (y > 0) abrirContatos();
                return;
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
        int d = k >= '0' && k <= '9' ? k - '0' : -1;
        switch (tela) {
            case INICIO:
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
                if (d >= 0) digitacao.tecla(d, SystemClock.elapsedRealtime());
                else if (k == '#') digitacao.trocarCaixa();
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
    public void apagar() {
        if (tela == Tela.LIGAR || tela == Tela.SMS_PARA) {
            if (!numero.isEmpty()) numero = numero.substring(0, numero.length() - 1);
        } else if (tela == Tela.SMS_ESCREVER) {
            digitacao.apagar();
        }
        mostrar();
    }

    @Override
    public void item(int indice) {
        selecionado = indice;
        ok();
    }

    @Override
    public void vermelho() {
        ir(Tela.INICIO);
    }

    @Override
    public void verde() {
        if (ChamadaRetro.emCurso) ChamadaRetro.telaNormal(this);
        else if (tela == Tela.LIGAR) ligar(numero, numero);
        else if (tela == Tela.CONTATOS && selecionado < contatos.size()) ligar(contatos.get(selecionado).numero, contatos.get(selecionado).nome);
        else {
            numero = "";
            ir(Tela.LIGAR);
        }
    }

    // ---------- ligação e contatos ----------

    private void ligar(String destino, String nome) {
        if (destino.isEmpty()) return;
        numero = destino;
        destinoDaLigacao = nome;
        Uri tel = Uri.fromParts("tel", destino, null);
        // o Android não deixa discar emergência direto: abre o telefone com o número pronto
        boolean direto = !emergencia(destino);
        boolean faltaTela = !Mensagens.pode(this, Manifest.permission.READ_PHONE_STATE)
                || !Mensagens.pode(this, Manifest.permission.ANSWER_PHONE_CALLS);
        if (direto && (!Mensagens.pode(this, Manifest.permission.CALL_PHONE) || (faltaTela && !pediuTela))) {
            pediuTela = true; // a tela de chamada retrô é opcional: pede uma vez e liga assim mesmo
            pedir(new String[]{Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE,
                    Manifest.permission.ANSWER_PHONE_CALLS}, 1);
            return;
        }
        if (direto) ChamadaRetro.vaiLigar(this, nome);
        try {
            startActivity(new Intent(direto ? Intent.ACTION_CALL : Intent.ACTION_DIAL, tel)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            status = "Este aparelho não faz ligações";
            mostrar();
        }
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

    private void abrirContatos() {
        if (!Mensagens.pode(this, Manifest.permission.READ_CONTACTS)) {
            pedir(new String[]{Manifest.permission.READ_CONTACTS}, 2);
            return;
        }
        depoisDoContato = tela;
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
            ligar(c.numero, c.nome);
        }
    }

    private void pularParaLetra(int digito) {
        for (int n = 1; n <= contatos.size(); n++) {
            int i = (selecionado + n) % contatos.size();
            String nome = contatos.get(i).nome;
            if (!nome.isEmpty() && TecladoAntigo.letraNaTecla(nome.charAt(0), digito)) {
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

    // ---------- câmera ----------

    private void abrirCamera() {
        if (camera != null || visor == null) return;
        if (!Mensagens.pode(this, Manifest.permission.CAMERA)) {
            avisoCamera = "Sem permissão";
            pedir(new String[]{Manifest.permission.CAMERA}, 5);
            return;
        }
        camera = new CameraAntiga(this, aviso -> {
            avisoCamera = aviso;
            mostrar();
        });
        CameraAntiga nova = camera;
        moldura.post(() -> {
            if (camera != nova) return;
            RectF a = visor.area();
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams((int) a.width(), (int) a.height());
            p.leftMargin = (int) a.left;
            p.topMargin = (int) a.top;
            moldura.addView(nova, p);
        });
    }

    private void fecharCamera() {
        if (camera == null) return;
        CameraAntiga c = camera;
        camera = null;
        c.fechar();
        moldura.removeView(c);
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
            avisoCamera = "Sem permissão";
        } else if (codigo == 1) {
            ligar(numero, destinoDaLigacao);
        } else if (codigo == 2) {
            abrirContatos();
        } else if (codigo == 5 && tela == Tela.CAMERA) {
            avisoCamera = "";
            abrirCamera();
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
        if (camera != null) camera.setVisibility(faltam > 0 ? View.INVISIBLE : View.VISIBLE);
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
                visor.titulo = "Até " + Agenda.hora(config.fim());
                visor.itens = menu;
                visor.emGrade = true;
                visor.dicaEsq = "OK Abrir";
                visor.dicaDir = ChamadaRetro.emCurso ? "Verde: chamada" : "";
                break;
            case LIGAR:
                visor.titulo = "Ligação";
                visor.corpoCentralizado = true;
                visor.grande = numero.isEmpty() ? "_" : numero;
                visor.corpo = !status.isEmpty() ? status : numero.isEmpty() ? "Digite o número" : "";
                visor.rodape = "Seta para baixo: contatos";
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
                visor.rodape = "Seta para baixo: contatos";
                visor.dicaEsq = "OK Continuar";
                break;
            case SMS_ESCREVER:
                visor.titulo = digitacao.maiuscula ? "SMS  ABC" : "SMS  abc";
                visor.cabecalho = "Para: " + nomeDestino;
                visor.contador = String.valueOf(digitacao.texto.length());
                visor.corpo = digitacao.texto + "_";
                visor.rodape = status.isEmpty() ? "Tecla # troca maiúscula" : status;
                visor.dicaEsq = "OK Enviar";
                break;
            case CAMERA:
                visor.titulo = "Câmera";
                if (camera == null) centro("Aperte OK para liberar a câmera");
                visor.dicaEsq = avisoCamera.isEmpty() ? "OK Fotografar" : avisoCamera;
                break;
            case COBRA:
                visor.titulo = "Pontos " + jogo.pontos;
                visor.jogo = jogo;
                visor.dicaEsq = jogo.fim ? "Fim! OK Jogar" : jogo.rodando ? "OK Pausar" : "OK Jogar";
                break;
            case SAIR:
                visor.titulo = "Bloqueado";
                visor.corpoCentralizado = true;
                visor.iconeGrande = Icones.CADEADO;
                visor.grande = "Faltam " + Agenda.duracao(config.ativoAte() - System.currentTimeMillis());
                visor.corpo = "Seu celular volta ao normal às " + Agenda.hora(config.fim()) + ".";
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
