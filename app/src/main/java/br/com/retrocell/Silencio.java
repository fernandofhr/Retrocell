package br.com.retrocell;

import android.app.NotificationManager;
import android.app.NotificationManager.Policy;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/**
 * Liga o "Não perturbe" durante o modo retrô e devolve tudo como estava no fim. Ligações, alarmes e
 * mídia continuam com som.
 *
 * O Android não deixa um aplicativo escolher quais outros fazem som. O que dá para fazer: com o
 * WhatsApp liberado, passam as mensagens de quem está nos contatos do celular. As redes sociais não
 * informam um contato do celular, então ficam mudas. Para os demais liberados, a pessoa os acrescenta
 * uma vez nas exceções do "Não perturbe" (excecoes()).
 * Se a pessoa já estava com o "Não perturbe" ligado, não mexe em nada.
 */
final class Silencio {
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
        if (n.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL) return;
        try {
            Policy antes = n.getNotificationPolicy();
            config.regrasAntigas(antes.priorityCategories + "," + antes.priorityCallSenders + ","
                    + antes.priorityMessageSenders + "," + antes.suppressedVisualEffects);
            int mensagens = whatsappLiberado(config) ? Policy.PRIORITY_CATEGORY_MESSAGES : 0;
            n.setNotificationPolicy(new Policy(
                    mensagens | Policy.PRIORITY_CATEGORY_CALLS | Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
                            | Policy.PRIORITY_CATEGORY_ALARMS | Policy.PRIORITY_CATEGORY_MEDIA
                            | Policy.PRIORITY_CATEGORY_SYSTEM,
                    Policy.PRIORITY_SENDERS_ANY, Policy.PRIORITY_SENDERS_CONTACTS,
                    Policy.SUPPRESSED_EFFECT_PEEK));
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
            n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
            String[] v = antes.split(",");
            n.setNotificationPolicy(new Policy(Integer.parseInt(v[0]), Integer.parseInt(v[1]),
                    Integer.parseInt(v[2]), Integer.parseInt(v[3])));
        } catch (RuntimeException ignorado) {
            // o som já voltou; só as regras antigas não puderam ser refeitas
        }
        config.regrasAntigas(null);
    }
}
