import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Faux prestataire de paiement, sans framework.
 *
 * PUT  /charges/{cle}?amount=60.00  encaisse (la cle rend l'appel idempotent)
 * GET  /charges/{cle}               etat d'un encaissement, 404 si inconnu
 * PUT  /refunds/{cle}               rembourse, ou annule la cle si rien n'a ete encaisse
 * PUT  /mode/{mode}                 NORMAL, SLOW (8 s), TIMEOUT (12 s), DOWN (503), DECLINE
 *
 * Les donnees sont en memoire : elles disparaissent si le conteneur redemarre.
 */
public class ProviderSimulator {

    // cle -> SUCCEEDED, DECLINED, REFUNDED ou VOIDED
    private static final Map<String, String> CHARGES = new ConcurrentHashMap<>();
    private static volatile String mode = "NORMAL";

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(8090), 0);
        server.setExecutor(Executors.newFixedThreadPool(50));
        server.createContext("/", ProviderSimulator::handle);
        server.start();
        System.out.println("Prestataire simule pret, mode " + mode);
    }

    private static void handle(HttpExchange http) throws IOException {
        String[] path = http.getRequestURI().getPath().split("/"); // ["", "charges", "42"]
        String method = http.getRequestMethod();
        String resource = path.length == 3 ? method + " " + path[1] : "";
        String key = path.length == 3 ? path[2] : "";

        if (resource.equals("PUT mode")) {
            mode = key;
            System.out.println("Mode " + mode);
            reply(http, 200, mode);
            return;
        }
        if (mode.equals("DOWN")) {
            reply(http, 503, "DOWN");
            return;
        }
        switch (resource) {
            case "PUT charges" -> {
                String wanted = mode.equals("DECLINE") ? "DECLINED" : "SUCCEEDED";
                // putIfAbsent : la meme cle n'est jamais encaissee deux fois
                String previous = CHARGES.putIfAbsent(key, wanted);
                String status = previous == null ? wanted : previous;
                System.out.println("Encaissement " + key + " : " + status + (previous == null ? "" : " (deja connu)"));
                // L'argent est deja pris AVANT l'attente : un timeout ne prouve pas l'echec
                if (mode.equals("SLOW")) sleep(8_000);
                if (mode.equals("TIMEOUT")) sleep(12_000);
                reply(http, 200, status);
            }
            case "GET charges" -> {
                String status = CHARGES.get(key);
                reply(http, status == null ? 404 : 200, status == null ? "UNKNOWN" : status);
            }
            case "PUT refunds" -> {
                // Rien d'encaisse : la cle est annulee, un encaissement tardif sera refuse
                String status = CHARGES.merge(key, "VOIDED",
                        (old, ignored) -> old.equals("SUCCEEDED") ? "REFUNDED" : old);
                System.out.println("Remboursement " + key + " : " + status);
                reply(http, 200, status);
            }
            default -> reply(http, 404, "NOT_FOUND");
        }
    }

    private static void reply(HttpExchange http, int code, String status) throws IOException {
        byte[] body = ("{\"status\":\"" + status + "\"}").getBytes(StandardCharsets.UTF_8);
        http.getResponseHeaders().set("Content-Type", "application/json");
        http.sendResponseHeaders(code, body.length);
        http.getResponseBody().write(body);
        http.close();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
