package br.com.retrocell;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Volta a cuidar dos horários depois que o celular é reiniciado ou o RetroCell é atualizado. */
public final class InicioReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
            VigiaService.sincronizar(c);
        }
    }
}
