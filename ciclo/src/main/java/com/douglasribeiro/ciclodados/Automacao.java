package com.douglasribeiro.ciclodados;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Uma automação: um par de palavras na notificação ("Desligar" / "Ativar") com ciclo, condições e horários
 * próprios. Cada uma tem a sua notificação; uma rotina da Samsung lê cada palavra.
 */
final class Automacao {

    /** Textos fixos que o app escreve nas notificações. Nenhuma palavra pode estar contida neles. */
    static final String TEXTOS_FIXOS = "pulso · até 00:00 · teste · reenviado · em funcionamento · "
            + "pausado até · pausar 1 h · retomar · pausar / retomar · iniciando · sinais às · após reiniciar · "
            + "tentar de novo · continuar · parar o pulso · pulso · pausado · "
            + Atualizacao.TITULO + " · " + Atualizacao.TEXTO + " · "
            + CicloService.ALERTA_TITULO + " · " + CicloService.ALERTA_OFF + " · " + CicloService.ALERTA_ON + " · "
            + CicloService.PERGUNTA_TITULO + " · " + CicloService.PERGUNTA_TEXTO;

    int id;
    String nome = "Dados móveis";
    String off = "Desligar", on = "Ativar";
    boolean ativo = true;
    boolean dados = true; // controla os dados móveis: respeitar, conferir, resumo
    int espera = 3, offMin = 15, onMin = 2;
    /** Quando sair da economia por uso do celular: ao acender a tela, só ao desbloquear, ou nunca. */
    static final String SAIR_TELA = "tela", SAIR_DESBLOQUEIO = "desbloqueio", SAIR_NUNCA = "nunca";
    String sair = SAIR_TELA;
    boolean wifi = true, carregando = true;
    /** Sem economia durante chamadas (ligação comum ou de app) e com o roteador Wi-Fi ligado. */
    boolean chamada = true, roteador = true;
    /** Sem economia tocando música/podcast ou com um envio/download grande em andamento. */
    boolean audio = true, transferencia = true;
    /** Sem economia conectado a estes aparelhos Bluetooth (endereços separados por vírgula). */
    boolean bluetooth = false;
    String btEnderecos = "", btNomes = "";
    /** Bateria baixa (e fora da tomada): troca o ciclo por um mais longo. */
    boolean bateria = false;
    int bateriaPct = 20, bateriaOff = 30, bateriaOn = 1;
    /** Volta ao normal alguns minutos antes do despertador. */
    boolean despertador = false;
    int despertadorMin = 5;
    List<Periodo> periodos = new ArrayList<>();

    /** Prefixo das chaves de estado desta automação. */
    String k() {
        return "a" + id + "_";
    }

    // ---------------- salvar ----------------

    JSONObject json() throws JSONException {
        return new JSONObject().put("id", id).put("nome", nome).put("off", off).put("on", on)
                .put("ativo", ativo).put("dados", dados).put("espera", espera).put("offMin", offMin)
                .put("onMin", onMin).put("sair", sair).put("wifi", wifi).put("carregando", carregando)
                .put("chamada", chamada).put("roteador", roteador)
                .put("audio", audio).put("transferencia", transferencia)
                .put("bluetooth", bluetooth).put("btEnderecos", btEnderecos).put("btNomes", btNomes)
                .put("bateria", bateria).put("bateriaPct", bateriaPct).put("bateriaOff", bateriaOff)
                .put("bateriaOn", bateriaOn).put("despertador", despertador).put("despertadorMin", despertadorMin)
                .put("periodos", Periodo.paraArray(periodos));
    }

    static Automacao de(JSONObject o) {
        Automacao a = new Automacao();
        a.id = o.optInt("id", 1);
        a.nome = o.optString("nome", a.nome);
        a.off = o.optString("off", a.off);
        a.on = o.optString("on", a.on);
        a.ativo = o.optBoolean("ativo", true);
        a.dados = o.optBoolean("dados", false);
        a.espera = o.optInt("espera", a.espera);
        a.offMin = o.optInt("offMin", a.offMin);
        a.onMin = o.optInt("onMin", a.onMin);
        a.sair = o.has("sair") ? o.optString("sair", SAIR_TELA)
                : (o.optBoolean("tela", true) ? SAIR_TELA : SAIR_NUNCA); // formato anterior
        a.wifi = o.optBoolean("wifi", true);
        a.carregando = o.optBoolean("carregando", true);
        a.chamada = o.optBoolean("chamada", true);
        a.roteador = o.optBoolean("roteador", true);
        a.audio = o.optBoolean("audio", true);
        a.transferencia = o.optBoolean("transferencia", true);
        a.bluetooth = o.optBoolean("bluetooth", false);
        a.btEnderecos = o.optString("btEnderecos", "");
        a.btNomes = o.optString("btNomes", "");
        a.bateria = o.optBoolean("bateria", false);
        a.bateriaPct = o.optInt("bateriaPct", a.bateriaPct);
        a.bateriaOff = o.optInt("bateriaOff", a.bateriaOff);
        a.bateriaOn = o.optInt("bateriaOn", a.bateriaOn);
        a.despertador = o.optBoolean("despertador", false);
        a.despertadorMin = o.optInt("despertadorMin", a.despertadorMin);
        a.periodos = Periodo.deArray(o.optJSONArray("periodos"));
        return a;
    }

