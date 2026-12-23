package br.com.retrocell;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;

/**
 * Mantém o aparelho numa camada fixa, acima dos aplicativos. O gesto de início encolhe só o que está
 * por baixo, então a tela original não aparece. A camada sai da frente apenas para um aplicativo
 * liberado, uma chamada, um pedido de permissão ou o fim do modo retrô.
 */
final class Escudo {
    private static View aparelho;
    private static View naTela;
    private static long liberadoAte, firmeAte, ultimaVolta;

    private Escudo() {}

    /** A RetroActivity entrega aqui o desenho do aparelho. */
    static void registrar(View v) {
        esconder();
        aparelho = v;
    }

    static void esquecer(View v) {
        if (aparelho != v) return;
        esconder();
        aparelho = null;
    }

    /** Devolve false quando a camada não pode ser usada. */
    static boolean mostrar(Context contexto) {
        if (aparelho == null) return false;
        if (naTela == aparelho) return true;
        Context c = contexto.getApplicationContext();
        if (!Settings.canDrawOverlays(c) || aparelho.getParent() != null) return false;
        try {
            c.getSystemService(WindowManager.class).addView(aparelho, janela());
            naTela = aparelho;
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void esconder() {
        if (naTela == null) return;
        View v = naTela;
        naTela = null;
        try {
            v.getContext().getApplicationContext().getSystemService(WindowManager.class).removeViewImmediate(v);
        } catch (RuntimeException ignorado) {
            // a janela já tinha sido retirada pelo sistema
        }
    }

    /** Vai abrir algo permitido: sai da frente e espera ele aparecer. */
    static void liberar() {
        liberadoAte = agora() + 3_000;
        firmeAte = 0;
        esconder();
    }

    static boolean esperandoLiberado() {
        return agora() < liberadoAte;
    }

    /** O aparelho voltou para a frente por conta própria. */
    static void chegou() {
        liberadoAte = 0;
    }

    /** Gesto de início ou recentes: cobre já, sem esperar o sistema registrar a troca. */
    static void segurar(Context c) {
        liberadoAte = 0;
        firmeAte = agora() + 1_500;
        voltar(c);
    }

    static boolean firme() {
        return agora() < firmeAte;
    }

    /** Cobre a tela e traz a RetroActivity de volta por baixo. */
    static void voltar(Context contexto) {
        Context c = contexto.getApplicationContext();
        mostrar(c);
        if (RetroActivity.visivel || agora() - ultimaVolta < 700) return;
        ultimaVolta = agora();
        c.startActivity(new Intent(c, RetroActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    static WindowManager.LayoutParams janela() {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.OPAQUE);
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        return p;
    }

    private static long agora() {
        return SystemClock.elapsedRealtime();
    }
}
