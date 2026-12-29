package br.daniel.ditado;

import java.io.*;
import java.net.*;
import org.json.*;

/** Chamadas à API da Groq. Sem dependências do Android, para poder ser testada no computador. */
public class Groq {
    static String base = "https://api.groq.com/openai/v1";
    static final String[] MODELS = {"openai/gpt-oss-120b", "openai/gpt-oss-20b"};
    static final String RULES =
        "Você é um editor de ditado em português do Brasil. Recebe um JSON com 'campo' (texto já escrito na caixa) "
      + "e 'ditado' (transcrição da fala). Devolva SOMENTE o texto final completo que deve ficar na caixa.\n"
      + "- Sem comando de edição, mantenha 'campo' como está e acrescente o ditado ao final.\n"
      + "- Obedeça comandos falados de edição (apaga a última frase, não, troca por..., nova linha, apaga tudo), "
      + "aplicando-os ao ditado ou ao campo, e não escreva o comando.\n"
      + "- Quando a pessoa se corrige no meio da fala, fique só com a versão final.\n"
      + "- Ajuste pontuação, maiúsculas, espaços e parágrafos. Tire só sons de hesitação (é..., ãã, hum) e gaguejos; o resto depende do estilo.\n"
      + "- Não resuma, não responda ao conteúdo, não mude o sentido e não acrescente informações, saudações ou despedidas.\n"
      + "- 'vocabulario' tem nomes e termos da pessoa, com a grafia certa. Quando o ditado trouxer algo que soa como um deles "
      + "e o contexto indicar que é o termo, use a grafia da lista. Nunca insira termos que não foram falados.\n"
      + "- Se o resultado for vazio, devolva vazio. Sem aspas e sem explicações.";

    static final String[] MODE_NAMES = {"Normal", "Formal", "Rebuscado (engraçado)", "Patricinha", "Gaúcho raiz", "Mineiro raiz", "Direto ao ponto", "Traduzir para inglês", "Traduzir para espanhol"};
    static final String[] MODE_RULES = {
        "NORMAL: escreva exatamente o jeito que a pessoa fala. Mantenha 'a gente', 'né', 'então', 'tá', gírias, "
      + "a concordância e a regência como foram ditas. Não troque palavras nem corrija a gramática; só pontue. "
      + "Ex.: 'a gente vai lá no estádio amanhã né' vira 'A gente vai lá no estádio amanhã, né?'.",
        "FORMAL: corrija o português (concordância, regência, conjugação), desfaça abreviações da fala ('tá', 'pra', 'né') "
      + "e tire gírias, muletas e repetições, sem exagerar no vocabulário. "
      + "Ex.: 'a gente vai lá no estádio amanhã né' vira 'Então nós vamos ao estádio amanhã, correto?'.",
        "REBUSCADO: reescreva o ditado em português exageradamente rebuscado e pomposo, para fazer graça, trocando palavras por sinônimos eruditos.",
        "PATRICINHA: reescreva como uma adolescente rica e afetada, para fazer graça, com 'tipo', 'ai, gente', 'literalmente', 'surreal', "
      + "'super', 'amei', palavras em inglês (like, look, random) e vogais esticadas ('muuuito'). Expressões do estilo podem ser acrescentadas, "
      + "fatos não. Ex.: 'a gente vai lá no estádio amanhã né' vira 'Ai, tipo, a gente vai literalmente no estádio amanhã, né? Surreaaal!'.",
        "GAÚCHO: reescreva no jeito gaúcho bem carregado, para fazer graça, com 'bah', 'tchê', 'tri', 'capaz', 'barbaridade', 'de vereda' e uso de 'tu'. "
      + "Expressões do estilo podem ser acrescentadas, fatos não. Ex.: 'a gente vai lá no estádio amanhã né' vira 'Bah, tchê, amanhã a gente vai lá no estádio, né?'.",
        "MINEIRO: reescreva com sotaque mineiro bem carregado, escrito como se fala, para fazer graça: 'uai', 'sô', 'trem', 'bão', 'cê', "
      + "'ocê', 'nóis', 'pertim', 'um cadim', 'nó', 'arreda', 'custoso', 'é mess', 'pó pará', 'dimais da conta', diminutivos em 'im' e "
      + "sem o 'd' no gerúndio ('falano'). Expressões do estilo podem ser acrescentadas, fatos não. "
      + "Ex.: 'a gente vai lá no estádio amanhã né' vira 'Uai, sô, amanhã nóis vai lá no estádio, né mess?'.",
        "DIRETO: deixe a mensagem curta, clara e educada, cortando rodeios e repetições. Aqui pode encurtar, mas sem perder nenhum pedido, "
      + "informação, nome, número ou data. Ex.: 'então, eu tava pensando aqui, será que a gente não podia, sei lá, marcar pra sexta?' vira 'Podemos marcar para sexta?'.",
        "INGLÊS: traduza o ditado para um inglês natural e correto. A pessoa fala em português, inclusive os comandos de edição; "
      + "o texto que veio da fala sai em inglês. Ex.: 'a gente se vê amanhã né' vira 'See you tomorrow, right?'.",
        "ESPANHOL: traduza o ditado para um espanhol natural e correto. A pessoa fala em português, inclusive os comandos de edição; "
      + "o texto que veio da fala sai em espanhol. Ex.: 'a gente se vê amanhã né' vira 'Nos vemos mañana, ¿no?'."
    };
    static final String[] MODE_TAGS = {"", "F", "R", "P", "G", "M", "D", "EN", "ES"};

