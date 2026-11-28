package com.douglasribeiro.ciclodados;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Confere tudo o que o Pulso precisa para funcionar e mostra o estado do celular agora. */
public class DiagnosticoActivity extends Activity {

    private static final String ROTINAS = "com.samsung.android.app.routines";

    private SharedPreferences prefs;
    private Ui ui;
    private LinearLayout checagens, estado, testes;
    private TextView versao;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean testando, recolocou;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = Registro.prefs(this);
        ui = new Ui(this);
        LinearLayout root = ui.raiz();
        ui.titulo(root, "Diagnóstico");

        ui.rotulo(root, "O que o Pulso precisa", "Na Samsung, confira também: Configurações → Bateria → "
                + "Limites de uso em segundo plano. O Pulso não pode estar em \"Apps em suspensão\" "
                + "nem em \"Apps em suspensão profunda\".");
        checagens = ui.cartao(root);

        ui.rotulo(root, "Celular agora", "Ligue o roteador ou faça uma chamada e toque em "
                + "\"Atualizar diagnóstico\" para ver se o Pulso percebe.");
        estado = ui.cartao(root);

        ui.rotulo(root, "Testar as rotinas de dados", "Manda a palavra de economia, confere se os dados "
                + "desligaram, depois manda a de normal e confere se religaram. A internet cai por uns "
                + "20 segundos. Para automações que não controlam os dados móveis, use os botões de teste "
                + "dentro da automação.");
        testes = ui.cartao(root);

        ui.rotulo(root, "Versão", "O Pulso procura versões novas sozinho a cada 12 horas, baixa em "
                + "segundo plano e avisa por notificação. Um toque instala por cima, sem perder as "
                + "configurações.");
        LinearLayout v = ui.cartao(root);
        versao = ui.texto("", 15, ui.texto);
        v.addView(versao);
        LinearLayout bv = new LinearLayout(this);
        bv.addView(ui.botao("Procurar atualização", this::procurar, false));
        bv.addView(ui.botao("Copiar link", () -> ui.copiar(Atualizacao.PAGINA), false));
        v.addView(bv);

