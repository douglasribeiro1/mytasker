package com.douglasribeiro.ciclodados;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Criar ou editar uma automação: nome, palavras (copiáveis), ciclo, condições e horários. */
public class AutomacaoActivity extends Activity {

    static final String EXTRA_ID = "id";

    private SharedPreferences prefs;
    private Ui ui;
    private Automacao a;
    private boolean nova;
    private List<Periodo> periodos;

    private EditText nome, palavraOff, palavraOn, espera, off, on;
    private CheckBox ativo, dados, wifi, carregando, chamada, roteador, audio, transferencia, bluetooth,
            bateria, despertador;
    private EditText bateriaPct, bateriaOff, bateriaOn, despertadorMin;
    private String btEnd = "", btNom = "";
    private TextView btResumo;
    private static final int REQ_BT = 7;
    private RadioGroup sair;
    private RadioButton sairTela, sairDesbloqueio, sairNunca;
    private LinearLayout lista;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = Registro.prefs(this);
        ui = new Ui(this);
        int id = getIntent().getIntExtra(EXTRA_ID, -1);
        List<Automacao> todas = Automacao.carregar(prefs);
        a = Automacao.porId(todas, id);
        nova = a == null;
        if (nova) {
            a = new Automacao();
            a.id = Automacao.novoId(todas);
            a.nome = "";
            a.off = "";
            a.on = "";
            a.dados = false;
            a.wifi = false;
            a.carregando = false;
        }
        periodos = new ArrayList<>(a.periodos);
        montar();
    }

    private void montar() {
        LinearLayout root = ui.raiz();
        ui.titulo(root, nova ? "Nova automação" : a.nome);

        LinearLayout c = ui.cartao(root);
        nome = ui.campo(c, "Nome", a.nome);
        nome.setHint("Ex.: Wi-Fi");
        ativo = ui.caixa(c, "Automação ativa", a.ativo);

        ui.rotulo(root, "Palavras da notificação", "Cada palavra vira o título da notificação desta "
                + "automação. Copie e cole cada uma na condição \"Notificação recebida\" da rotina "
                + "correspondente em Modos e Rotinas.\n\n"
                + "Pode juntar palavras para disparar várias rotinas de uma vez (ex.: economia \"Dados OFF "
                + "Wifi OFF\", normal \"Dados ON Wifi ON\").\n\n"
                + "O texto de economia não pode conter uma palavra de normal, nem o contrário (ex.: "
                + "\"Desligar Wi-Fi\" contém \"ligar Wi-Fi\"). Automações desativadas não contam.\n\n"
                + "O nome da automação é só para você: não aparece na notificação.");
        LinearLayout p = ui.cartao(root);
        palavraOff = ui.campoCopiavel(p, "Economia (a rotina desliga)", a.off);
        palavraOff.setHint("Ex.: Desligar Wi-Fi");
        palavraOn = ui.campoCopiavel(p, "Normal (a rotina religa)", a.on);
        palavraOn.setHint("Ex.: Religar Wi-Fi");

        ui.rotulo(root, "Ciclo padrão", "Vale fora dos horários da lista. A tela apaga, o Pulso espera, "
                + "manda a economia, depois o normal, e repete.\n\nEspera 0 = a economia começa assim que a "
                + "tela apaga.");
        LinearLayout t = ui.cartao(root);
        espera = ui.numero(t, "Espera após apagar a tela (min)", a.espera);
        off = ui.numero(t, "Economia (min)", a.offMin);
        on = ui.numero(t, "Normal (min)", a.onMin);

        ui.rotulo(root, "Sair da economia", "Volta ao normal enquanto durar qualquer uma destas situações.\n\n"
                + "Ao usar o celular:\n"
                + "• Ao acender a tela: qualquer toque na tela volta ao normal.\n"
                + "• Ao desbloquear: olhar as horas não interrompe.\n"
                + "• Nunca: o ciclo segue mesmo com o celular em uso.\n\n"
                + "Também:\n"
                + "• Chamadas: ligação comum, WhatsApp, Meet e outros.\n"
                + "• Música ou podcast: qualquer app tocando áudio, mesmo com a tela apagada.\n"
                + "• Envio ou download: antes de cortar, o Pulso mede o tráfego por 10 s. Se estiver "
                + "passando muita coisa (backup, vídeo subindo), adia de 2 em 2 min, no máximo 30 min.\n"
                + "• Bluetooth: só os aparelhos que você escolher (o carro, um fone).\n\n"
                + "Se a rotina desliga o Wi-Fi, não marque \"No Wi-Fi\".");
        LinearLayout cSusp = ui.cartao(root);
        cSusp.addView(subtitulo("Ao usar o celular", false));
        sair = new RadioGroup(this);
        sairTela = radio(sair, "Ao acender a tela");
        sairDesbloqueio = radio(sair, "Ao desbloquear");
        sairNunca = radio(sair, "Nunca");
        sair.check(Automacao.SAIR_DESBLOQUEIO.equals(a.sair) ? sairDesbloqueio.getId()
                : Automacao.SAIR_NUNCA.equals(a.sair) ? sairNunca.getId() : sairTela.getId());
        cSusp.addView(sair);
        cSusp.addView(subtitulo("Também", true));
        chamada = ui.caixa(cSusp, "Em chamadas", a.chamada);
        audio = ui.caixa(cSusp, "Tocando música ou podcast", a.audio);
        transferencia = ui.caixa(cSusp, "Enviando ou baixando arquivos", a.transferencia);
        wifi = ui.caixa(cSusp, "No Wi-Fi", a.wifi);
        carregando = ui.caixa(cSusp, "Carregando", a.carregando);
        roteador = ui.caixa(cSusp, "Com o roteador ligado", a.roteador);
        bluetooth = ui.caixa(cSusp, "Com Bluetooth conectado", a.bluetooth);
        LinearLayout btExtra = sub(cSusp, bluetooth);
        btEnd = a.btEnderecos;
        btNom = a.btNomes;
        btResumo = ui.texto("", 13, ui.suave);
        btExtra.addView(btResumo);
        btExtra.addView(ui.botao("Escolher aparelhos", this::pedirBt, false));
        mostrarBt();

        ui.rotulo(root, "Ajustes automáticos", "• Bateria baixa: fora da tomada e abaixo da porcentagem, "
                + "o ciclo padrão troca pelo ciclo daqui (economia mais longa).\n"
                + "• Despertador: alguns minutos antes do alarme do relógio, volta ao normal, para as "
                + "mensagens da madrugada chegarem antes de você acordar. Vale mesmo nos horários de "
                + "economia.");
        LinearLayout cAjuste = ui.cartao(root);
        bateria = ui.caixa(cAjuste, "Bateria baixa: ciclo mais longo", a.bateria);
        LinearLayout batExtra = sub(cAjuste, bateria);
        bateriaPct = ui.numero(batExtra, "Abaixo de (%)", a.bateriaPct);
        bateriaOff = ui.numero(batExtra, "Economia (min)", a.bateriaOff);
        bateriaOn = ui.numero(batExtra, "Normal (min)", a.bateriaOn);
        despertador = ui.caixa(cAjuste, "Normal antes do despertador", a.despertador);
        LinearLayout despExtra = sub(cAjuste, despertador);
        despertadorMin = ui.numero(despExtra, "Minutos antes", a.despertadorMin);

        ui.rotulo(root, "Dados móveis", "Marque se esta automação liga e desliga os dados móveis. Aí o "
                + "Pulso confere cada sinal (reenvia e avisa com som se a rotina falhar), pergunta se você "
                + "quer parar quando os dados são desligados por fora e mostra o tempo em economia.");
        LinearLayout cDados = ui.cartao(root);
        dados = ui.caixa(cDados, "Controla os dados móveis", a.dados);

        ui.rotulo(root, "Horários", "Fora dos horários vale o ciclo padrão. Se dois se sobrepõem, vale o "
                + "primeiro da lista (use ↑ para reordenar).");
        LinearLayout h = ui.cartao(root);
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        h.addView(lista);
        h.addView(ui.botao("+ Adicionar horário", () -> editarPeriodo(-1), false));
        desenharPeriodos();

        root.addView(ui.botao("Salvar", this::salvar, true));

        if (!nova) {
            ui.rotulo(root, "Testar", "Manda a palavra agora, para ver se a rotina reage. Salve antes; "
                    + "o Pulso precisa estar ligado.");
            LinearLayout teste = new LinearLayout(this);
            teste.addView(ui.botao("Enviar economia", () -> testar(CicloService.ACTION_TESTE_OFF), false));
            teste.addView(ui.botao("Enviar normal", () -> testar(CicloService.ACTION_TESTE_ON), false));
            root.addView(teste);
            Button excluir = ui.botao("Excluir automação", this::excluir, false);
            excluir.setTextColor(ui.alerta);
            root.addView(excluir);
        }
        ui.mostrar(root);
    }

    private void salvar() {
        Integer w = Ui.ler(espera, 0, 120), vOff = Ui.ler(off, 1, 1440), vOn = Ui.ler(on, 1, 1440);
        if (w == null || vOff == null || vOn == null) {
            ui.toast("Tempos inválidos: espera 0–120 min; economia e normal 1–1440 min.");
            return;
        }
        Integer bPct = Ui.ler(bateriaPct, 1, 99), bOff = Ui.ler(bateriaOff, 1, 1440), bOn = Ui.ler(bateriaOn, 1, 1440);
        if (bateria.isChecked() && (bPct == null || bOff == null || bOn == null)) {
            ui.toast("Bateria baixa: porcentagem 1–99; economia e normal 1–1440 min.");
            return;
        }
        Integer dMin = Ui.ler(despertadorMin, 1, 120);
        if (despertador.isChecked() && dMin == null) {
            ui.toast("Despertador: de 1 a 120 minutos antes.");
            return;
        }
        if (bluetooth.isChecked() && btEnd.isEmpty()) {
            ui.toast("Escolha pelo menos um aparelho Bluetooth.");
            return;
        }
        String n = nome.getText().toString().trim();
        if (n.isEmpty()) {
            ui.toast("Dê um nome à automação.");
            return;
        }
        List<Automacao> todas = Automacao.carregar(prefs);
        Automacao antiga = Automacao.porId(todas, a.id);
        String offAntes = antiga != null ? antiga.off : "", onAntes = antiga != null ? antiga.on : "";
        a.nome = n;
        a.off = palavraOff.getText().toString().trim();
        a.on = palavraOn.getText().toString().trim();
        a.ativo = ativo.isChecked();
        a.dados = dados.isChecked();
        a.espera = w;
        a.offMin = vOff;
        a.onMin = vOn;
        int s = sair.getCheckedRadioButtonId();
        a.sair = s == sairDesbloqueio.getId() ? Automacao.SAIR_DESBLOQUEIO
                : s == sairNunca.getId() ? Automacao.SAIR_NUNCA : Automacao.SAIR_TELA;
        a.wifi = wifi.isChecked();
        a.carregando = carregando.isChecked();
        a.chamada = chamada.isChecked();
        a.roteador = roteador.isChecked();
        a.audio = audio.isChecked();
        a.transferencia = transferencia.isChecked();
        a.bluetooth = bluetooth.isChecked();
        a.btEnderecos = btEnd;
        a.btNomes = btNom;
        a.bateria = bateria.isChecked();
        if (bPct != null) a.bateriaPct = bPct;
        if (bOff != null) a.bateriaOff = bOff;
        if (bOn != null) a.bateriaOn = bOn;
        a.despertador = despertador.isChecked();
        if (dMin != null) a.despertadorMin = dMin;
        a.periodos = periodos;
        if (antiga != null) todas.set(todas.indexOf(antiga), a);
        else todas.add(a);
        String erro = Automacao.conflito(todas);
        if (erro != null) {
            ui.toast(erro);
            return;
        }
        boolean trocouPalavras = antiga != null && (!offAntes.equals(a.off) || !onAntes.equals(a.on));
        if (trocouPalavras && "off".equals(prefs.getString(a.k() + "sinal", "on"))) {
            ui.toast("Esta automação está em economia agora. Pause o Pulso antes de trocar as palavras.");
            return;
        }
        Automacao.salvar(prefs, todas);
        Registro.add(this, "Automação \"" + a.nome + "\" salva.");
        avisarServico();
        ui.toast(trocouPalavras || nova ? "Salvo. Agora crie/atualize as rotinas com essas palavras." : "Salvo.");
        finish();
    }

    /** Subtítulo dentro de um quadro; separado = com uma linha fina acima. */
    private View subtitulo(String texto, boolean separado) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        if (separado) {
            View linha = new View(this);
            linha.setBackgroundColor(ui.borda);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(1));
            lp.setMargins(0, ui.dp(10), 0, ui.dp(10));
            l.addView(linha, lp);
        }
        TextView t = ui.texto(texto, 13, ui.suave);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(t);
        return l;
    }

    /** Campos extras que só aparecem com a caixa marcada. */
    private LinearLayout sub(LinearLayout pai, CheckBox c) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(ui.dp(32), 0, 0, ui.dp(6));
        l.setVisibility(c.isChecked() ? View.VISIBLE : View.GONE);
        pai.addView(l);
        c.setOnCheckedChangeListener((b, on) -> l.setVisibility(on ? View.VISIBLE : View.GONE));
        return l;
    }

    // ---------------- Bluetooth ----------------

    private void mostrarBt() {
        btResumo.setText(btNom.isEmpty() ? "Nenhum aparelho escolhido." : btNom.replace(",", ", "));
    }

    private void pedirBt() {
        if (!Aparelho.btPermitido(this)) {
            requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
            return;
        }
        escolherBt();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode != REQ_BT) return;
        if (Aparelho.btPermitido(this)) escolherBt();
        else ui.toast("Sem a permissão de Bluetooth o Pulso não vê os aparelhos.");
    }

    private void escolherBt() {
        List<String> ends = new ArrayList<>(), nomes = new ArrayList<>();
        try {
            android.bluetooth.BluetoothAdapter ad =
                    getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
            if (ad != null) {
                for (android.bluetooth.BluetoothDevice d : ad.getBondedDevices()) {
                    ends.add(d.getAddress());
                    String n = d.getName();
                    nomes.add(n != null ? n.replace(",", " ") : d.getAddress());
                }
            }
        } catch (RuntimeException e) {
            ui.toast("Não consegui ler os aparelhos Bluetooth.");
            return;
        }
        if (ends.isEmpty()) {
            ui.toast("Nenhum aparelho pareado. Pareie o carro ou o fone nas configurações de Bluetooth.");
            return;
        }
        List<String> atuais = java.util.Arrays.asList(btEnd.split(","));
        boolean[] marcado = new boolean[ends.size()];
        for (int i = 0; i < ends.size(); i++) marcado[i] = atuais.contains(ends.get(i));
        new AlertDialog.Builder(this)
                .setTitle("Aparelhos Bluetooth")
                .setMultiChoiceItems(nomes.toArray(new String[0]), marcado, (d, i, v) -> marcado[i] = v)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("OK", (d, w) -> {
                    StringBuilder e = new StringBuilder(), n = new StringBuilder();
                    for (int i = 0; i < ends.size(); i++) {
                        if (!marcado[i]) continue;
                        if (e.length() > 0) {
                            e.append(',');
                            n.append(',');
                        }
                        e.append(ends.get(i));
                        n.append(nomes.get(i));
                    }
                    btEnd = e.toString();
                    btNom = n.toString();
                    mostrarBt();
                })
                .show();
    }

    private RadioButton radio(RadioGroup g, String texto) {
        RadioButton r = new RadioButton(this);
        r.setText(texto);
        r.setTextColor(ui.texto);
        ui.tingir(r);
        r.setId(View.generateViewId());
        g.addView(r);
        return r;
    }

    private void excluir() {
        new AlertDialog.Builder(this)
                .setTitle("Excluir \"" + a.nome + "\"?")
                .setMessage("Se estiver em economia, o app manda a palavra de normal antes de remover. "
                        + "As rotinas na Samsung você apaga lá.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Excluir", (d, w) -> {
                    List<Automacao> todas = Automacao.carregar(prefs);
                    Automacao x = Automacao.porId(todas, a.id);
                    if (x != null) todas.remove(x);
                    Automacao.salvar(prefs, todas);
                    Registro.add(this, "Automação \"" + a.nome + "\" excluída.");
                    avisarServico();
                    finish();
                })
                .show();
    }

    private void testar(String action) {
        if (!prefs.getBoolean("enabled", false)) {
            ui.toast("Ligue o Pulso primeiro.");
            return;
        }
        startForegroundService(new Intent(this, CicloService.class).setAction(action)
                .putExtra(CicloService.EXTRA_ID, a.id));
        ui.toast("Sinal enviado. Veja se a rotina reagiu.");
    }

    private void avisarServico() {
        if (prefs.getBoolean("enabled", false)) {
            startForegroundService(new Intent(this, CicloService.class).setAction(CicloService.ACTION_REAVALIAR));
        }
    }

    // ---------------- Horários ----------------

    private void desenharPeriodos() {
        lista.removeAllViews();
        if (periodos.isEmpty()) {
            TextView t = ui.texto("Nenhum horário.", 14, ui.suave);
            t.setPadding(0, ui.dp(8), 0, ui.dp(8));
            lista.addView(t);
            return;
        }
        for (int i = 0; i < periodos.size(); i++) {
            Periodo p = periodos.get(i);
            final int idx = i;
            LinearLayout linha = new LinearLayout(this);
            linha.setGravity(Gravity.CENTER_VERTICAL);
            linha.setPadding(0, ui.dp(10), 0, ui.dp(10));
            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView n = ui.texto((p.ativo ? "" : "(desativado) ") + p.nome, 16, p.ativo ? ui.texto : ui.suave);
            n.setTypeface(Typeface.DEFAULT_BOLD);
            txt.addView(n);
            txt.addView(ui.texto(p.textoDias() + " · " + p.textoHorario() + "\n" + p.textoModo(), 13, ui.suave));
            linha.addView(txt);
            linha.setOnClickListener(v -> editarPeriodo(idx));
            if (i > 0) {
                linha.addView(ui.botao("↑", () -> {
                    periodos.add(idx - 1, periodos.remove(idx));
                    desenharPeriodos();
                }, false));
            }
            lista.addView(linha);
        }
    }

    private void editarPeriodo(int idx) {
        Periodo p = idx >= 0 ? periodos.get(idx) : new Periodo();
        final int[] ini = {p.ini}, fim = {p.fim};

        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);

        EditText nomeP = ui.campo(f, "Nome", idx >= 0 ? p.nome : "Madrugada");

        f.addView(ui.texto("Dias", 13, ui.suave));
        LinearLayout dias = new LinearLayout(this);
        CheckBox[] cbs = new CheckBox[7];
        for (int i = 0; i < 7; i++) {
            cbs[i] = new CheckBox(this);
            cbs[i].setText(Periodo.LETRAS[i]);
            cbs[i].setChecked((p.dias & (1 << i)) != 0);
            ui.tingir(cbs[i]);
            dias.addView(cbs[i]);
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.addView(dias);
        f.addView(hs);

        LinearLayout horas = new LinearLayout(this);
        Button bIni = new Button(this), bFim = new Button(this);
        bIni.setAllCaps(false);
        bFim.setAllCaps(false);
        bIni.setText("Início " + Periodo.hhmm(ini[0]));
        bFim.setText("Fim " + Periodo.hhmm(fim[0]));
        bIni.setOnClickListener(v -> new TimePickerDialog(this, (tp, hh, mm) -> {
            ini[0] = hh * 60 + mm;
            bIni.setText("Início " + Periodo.hhmm(ini[0]));
        }, ini[0] / 60, ini[0] % 60, true).show());
        bFim.setOnClickListener(v -> new TimePickerDialog(this, (tp, hh, mm) -> {
            fim[0] = hh * 60 + mm;
            bFim.setText("Fim " + Periodo.hhmm(fim[0]));
        }, fim[0] / 60, fim[0] % 60, true).show());
        horas.addView(bIni);
        horas.addView(bFim);
        f.addView(horas);
        f.addView(ui.texto("Início igual ao fim: o dia todo.", 12, ui.suave));

        f.addView(ui.texto("\nO que fazer nesse horário", 13, ui.suave));
        RadioGroup modo = new RadioGroup(this);
        RadioButton rEco = new RadioButton(this), rCiclo = new RadioButton(this), rNormal = new RadioButton(this);
        rEco.setText("Economia o tempo todo (mesmo com a tela acesa)");
        rEco.setId(View.generateViewId());
        rCiclo.setText("Ciclo com tempos próprios");
        rCiclo.setId(View.generateViewId());
        rNormal.setText("Sem ciclo (tudo normal)");
        rNormal.setId(View.generateViewId());
        ui.tingir(rEco);
        ui.tingir(rCiclo);
        ui.tingir(rNormal);
        modo.addView(rEco);
        modo.addView(rCiclo);
        modo.addView(rNormal);
        f.addView(modo);

        LinearLayout tempos = new LinearLayout(this);
        tempos.setOrientation(LinearLayout.VERTICAL);
        EditText offP = ui.numero(tempos, "Economia (min)", p.off);
        EditText onP = ui.numero(tempos, "Normal (min)", p.on);
        f.addView(tempos);
        modo.setOnCheckedChangeListener((g, id) -> tempos.setVisibility(id == rCiclo.getId() ? View.VISIBLE : View.GONE));
        modo.check(Periodo.CICLO.equals(p.modo) ? rCiclo.getId()
                : Periodo.NORMAL.equals(p.modo) ? rNormal.getId() : rEco.getId());
        tempos.setVisibility(Periodo.CICLO.equals(p.modo) ? View.VISIBLE : View.GONE);

        CheckBox ativoP = new CheckBox(this);
        ui.tingir(ativoP);
        ativoP.setText("Horário ativo");
        ativoP.setChecked(p.ativo);
        f.addView(ativoP);

        ScrollView sv = new ScrollView(this);
        sv.addView(f);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(idx >= 0 ? "Editar horário" : "Novo horário")
                .setView(sv)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("OK", null);
        if (idx >= 0) {
            b.setNeutralButton("Excluir", (d, w) -> {
                periodos.remove(idx);
                desenharPeriodos();
            });
        }
        AlertDialog d = b.create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int mask = 0;
            for (int i = 0; i < 7; i++) if (cbs[i].isChecked()) mask |= 1 << i;
            if (mask == 0) {
                ui.toast("Escolha pelo menos um dia.");
                return;
            }
            String m = modo.getCheckedRadioButtonId() == rCiclo.getId() ? Periodo.CICLO
                    : modo.getCheckedRadioButtonId() == rNormal.getId() ? Periodo.NORMAL : Periodo.ECONOMIA;
            Integer vOff = Ui.ler(offP, 1, 1440), vOn = Ui.ler(onP, 1, 1440);
            if (Periodo.CICLO.equals(m) && (vOff == null || vOn == null)) {
                ui.toast("Tempos inválidos: 1 a 1440 min.");
                return;
            }
            String nn = nomeP.getText().toString().trim();
            p.nome = nn.isEmpty() ? "Horário" : nn;
            p.dias = mask;
            p.ini = ini[0];
            p.fim = fim[0];
            p.modo = m;
            if (vOff != null) p.off = vOff;
            if (vOn != null) p.on = vOn;
            p.ativo = ativoP.isChecked();
            if (idx < 0) periodos.add(p);
            desenharPeriodos();
            ui.toast("Lembre de tocar em Salvar.");
            d.dismiss();
        }));
        d.show();
    }
}
