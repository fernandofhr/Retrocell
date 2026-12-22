package br.com.retrocell;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.view.accessibility.AccessibilityEvent;

/** Percebe qual aplicativo abriu e volta para o celular antigo quando ele não está liberado. */
public final class VigiaService extends AccessibilityService {
    private Config config;
    private Regras regras;
    private String atual;
    private boolean registrado;

    /** O sistema avisa a cada minuto com a tela ligada: é assim que o modo começa na hora certa. */
    private final BroadcastReceiver relogio = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            verificar();
        }
    };

    @Override
    protected void onServiceConnected() {
        config = new Config(this);
        regras = new Regras(this);
        if (!registrado) {
            IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_USER_PRESENT);
            f.addAction(Intent.ACTION_TIME_CHANGED);
            f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            registerReceiver(relogio, f);
            registrado = true;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (regras == null || e.getPackageName() == null) return;
        String pacote = e.getPackageName().toString();
        if (regras.neutro(pacote)) return;
        atual = pacote;
        if (config.ativoAte() > 0 && regras.deveBloquear(pacote)) abrirAparelho();
    }

    private void verificar() {
        if (regras == null || config.ativoAte() == 0) return;
        regras.atualizar();
        boolean naConfiguracao = getPackageName().equals(atual) && !RetroActivity.visivel;
        if (atual == null || naConfiguracao || regras.deveBloquear(atual)) abrirAparelho();
    }

    private void abrirAparelho() {
        startActivity(new Intent(this, RetroActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        if (registrado) unregisterReceiver(relogio);
        registrado = false;
        super.onDestroy();
    }
}
