package br.daniel.ditado;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
public class T {
  public static void main(String[] a) throws Exception {
    final int[] chats = {0};
    HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    s.createContext("/", new HttpHandler() { public void handle(HttpExchange x) throws IOException {
      String body = new String(x.getRequestBody().readAllBytes(), "UTF-8");
      int code = 200; String r;
      if (x.getRequestURI().getPath().endsWith("transcriptions")) {
        if (!body.contains("Vocabulário: Termo, Outro Nome.") || !body.contains("name=\"file\"")) code = 400;
        r = "{\"text\":\" olá, ção \"}";
      } else if (chats[0]++ == 0) { code = 429; r = "{}"; }
      else r = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"Olá, ção.\"}}]}";
      byte[] o = r.getBytes("UTF-8"); x.sendResponseHeaders(code, o.length); x.getResponseBody().write(o); x.close();
    }});
    s.start();
    Groq.base = "http://127.0.0.1:" + s.getAddress().getPort();
    File f = File.createTempFile("audio", ".m4a");
    String t = Groq.transcribe("k", f, "Termo\n\n Outro Nome,");
    System.out.println("transcrito=[" + t + "] editado=[" + Groq.edit("k", "", t, "Termo", 1) + "] chamadas=" + chats[0]);
    System.out.println("join=[" + Groq.join("Oi", "tudo") + "]");
    if (Groq.MODE_NAMES.length != Groq.MODE_RULES.length || Groq.MODE_NAMES.length != Groq.MODE_TAGS.length) throw new AssertionError("modos");
    System.out.println("modos=" + Groq.MODE_NAMES.length);
    s.stop(0);
  }
}
