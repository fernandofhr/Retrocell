package br.com.retrocell;

import android.media.AudioManager;
import android.media.ToneGenerator;

/** Toques de teclado antigo. Seguem o volume do sistema: no silencioso, não tocam. */
final class SomDasTeclas {
    private static ToneGenerator gerador;

    private SomDasTeclas() {}

    static void tocar(char k) {
        int tom = k >= '0' && k <= '9' ? ToneGenerator.TONE_DTMF_0 + (k - '0')
                : k == '*' ? ToneGenerator.TONE_DTMF_S : k == '#' ? ToneGenerator.TONE_DTMF_P
                : ToneGenerator.TONE_PROP_BEEP;
        try {
            if (gerador == null) gerador = new ToneGenerator(AudioManager.STREAM_SYSTEM, 50);
            gerador.startTone(tom, 70);
        } catch (RuntimeException ignorado) {
            gerador = null; // sem áudio disponível agora
        }
    }
}
