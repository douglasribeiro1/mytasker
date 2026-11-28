package com.douglasribeiro.ciclodados;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Atualização automática pelo GitHub (Releases do repositório público):
 * confere a cada 12 h, baixa o APK novo em segundo plano e avisa com uma notificação.
 * Um toque abre o instalador do Android. Se o próprio Pulso instalou a versão atual (Android 12+),
 * o Android pode instalar as próximas sem perguntar; aí o Pulso instala sozinho com a tela apagada.
 */
final class Atualizacao {

    static final String PAGINA = "https://github.com/douglasribeiro1/mytasker/releases/latest";
    private static final String API = "https://api.github.com/repos/douglasribeiro1/mytasker/releases/latest";
    private static final long INTERVALO = 12 * 3_600_000L;
    private static final long REPETIR_DOWNLOAD = 30 * 60_000L;

    static final String CANAL = "atualizacao";
    static final int NOTIF_ID = 9000;
    static final String TITULO = "Nova versão do Pulso";
    static final String TEXTO = "Toque para instalar";
    /** Resultado da instalação feita sem perguntar (vai para o AtualizacaoReceiver). */
    static final String ACAO_STATUS = "com.douglasribeiro.ciclodados.ATUALIZACAO_STATUS";

    private static volatile boolean baixando;

    interface Fim {
        /** erro != null se não deu para consultar. */
        void pronto(String erro);
    }

    private Atualizacao() {
    }

    /** Número da versão deste app ("1.0.21" → 21). */
    static int atual(Context c) {
        try {
            return numero(c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
        } catch (Exception e) {
            return 0;
        }
    }

    static String nomeAtual(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    static int numero(String v) {
        if (v == null) return 0;
        String[] partes = v.replaceAll("[^0-9.]", "").split("\\.");
        try {
            return Integer.parseInt(partes[partes.length - 1]);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Versão nova disponível (nome), ou null. */
    static String disponivel(Context c) {
        SharedPreferences p = Registro.prefs(c);
        String v = p.getString("upd_versao", null);
        return v != null && numero(v) > atual(c) ? v : null;
    }

    static String link(Context c) {
        return Registro.prefs(c).getString("upd_url", PAGINA);
    }

    /** APK da versão nova já baixado e conferido, ou null. */
    static File pronta(Context c) {
        SharedPreferences p = Registro.prefs(c);
        String caminho = p.getString("upd_arquivo", null);
        String versao = p.getString("upd_arquivo_versao", null);
        if (caminho == null || numero(versao) <= atual(c)) return null;
        File f = new File(caminho);
        return f.isFile() ? f : null;
    }

    static String versaoPronta(Context c) {
        return Registro.prefs(c).getString("upd_arquivo_versao", "");
    }

    /** Chamado pelo serviço e pelo app: confere (no máximo a cada 12 h), baixa e avisa. Não bloqueia. */
    static void automatico(Context c) {
        Context app = c.getApplicationContext();
        limparVelhos(app);
        verificar(app, false, erro -> baixarSePreciso(app, false, null));
    }

    /** Consulta em segundo plano. Sem forcar, no máximo a cada 12 h. */
    static void verificar(Context c, boolean forcar, Fim fim) {
        SharedPreferences p = Registro.prefs(c);
        long agora = System.currentTimeMillis();
        if (!forcar && agora - p.getLong("upd_quando", 0) < INTERVALO) {
            if (fim != null) fim.pronto(null);
            return;
        }
        Handler ui = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String erro = null;
            HttpURLConnection con = null;
            try {
                con = (HttpURLConnection) new URL(API).openConnection();
                con.setConnectTimeout(10_000);
                con.setReadTimeout(10_000);
                con.setRequestProperty("Accept", "application/vnd.github+json");
                int code = con.getResponseCode();
                if (code == 404) {
                    erro = "Nenhuma versão publicada ainda.";
                } else if (code != 200) {
                    erro = "O GitHub respondeu " + code + ".";
                } else {
                    JSONObject o = new JSONObject(ler(con.getInputStream()));
                    String versao = o.optString("tag_name", "").replaceFirst("^v", "");
                    String url = o.optString("html_url", PAGINA);
                    String apk = null;
                    long tamanho = 0;
                    JSONArray assets = o.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject as = assets.getJSONObject(i);
                            String u = as.optString("browser_download_url", "");
                            if (u.endsWith(".apk")) {
                                url = u;
                                apk = u;
                                tamanho = as.optLong("size", 0);
                            }
                        }
                    }
                    SharedPreferences.Editor e = p.edit().putString("upd_versao", versao).putString("upd_url", url)
                            .putLong("upd_tamanho", tamanho).putLong("upd_quando", System.currentTimeMillis());
                    if (apk != null) e.putString("upd_apk", apk);
                    else e.remove("upd_apk");
                    e.apply();
                }
            } catch (Exception e) {
                erro = "Sem conexão com o GitHub.";
            } finally {
                if (con != null) con.disconnect();
            }
            String e = erro;
            if (fim != null) ui.post(() -> fim.pronto(e));
        }).start();
    }

