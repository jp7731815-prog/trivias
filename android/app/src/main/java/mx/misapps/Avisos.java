package mx.misapps;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import org.json.JSONArray;

/** Recordatorios del celular. La lista llega como [[hora en milisegundos, título, texto], ...]. */
public class Avisos extends BroadcastReceiver {
    private static final int TOPE = 101;

    private static PendingIntent cita(Context c, int i, String titulo, String texto) {
        Intent x = new Intent(c, Avisos.class).setAction("mx.misapps.AVISO." + i).putExtra("titulo", titulo).putExtra("texto", texto);
        return PendingIntent.getBroadcast(c, i, x, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void programar(Context c, String json) {
        try {
            JSONArray l = new JSONArray(json);
            c.getSharedPreferences("avisos", Context.MODE_PRIVATE).edit().putString("lista", json).apply();
            AlarmManager a = c.getSystemService(AlarmManager.class);
            for (int i = 0; i < TOPE; i++) a.cancel(cita(c, i, "", ""));
            for (int i = 0; i < Math.min(l.length(), TOPE); i++) {
                JSONArray x = l.getJSONArray(i);
                if (x.getLong(0) > System.currentTimeMillis())
                    a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, x.getLong(0), cita(c, i, x.getString(1), x.getString(2)));
            }
        } catch (Exception e) { /* lista mal escrita: se queda la anterior */ }
    }

    @Override public void onReceive(Context c, Intent i) {
        String titulo = i.getStringExtra("titulo");
        if (titulo == null) { // se reinició el celular o se actualizó la app
            SharedPreferences p = c.getSharedPreferences("avisos", Context.MODE_PRIVATE);
            programar(c, p.getString("lista", "[]"));
            String n = Nube.notas(c).getString("conf", "");
            if (!n.isEmpty()) Nube.poner(c, n);
            return;
        }
        mostrar(c, titulo, i.getStringExtra("texto"));
    }

    static void mostrar(Context c, String titulo, String texto) {
        NotificationManager n = c.getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel("avisos", "Recordatorios", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent abrir = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE);
        n.notify((titulo + texto).hashCode(), new Notification.Builder(c, "avisos").setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(titulo).setContentText(texto).setStyle(new Notification.BigTextStyle().bigText(texto)).setContentIntent(abrir).setAutoCancel(true).build());
    }
}
