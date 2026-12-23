package br.com.retrocell;

import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.widget.Toast;

import java.time.ZonedDateTime;

/**
 * Percebe qual aplicativo está aberto e volta para o celular antigo quando ele não está liberado.
 * Usa "Acesso ao uso" (qual aplicativo abriu) e "Sobrepor a outros apps" (poder voltar para a tela
 * do RetroCell). Não tem acesso ao conteúdo da tela.
 */
public final class VigiaService extends Service {
    private static final String CANAL = "vigia";
    private static final String TROCA = "br.com.retrocell.TROCA";
    private static final long INTERVALO = 300;

    private final Handler relogio = new Handler(Looper.getMainLooper());
    private Config config;
    private Regras regras;
    private UsageStatsManager uso;
    private PowerManager energia;
    private KeyguardManager bloqueio;
    private String atual;
    private long lidoAte;
    private int semDono;
    private boolean apagou;

    private final Runnable olhar = new Runnable() {
        @Override
        public void run() {
            long ate = config.ativoAte();
            if (ate == 0) {
                Escudo.esconder();
                config.terminou();
                Silencio.desligar(VigiaService.this, config);
                if (!config.vigiar()) stopSelf();
                return;
            }
            config.valendo(ate);
            Silencio.ligar(VigiaService.this, config);
            if (!energia.isInteractive()) return;
            if (!bloqueio.isKeyguardLocked()) {
                lerAplicativoAtual();
                decidir();
            }
            relogio.postDelayed(this, INTERVALO);
        }
    };

    private void decidir() {
        boolean meu = getPackageName().equals(atual);
        if (!meu || RetroActivity.visivel) semDono = 0;
        if (MainActivity.visivel) {
            Escudo.voltar(this);
        } else if (RetroActivity.visivel) {
            Escudo.mostrar(this);
        } else if (Escudo.esperandoLiberado()) {
            return;
        } else if (meu) {
            // o aparelho saiu da frente e o sistema ainda não contou para quem: pode ser uma chamada
            // chegando, então espera um pouco antes de voltar por cima
            if (++semDono * INTERVALO > 1_800) Escudo.voltar(this);
        } else if (atual == null || regras.deveBloquear(atual)) {
            Escudo.voltar(this);
        } else if (!Escudo.firme()) {
            Escudo.esconder();
        }
    }

    /** O sistema avisa a cada minuto com a tela ligada: é assim que o modo começa na hora certa. */
    private final BroadcastReceiver avisos = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                // na ligação, a tela apaga ao encostar no rosto: não conta
                apagou = getSystemService(AudioManager.class).getMode() == AudioManager.MODE_NORMAL;
                return;
            }
            relogioAoDesbloquear();
            recomecar();
            if (Intent.ACTION_TIME_TICK.equals(i.getAction())) avisarAntes();
        }
    };

    private void relogioAoDesbloquear() {
        if (!apagou || !energia.isInteractive() || bloqueio.isKeyguardLocked()) return;
        apagou = false;
        if (config.ativoAte() == 0) return;
        RetroActivity.mostrarRelogio();
        Escudo.segurar(this);
    }

    /** Início ou recentes apertados dentro de um aplicativo liberado: volta ao aparelho na hora. */
    private final BroadcastReceiver gestos = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String motivo = i.getStringExtra("reason");
            if (motivo == null || !(motivo.contains("home") || motivo.contains("recent"))) return;
            if (config.ativoAte() > 0 && !RetroActivity.visivel) Escudo.segurar(c);
        }
    };

    /** Liga ou desliga o vigia conforme a configuração. */
    static void sincronizar(Context c) {
        Intent i = new Intent(c, VigiaService.class);
        try {
            if (new Config(c).vigiar() && permissoesOk(c)) c.startForegroundService(i);
            else {
                c.stopService(i);
                Config config = new Config(c);
                config.terminou();
                Silencio.desligar(c, config);
            }
        } catch (IllegalStateException ignorado) {
            // o Android recusou iniciar agora; tenta de novo quando o RetroCell for aberto
        }
    }

    static boolean permissoesOk(Context c) {
        return podeVerUso(c) && Settings.canDrawOverlays(c);
    }

    static boolean podeVerUso(Context c) {
        AppOpsManager ops = c.getSystemService(AppOpsManager.class);
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                == AppOpsManager.MODE_ALLOWED;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        config = new Config(this);
        regras = new Regras(this);
        uso = getSystemService(UsageStatsManager.class);
        energia = getSystemService(PowerManager.class);
        bloqueio = getSystemService(KeyguardManager.class);
        lidoAte = System.currentTimeMillis() - 60 * 60_000;
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(avisos, f);
        IntentFilter t = new IntentFilter(TROCA);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(avisos, t, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(avisos, t);
        IntentFilter g = new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(gestos, g, Context.RECEIVER_EXPORTED);
        else registerReceiver(gestos, g);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        try {
            startForeground(1, notificacao());
        } catch (IllegalStateException e) { // recusado em segundo plano: volta quando o RetroCell for aberto
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!config.vigiar() || !permissoesOk(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        recomecar();
        return START_STICKY;
    }

    private void recomecar() {
        relogio.removeCallbacks(olhar);
        if (config.ativoAte() > 0) regras.atualizar();
        olhar.run();
        marcarProximaTroca();
    }

    /** Com a tela apagada não há aviso a cada minuto: um alarme garante a hora de começar e terminar. */
    private void marcarProximaTroca() {
        long quando = config.ativoAte();
        if (quando == 0) {
            ZonedDateTime p = config.proximoInicio();
            if (p == null) return;
            quando = p.toInstant().toEpochMilli();
        }
        PendingIntent aviso = PendingIntent.getBroadcast(this, 0, new Intent(TROCA).setPackage(getPackageName()),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando + 500, aviso);
    }

    private void avisarAntes() {
        ZonedDateTime p = config.ativoAte() > 0 ? null : config.proximoInicio();
        if (p == null) return;
        long falta = p.toInstant().toEpochMilli() - System.currentTimeMillis();
        if (falta > 4 * 60_000 && falta <= 5 * 60_000) {
            Toast.makeText(this, "O RetroCell começa em 5 minutos", Toast.LENGTH_LONG).show();
        }
    }

    private void lerAplicativoAtual() {
        long agora = System.currentTimeMillis();
        if (agora < lidoAte) lidoAte = agora - 60_000; // o relógio foi atrasado
        UsageEvents eventos = uso.queryEvents(lidoAte, agora);
        if (eventos == null) return;
        UsageEvents.Event e = new UsageEvents.Event();
        while (eventos.hasNextEvent()) {
            eventos.getNextEvent(e);
            if (e.getEventType() != UsageEvents.Event.ACTIVITY_RESUMED) continue;
            if (!regras.neutro(e.getPackageName())) atual = e.getPackageName();
        }
        // relê os últimos segundos, porque o sistema pode registrar com atraso
        lidoAte = Math.max(lidoAte, agora - 3_000);
    }

    private Notification notificacao() {
        NotificationChannel canal = new NotificationChannel(CANAL, "RetroCell habilitado",
                NotificationManager.IMPORTANCE_MIN);
        canal.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(canal);
        PendingIntent abrir = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CANAL)
                .setSmallIcon(R.drawable.icone_aviso)
                .setContentTitle("RetroCell habilitado")
                .setContentText("Cuidando dos seus horários")
                .setContentIntent(abrir)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        relogio.removeCallbacksAndMessages(null);
        Escudo.esconder();
        unregisterReceiver(avisos);
        unregisterReceiver(gestos);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