    /**
     * Se há versão nova e ela ainda não foi baixada, baixa. Quando fica pronta, avisa (uma vez por versão)
     * ou instala sozinha, se o Android deixar. forcar = ignora a espera entre tentativas.
     */
    static void baixarSePreciso(Context c, boolean forcar, Fim fim) {
        SharedPreferences p = Registro.prefs(c);
        String nova = disponivel(c);
        if (nova == null) {
            if (fim != null) fim.pronto("Você já está na versão mais recente.");
            return;
        }
        if (pronta(c) != null) {
            aoFicarPronta(c);
            if (fim != null) fim.pronto(null);
            return;
        }
        String url = p.getString("upd_apk", null);
        long agora = System.currentTimeMillis();
        if (url == null || baixando || (!forcar && agora - p.getLong("upd_tentativa", 0) < REPETIR_DOWNLOAD)) {
            if (fim != null) fim.pronto(url == null ? "Essa versão não tem APK para baixar." : "Baixando…");
            return;
        }
        baixando = true;
        p.edit().putLong("upd_tentativa", agora).apply();
        long esperado = p.getLong("upd_tamanho", 0);
        Handler ui = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String erro = null;
            File pasta = new File(c.getFilesDir(), "atualizacao");
            File parcial = new File(pasta, "baixando.apk");
            File destino = new File(pasta, "Pulso-" + nova + ".apk");
            HttpURLConnection con = null;
            try {
                if (!pasta.isDirectory() && !pasta.mkdirs()) throw new IllegalStateException("pasta");
                con = (HttpURLConnection) new URL(url).openConnection();
                con.setConnectTimeout(15_000);
                con.setReadTimeout(30_000);
                con.setInstanceFollowRedirects(true);
                if (con.getResponseCode() != 200) throw new IllegalStateException("http " + con.getResponseCode());
                long total = 0;
                try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(parcial)) {
                    byte[] b = new byte[16384];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        out.write(b, 0, n);
                        total += n;
                        if (total > 50L * 1024 * 1024) throw new IllegalStateException("grande demais");
                    }
                }
                if (esperado > 0 && total != esperado) throw new IllegalStateException("incompleto");
                // Confere que é o Pulso e que é mais novo. A assinatura o próprio Android confere ao instalar.
                PackageInfo info = c.getPackageManager().getPackageArchiveInfo(parcial.getPath(), 0);
                long atualCode = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
                if (info == null || !c.getPackageName().equals(info.packageName)
                        || info.getLongVersionCode() <= atualCode) {
                    throw new IllegalStateException("apk inválido");
                }
                for (File velho : pasta.listFiles()) if (!velho.equals(parcial)) velho.delete();
                if (!parcial.renameTo(destino)) throw new IllegalStateException("renomear");
                p.edit().putString("upd_arquivo", destino.getPath()).putString("upd_arquivo_versao", nova).apply();
                Registro.add(c, "Versão " + nova + " baixada.");
            } catch (Exception e) {
                parcial.delete();
                erro = "Não deu para baixar agora. Tento de novo mais tarde.";
            } finally {
                if (con != null) con.disconnect();
                baixando = false;
            }
            String e = erro;
            ui.post(() -> {
                if (e == null) aoFicarPronta(c);
                if (fim != null) fim.pronto(e);
            });
        }).start();
    }

    /** Versão baixada: tenta instalar sem perguntar (só se o Android deixar); senão, avisa uma vez. */
    private static void aoFicarPronta(Context c) {
        SharedPreferences p = Registro.prefs(c);
        String v = versaoPronta(c);
        if (v.equals(p.getString("upd_avisada", ""))) return;
        if (podeSemPerguntar(c) && !Aparelho.telaLigada(c) && !v.equals(p.getString("upd_silenciosa", ""))) {
            p.edit().putString("upd_silenciosa", v).apply();
            try {
                Registro.add(c, "Instalando a versão " + v + " sozinho.");
                instalar(c, pronta(c), PendingIntent.getBroadcast(c, 0,
                        new Intent(c, AtualizacaoReceiver.class).setAction(ACAO_STATUS),
                        PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
                return;
            } catch (Exception e) {
                Registro.add(c, "Instalação automática falhou: " + e.getClass().getSimpleName() + ".");
            }
        }
        avisar(c);
    }

    /** Notificação "Nova versão do Pulso · Toque para instalar". */
    static void avisar(Context c) {
        SharedPreferences p = Registro.prefs(c);
        String v = versaoPronta(c);
        if (pronta(c) == null) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CANAL, "Atualizações",
                NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent abrir = PendingIntent.getActivity(c, 30,
                new Intent(c, InstalarActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(TITULO)
                .setContentText(TEXTO + " (" + v + ")")
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build();
        nm.notify(NOTIF_ID, n);
        p.edit().putString("upd_avisada", v).apply();
    }

    /** Android 12+ e a versão atual foi instalada pelo próprio Pulso: o Android pode atualizar sem perguntar. */
    private static boolean podeSemPerguntar(Context c) {
        if (Build.VERSION.SDK_INT < 31) return false;
        try {
            if (!c.getPackageManager().canRequestPackageInstalls()) return false;
            String quem = c.getPackageManager().getInstallSourceInfo(c.getPackageName()).getInstallingPackageName();
            return c.getPackageName().equals(quem);
        } catch (Exception e) {
            return false;
        }
    }

    /** Abre uma sessão do instalador do Android com o APK e confirma. O resultado vai para status. */
    static void instalar(Context c, File apk, PendingIntent status) throws Exception {
        if (apk == null) throw new IllegalStateException("sem arquivo");
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(c.getPackageName());
        sp.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31) {
            sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int id = pi.createSession(sp);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("pulso.apk", 0, apk.length())) {
                byte[] b = new byte[65536];
                int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
                s.fsync(out);
            }
            s.commit(status.getIntentSender());
        } catch (Exception e) {
            try {
                pi.abandonSession(id);
            } catch (RuntimeException ignored) {
            }
            throw e;
        }
    }

    /** Já instalou: apaga o arquivo e o aviso. */
    static void limparVelhos(Context c) {
        SharedPreferences p = Registro.prefs(c);
        String caminho = p.getString("upd_arquivo", null);
        if (caminho == null) return;
        if (numero(p.getString("upd_arquivo_versao", null)) > atual(c)) return;
        new File(caminho).delete();
        p.edit().remove("upd_arquivo").remove("upd_arquivo_versao").remove("upd_avisada")
                .remove("upd_silenciosa").apply();
        c.getSystemService(NotificationManager.class).cancel(NOTIF_ID);
    }

    private static String ler(InputStream in) throws Exception {
        try (InputStream is = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            int n;
            while ((n = is.read(b)) > 0) out.write(b, 0, n);
            return out.toString("UTF-8");
        }
    }
}
