package br.daniel.ditado;

import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Atalhos "frase = texto", um por linha. Java puro, testado no computador. */
class Snippets {
    private static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase().replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static String[] parse(String line) {
        int at = line.indexOf('=');
        if (at < 0) return null;
        String name = line.substring(0, at).trim(), value = line.substring(at + 1).trim();
        return plain(name).length() == 0 || value.length() == 0 ? null : new String[]{name, value};
    }

    /** Texto do atalho quando o ditado inteiro é só a frase (com ou sem "atalho" antes); senão null. */
    static String whole(String list, String spoken) {
        String said = plain(spoken);
        for (String line : list.split("\\r?\\n")) {
            String[] s = parse(line);
            if (s != null && (said.equals(plain(s[0])) || said.equals("atalho " + plain(s[0])))) return s[1];
        }
        return null;
    }

    /** No meio de uma frase, só troca quando a pessoa fala "atalho" antes, para não enviar dado sem querer. */
    static String inline(String list, String text) {
        for (String line : list.split("\\r?\\n")) {
            String[] s = parse(line);
            if (s == null) continue;
            text = Pattern.compile("\\batalho[,:]?\\s+" + Pattern.quote(s[0]) + "(?![\\p{L}\\p{N}])",
                            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                    .matcher(text).replaceAll(Matcher.quoteReplacement(s[1]));
        }
        return text;
    }
}
