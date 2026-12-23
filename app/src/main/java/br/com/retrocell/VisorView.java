package br.com.retrocell;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** O visor verde. Só desenha; quem manda é a RetroActivity. */
@SuppressLint("ViewConstructor")
final class VisorView extends View {
    static final int TINTA = 0xFF1B2410;
    static final int LUZ = 0xFFB9C96A;

    /** Linha de menu ou de lista. */
    static final class Item {
        final String titulo, detalhe, icone;
        final Drawable imagem;

        Item(String titulo, String detalhe, String icone, Drawable imagem) {
            this.titulo = titulo;
            this.detalhe = detalhe;
            this.icone = icone;
            this.imagem = imagem;
            if (imagem != null) imagem.setColorFilter(filtroVerde());
        }
    }

    /** Botão desenhado dentro do visor. */
    static final class Acao {
        final String nome;
        final Runnable fazer;

        Acao(String nome, Runnable fazer) {
            this.nome = nome;
            this.fazer = fazer;
        }
    }

    interface AoTocar {
        void item(int indice);
        void toqueEsquerda();
        void toqueDireita();
        void toqueCorpo();
        /** Direção do dedo: -1, 0 ou 1 em cada eixo. */
        void arrastar(int x, int y);
    }

    // conteúdo atual, preenchido pela RetroActivity
    String titulo = "", hora = "", dicaEsq = "", dicaDir = "";
    String grande = "", cabecalho = "", contador = "", corpo = "", rodape = "", iconeGrande;
    boolean corpoCentralizado;
    /** 0 escolhe pelo comprimento do texto. */
    float tamanhoGrande;
    List<Item> itens;
    boolean emGrade;
    int selecionado;
    Cobrinha jogo;
    final List<Acao> acoes = new ArrayList<>();

    private final float u;
    private final AoTocar aoTocar;
    private final TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Typeface media, negrito;
    private int primeiroVisivel;
    private float toqueX, toqueY;
    private boolean arrastou;

    VisorView(Context c, float u, Typeface media, Typeface negrito, AoTocar aoTocar) {
        super(c);
        this.u = u;
        this.media = media;
        this.negrito = negrito;
        this.aoTocar = aoTocar;
    }