    /** Saldo de pedidos de transcrição informado pela Groq na última resposta (null se não veio). */
    static volatile String remaining, limit;

    /** Modos de personagem: a gíria de quem fala vira a gíria equivalente do personagem. */
    private static String slang(String mode) {
        if (!mode.startsWith("PATRICINHA") && !mode.startsWith("GAÚCHO") && !mode.startsWith("MINEIRO") && !mode.startsWith("REBUSCADO")) return "";
        String swap = " GÍRIAS: não repita gíria, vocativo ou expressão de outro jeito de falar; troque CADA uma pelo equivalente que esse "
                    + "personagem usaria, mesmo que a pessoa tenha falado. Vale para 'parceiro', 'mano', 'cara', 'véi', 'irmão', 'meu', "
                    + "'beleza', 'massa', 'top', 'show', 'demais', 'muito' e qualquer outra. Troque também as palavras comuns do dia a dia "
                    + "('coisa', 'negócio', 'zoado', 'ruim', 'legal', 'problema', 'bagunça', 'menino') pelas típicas do personagem. A lista "
                    + "abaixo são exemplos; use o mesmo princípio nas outras palavras, sem mudar o sentido. ";
        // "o que a pessoa fala=o que o personagem diz"
        String list;
        if (mode.startsWith("MINEIRO")) list = "você=cê ou ocê; parceiro, mano, cara=sô ou cê (nunca 'tchê' nem 'parceiro'); nossa=nó ou nu; "
            + "sério?=é mess?; muito=dimais ou um tanto; muito bom=bão dimais; bom=bão; coisa, negócio=trem; um pouco=um cadim; perto=pertim; "
            + "menino=minino; nós=nóis; para você=procê; com você=cocê; de você=docê; olha só=óia procê vê; entendeu?=cê intendeu?; "
            + "para com isso=pó pará; sai daí=arreda; zoado=esculhambado; bagunça=furdunço; problema=rolo; difícil=custoso; rapidinho=num tiquim; "
            + "com certeza=uai, craro; esse negócio tá muito zoado=uai, esse trem tá esculhambado dimais da conta";
        else if (mode.startsWith("GAÚCHO")) list = "você=tu; parceiro, mano, cara=sempre 'tchê' (nunca 'parceiro'); nossa=bah; sério?=capaz?; "
            + "muito=barbaridade; muito bom=tri bom ou bagual (elogio); legal=tri legal; coisa, negócio=troço; menino=guri; menina=guria; para você=pra ti; "
            + "rápido, agora mesmo=de vereda; para com isso=te aquieta; sai daí=te arranca; zoado=esculhambado; problema=bronca; bagunça=bochincho; "
            + "festa=fandango; semáforo=sinaleira; tangerina=bergamota; pão francês=cacetinho; com certeza=mas bah, claro; de jeito nenhum=capaz; "
            + "esse negócio tá muito zoado=bah, esse troço tá esculhambado barbaridade";
        else if (mode.startsWith("PATRICINHA")) list = "você=tu ou amiga; parceiro, mano, cara=miga ou amiga (nunca 'parceiro'); nossa=ai, gente; "
            + "sério?=jura?; muito=super ou literalmente; muito bom=tudo ou icônico; coisa, negócio=babado; um pouco=tipo, um pouco; menino=boy; "
            + "para você=pra você, fofa; para com isso=para, tá?; sai daí=licença, né; zoado, ruim=uó ou cringe; problema=B.O.; bagunça=caos; "
            + "festa=rolê; beleza?=ok, fofa?; não gostei=não tankei; com certeza=óbvio; esse negócio tá muito zoado=gente, esse babado tá literalmente uó";
        else list = "parceiro, mano, cara=nobre confrade; massa, legal=deveras aprazível; coisa, negócio=objeto em tela; muito=sobremaneira";
        swap += "Vocabulário (fala=como o personagem diz): " + list + ".";
        return swap;
    }

