package br.com.retrocell;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * Cobre a tela com a imagem do próprio RetroCell enquanto ele volta para a frente, para a tela
 * original do celular não aparecer. Sai sozinha depois de poucos segundos, aconteça o que acontecer.
 */
final class Cortina {
    private static final long LIMITE = 2_500;
    private static final Handler relogio = new Handler(Looper.getMainLooper());

    /** Última imagem do aparelho, feita pela RetroActivity ao sair da frente. */
    static Bitmap imagem;

    private static ImageView tela;
    private static float toqueX, toqueY;

    private Cortina() {}

    /** Fecha a cortina e traz o aparelho de volta. Não faz nada fora do horário. */
    static void fechar(Context contexto) {
        Context c = contexto.getApplicationContext();
        if (new Config(c).ativoAte() == 0) return;
        if (tela != null) return; // já está voltando; não adia o limite de tempo
        cobrir(c);
        relogio.removeCallbacksAndMessages(null);
        relogio.postDelayed(Cortina::abrir, LIMITE);
        // logo depois do gesto de início o Android pode ignorar o primeiro pedido
        for (long espera : new long[]{0, 350, 900, 1600}) {
            relogio.postDelayed(() -> {
                if (!RetroActivity.visivel && new Config(c).ativoAte() > 0) trazerAparelho(c);
            }, espera);
        }
    }

    /** O aparelho já está na frente: espera o primeiro desenho dele e abre. */
    static void aparelhoNaFrente() {
        relogio.removeCallbacksAndMessages(null);
        if (tela != null) relogio.postDelayed(Cortina::abrir, 250);
    }

    static void abrir() {
        relogio.removeCallbacksAndMessages(null);
        if (tela == null) return;
        ImageView t = tela;
        tela = null;
        try {
            t.getContext().getSystemService(WindowManager.class).removeViewImmediate(t);
        } catch (RuntimeException ignorado) {
            // a janela já tinha sido retirada pelo sistema
        }
    }

    private static void trazerAparelho(Context c) {
        c.startActivity(new Intent(c, RetroActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    @SuppressLint("ClickableViewAccessibility")
    private static void cobrir(Context c) {
        if (tela != null || !Settings.canDrawOverlays(c)) return;
        ImageView v = new ImageView(c);
        v.setBackgroundColor(0xFF27405E);
        v.setScaleType(ImageView.ScaleType.FIT_XY);
        if (imagem != null) v.setImageBitmap(imagem);
        // as passadas da saída de emergência contam também aqui
        v.setOnTouchListener((x, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                toqueX = e.getX();
                toqueY = e.getY();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                boolean embaixo = toqueY > x.getHeight() * .85f;
                boolean passou = Math.hypot(e.getX() - toqueX, e.getY() - toqueY) > x.getWidth() * .08f;
                if (embaixo && passou) RetroActivity.contarPassada(c, 150);
            }
            return true;
        });

        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        try {
            c.getSystemService(WindowManager.class).addView(v, p);
            tela = v;
        } catch (RuntimeException ignorado) {
            // sem a cortina o aparelho ainda volta, só que a tela original aparece por um instante
        }
    }
}
