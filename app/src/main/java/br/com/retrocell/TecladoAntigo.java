package br.com.retrocell;

/** Digitação de celular antigo: apertar a mesma tecla várias vezes troca a letra. */
final class TecladoAntigo {
    private static final long ESPERA = 900;
    private static final String[] LETRAS = {
            " 0", ".,?!1-@/:", "abc2áàâãç", "def3éê", "ghi4í", "jkl5", "mno6óôõ", "pqrs7", "tuv8ú", "wxyz9"};

    final StringBuilder texto = new StringBuilder();
    boolean maiuscula = true;

    private final int limite;
    private int teclaAnterior = -1;
    private int posicao;
    private long momento;
    private boolean ultimaMaiuscula;

    TecladoAntigo(int limite) {
        this.limite = limite;
    }

    void tecla(int digito, long agora) {
        String letras = LETRAS[digito];
        if (digito == teclaAnterior && agora - momento < ESPERA && texto.length() > 0) {
            posicao = (posicao + 1) % letras.length();
            texto.setCharAt(texto.length() - 1, caixa(letras.charAt(posicao), ultimaMaiuscula));
        } else {
            if (texto.length() >= limite) return;
            posicao = 0;
            ultimaMaiuscula = maiuscula;
            texto.append(caixa(letras.charAt(0), maiuscula));
            if (digito > 1) maiuscula = false;
        }
        teclaAnterior = digito;
        momento = agora;
    }

    void trocarCaixa() {
        maiuscula = !maiuscula;
        teclaAnterior = -1;
    }

    void apagar() {
        teclaAnterior = -1;
        if (texto.length() > 0) texto.setLength(texto.length() - 1);
        if (texto.length() == 0) maiuscula = true;
    }

    void limpar() {
        texto.setLength(0);
        maiuscula = true;
        teclaAnterior = -1;
    }

    /** Dígito (2 a 9) onde fica a letra, para achar contatos pela inicial. */
    static boolean letraNaTecla(char c, int digito) {
        return LETRAS[digito].indexOf(Character.toLowerCase(c)) >= 0;
    }

    private static char caixa(char c, boolean maiuscula) {
        return maiuscula ? Character.toUpperCase(c) : c;
    }
}