    static synchronized List<Automacao> carregar(SharedPreferences p) {
        if (!p.contains("automacoes")) migrar(p);
        List<Automacao> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("automacoes", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(de(a.getJSONObject(i)));
        } catch (JSONException ignored) {
        }
        return l;
    }

    static synchronized void salvar(SharedPreferences p, List<Automacao> l) {
        JSONArray a = new JSONArray();
        try {
            for (Automacao x : l) a.put(x.json());
        } catch (JSONException ignored) {
        }
        p.edit().putString("automacoes", a.toString()).apply();
    }

    static Automacao porId(List<Automacao> l, int id) {
        for (Automacao a : l) if (a.id == id) return a;
        return null;
    }

    static int novoId(List<Automacao> l) {
        int m = 0;
        for (Automacao a : l) m = Math.max(m, a.id);
        return m + 1;
    }

    /** Converte a configuração de antes (uma automação só) na automação "Dados móveis". */
    private static void migrar(SharedPreferences p) {
        Automacao a = new Automacao();
        a.id = 1;
        a.dados = true;
        a.off = p.getString("palavra_off", "Desligar");
        a.on = p.getString("palavra_on", "Ativar");
        a.espera = p.getInt("wait_min", 3);
        a.offMin = p.getInt("off_min", 15);
        a.onMin = p.getInt("on_min", 2);
        a.sair = p.getBoolean("tela_interrompe", true) ? SAIR_TELA : SAIR_NUNCA;
        a.wifi = p.getBoolean("pular_wifi", true);
        a.carregando = p.getBoolean("pular_carregando", true);
        a.periodos = Periodo.carregar(p);
        SharedPreferences.Editor e = p.edit();
        String k = a.k();
        e.putInt(k + "step", 0);
        e.putString(k + "sinal", p.getString("sinal", "on"));
        if (p.contains("eco_dias")) e.putString(k + "eco_dias", p.getString("eco_dias", "{}"));
        if (p.getLong("eco_desde", 0) > 0) e.putLong(k + "eco_desde", p.getLong("eco_desde", 0));
        e.apply();
        List<Automacao> l = new ArrayList<>();
        l.add(a);
        salvar(p, l);
    }

    // ---------------- validação ----------------

    /**
     * Devolve o problema com as palavras das automações ATIVAS, ou null se estiver tudo certo.
     * Pode juntar palavras do mesmo tipo (ex.: economia "Dados OFF Wifi OFF" dispara as duas rotinas de
     * desligar). O proibido é um texto de economia conter uma palavra de normal, ou o contrário:
     * aí uma rotina liga e outra desliga ao mesmo tempo.
     */
    static String conflito(List<Automacao> l) {
        List<Automacao> ativas = new ArrayList<>();
        for (Automacao a : l) if (a.ativo) ativas.add(a);
        for (Automacao a : ativas) {
            String off = a.off.trim().toLowerCase(Locale.ROOT), on = a.on.trim().toLowerCase(Locale.ROOT);
            if (off.isEmpty() || on.isEmpty()) return "\"" + a.nome + "\": as duas palavras são obrigatórias.";
            if (off.equals(on)) return "\"" + a.nome + "\": as duas palavras são iguais.";
            for (String w : new String[]{a.off, a.on}) {
                if (TEXTOS_FIXOS.toLowerCase(Locale.ROOT).contains(w.trim().toLowerCase(Locale.ROOT))) {
                    return "\"" + w + "\" aparece nos textos que o app já escreve. Use outra palavra.";
                }
            }
            for (Automacao b : ativas) {
                String bOff = b.off.trim().toLowerCase(Locale.ROOT), bOn = b.on.trim().toLowerCase(Locale.ROOT);
                if (!bOn.isEmpty() && off.contains(bOn)) {
                    return "A economia de \"" + a.nome + "\" (\"" + a.off + "\") contém a palavra de normal \""
                            + b.on + "\"" + (a == b ? "" : " de \"" + b.nome + "\"")
                            + ". Uma rotina ligaria e outra desligaria ao mesmo tempo.";
                }
                if (!bOff.isEmpty() && on.contains(bOff)) {
                    return "O normal de \"" + a.nome + "\" (\"" + a.on + "\") contém a palavra de economia \""
                            + b.off + "\"" + (a == b ? "" : " de \"" + b.nome + "\"")
                            + ". Uma rotina ligaria e outra desligaria ao mesmo tempo.";
                }
            }
        }
        return null;
    }
}
