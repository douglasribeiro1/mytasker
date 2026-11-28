package com.douglasribeiro.ciclodados;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Resultado da instalação que o Pulso tentou fazer sozinho. Se o Android quiser confirmação, vira aviso. */
public class AtualizacaoReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_SUCCESS) return; // o app é substituído; o BootReceiver retoma
        if (st != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Registro.add(context, "Instalação automática não concluiu (" + st + (msg != null ? ": " + msg : "") + ").");
        } else {
            int id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
            if (id >= 0) {
                try {
                    context.getPackageManager().getPackageInstaller().abandonSession(id);
                } catch (RuntimeException ignored) {
                }
            }
        }
        Atualizacao.avisar(context);
    }
}
