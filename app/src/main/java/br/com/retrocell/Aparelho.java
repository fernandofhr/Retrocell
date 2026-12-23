package br.com.retrocell;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Monta o corpo do celular antigo: nome, visor, comandos, teclado e faixa da saída de emergência. */
final class Aparelho {
    static final int FUNDO = 0xFF27405E;
    private static final int TINTA = 0xFF14202E;

    interface Comandos {
        void item(int indice);
        void ok();
        void mover(int x, int y);
        /** Tecla numérica, ou letra quando o teclado completo está aberto. */
        void tecla(char k);
        void trocarCaixa();
        boolean seguraZero();
        void apagar();
        void voltar();
        void verde();
        void vermelho();
    }

    /** Pixels de uma unidade do desenho original, que tem 390 de largura. */
    final float u;
    final FrameLayout moldura;
    final VisorView visor;

    private final View numerico;
    private final LinearLayout completo;
    private final List<TeclaView> teclasDeLetra = new ArrayList<>();
    private boolean simbolos, maiuscula;

    private final Context c;
    private final Comandos cmd;
    private final Typeface media, negrito;

    Aparelho(Context contexto, FrameLayout raiz, int topo, Comandos comandos) {
        c = contexto;
        cmd = comandos;
        media = c.getResources().getFont(R.font.rubik_medium);
        negrito = c.getResources().getFont(R.font.rubik_bold);
        u = Math.min(raiz.getWidth() / 390f, (raiz.getHeight() - topo) / 760f);

        LinearLayout corpo = new LinearLayout(c);
        corpo.setOrientation(LinearLayout.VERTICAL);
        corpo.setPadding(px(24), topo + px(14), px(24), px(6));
        raiz.addView(corpo, new FrameLayout.LayoutParams(px(390),
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL));

        TextView nome = new TextView(c);
        nome.setText(R.string.app_name);
        nome.setTextColor(0xFFDCE5EC);
        nome.setTypeface(negrito);
        nome.setTextSize(TypedValue.COMPLEX_UNIT_PX, 17 * u);
        nome.setGravity(Gravity.CENTER);
        corpo.addView(nome, linha(30, 0));

        moldura = new FrameLayout(c);
        visor = new VisorView(c, u, media, negrito, cmd::item);
        moldura.addView(visor);
        LinearLayout.LayoutParams lv = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        lv.topMargin = px(6);
        corpo.addView(moldura, lv);

        LinearLayout baixo = new LinearLayout(c);
        baixo.setOrientation(LinearLayout.VERTICAL);
        baixo.addView(comandos(), linha(144, 14));
        String[][] teclas = {{"1", ".,?"}, {"2", "abc"}, {"3", "def"}, {"4", "ghi"}, {"5", "jkl"}, {"6", "mno"},
                {"7", "pqrs"}, {"8", "tuv"}, {"9", "wxyz"}, {"*", ""}, {"0", "espaço"}, {"#", ""}};
        for (int l = 0; l < 4; l++) {
            LinearLayout fila = new LinearLayout(c);
            for (int k = 0; k < 3; k++) {
                String[] t = teclas[l * 3 + k];
                TeclaView v = new TeclaView(c, u, "Tecla " + t[0], () -> cmd.tecla(t[0].charAt(0)))
                        .fundo(0xFFE9EEF2, 12).sombra().texto(t[0], 25, negrito).letras(t[1], media);
                if (t[0].equals("0")) v.setOnLongClickListener(x -> cmd.seguraZero());
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1);
                if (k > 0) p.leftMargin = px(8);
                fila.addView(v, p);
            }
            baixo.addView(fila, linha(53, l == 0 ? 14 : 6));
        }
        numerico = baixo;
        completo = new LinearLayout(c);
        completo.setOrientation(LinearLayout.VERTICAL);
        completo.setVisibility(View.GONE);
        montarCompleto();
        FrameLayout teclados = new FrameLayout(c);
        int cheio = FrameLayout.LayoutParams.MATCH_PARENT;
        teclados.addView(numerico, new FrameLayout.LayoutParams(cheio, cheio));
        teclados.addView(completo, new FrameLayout.LayoutParams(cheio, cheio));
        corpo.addView(teclados, linha(402, 0));

