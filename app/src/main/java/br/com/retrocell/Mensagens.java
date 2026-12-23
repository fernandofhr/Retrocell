package br.com.retrocell;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.provider.ContactsContract;
import android.telephony.SmsManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Contatos e envio de SMS. Chamar contatos() fora da linha principal. */
final class Mensagens {
    static final String ACAO_ENVIADO = "br.com.retrocell.SMS_ENVIADO";

    static final class Contato {
        final String nome, numero;

        Contato(String nome, String numero) {
            this.nome = nome;
            this.numero = numero;
        }
    }

    private Mensagens() {}

    static boolean pode(Context c, String permissao) {
        return c.checkSelfPermission(permissao) == PackageManager.PERMISSION_GRANTED;
    }

    static List<Contato> contatos(Context c) {
        List<Contato> lista = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        String nome = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME;
        String numero = ContactsContract.CommonDataKinds.Phone.NUMBER;
        try (Cursor q = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{nome, numero}, null, null, nome + " COLLATE LOCALIZED ASC")) {
            while (q != null && q.moveToNext()) {
                String n = q.getString(0), t = q.getString(1);
                if (n == null || t == null) continue;
                if (vistos.add(n + "|" + t.replaceAll("[^0-9+]", ""))) lista.add(new Contato(n, t));
            }
        }
        return lista;
    }

    /** O resultado de cada parte volta pelo aviso ACAO_ENVIADO. Devolve quantas partes foram. */
    static int enviar(Context c, String numero, String texto) {
        SmsManager sms = Build.VERSION.SDK_INT >= 31
                ? c.getSystemService(SmsManager.class) : SmsManager.getDefault();
        ArrayList<String> partes = sms.divideMessage(texto);
        ArrayList<PendingIntent> avisos = new ArrayList<>();
        for (int i = 0; i < partes.size(); i++) {
            Intent aviso = new Intent(ACAO_ENVIADO).setPackage(c.getPackageName());
            avisos.add(PendingIntent.getBroadcast(c, i, aviso, PendingIntent.FLAG_IMMUTABLE));
        }
        sms.sendMultipartTextMessage(numero, null, partes, avisos, null);
        return partes.size();
    }
}
