package br.com.retrocell;

/** Texto do SMS, com maiúscula automática no começo das frases. */
final class Escrita {
    private static final int LIMITE = 480;
    private static final String[] LETRAS = {
            "", "", "abcáàâãç", "deféê", "ghií", "jkl", "mnoóôõ", "pqrs", "tuvú", "wxyz"};

    final StringBuilder texto = new StringBuilder();
    boolean maiuscula = true;

    void letra(char c) {
        if (texto.length() >= LIMITE) return;
        texto.append(maiuscula ? Character.toUpperCase(c) : c);
        ajustar();
    }

    void apagar() {
        if (texto.length() > 0) texto.setLength(texto.length() - 1);
        ajustar();
    }

    void limpar() {
        texto.setLength(0);
        ajustar();
    }

    private void ajustar() {
        String t = texto.toString();
        maiuscula = t.isEmpty() || t.endsWith(". ") || t.endsWith("? ") || t.endsWith("! ");
    }

    /** Tecla numérica (2 a 9) onde fica a letra, para achar contatos pela inicial. */
    static boolean letraNaTecla(char c, int digito) {
        return LETRAS[digito].indexOf(Character.toLowerCase(c)) >= 0;
    }
}