        ui.rotulo(root, "Backup", "Copia todas as automações (palavras, tempos, condições e horários) "
                + "como texto. Guarde numa nota ou mande para você mesmo. Para restaurar, copie o texto e "
                + "toque em \"Restaurar\". Com o Pulso desligado, as automações atuais são substituídas.");
        LinearLayout bk = ui.cartao(root);
        LinearLayout bkb = new LinearLayout(this);
        bkb.addView(ui.botao("Copiar", () -> {
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                    android.content.ClipData.newPlainText("Backup do Pulso", Backup.exportar(prefs)));
            ui.toast("Backup copiado.");
        }, false));
        bkb.addView(ui.botao("Enviar", this::enviarBackup, false));
        bkb.addView(ui.botao("Restaurar", this::restaurar, false));
        bk.addView(bkb);

        root.addView(ui.botaoLargo("Atualizar diagnóstico", this::preencher, true));
        ui.mostrar(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        preencher();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void preencher() {
        checagens.removeAllViews();
        NotificationManager nm = getSystemService(NotificationManager.class);
        boolean ligado = prefs.getBoolean("enabled", false);
        List<Automacao> todas = Automacao.carregar(prefs);
        int ativas = 0;
        for (Automacao a : todas) if (a.ativo) ativas++;

        item(ligado, "Pulso ligado", ligado ? null : "Ligue na tela inicial.", null, null);

        // Conta a de estado e as de sinal: qualquer uma na barra quer dizer que o Pulso está publicando.
        boolean resumo = false;
        int sinais = 0;
        if (ligado) {
            try {
                for (StatusBarNotification s : nm.getActiveNotifications()) {
                    if (s.getId() == CicloService.RESUMO_ID) resumo = true;
                    else if (s.getId() >= CicloService.NOTIF_BASE && s.getId() < CicloService.NOTIF_BASE + 1000) sinais++;
                }
            } catch (RuntimeException ignored) {
            }
            if (!resumo && sinais == 0 && !recolocou) {
                // Nenhuma na barra (arrastada ou limpa): pede ao serviço para pôr de volta e confere de novo.
                recolocou = true;
                recolocar();
            }
        }
        boolean naBarra = resumo || sinais > 0;
        item(!ligado || naBarra, "Notificação do Pulso na barra",
                !ligado ? "Aparece quando o Pulso está ligado." : naBarra ? null
                        : "Não está aparecendo.", "Corrigir", this::recolocar);

        boolean notif = nm.areNotificationsEnabled();
        NotificationChannel ch = nm.getNotificationChannel("sinal");
        boolean canal = ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE;
        item(notif && canal, "Notificações permitidas",
                notif && canal ? null : "Sem elas as rotinas não recebem o sinal.",
                "Abrir", () -> abrir(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));

        boolean bateria = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        item(bateria, "Bateria \"Sem restrições\"",
                bateria ? null : "O Android pode atrasar ou parar os ciclos.", "Corrigir", this::pedirBateria);

        if (Build.VERSION.SDK_INT >= 28) {
            boolean restrito = getSystemService(ActivityManager.class).isBackgroundRestricted();
            item(!restrito, "Segundo plano liberado",
                    restrito ? "O app está restrito em segundo plano." : null, "Abrir", this::detalhesApp);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            boolean alarmes = getSystemService(AlarmManager.class).canScheduleExactAlarms();
            item(alarmes, "Alarmes no horário exato", alarmes ? null : "Os tempos podem atrasar.", null, null);
        }

        boolean rotinas = getPackageManager().getLaunchIntentForPackage(ROTINAS) != null;
        item(rotinas, "Modos e Rotinas da Samsung",
                rotinas ? null : "Não encontrado. O Pulso precisa dele (só celulares Samsung).",
                rotinas ? "Abrir" : null, rotinas ? () -> abrir(getPackageManager().getLaunchIntentForPackage(ROTINAS)) : null);

        item(ativas > 0, "Automações ativas: " + ativas, ativas > 0 ? null : "Crie ou ative uma automação.", null, null);
        String conflito = Automacao.conflito(todas);
        item(conflito == null, "Palavras sem conflito", conflito, null, null);


        estado.removeAllViews();
        linha(estado, "Tela", Aparelho.telaLigada(this)
                ? (Aparelho.bloqueado(this) ? "acesa, bloqueada" : "acesa, desbloqueada") : "apagada");
        linha(estado, "Carregando", Aparelho.carregando(this) ? "sim" : "não");
        linha(estado, "Rede em uso", Aparelho.rede(this));
        linha(estado, "Dados móveis", Aparelho.dadosLigados(this) ? "ligados" : "desligados");
        linha(estado, "Roteador Wi-Fi", Aparelho.roteadorLigado(this) ? "ligado" : "desligado");
        linha(estado, "Em chamada", Aparelho.emChamada(this) ? "sim" : "não");
        linha(estado, "Tocando áudio", Aparelho.tocandoAudio(this) ? "sim" : "não");
        int bat = Aparelho.bateria(this);
        linha(estado, "Bateria", bat >= 0 ? bat + "%" : "?");
        long desp = Aparelho.proximoDespertador(this);
        linha(estado, "Próximo despertador", desp > 0 ? dataHora(desp) : "nenhum");
        List<String> bt = Aparelho.btNomesConectados();
        linha(estado, "Bluetooth", bt.isEmpty() ? "nenhum (dos escolhidos)" : String.join(", ", bt));
        long pausa = prefs.getLong("pausa_ate", 0);
        if (pausa > System.currentTimeMillis()) linha(estado, "Pausa", "até " + CicloService.hora(pausa));

        testes.removeAllViews();
        boolean algum = false;
        for (Automacao a : todas) {
            if (!a.ativo || !a.dados) continue;
            algum = true;
            testes.addView(ui.botao("Testar \"" + a.nome + "\"", () -> testar(a), false));
        }
        if (!algum) {
            testes.addView(ui.texto("Nenhuma automação ativa controla os dados móveis.", 13, ui.suave));
        }

        String nova = Atualizacao.disponivel(this);
        versao.setText("Instalada: " + Atualizacao.nomeAtual(this)
                + (nova != null ? "\nDisponível: " + nova + (Atualizacao.pronta(this) != null ? " (baixada)" : "") : ""));
    }

    private void item(boolean bom, String titulo, String detalhe, String acao, Runnable r) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(0, ui.dp(6), 0, ui.dp(6));
        TextView ic = ui.texto(bom ? "✓" : "!", 16, 0xFFFFFFFF);
        ic.setTypeface(Typeface.DEFAULT_BOLD);
        ic.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(bom ? ui.ok : ui.alerta);
        ic.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28));
        lp.rightMargin = ui.dp(12);
        l.addView(ic, lp);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        txt.addView(ui.texto(titulo, 15, ui.texto));
        if (detalhe != null) txt.addView(ui.texto(detalhe, 12, bom ? ui.suave : ui.alerta));
        l.addView(txt);
        if (!bom && acao != null && r != null) l.addView(ui.botao(acao, r, false));
        checagens.addView(l);
    }

    private void linha(LinearLayout pai, String nome, String valor) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(0, ui.dp(4), 0, ui.dp(4));
        TextView n = ui.texto(nome, 15, ui.suave);
        n.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        l.addView(n);
        TextView v = ui.texto(valor, 15, ui.texto);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(v);
        pai.addView(l);
    }

    // ---------------- Teste da rotina ----------------

    private void testar(Automacao a) {
        if (!prefs.getBoolean("enabled", false)) {
            ui.toast("Ligue o Pulso primeiro.");
            return;
        }
        if (testando) {
            ui.toast("Já tem um teste em andamento.");
            return;
        }
        if (!Aparelho.dadosLigados(this)) {
            ui.toast("Os dados móveis já estão desligados. Ligue-os antes do teste.");
            return;
        }
        testando = true;
        TextView r = ui.texto("\"" + a.nome + "\": enviando \"" + a.off + "\"…", 14, ui.texto);
        r.setPadding(0, ui.dp(8), 0, 0);
        testes.addView(r);
        enviar(CicloService.ACTION_TESTE_OFF, a);
        h.postDelayed(() -> {
            boolean desligou = !Aparelho.dadosLigados(this);
            r.append(desligou ? "\n✓ dados desligaram." : "\n✗ dados NÃO desligaram: confira a rotina de \"" + a.off + "\".");
            r.append("\nEnviando \"" + a.on + "\"…");
            enviar(CicloService.ACTION_TESTE_ON, a);
            h.postDelayed(() -> {
                boolean religou = Aparelho.dadosLigados(this);
                r.append(religou ? "\n✓ dados religaram." : "\n✗ dados NÃO religaram: confira a rotina de \"" + a.on + "\".");
                r.append(desligou && religou ? "\nTudo certo!" : "");
                r.setTextColor(desligou && religou ? ui.ok : ui.alerta);
                testando = false;
            }, 20_000);
        }, 20_000);
    }

    private void enviar(String action, Automacao a) {
        startForegroundService(new Intent(this, CicloService.class).setAction(action)
                .putExtra(CicloService.EXTRA_ID, a.id));
    }

    // ---------------- Outros ----------------

    private void procurar() {
        ui.toast("Procurando…");
        Atualizacao.verificar(this, true, erro -> {
            if (erro != null) {
                ui.toast(erro);
                return;
            }
            String nova = Atualizacao.disponivel(this);
            if (nova == null) ui.toast("Você já está na versão mais recente.");
            else startActivity(new Intent(this, InstalarActivity.class));
            preencher();
        });
    }

    private static String dataHora(long t) {
        long hoje = System.currentTimeMillis();
        String dia = new java.text.SimpleDateFormat("dd/MM", java.util.Locale.ROOT).format(new java.util.Date(t));
        String d0 = new java.text.SimpleDateFormat("dd/MM", java.util.Locale.ROOT).format(new java.util.Date(hoje));
        return (dia.equals(d0) ? "hoje" : dia) + " " + CicloService.hora(t);
    }

    private void enviarBackup() {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Backup do Pulso")
                .putExtra(Intent.EXTRA_TEXT, Backup.exportar(prefs));
        abrir(Intent.createChooser(i, "Enviar backup"));
    }

    private void restaurar() {
        if (prefs.getBoolean("enabled", false)) {
            ui.toast("Desligue o Pulso antes de restaurar.");
            return;
        }
        android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
        CharSequence t = null;
        if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
            t = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
        }
        List<Automacao> novas;
        try {
            novas = Backup.ler(t != null ? t.toString() : null);
        } catch (IllegalArgumentException e) {
            ui.toast(e.getMessage());
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Restaurar " + novas.size() + (novas.size() == 1 ? " automação?" : " automações?"))
                .setMessage("As automações atuais serão substituídas.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Restaurar", (d, w) -> {
                    Automacao.salvar(prefs, novas);
                    Registro.add(this, "Backup restaurado (" + novas.size() + ").");
                    ui.toast("Restaurado.");
                    preencher();
                })
                .show();
    }

    /** Pede ao serviço para recolocar a notificação de estado e confere de novo. */
    private void recolocar() {
        if (!prefs.getBoolean("enabled", false)) return;
        try {
            startForegroundService(new Intent(this, CicloService.class).setAction(CicloService.ACTION_REAVALIAR));
        } catch (RuntimeException ignored) {
        }
        h.postDelayed(this::preencher, 1500);
    }

    private void pedirBateria() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            detalhesApp();
        }
    }

    private void detalhesApp() {
        abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private void abrir(Intent i) {
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            ui.toast("Não consegui abrir.");
        }
    }
}
