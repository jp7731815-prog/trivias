package mx.misapps;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Mi Servicio: revisa de vez en cuando si cambió el rol, aunque la app esté cerrada, y vuelve a poner los recordatorios. */
public class Nube extends JobService {
    private static final int TAREA = 7;
    private static final Locale MX = new Locale("es", "MX");

    static SharedPreferences notas(Context c) { return c.getSharedPreferences("nube", MODE_PRIVATE); }

    /** conf: {url, yo, dia, hr, v, mios:["fecha|hora|servicio"]}. Sin url se deja de revisar. */
    static void poner(Context c, String conf) {
        try {
            String url = new JSONObject(conf).optString("url");
            notas(c).edit().putString("conf", conf).apply();
            JobScheduler j = c.getSystemService(JobScheduler.class);
            if (url.isEmpty()) j.cancel(TAREA);
            else if (j.getPendingJob(TAREA) == null)
                j.schedule(new JobInfo.Builder(TAREA, new ComponentName(c, Nube.class)).setPeriodic(15 * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
        } catch (Exception e) { /* configuración mal escrita */ }
    }

    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> { try { revisar(); } catch (Exception e) { /* sin internet: será la próxima */ } jobFinished(p, false); }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return true; }

    private static String norm(String s) { return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("[\\u0300-\\u036f]", "").toLowerCase(MX).trim(); }

    private static boolean toca(String personas, String yo) {
        if (yo.isEmpty()) return false;
        for (String n : personas.split(",|\\s+y\\s+")) if (norm(n).equals(norm(yo))) return true;
        return false;
    }

    private static JSONArray cita(long t, String a, String b) { return new JSONArray().put(t).put(a).put(b); }

    private void revisar() throws Exception {
        String antes = notas(this).getString("conf", "");
        JSONObject f = new JSONObject(antes);
        HttpURLConnection h = (HttpURLConnection) new URL(f.getString("url")).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        h.setUseCaches(false);
        if (h.getResponseCode() != 200) return;
        JSONObject r = new JSONObject(new JSONObject(new String(MainActivity.leer(h.getInputStream()), StandardCharsets.UTF_8))
            .getJSONObject("fields").getJSONObject("datos").getString("stringValue"));
        if (r.getLong("v") <= f.optLong("v")) return;

        Set<String> tenia = new HashSet<>();
        JSONArray m = f.optJSONArray("mios");
        for (int i = 0; m != null && i < m.length(); i++) tenia.add(m.getString(i));
        String yo = f.optString("yo");
        int dia = f.optInt("dia"), hr = f.optInt("hr");
        long ya = System.currentTimeMillis();
        List<JSONArray> l = new ArrayList<>();
        List<String> nuevos = new ArrayList<>();
        JSONArray mios = new JSONArray(), s = r.getJSONArray("s");
        for (int i = 0; i < s.length(); i++) {
            JSONArray x = s.getJSONArray(i);
            if (!toca(x.getString(3), yo)) continue;
            Date d = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(x.getString(0) + " " + x.getString(1));
            String clave = x.getString(0) + "|" + x.getString(1) + "|" + x.getString(2), nota = x.optString(4);
            String q = new SimpleDateFormat("EEEE, d 'de' MMMM", MX).format(d);
            q = q.substring(0, 1).toUpperCase(MX) + q.substring(1) + " a las " + new SimpleDateFormat("h:mm a", MX).format(d);
            mios.put(clave);
            if (!tenia.remove(clave) && d.getTime() > ya) nuevos.add(x.getString(2) + ": " + q);
            String t = "Te toca: " + x.getString(2);
            if (!nota.isEmpty()) q += " " + nota;
            if (dia > 0) {
                Calendar c = Calendar.getInstance();
                c.setTime(d);
                c.set(Calendar.HOUR_OF_DAY, 19);
                c.set(Calendar.MINUTE, 0);
                c.add(Calendar.DAY_OF_MONTH, -dia);
                if (c.getTimeInMillis() > ya) l.add(cita(c.getTimeInMillis(), t, q));
            }
            if (hr > 0 && d.getTime() - hr * 3600000L > ya) l.add(cita(d.getTime() - hr * 3600000L, t, q));
        }
        boolean quitaron = false;
        String hoy = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        for (String k : tenia) if (k.substring(0, 10).compareTo(hoy) >= 0) quitaron = true;
        Collections.sort(l, (a, b) -> Long.compare(a.optLong(0), b.optLong(0)));
        // Si la app se abrió mientras tanto, ella ya puso lo más nuevo
        if (!antes.equals(notas(this).getString("conf", ""))) return;
        Avisos.programar(this, new JSONArray(l.subList(0, Math.min(l.size(), 100))).toString());
        notas(this).edit().putString("conf", f.put("v", r.getLong("v")).put("mios", mios).toString()).apply();
        if (!nuevos.isEmpty()) Avisos.mostrar(this, nuevos.size() == 1 ? "Te toca un servicio nuevo" : "Te tocan " + nuevos.size() + " servicios nuevos", String.join("\n", nuevos));
        else if (quitaron) Avisos.mostrar(this, "Cambió tu servicio", "Abre Mi Servicio para ver cómo quedó el rol.");
    }
}
