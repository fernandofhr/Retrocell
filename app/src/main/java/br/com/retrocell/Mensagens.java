package br.com.retrocell;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.telephony.SmsManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Agenda de contatos e SMS do próprio celular. Chamar fora da linha principal, exceto enviar(). */
final class Mensagens {
    static final String ACAO_ENVIADO = "br.com.retrocell.SMS_ENVIADO";

    static final class Sms {
        final String numero, nome, texto;
        final long data;

        Sms(String numero, String nome, String texto, long data) {
            this.numero = numero;
            this.nome = nome;
            this.texto = texto;
            this.data = data;
        }
    }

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

    static List<Sms> recebidas(Context c, int limite) {
        List<Sms> lista = new ArrayList<>();
        Map<String, String> nomes = new HashMap<>();
        String[] colunas = {Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE};
        try (Cursor q = c.getContentResolver().query(
                Telephony.Sms.Inbox.CONTENT_URI, colunas, null, null, Telephony.Sms.DATE + " DESC")) {
            while (q != null && q.moveToNext() && lista.size() < limite) {
                String numero = q.getString(0) == null ? "" : q.getString(0);
                String texto = q.getString(1) == null ? "" : q.getString(1);
                if (!nomes.containsKey(numero)) nomes.put(numero, nomeDe(c, numero));
                lista.add(new Sms(numero, nomes.get(numero), texto, q.getLong(2)));
            }
        }
        return lista;
    }

    static String nomeDe(Context c, String numero) {
        if (numero.isEmpty() || !pode(c, Manifest.permission.READ_CONTACTS)) return numero;
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(numero));
        try (Cursor q = c.getContentResolver().query(
                uri, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst() && q.getString(0) != null) return q.getString(0);
        } catch (IllegalArgumentException ignorado) {
            // remetentes que não são números de telefone
        }
        return numero;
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
