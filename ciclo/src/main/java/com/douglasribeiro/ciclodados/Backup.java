package com.douglasribeiro.ciclodados;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Exporta e importa as automações (palavras, tempos, condições e horários) como texto. */
final class Backup {

    private Backup() {
    }

    static String exportar(SharedPreferences p) {
        try {
            JSONArray l = new JSONArray();
            for (Automacao a : Automacao.carregar(p)) l.put(a.json());
            return new JSONObject().put("pulso", 1).put("automacoes", l).toString(2);
        } catch (JSONException e) {
            return "";
        }
    }

    /** Lê o texto colado. Devolve as automações ou lança IllegalArgumentException com o motivo. */
    static List<Automacao> ler(String texto) {
        if (texto == null || texto.trim().isEmpty()) throw new IllegalArgumentException("Nada copiado.");
        JSONArray l;
        try {
            String t = texto.trim();
            l = t.startsWith("[") ? new JSONArray(t) : new JSONObject(t).getJSONArray("automacoes");
        } catch (JSONException e) {
            throw new IllegalArgumentException("O texto copiado não é um backup do Pulso.");
        }
        List<Automacao> r = new ArrayList<>();
        for (int i = 0; i < l.length(); i++) {
            JSONObject o = l.optJSONObject(i);
            if (o == null) continue;
            Automacao a = Automacao.de(o);
            if (Automacao.porId(r, a.id) != null) a.id = Automacao.novoId(r);
            r.add(a);
        }
        if (r.isEmpty()) throw new IllegalArgumentException("O backup não tem automações.");
        String erro = Automacao.conflito(r);
        if (erro != null) throw new IllegalArgumentException(erro);
        return r;
    }
}
