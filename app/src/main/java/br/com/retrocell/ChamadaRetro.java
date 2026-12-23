package br.com.retrocell;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.text.format.DateFormat;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.Date;
import java.util.Locale;

/**
 * Tela de chamada do celular antigo, por cima da tela original, só no horário do modo retrô.
 *
 * Cobre apenas ligações feitas pelo RetroCell ou recebidas e já atendidas. Nunca cobre o toque de uma
 * chamada chegando (quem mostra o nome e atende é o telefone) nem uma ligação de emergência.
 */
@SuppressLint("StaticFieldLeak") // guarda somente o contexto do aplicativo
final class ChamadaRetro {
    private static final Handler relogio = new Handler(Looper.getMainLooper());
    private static final long VALIDADE_DO_PEDIDO = 20_000;

    /** Há uma chamada em andamento, coberta ou não. */
    static boolean emCurso;

    private static Context app;
    private static Object escuta;
    private static boolean tocou, dispensada;
    private static String quem = "";
    private static long pedidaEm = -VALIDADE_DO_PEDIDO, inicio;
    private static FrameLayout tela;
    private static Aparelho aparelho;

    private ChamadaRetro() {}

    /** O RetroCell vai ligar para alguém. */
    static void vaiLigar(Context c, String nomeOuNumero) {
        escutar(c);
        quem = nomeOuNumero;
        pedidaEm = SystemClock.elapsedRealtime();
    }