        FrameLayout base = new FrameLayout(c);
        View risco = new View(c);
        risco.setBackground(caixa(0xFF7F95AB, 3));
        base.addView(risco, new FrameLayout.LayoutParams(px(120), px(5), Gravity.CENTER));
        base.setContentDescription("Saída de emergência: passe o dedo aqui 10 vezes");
        corpo.addView(base, linha(48, 0));
    }

    /** Alterna entre o teclado numérico e o de escrever. */
    void escrever(boolean sim, boolean emMaiuscula) {
        numerico.setVisibility(sim ? View.GONE : View.VISIBLE);
        completo.setVisibility(sim ? View.VISIBLE : View.GONE);
        if (!sim && simbolos) {
            simbolos = false;
            montarCompleto();
        }
        if (sim && maiuscula != emMaiuscula) {
            maiuscula = emMaiuscula;
            for (TeclaView t : teclasDeLetra) t.trocarTexto(naCaixa((String) t.getTag()));
        }
    }

    private String naCaixa(String s) {
        return maiuscula ? s.toUpperCase(Locale.ROOT) : s;
    }

    private void montarCompleto() {
        completo.removeAllViews();
        teclasDeLetra.clear();
        LinearLayout topo = filaCompleta(14, 50);
        larga(topo, new TeclaView(c, u, "Voltar", cmd::voltar).fundo(0xFFB7C6D3, 12).texto("Voltar", 16, media), 1);
        larga(topo, new TeclaView(c, u, "Enviar", cmd::ok).fundo(0xFFF4743B, 12).texto("Enviar", 18, negrito), 2);

        String[] filas = simbolos
                ? new String[]{"1234567890", "@#$%&*-+=/", "()[]:;\"'_", "!?.,ºª°"}
                : new String[]{"áàãâéêíóôõú", "qwertyuiop", "asdfghjklç", "zxcvbnm"};
        for (int i = 0; i < 4; i++) {
            LinearLayout f = filaCompleta(8, 0);
            if (i == 3) {
                if (!simbolos) larga(f, new TeclaView(c, u, "Maiúscula", cmd::trocarCaixa)
                        .fundo(0xFFB7C6D3, 8).texto("Aa", 17, media), 1.5f);
            }
            for (char k : filas[i].toCharArray()) letra(f, k);
            if (i == 3) larga(f, new TeclaView(c, u, "Apagar", cmd::apagar)
                    .fundo(0xFFB7C6D3, 8).texto("Apagar", 14, media), 2);
        }
        LinearLayout f = filaCompleta(8, 0);
        larga(f, new TeclaView(c, u, simbolos ? "Letras" : "Números e símbolos", () -> {
            simbolos = !simbolos;
            montarCompleto();
        }).fundo(0xFFB7C6D3, 8).texto(simbolos ? "abc" : "123", 17, media), 1.6f);
        letra(f, ',');
        larga(f, new TeclaView(c, u, "Espaço", () -> cmd.tecla(' '))
                .fundo(0xFFE9EEF2, 8).sombra().texto("espaço", 15, media), 4);
        letra(f, '.');
        letra(f, '?');
    }

    private LinearLayout filaCompleta(float margem, float altura) {
        LinearLayout f = new LinearLayout(c);
        LinearLayout.LayoutParams p = altura > 0 ? linha(altura, margem)
                : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        p.topMargin = px(margem);
        completo.addView(f, p);
        return f;
    }

    private void letra(LinearLayout fila, char k) {
        String s = String.valueOf(k);
        TeclaView t = new TeclaView(c, u, "Tecla " + s, () -> cmd.tecla(k))
                .fundo(0xFFE9EEF2, 8).sombra().texto(naCaixa(s), 20, media);
        t.setTag(s);
        teclasDeLetra.add(t);
        larga(fila, t, 1);
    }

    private void larga(LinearLayout fila, View v, float peso) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, peso);
        if (fila.getChildCount() > 0) p.leftMargin = px(4);
        fila.addView(v, p);
    }

    static int alturaDaBarra(Context c) {
        @SuppressLint({"InternalInsetResource", "DiscouragedApi"})
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id == 0 ? 0 : c.getResources().getDimensionPixelSize(id);
    }

    private View comandos() {
        LinearLayout fila = new LinearLayout(c);
        LinearLayout esq = coluna(
                new TeclaView(c, u, "Apagar", cmd::apagar).fundo(0xFFB7C6D3, 26, 10, 10, 10).texto("Apagar", 15, media),
                new TeclaView(c, u, "Ligar", cmd::verde).fundo(0xFF7CCB8B, 10, 10, 10, 26).icone(Icones.FONE));
        LinearLayout dir = coluna(
                new TeclaView(c, u, "Voltar", cmd::voltar).fundo(0xFFB7C6D3, 10, 26, 10, 10).texto("Voltar", 15, media),
                new TeclaView(c, u, "Desligar", cmd::vermelho).fundo(0xFFEF7F78, 10, 10, 26, 10).icone(Icones.DESLIGAR));

        FrameLayout setas = new FrameLayout(c);
        setas.setBackground(caixa(TINTA, 30));
        int todo = FrameLayout.LayoutParams.MATCH_PARENT;
        setas.addView(new TeclaView(c, u, "Cima", () -> cmd.mover(0, -1)).seta(0),
                new FrameLayout.LayoutParams(todo, px(46), Gravity.TOP));
        setas.addView(new TeclaView(c, u, "Baixo", () -> cmd.mover(0, 1)).seta(2),
                new FrameLayout.LayoutParams(todo, px(46), Gravity.BOTTOM));
        setas.addView(new TeclaView(c, u, "Esquerda", () -> cmd.mover(-1, 0)).seta(3),
                new FrameLayout.LayoutParams(px(46), px(52), Gravity.START | Gravity.CENTER_VERTICAL));
        setas.addView(new TeclaView(c, u, "Direita", () -> cmd.mover(1, 0)).seta(1),
                new FrameLayout.LayoutParams(px(46), px(52), Gravity.END | Gravity.CENTER_VERTICAL));
        setas.addView(new TeclaView(c, u, "OK", cmd::ok).fundo(0xFFF4743B, 14).texto("OK", 19, negrito),
                new FrameLayout.LayoutParams(px(54), px(52), Gravity.CENTER));

        fila.addView(esq, new LinearLayout.LayoutParams(px(84), todo));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, todo, 1);
        p.leftMargin = p.rightMargin = px(14);
        fila.addView(setas, p);
        fila.addView(dir, new LinearLayout.LayoutParams(px(84), todo));
        return fila;
    }

    private LinearLayout coluna(View cima, View baixo) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        b.topMargin = px(8);
        l.addView(cima, a);
        l.addView(baixo, b);
        return l;
    }

    private LinearLayout.LayoutParams linha(float altura, float margem) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(altura));
        p.topMargin = px(margem);
        return p;
    }

    private GradientDrawable caixa(int cor, float raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(raio * u);
        return g;
    }

    private int px(float v) {
        return Math.round(v * u);
    }
}
