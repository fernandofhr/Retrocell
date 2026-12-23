package br.com.retrocell;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Decide o que pode ser escolhido na configuração e o que pode abrir no modo retrô. */
final class Regras {
    private static final Set<String> WHATSAPP = conjunto("com.whatsapp", "com.whatsapp.w4b");

    private static final Set<String> REDES_SOCIAIS = conjunto(
            "com.instagram.android", "com.instagram.lite", "com.instagram.barcelona",
            "com.facebook.katana", "com.facebook.lite", "com.facebook.orca", "com.facebook.mlite",
            "com.zhiliaoapp.musically", "com.zhiliaoapp.musically.go", "com.ss.android.ugc.trill",
            "com.google.android.youtube", "com.google.android.apps.youtube.mango",
            "com.google.android.apps.youtube.kids", "app.revanced.android.youtube",
            "com.twitter.android", "com.twitter.android.lite", "xyz.blueskyweb.app",
            "com.kwai.video", "com.kwai.global.video.social.kwaigo", "com.snapchat.android",
            "com.pinterest", "com.pinterest.twa", "com.reddit.frontpage", "com.linkedin.android",
            "com.tumblr", "com.bereal.ft", "com.discord", "org.telegram.messenger",
            "org.telegram.messenger.web", "org.thunderdog.challegram", "tv.twitch.android.app",
            "org.joinmastodon.android", "com.lemon8.android");

    /** Permitiriam contornar o modo retrô: desligar o RetroCell ou instalar outros aplicativos. */
    private static final Set<String> CONTORNOS = conjunto(
            "com.android.settings", "com.android.vending", "com.sec.android.app.samsungapps",
            "com.xiaomi.mipicks", "com.miui.securitycenter");

    private static final Set<String> SISTEMA = conjunto(
            "android", "com.android.systemui", "com.android.phone", "com.android.server.telecom",
            "com.android.incallui", "com.samsung.android.incallui", "com.android.emergency",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            // telas de foto e vídeo abertas de dentro da galeria e da câmera da Samsung
            "com.samsung.android.video", "com.sec.android.mimage.photoretouching",
            "com.samsung.android.app.dressroom", "com.samsung.android.media.photoeditor",
            "com.android.documentsui", "com.google.android.documentsui");

    private final Context c;
    private final PackageManager pm;
    private final Set<String> liberados = new HashSet<>();
    private final Set<String> teclados = new HashSet<>();
    private final Set<String> telasIniciais = new HashSet<>();
    private final Set<String> navegadores = new HashSet<>();

    Regras(Context contexto) {
        c = contexto;
        pm = c.getPackageManager();
        atualizar();
    }

    private static Set<String> conjunto(String... s) {
        return new HashSet<>(Arrays.asList(s));
    }

    void atualizar() {
        telasIniciais.clear();
        juntar(telasIniciais, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        navegadores.clear();
        juntar(navegadores, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/"))
                .addCategory(Intent.CATEGORY_BROWSABLE));

        teclados.clear();
        InputMethodManager imm = c.getSystemService(InputMethodManager.class);
        for (InputMethodInfo i : imm.getEnabledInputMethodList()) teclados.add(i.getPackageName());

        liberados.clear();
        liberados.add(c.getPackageName());
        liberados.addAll(SISTEMA);
        // o alarme precisa conseguir tocar e ser desligado
        juntar(liberados, new Intent(AlarmClock.ACTION_SHOW_ALARMS));
        // a tela da chamada em andamento é do telefone padrão; o SMS padrão mostra as notificações
        TelecomManager telecom = c.getSystemService(TelecomManager.class);
        if (telecom != null && telecom.getDefaultDialerPackage() != null) {
            liberados.add(telecom.getDefaultDialerPackage());
        }
        for (String p : new String[]{camera(c), galeria(c)}) if (p != null) liberados.add(p);
        String sms = Telephony.Sms.getDefaultSmsPackage(c);
        if (sms != null) liberados.add(sms);
        for (String app : new Config(c).apps()) if (motivoBloqueio(app) == null) liberados.add(app);
    }

    private void juntar(Set<String> destino, Intent intent) {
        for (ResolveInfo r : pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)) {
            destino.add(r.activityInfo.packageName);
        }
    }

    /** Janelas que aparecem por cima dos aplicativos e não contam como troca de aplicativo. */
    boolean neutro(String pacote) {
        return pacote.equals("android") || pacote.equals("com.android.systemui") || teclados.contains(pacote);
    }

    boolean deveBloquear(String pacote) {
        if (neutro(pacote) || liberados.contains(pacote)) return false;
        if (telasIniciais.contains(pacote) || CONTORNOS.contains(pacote)) return true;
        // peças internas do sistema, sem ícone próprio, seguem livres
        return pm.getLaunchIntentForPackage(pacote) != null;
    }

    /** Por que o aplicativo não pode ser um dos 3 escolhidos, ou null se pode. */
    String motivoBloqueio(String pacote) {
        if (WHATSAPP.contains(pacote)) return null;
        if (REDES_SOCIAIS.contains(pacote)) return "Rede social";
        if (navegadores.contains(pacote)) return "Navegador (abre redes sociais)";
        if (CONTORNOS.contains(pacote)) return "Permite burlar o RetroCell";
        return null;
    }

    /** Câmera que veio com o celular, ou null. */
    static String camera(Context c) {
        return doSistema(c, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                "com.sec.android.app.camera", "com.google.android.GoogleCamera", "com.android.camera2",
                "com.android.camera", "com.motorola.camera3");
    }

    /** Galeria que veio com o celular, ou null. */
    static String galeria(Context c) {
        return doSistema(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
                "com.sec.android.gallery3d", "com.miui.gallery", "com.google.android.apps.photos",
                "com.google.android.apps.photosgo", "com.android.gallery3d");
    }

    /** Preferência pelos conhecidos; depois, qualquer um de fábrica que não seja rede social. */
    private static String doSistema(Context c, Intent intent, String... conhecidos) {
        PackageManager pm = c.getPackageManager();
        for (String p : conhecidos) if (pm.getLaunchIntentForPackage(p) != null) return p;
        for (ResolveInfo r : pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)) {
            ApplicationInfo a = r.activityInfo.applicationInfo;
            if ((a.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && !REDES_SOCIAIS.contains(a.packageName)
                    && pm.getLaunchIntentForPackage(a.packageName) != null) return a.packageName;
        }
        return null;
    }

    static CharSequence nome(Context c, String pacote) {
        PackageManager pm = c.getPackageManager();
        try {
            ApplicationInfo info = pm.getApplicationInfo(pacote, 0);
            return pm.getApplicationLabel(info);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}