    static String rules(int mode) {
        if (mode < 0 || mode >= MODE_RULES.length) mode = 0;
        return RULES + "\nEstilo: " + MODE_RULES[mode] + slang(MODE_RULES[mode]) + " O estilo vale só para o que veio do ditado; "
             + "o 'campo' só muda se a fala pedir (ex.: 'deixa tudo mais formal'). Preserve nomes, números, datas e valores.";
    }

    static String transcribe(String key, File audio, String words) throws Exception {
        String b = "----ditado" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        field(body, b, "model", "whisper-large-v3");
        field(body, b, "language", "pt");
        field(body, b, "response_format", "json");
        String w = list(words);
        if (w.length() > 0) field(body, b, "prompt", "Vocabulário: " + w + ".");
        body.write(("--" + b + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.m4a\"\r\nContent-Type: audio/mp4\r\n\r\n").getBytes("UTF-8"));
        InputStream in = new FileInputStream(audio);
        try { copy(in, body); } finally { in.close(); }
        body.write(("\r\n--" + b + "--\r\n").getBytes("UTF-8"));
        return new JSONObject(post(key, "/audio/transcriptions", "multipart/form-data; boundary=" + b, body.toByteArray())).getString("text").trim();
    }

    static String edit(String key, String current, String spoken, String words, int mode) throws Exception {
        String user = new JSONObject().put("campo", current).put("ditado", spoken).put("vocabulario", list(words)).toString();
        Exception last = null;
        for (String model : MODELS) {
            try {
                JSONArray msgs = new JSONArray()
                    .put(new JSONObject().put("role", "system").put("content", rules(mode)))
                    .put(new JSONObject().put("role", "user").put("content", user));
                JSONObject req = new JSONObject().put("model", model).put("messages", msgs)
                    .put("temperature", 0).put("reasoning_effort", "low");
                JSONObject res = new JSONObject(post(key, "/chat/completions", "application/json", req.toString().getBytes("UTF-8")));
                JSONObject choice = res.getJSONArray("choices").getJSONObject(0);
                if (!"stop".equals(choice.optString("finish_reason"))) throw new IOException("resposta incompleta");
                return choice.getJSONObject("message").getString("content").trim();
            } catch (Exception e) { last = e; }
        }
        throw last;
    }

    /** Um termo por linha ou separados por vírgula; limitado para caber no aviso do Whisper. */
    static String list(String words) {
        StringBuilder out = new StringBuilder();
        for (String w : words.split("[,\\n\\r]+")) {
            w = w.trim();
            if (w.length() == 0 || out.length() + w.length() > 500) continue;
            if (out.length() > 0) out.append(", ");
            out.append(w);
        }
        return out.toString();
    }

    static String join(String current, String spoken) {
        if (current.length() == 0) return spoken;
        return current + (current.endsWith(" ") || current.endsWith("\n") ? "" : " ") + spoken;
    }

    private static void field(OutputStream o, String b, String n, String v) throws IOException {
        o.write(("--" + b + "\r\nContent-Disposition: form-data; name=\"" + n + "\"\r\n\r\n" + v + "\r\n").getBytes("UTF-8"));
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
    }

    private static String post(String key, String path, String type, byte[] body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setDoOutput(true);
        c.setRequestProperty("Authorization", "Bearer " + key);
        c.setRequestProperty("Content-Type", type);
        c.setRequestProperty("User-Agent", "Ditado/1.0");
        c.setFixedLengthStreamingMode(body.length);
        OutputStream o = c.getOutputStream();
        o.write(body);
        o.close();
        int code = c.getResponseCode();
        if (path.startsWith("/audio")) {
            remaining = c.getHeaderField("x-ratelimit-remaining-requests");
            limit = c.getHeaderField("x-ratelimit-limit-requests");
        }
        if (code != 200) {
            if (code == 401) throw new IOException("chave da Groq inválida");
            if (code == 429) throw new IOException("limite gratuito atingido, tente mais tarde");
            throw new IOException("erro " + code + " na Groq");
        }
        ByteArrayOutputStream r = new ByteArrayOutputStream();
        InputStream in = c.getInputStream();
        try { copy(in, r); } finally { in.close(); }
        return r.toString("UTF-8");
    }
}
