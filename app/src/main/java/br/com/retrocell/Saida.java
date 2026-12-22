package br.com.retrocell;

/** Saída de emergência: 10 passadas de dedo; a contagem aparece a partir da 7ª. */
final class Saida {
    static final int TOTAL = 10;
    static final int MOSTRAR_EM = 7;
    static final long INTERVALO_MAX = 5_000;

    private int passadas;
    private long ultima;

    /** Registra uma passada. Devolve true quando é hora de sair. */
    boolean passada(long agora) {
        if (agora - ultima > INTERVALO_MAX) passadas = 0;
        ultima = agora;
        passadas++;
        if (passadas < TOTAL) return false;
        passadas = 0;
        return true;
    }

    /** Quantas faltam, ou 0 quando a contagem não deve aparecer. */
    int contagem(long agora) {
        if (passadas < MOSTRAR_EM || agora - ultima > INTERVALO_MAX) return 0;
        return TOTAL - passadas;
    }
}
