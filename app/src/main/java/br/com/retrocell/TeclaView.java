package br.com.retrocell;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Uma tecla do aparelho: texto, letras pequenas, ícone ou seta. */
@SuppressLint("ViewConstructor")
final class TeclaView extends View {
    private static final int TINTA = 0xFF14202E;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path caminho = new Path();
    private final float u;

    private int cor, corTexto = TINTA;
    private float[] cantos = new float[8];
    private float sombra;
    private String texto = "", letras = "", icone;
    private float tamanho = 25;
    private Typeface fonteTexto = Typeface.DEFAULT, fonteLetras = Typeface.DEFAULT;
    private int seta = -1;

    /** u = tamanho, em pixels, de uma unidade do desenho original (largura 390). */
    TeclaView(Context c, float u, String descricao, Runnable acao) {
        super(c);
        this.u = u;
        setContentDescription(descricao);
        setOnClickListener(v -> {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            acao.run();
        });
    }

    TeclaView fundo(int cor, float... raios) {
        this.cor = cor;
        for (int i = 0; i < 4; i++) {
            float raio = raios[raios.length == 1 ? 0 : i] * u;
            cantos[i * 2] = raio;
            cantos[i * 2 + 1] = raio;
        }
        return this;
    }

    TeclaView sombra() {
        sombra = 3 * u;
        return this;
    }

    TeclaView texto(String t, float tamanho, Typeface fonte) {
        texto = t;
        this.tamanho = tamanho;
        fonteTexto = fonte;
        return this;
    }

    void trocarTexto(String t) {
        if (t.equals(texto)) return;
        texto = t;
        invalidate();
    }

    TeclaView letras(String l, Typeface fonte) {
        letras = l;
        fonteLetras = fonte;
        return this;
    }

    TeclaView icone(String desenho) {
        icone = desenho;
        return this;
    }

    /** 0 cima, 1 direita, 2 baixo, 3 esquerda. */
    TeclaView seta(int direcao) {
        seta = direcao;
        corTexto = 0xFFDCE5EC;
        return this;
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float desce = isPressed() ? Math.max(sombra, u) : 0;
        if (cor != 0) {
            if (sombra > 0 && !isPressed()) {
                r.set(0, sombra, w, h);
                pintar(c, TINTA);
            }
            r.set(0, sombra > 0 ? desce : 0, w, h - sombra + (sombra > 0 ? desce : 0));
            pintar(c, isPressed() ? escurecer(cor) : cor);
        } else {
            r.set(0, 0, w, h);
        }
        float cx = r.centerX(), cy = r.centerY();
        p.setColor(corTexto);
        if (icone != null) {
            Icones.desenhar(c, icone, cx - 15 * u, cy - 15 * u, 30 * u, p);
        } else if (seta >= 0) {
            c.save();
            c.rotate(90 * seta, cx, cy);
            caminho.reset();
            caminho.moveTo(cx, cy - 6 * u);
            caminho.lineTo(cx + 9 * u, cy + 6 * u);
            caminho.lineTo(cx - 9 * u, cy + 6 * u);
            caminho.close();
            c.drawPath(caminho, p);
            c.restore();
        } else {
            p.setTypeface(fonteTexto);
            p.setTextSize(tamanho * u);
            float larguraTexto = p.measureText(texto), base = cy - (p.ascent() + p.descent()) / 2;
            p.setTypeface(fonteLetras);
            p.setTextSize(14 * u);
            float larguraLetras = letras.isEmpty() ? 0 : p.measureText(letras) + 9 * u;
            float x = cx - (larguraTexto + larguraLetras) / 2;
            float baseLetras = cy - (p.ascent() + p.descent()) / 2;
            p.setColor(0xFF3B4B5C);
            c.drawText(letras, x + larguraTexto + 9 * u, baseLetras, p);
            p.setColor(corTexto);
            p.setTypeface(fonteTexto);
            p.setTextSize(tamanho * u);
            c.drawText(texto, x, base, p);
        }
    }

    private void pintar(Canvas c, int cor) {
        p.setColor(cor);
        caminho.reset();
        caminho.addRoundRect(r, cantos, Path.Direction.CW);
        c.drawPath(caminho, p);
    }

    private static int escurecer(int cor) {
        int r = (cor >> 16 & 255) * 85 / 100, g = (cor >> 8 & 255) * 85 / 100, b = (cor & 255) * 85 / 100;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}
