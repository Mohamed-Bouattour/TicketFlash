package com.ticketflash.payment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Prestataire de test : on choisit sa reponse et on compte les encaissements. */
class FakeProvider {

    enum Mode { OK, DECLINE, DOWN, TOO_SLOW }

    volatile Mode mode = Mode.OK;
    final Map<String, String> charges = new ConcurrentHashMap<>();
    final AtomicInteger calls = new AtomicInteger();
    final AtomicInteger moneyTaken = new AtomicInteger();
    private final HttpServer server;

    FakeProvider() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", this::handle);
        server.start();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private void handle(HttpExchange http) throws IOException {
        calls.incrementAndGet();
        String[] path = http.getRequestURI().getPath().split("/");
        String key = path[2];
        if (mode == Mode.DOWN) {
            reply(http, 503, "DOWN");
        } else if (path[1].equals("refunds")) {
            reply(http, 200, charges.merge(key, "VOIDED", (old, x) -> old.equals("SUCCEEDED") ? "REFUNDED" : old));
        } else if (http.getRequestMethod().equals("GET")) {
            reply(http, charges.containsKey(key) ? 200 : 404, charges.getOrDefault(key, "UNKNOWN"));
        } else {
            String wanted = mode == Mode.DECLINE ? "DECLINED" : "SUCCEEDED";
            if (charges.putIfAbsent(key, wanted) == null && wanted.equals("SUCCEEDED")) {
                moneyTaken.incrementAndGet();
            }
            if (mode == Mode.TOO_SLOW) {
                pause(1500); // plus long que le timeout du test (1 s)
            }
            reply(http, 200, charges.get(key));
        }
    }

    private static void reply(HttpExchange http, int code, String status) throws IOException {
        byte[] body = ("{\"status\":\"" + status + "\"}").getBytes();
        http.getResponseHeaders().set("Content-Type", "application/json");
        http.sendResponseHeaders(code, body.length);
        http.getResponseBody().write(body);
        http.close();
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
