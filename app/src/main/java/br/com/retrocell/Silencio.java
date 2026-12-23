package br.com.retrocell;

import android.app.NotificationManager;
import android.app.NotificationManager.Policy;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

/**
 * Usa o "Não perturbe" do celular durante o modo retrô e devolve tudo como estava no fim. O que não
 * está liberado não faz som e não aparece em lugar nenhum. Ligações, alarmes e mídia passam sempre.
 *
 * O Android não deixa um aplicativo escolher quais outros notificam (só com uma permissão que faz o
 * Play Protect barrar a instalação). Por isso a pessoa acrescenta os liberados, uma vez, nas exceções
 * do celular. Até lá, com o WhatsApp liberado, passam as mensagens de todos os aplicativos: é melhor
 * escapar uma mensagem de rede social do que sumir a de um cliente.
 */
final class Silencio {
    private static final int ESCONDER_TUDO = Policy.SUPPRESSED_EFFECT_PEEK
            | Policy.SUPPRESSED_EFFECT_STATUS_BAR | Policy.SUPPRESSED_EFFECT_BADGE
            | Policy.SUPPRESSED_EFFECT_LIGHTS | Policy.SUPPRESSED_EFFECT_FULL_SCREEN_INTENT
            | Policy.SUPPRESSED_EFFECT_AMBIENT | Policy.SUPPRESSED_EFFECT_NOTIFICATION_LIST;

    private Silencio() {}

    static boolean pode(Context c) {
        return c.getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted();
    }

    static boolean whatsappLiberado(Config config) {
        for (String app : config.apps()) if (app.startsWith("com.whatsapp")) return true;
        return false;
    }

    /** Tela do celular onde se escolhem os aplicativos que fazem som mesmo com o "Não perturbe". */
    static Intent excecoes() {
        return new Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS);
    }

    static void ligar(Context c, Config config) {
        if (!config.silenciar() || config.regrasAntigas() != null || !pode(c)) return;
        NotificationManager n = c.getSystemService(NotificationManager.class);
        int filtro = n.getCurrentInterruptionFilter();
        // silêncio total ou só alarmes: a pessoa escolheu algo mais forte
        if (filtro == NotificationManager.INTERRUPTION_FILTER_NONE
                || filtro == NotificationManager.INTERRUPTION_FILTER_ALARMS) return;
        try {
            Policy antes = n.getNotificationPolicy();
            config.regrasAntigas(antes.priorityCategories + "," + antes.priorityCallSenders + ","
                    + antes.priorityMessageSenders + "," + antes.suppressedVisualEffects + "," + filtro);
            int mensagens = whatsappLiberado(config) && !config.excecoesFeitas() ? Policy.PRIORITY_CATEGORY_MESSAGES : 0;
            n.setNotificationPolicy(new Policy(
                    mensagens | Policy.PRIORITY_CATEGORY_CALLS | Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
                            | Policy.PRIORITY_CATEGORY_ALARMS | Policy.PRIORITY_CATEGORY_MEDIA
                            | Policy.PRIORITY_CATEGORY_SYSTEM,
                    Policy.PRIORITY_SENDERS_ANY, Policy.PRIORITY_SENDERS_ANY, ESCONDER_TUDO));
            n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
        } catch (RuntimeException e) {
            desligar(c, config);
        }
    }

    static void desligar(Context c, Config config) {
        String antes = config.regrasAntigas();
        if (antes == null) return;
        if (!pode(c)) return; // tenta de novo quando a permissão voltar
        NotificationManager n = c.getSystemService(NotificationManager.class);
        try {
            String[] v = antes.split(",");
            // do Android 15 em diante, isto só desfaz a parte do RetroCell; o que a pessoa ligou continua
            boolean sempreTudo = Build.VERSION.SDK_INT >= 35 || v.length < 5;
            n.setInterruptionFilter(sempreTudo ? NotificationManager.INTERRUPTION_FILTER_ALL : Integer.parseInt(v[4]));
            n.setNotificationPolicy(new Policy(Integer.parseInt(v[0]), Integer.parseInt(v[1]),
                    Integer.parseInt(v[2]), Integer.parseInt(v[3])));
        } catch (RuntimeException ignorado) {
            // o som já voltou; só as regras antigas não puderam ser refeitas
        }
        config.regrasAntigas(null);
    }
}