    /** Deixa os ícones coloridos dos aplicativos com a cara do visor. */
    static ColorMatrixColorFilter filtroVerde() {
        float lr = .30f, lg = .59f, lb = .11f;
        float dr = (0xB9 - 0x1B) / 255f, dg = (0xC9 - 0x24) / 255f, db = (0x6A - 0x10) / 255f;
        return new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                lr * dr, lg * dr, lb * dr, 0, 0x1B,
                lr * dg, lg * dg, lb * dg, 0, 0x24,
                lr * db, lg * db, lb * db, 0, 0x10,
                0, 0, 0, 1, 0}));
    }

    void limpar() {
        titulo = dicaEsq = dicaDir = grande = cabecalho = contador = corpo = rodape = "";
        iconeGrande = null;
        corpoCentralizado = false;
        tamanhoGrande = 0;
        itens = null;
        emGrade = false;
        jogo = null;
        acoes.clear();
    }

    /** Área útil do visor, entre a barra de cima e os botões de baixo. */
    private RectF area() {
        float fundo = getHeight() - (acoes.isEmpty() ? 52 : 98) * u;
        return new RectF(20 * u, 46 * u, getWidth() - 20 * u, fundo);
    }

    private RectF botaoDaAcao(int i) {
        float w = (getWidth() - 40 * u + 6 * u) / acoes.size(), y = getHeight() - 92 * u;
        return new RectF(20 * u + i * w, y, 20 * u + (i + 1) * w - 6 * u, y + 40 * u);
    }

    /** Contorno que mostra que ali dá para tocar. */
    private void botao(Canvas c, RectF b, String nome, float tam) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f * u);
        c.drawRoundRect(b, 6 * u, 6 * u, p);
        p.setStyle(Paint.Style.FILL);
        linha(c, nome, b.centerX(), b.centerY() / u, tam, Paint.Align.CENTER, media);
    }

    private void dica(Canvas c, String nome, boolean esquerda) {
        if (nome.isEmpty()) return;
        p.setTypeface(media);
        p.setTextSize(15 * u);
        float w = p.measureText(nome) + 18 * u, h = getHeight();
        float x = esquerda ? 18 * u : getWidth() - 18 * u - w;
        botao(c, new RectF(x, h - 46 * u, x + w, h - 17 * u), nome, 15);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        p.setColor(0xFF14202E);
        c.drawRoundRect(0, 0, w, h, 20 * u, 20 * u, p);
        p.setColor(LUZ);
        c.drawRoundRect(10 * u, 10 * u, w - 10 * u, h - 10 * u, 8 * u, 8 * u, p);

        p.setColor(TINTA);
        for (int i = 0; i < 4; i++) {
            float alto = (4 + i * 4) * u;
            c.drawRect((20 + i * 6) * u, 37 * u - alto, (24 + i * 6) * u, 37 * u, p);
        }
        linha(c, titulo, w / 2, 29, 15, Paint.Align.CENTER, media);
        linha(c, hora, w - 20 * u, 29, 15, Paint.Align.RIGHT, media);
        dica(c, dicaEsq, true);
        dica(c, dicaDir, false);
        for (int i = 0; i < acoes.size(); i++) {
            String nome = acoes.get(i).nome;
            botao(c, botaoDaAcao(i), nome, nome.length() == 1 ? 24 : 15);
        }

        RectF a = area();
        c.save();
        c.clipRect(a.left - 3 * u, a.top - 3 * u, a.right + 3 * u, a.bottom + 3 * u);
        if (jogo != null) desenharJogo(c, a);
        else if (itens != null) desenharItens(c, a);
        else desenharTexto(c, a);
        c.restore();
    }

    private void linha(Canvas c, String t, float x, float centroY, float tam, Paint.Align lado, Typeface f) {
        p.setTypeface(f);
        p.setTextSize(tam * u);
        p.setTextAlign(lado);
        c.drawText(t, x, centroY * u - (p.ascent() + p.descent()) / 2, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private StaticLayout texto(String t, float tam, Typeface f, float largura, boolean centro) {
        p.setTypeface(f);
        p.setTextSize(tam * u);
        return StaticLayout.Builder.obtain(t, 0, t.length(), new TextPaint(p), (int) largura)
                .setAlignment(centro ? Layout.Alignment.ALIGN_CENTER : Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0, 1.12f)
                .build();
    }

    private void desenharTexto(Canvas c, RectF a) {
        float topo = a.top, fundo = a.bottom;
        if (!cabecalho.isEmpty() || !contador.isEmpty()) {
            linha(c, contador, a.right, topo / u + 10, 16, Paint.Align.RIGHT, media);
            float livre = a.width() - p.measureText(contador) - 10 * u;
            linha(c, TextUtils.ellipsize(cabecalho, p, livre, TextUtils.TruncateAt.END).toString(),
                    a.left, topo / u + 10, 16, Paint.Align.LEFT, media);
            c.drawRect(a.left, topo + 24 * u, a.right, topo + 26 * u, p);
            topo += 34 * u;
        }
        if (!rodape.isEmpty()) {
            StaticLayout l = texto(rodape, 14, media, a.width(), corpoCentralizado);
            fundo -= l.getHeight() + 4 * u;
            desenhar(c, l, a.left, fundo + 4 * u);
        }
        StaticLayout lg = grande.isEmpty() ? null
                : texto(grande, tamanhoGrande > 0 ? tamanhoGrande : grande.length() == 1 ? 90 : grande.length() > 14 ? 22 : 27, negrito, a.width(), true);
        StaticLayout lc = corpo.isEmpty() ? null
                : texto(corpo, corpoCentralizado ? 16 : 20, media, a.width(), corpoCentralizado);
        float icone = iconeGrande == null ? 0 : 60 * u;
        float altura = icone + (lg == null ? 0 : lg.getHeight()) + (lc == null ? 0 : lc.getHeight() + 6 * u);
        // texto digitado cresce para baixo; quando não cabe, mostra sempre o final
        float y = corpoCentralizado ? topo + Math.max(0, (fundo - topo - altura) / 2)
                : Math.min(topo, fundo - altura);
        c.save();
        c.clipRect(a.left, topo, a.right, fundo);
        if (iconeGrande != null) {
            Icones.desenhar(c, iconeGrande, a.centerX() - 24 * u, y, 48 * u, p);
            y += icone;
        }
        if (lg != null) {
            desenhar(c, lg, a.left, y);
            y += lg.getHeight() + 6 * u;
        }
        if (lc != null) desenhar(c, lc, a.left, y);
        c.restore();
    }

    private void desenhar(Canvas c, StaticLayout l, float x, float y) {
        c.save();
        c.translate(x, y);
        l.draw(c);
        c.restore();
    }

    private int colunas() { return emGrade ? 3 : 1; }

    private int linhasVisiveis(RectF a) {
        if (emGrade) return Math.max(3, (itens.size() + 2) / 3);
        return Math.max(1, (int) (a.height() / (46 * u)));
    }

    private void desenharItens(Canvas c, RectF a) {
        int cols = colunas(), visiveis = linhasVisiveis(a), linhaSel = selecionado / cols;
        if (linhaSel < primeiroVisivel) primeiroVisivel = linhaSel;
        if (linhaSel >= primeiroVisivel + visiveis) primeiroVisivel = linhaSel - visiveis + 1;
        int totalLinhas = (itens.size() + cols - 1) / cols;
        primeiroVisivel = Math.max(0, Math.min(primeiroVisivel, totalLinhas - visiveis));
        float lw = a.width() / cols, lh = a.height() / visiveis;
        for (int i = primeiroVisivel * cols; i < Math.min(itens.size(), (primeiroVisivel + visiveis) * cols); i++) {
            Item it = itens.get(i);
            boolean sel = i == selecionado;
            float x = a.left + (i % cols) * lw, y = a.top + (i / cols - primeiroVisivel) * lh;
            r.set(x + u, y + u, x + lw - u, y + lh - u);
            if (sel) {
                p.setColor(TINTA);
                c.drawRect(r, p);
            }
            p.setColor(sel ? LUZ : TINTA);
            if (emGrade) {
                desenharNaGrade(c, it);
                continue;
            }
            float tx = r.left + 7 * u;
            if (it.icone != null) {
                Icones.desenhar(c, it.icone, tx, r.centerY() - 13 * u, 26 * u, p);
                tx += 34 * u;
            } else if (it.imagem != null) {
                int t = (int) (r.centerY() - 14 * u), l = (int) tx, s = (int) (28 * u);
                it.imagem.setBounds(l, t, l + s, t + s);
                it.imagem.draw(c);
                tx += 35 * u;
            }
            boolean doisTextos = !it.detalhe.isEmpty();
            p.setTypeface(media);
            p.setTextSize(16 * u);
            float livre = r.right - 4 * u - tx, cy = r.centerY() / u;
            linha(c, TextUtils.ellipsize(it.titulo, p, livre, TextUtils.TruncateAt.END).toString(),
                    tx, doisTextos ? cy - 9 : cy, 16, Paint.Align.LEFT, media);
            if (doisTextos) {
                p.setTextSize(14 * u);
                linha(c, TextUtils.ellipsize(it.detalhe, p, livre, TextUtils.TruncateAt.END).toString(),
                        tx, cy + 10, 14, Paint.Align.LEFT, media);
            }
        }
        p.setColor(TINTA);
    }

    private void desenharNaGrade(Canvas c, Item it) {
        float lado = 25 * u, x = r.centerX() - lado / 2, y = r.centerY() - 23 * u;
        if (it.icone != null) {
            Icones.desenhar(c, it.icone, x, y, lado, p);
        } else if (it.imagem != null) {
            it.imagem.setBounds((int) x, (int) y, (int) (x + lado), (int) (y + lado));
            it.imagem.draw(c);
        }
        p.setTypeface(media);
        p.setTextSize(14 * u);
        linha(c, TextUtils.ellipsize(it.titulo, p, r.width() - 4 * u, TextUtils.TruncateAt.END).toString(),
                r.centerX(), r.centerY() / u + 14, 14, Paint.Align.CENTER, media);
    }

    private void desenharJogo(Canvas c, RectF a) {
        float q = Math.min(a.width() / Cobrinha.COLUNAS, a.height() / Cobrinha.LINHAS);
        float x0 = a.centerX() - q * Cobrinha.COLUNAS / 2, y0 = a.centerY() - q * Cobrinha.LINHAS / 2;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * u);
        c.drawRect(x0 - u, y0 - u, x0 + q * Cobrinha.COLUNAS + u, y0 + q * Cobrinha.LINHAS + u, p);
        p.setStyle(Paint.Style.FILL);
        float f = q * .07f;
        for (int[] b : jogo.corpo) {
            c.drawRect(x0 + b[0] * q + f, y0 + b[1] * q + f, x0 + (b[0] + 1) * q - f, y0 + (b[1] + 1) * q - f, p);
        }
        float cx = x0 + (jogo.comida[0] + .5f) * q, cy = y0 + (jogo.comida[1] + .5f) * q;
        c.drawCircle(cx, cy, q * .42f, p);
        p.setColor(LUZ);
        c.drawCircle(cx, cy, q * .15f, p);
        p.setColor(TINTA);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                toqueX = x;
                toqueY = y;
                arrastou = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = x - toqueX, dy = y - toqueY;
                if (Math.max(Math.abs(dx), Math.abs(dy)) < 26 * u) break;
                arrastou = true;
                toqueX = x;
                toqueY = y;
                if (Math.abs(dx) > Math.abs(dy)) aoTocar.arrastar(dx > 0 ? 1 : -1, 0);
                else aoTocar.arrastar(0, dy > 0 ? 1 : -1);
                break;
            case MotionEvent.ACTION_UP:
                if (!arrastou) tocar(x, y);
                break;
            default:
                break;
        }
        return true;
    }

    private void tocar(float x, float y) {
        if (y > getHeight() - 50 * u) {
            if (x < getWidth() / 2f && !dicaEsq.isEmpty()) sentir(aoTocar::toqueEsquerda);
            else if (x >= getWidth() / 2f && !dicaDir.isEmpty()) sentir(aoTocar::toqueDireita);
            return;
        }
        for (int i = 0; i < acoes.size(); i++) {
            if (botaoDaAcao(i).contains(x, y)) {
                sentir(acoes.get(i).fazer);
                return;
            }
        }
        RectF a = area();
        if (!a.contains(x, y)) return;
        if (itens == null) {
            aoTocar.toqueCorpo();
            return;
        }
        int cols = colunas(), visiveis = linhasVisiveis(a);
        int col = Math.min(cols - 1, (int) ((x - a.left) / (a.width() / cols)));
        int lin = (int) ((y - a.top) / (a.height() / visiveis)) + primeiroVisivel;
        int i = lin * cols + col;
        if (i < itens.size()) sentir(() -> aoTocar.item(i));
    }

    private void sentir(Runnable acao) {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        acao.run();
    }
}
