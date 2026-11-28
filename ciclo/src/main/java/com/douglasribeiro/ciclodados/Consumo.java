package com.douglasribeiro.ciclodados;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Iterator;
import java.util.Locale;
import java.util.TreeSet;

/**
 * Quanto a bateria cai por hora com a tela apagada e fora da tomada: em economia × normal.
 * O tempo é cortado em trechos a cada evento (tela, tomada, sinal). Cada trecho conta para o tipo que
 * tinha quando começou. Trechos com a tela acesa ou carregando não contam. Guarda 8 dias.
 */
final class Consumo {

    private static final int NADA = 0, ECONOMIA = 1, NORMAL = 2;
    private static final long TRECHO_MAX = 6 * 3_600_000L;
    /** Abaixo disto, ainda não dá para comparar. */
    private static final long MINIMO_MS = 2 * 3_600_000L;

    private Consumo() {
    }

    /** Fecha o trecho em andamento e abre outro com o estado de agora. economia = algum sinal de economia ativo. */
    static synchronized void marcar(Context c, boolean economia) {
        SharedPreferences p = Registro.prefs(c);
        long agora = System.currentTimeMillis();
        int nivel = Aparelho.bateria(c);
        long t0 = p.getLong("cons_t", 0);
        int n0 = p.getInt("cons_nivel", -1), tipo0 = p.getInt("cons_tipo", NADA);
        if (t0 > 0 && tipo0 != NADA && n0 >= 0 && nivel >= 0 && agora > t0 && agora - t0 < TRECHO_MAX && n0 >= nivel) {
            somar(p, t0, tipo0, n0 - nivel, agora - t0);
        }
        int tipo = nivel < 0 || Aparelho.telaLigada(c) || Aparelho.carregando(c) ? NADA : economia ? ECONOMIA : NORMAL;
        p.edit().putLong("cons_t", agora).putInt("cons_nivel", nivel).putInt("cons_tipo", tipo).apply();
    }

    /** Pulso desligado: para de medir. */
    static synchronized void parar(Context c) {
        Registro.prefs(c).edit().remove("cons_t").remove("cons_nivel").remove("cons_tipo").apply();
    }

    private static void somar(SharedPreferences p, long t0, int tipo, int pct, long ms) {
        JSONObject dias = ler(p);
        String dia = new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date(t0));
        JSONArray v = dias.optJSONArray(dia);
        try {
            if (v == null) v = new JSONArray().put(0).put(0L).put(0).put(0L);
            int i = tipo == ECONOMIA ? 0 : 2;
            v.put(i, v.optInt(i) + pct);
            v.put(i + 1, v.optLong(i + 1) + ms);
            dias.put(dia, v);
        } catch (JSONException ignored) {
        }
        TreeSet<String> ks = new TreeSet<>();
        for (Iterator<String> it = dias.keys(); it.hasNext(); ) ks.add(it.next());
        while (ks.size() > 8) dias.remove(ks.pollFirst());
        p.edit().putString("cons_dias", dias.toString()).apply();
    }

    /** Resumo dos últimos 7 dias. */
    static String resumo(Context c) {
        JSONObject dias = ler(Registro.prefs(c));
        Calendar cal = Calendar.getInstance();
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        int ePct = 0, nPct = 0;
        long eMs = 0, nMs = 0;
        for (int i = 0; i < 7; i++) {
            JSONArray v = dias.optJSONArray(f.format(cal.getTime()));
            if (v != null) {
                ePct += v.optInt(0);
                eMs += v.optLong(1);
                nPct += v.optInt(2);
                nMs += v.optLong(3);
            }
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        if (eMs < MINIMO_MS || nMs < MINIMO_MS) {
            return "Coletando dados: " + Estatistica.duracao(eMs) + " em economia e " + Estatistica.duracao(nMs)
                    + " normal, com a tela apagada. Precisa de 2 h de cada.";
        }
        double e = ePct / (eMs / 3_600_000.0), n = nPct / (nMs / 3_600_000.0);
        String r = "Em economia: " + taxa(e) + "\nNormal: " + taxa(n);
        if (n > 0 && e < n) r += "\nA economia gasta " + Math.round(100 - 100 * e / n) + "% menos.";
        return r;
    }

    private static String taxa(double v) {
        return String.format(new Locale("pt", "BR"), "%.1f%% por hora", v);
    }

    private static JSONObject ler(SharedPreferences p) {
        try {
            return new JSONObject(p.getString("cons_dias", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }
}