    /** Acompanha o estado do telefone. Pode ser chamado várias vezes. */
    static void escutar(Context c) {
        app = c.getApplicationContext();
        if (escuta != null || !Mensagens.pode(app, Manifest.permission.READ_PHONE_STATE)) return;
        TelephonyManager t = app.getSystemService(TelephonyManager.class);
        if (t == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                EscutaNova e = new EscutaNova();
                t.registerTelephonyCallback(app.getMainExecutor(), e);
                escuta = e;
            } else {
                EscutaAntiga e = new EscutaAntiga();
                t.listen(e, PhoneStateListener.LISTEN_CALL_STATE);
                escuta = e;
            }
        } catch (RuntimeException ignorado) {
            // sem acompanhar as chamadas, fica a tela original
        }
    }

    private static final class EscutaNova extends TelephonyCallback implements TelephonyCallback.CallStateListener {
        @Override
        public void onCallStateChanged(int estado) {
            mudou(estado);
        }
    }

    @SuppressWarnings("deprecation")
    private static final class EscutaAntiga extends PhoneStateListener {
        @Override
        public void onCallStateChanged(int estado, String numero) {
            mudou(estado);
        }
    }

    private static void mudou(int estado) {
        if (estado == TelephonyManager.CALL_STATE_RINGING) {
            tocou = true;
            descobrir(); // inclui a segunda chamada: a pessoa precisa ver quem é
        } else if (estado == TelephonyManager.CALL_STATE_OFFHOOK) {
            boolean minha = SystemClock.elapsedRealtime() - pedidaEm < VALIDADE_DO_PEDIDO;
            if (!emCurso) {
                emCurso = true;
                dispensada = !minha && !tocou;
                inicio = SystemClock.elapsedRealtime();
                if (!minha) quem = "";
            }
            tocou = false;
            if (!dispensada) cobrir();
        } else if (emCurso || tocou) { // o aviso inicial de "sem chamada" não apaga o pedido recém-feito
            emCurso = tocou = dispensada = false;
            quem = "";
            pedidaEm = -VALIDADE_DO_PEDIDO;
            descobrir();
        }
    }

    private static void cobrir() {
        if (tela != null || !Settings.canDrawOverlays(app) || new Config(app).ativoAte() == 0) return;
        RaizView raiz = new RaizView(app, () -> {
            if (RetroActivity.contarPassada(app)) descobrir();
            else mostrar();
        });
        raiz.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) raiz.post(() -> {
                if (tela != raiz || raiz.getWidth() == 0) return;
                raiz.removeAllViews();
                aparelho = new Aparelho(app, raiz, Aparelho.alturaDaBarra(app), COMANDOS);
                mostrar();
            });
        });
        try {
            app.getSystemService(WindowManager.class).addView(raiz, Escudo.janela());
            tela = raiz;
            relogio.postDelayed(ChamadaRetro::aCadaSegundo, 1000);
        } catch (RuntimeException ignorado) {
            // fica a tela original
        }
    }

    static void descobrir() {
        relogio.removeCallbacksAndMessages(null);
        aparelho = null;
        if (tela == null) return;
        FrameLayout t = tela;
        tela = null;
        try {
            app.getSystemService(WindowManager.class).removeViewImmediate(t);
        } catch (RuntimeException ignorado) {
            // a janela já tinha sido retirada pelo sistema
        }
    }

    private static void aCadaSegundo() {
        if (tela == null) return;
        if (!emCurso || new Config(app).ativoAte() == 0) {
            descobrir();
            return;
        }
        mostrar();
        relogio.postDelayed(ChamadaRetro::aCadaSegundo, 1000);
    }

    private static void mostrar() {
        if (aparelho == null) return;
        VisorView v = aparelho.visor;
        v.limpar();
        v.hora = DateFormat.getTimeFormat(app).format(new Date());
        v.corpoCentralizado = true;
        int faltam = RetroActivity.contagemDaSaida();
        if (faltam > 0) {
            v.titulo = "Saindo do RetroCell em";
            v.grande = String.valueOf(faltam);
        } else {
            long s = (SystemClock.elapsedRealtime() - inicio) / 1000;
            v.titulo = "Ligação";
            v.iconeGrande = Icones.FONE;
            v.grande = quem.isEmpty() ? "Em ligação" : quem;
            v.corpo = String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60);
            if (vivaVozLigado()) v.corpo += "  viva-voz";
            v.rodape = "Viva-voz, mudo e teclado ficam na tela normal.";
            v.dicaEsq = "Tela normal";
            v.dicaDir = "Desligar";
        }
        v.invalidate();
    }

    /** Tira a tela retrô desta chamada e traz a original para a frente. */
    static void telaNormal(Context c) {
        dispensada = true;
        Escudo.liberar();
        descobrir();
        try {
            c.getSystemService(TelecomManager.class).showInCallScreen(false);
        } catch (RuntimeException ignorado) {
            // a chamada continua acessível pela notificação
        }
        if (emCurso && app != null) esperarVivaVoz(vivaVozLigado());
    }

    @SuppressWarnings("deprecation")
    private static boolean vivaVozLigado() {
        return app.getSystemService(AudioManager.class).isSpeakerphoneOn();
    }

    /** Depois de trocar o viva-voz na tela normal, a tela retrô volta sozinha. */
    private static void esperarVivaVoz(boolean antes) {
        relogio.postDelayed(() -> {
            if (!emCurso || !dispensada) return;
            if (vivaVozLigado() == antes) {
                esperarVivaVoz(antes);
            } else {
                dispensada = false;
                cobrir();
            }
        }, 800);
    }

    @SuppressWarnings("deprecation") // o substituto exige ser o aplicativo de telefone padrão o dia todo
    private static void desligar() {
        boolean desligou = false;
        try {
            desligou = Mensagens.pode(app, Manifest.permission.ANSWER_PHONE_CALLS)
                    && app.getSystemService(TelecomManager.class).endCall();
        } catch (RuntimeException ignorado) {
            // segue para a tela original
        }
        if (!desligou) telaNormal(app);
    }

    private static final Aparelho.Comandos COMANDOS = new Aparelho.Comandos() {
        @Override public void item(int indice) {}
        @Override public void toqueEsquerda() { telaNormal(app); }
        @Override public void toqueDireita() { desligar(); }
        @Override public void toqueCorpo() {}
        @Override public void arrastar(int x, int y) {}
        @Override public void ok() { telaNormal(app); }
        @Override public void mover(int x, int y) {}
        @Override public void tecla(char k) {}
        @Override public boolean seguraZero() { return true; }
        @Override public void apagar() {}
        @Override public void trocarCaixa() {}
        @Override public void voltar() {}
        @Override public void verde() { telaNormal(app); }
        @Override public void vermelho() { desligar(); }
    };
}
