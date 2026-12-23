package br.com.retrocell;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/** Fundo do aparelho. Percebe as passadas de dedo na parte de baixo, para a saída de emergência. */
@SuppressLint("ViewConstructor")
final class RaizView extends FrameLayout {
    private final Runnable aoPassar;
    private float x0, y0;

    RaizView(Context c, Runnable aoPassar) {
        super(c);
        this.aoPassar = aoPassar;
        setBackgroundColor(Aparelho.FUNDO);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        int acao = e.getActionMasked();
        boolean tratado = super.dispatchTouchEvent(e);
        if (acao == MotionEvent.ACTION_DOWN) {
            x0 = e.getX();
            y0 = e.getY();
        } else if (y0 > getHeight() * .92f) {
            // CANCEL: o Android tomou o movimento para si, como gesto de início. Também é uma passada.
            boolean andou = Math.hypot(e.getX() - x0, e.getY() - y0) > getWidth() * .08f;
            if (acao == MotionEvent.ACTION_CANCEL || (acao == MotionEvent.ACTION_UP && andou)) post(aoPassar);
        }
        return tratado || acao == MotionEvent.ACTION_DOWN;
    }
}
