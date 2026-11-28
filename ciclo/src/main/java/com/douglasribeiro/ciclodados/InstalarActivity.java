package com.douglasribeiro.ciclodados;

import android.app.Activity;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Instala a versão baixada: libera "instalar apps" uma vez, abre o instalador do Android e mostra o resultado. */
public class InstalarActivity extends Activity {

    private static final String ACAO = "com.douglasribeiro.ciclodados.INSTALAR_STATUS";

    private Ui ui;
    private TextView titulo, estado;
    private Button botao;
    private boolean instalando, registrado;

    private final BroadcastReceiver status = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirmar = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirmar != null) {
                    try {
                        startActivity(confirmar);
                        return;
                    } catch (RuntimeException ignored) {
                    }
                }
                falhou("O Android não abriu o instalador.");
            } else if (st == PackageInstaller.STATUS_SUCCESS) {
                estado.setText("Atualizado.");
            } else if (st == PackageInstaller.STATUS_FAILURE_ABORTED) {
                instalando = false;
                estado.setText("Instalação cancelada.");
                mostrarBotao("Instalar", InstalarActivity.this::passo);
            } else if (st == PackageInstaller.STATUS_FAILURE_CONFLICT || st == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
                falhou("Esta versão foi assinada com outra chave. Baixe pelo link e instale do zero.");
            } else {
                String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                falhou("Não deu para instalar" + (msg != null ? " (" + msg + ")" : "") + ".");
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ui = new Ui(this);
        LinearLayout root = ui.raiz();
        ui.titulo(root, "Atualização");
        LinearLayout c = ui.cartao(root);
        titulo = ui.texto("", 18, ui.texto);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        c.addView(titulo);
        estado = ui.texto("", 14, ui.suave);
        estado.setPadding(0, ui.dp(6), 0, ui.dp(6));
        c.addView(estado);
        botao = ui.botao("", () -> { }, true);
        c.addView(botao);
        ui.mostrar(root);

        IntentFilter f = new IntentFilter(ACAO);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(status, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(status, f);
        registrado = true;
        getSystemService(NotificationManager.class).cancel(Atualizacao.NOTIF_ID);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!instalando) passo();
    }

    @Override
    protected void onDestroy() {
        if (registrado) unregisterReceiver(status);
        super.onDestroy();
    }

    /** Decide o próximo passo: baixar, liberar a permissão ou instalar. */
    private void passo() {
        String nova = Atualizacao.disponivel(this);
        if (nova == null && Atualizacao.pronta(this) == null) {
            titulo.setText("Pulso " + Atualizacao.nomeAtual(this));
            estado.setText("Você já está na versão mais recente.");
            mostrarBotao("Fechar", this::finish);
            return;
        }
        if (Atualizacao.pronta(this) == null) {
            titulo.setText("Pulso " + nova);
            estado.setText("Baixando…");
            botao.setVisibility(View.GONE);
            Atualizacao.baixarSePreciso(this, true, erro -> {
                if (isFinishing()) return;
                if (Atualizacao.pronta(this) != null) {
                    passo();
                } else if (!"Baixando…".equals(erro)) {
                    estado.setText(erro != null ? erro : "Não deu para baixar agora.");
                    mostrarBotao("Abrir o link", () -> abrir(new Intent(Intent.ACTION_VIEW,
                            Uri.parse(Atualizacao.link(this)))));
                }
            });
            return;
        }
        titulo.setText("Pulso " + Atualizacao.versaoPronta(this));
        if (!getPackageManager().canRequestPackageInstalls()) {
            estado.setText("Permita que o Pulso instale as próprias atualizações. É só uma vez.");
            mostrarBotao("Permitir", () -> abrir(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()))));
            return;
        }
        instalar();
    }

    private void instalar() {
        instalando = true;
        estado.setText("Abrindo o instalador…");
        botao.setVisibility(View.GONE);
        try {
            Intent i = new Intent(ACAO).setPackage(getPackageName());
            PendingIntent pi = PendingIntent.getBroadcast(this, 1, i,
                    PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Atualizacao.instalar(this, Atualizacao.pronta(this), pi);
        } catch (Exception e) {
            falhou("Não deu para abrir o instalador.");
        }
    }

    private void falhou(String msg) {
        instalando = false;
        estado.setText(msg);
        estado.setTextColor(ui.alerta);
        mostrarBotao("Abrir o link", () -> abrir(new Intent(Intent.ACTION_VIEW, Uri.parse(Atualizacao.link(this)))));
    }

    private void mostrarBotao(String texto, Runnable r) {
        botao.setText(texto);
        botao.setOnClickListener(v -> r.run());
        botao.setVisibility(View.VISIBLE);
    }

    private void abrir(Intent i) {
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            ui.toast("Não consegui abrir.");
        }
    }
}
