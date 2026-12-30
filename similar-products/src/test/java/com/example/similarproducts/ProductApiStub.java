package com.example.similarproducts;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Local HTTP server that simulates the product APIs. Returns 404 for unknown paths. */
class ProductApiStub {

    private record Response(int status, String body, long delayMillis) {
    }

    private final Map<String, Response> responses = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();
    private final HttpServer server;

    ProductApiStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::respond);
        server.start();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    void reset() {
        responses.clear();
        calls.clear();
    }

    void stop() {
        server.stop(0);
    }

    void similarIds(String productId, String ids) {
        respondWith("/product/" + productId + "/similarids", 200, ids, 0);
    }

    void similarIdsFailure(String productId) {
        respondWith("/product/" + productId + "/similarids", 500, "", 0);
    }

    void product(String id) {
        slowProduct(id, 0);
    }

    void slowProduct(String id, long delayMillis) {
        respondWith("/product/" + id, 200, """
                {"id":"%s","name":"Product %s","price":9.99,"availability":true}""".formatted(id, id), delayMillis);
    }

    void productFailure(String id, int status) {
        respondWith("/product/" + id, status, "", 0);
    }

    int calls(String path) {
        return calls.getOrDefault(path, new AtomicInteger()).get();
    }

    private void respondWith(String path, int status, String body, long delayMillis) {
        responses.put(path, new Response(status, body, delayMillis));
    }

    private void respond(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        calls.computeIfAbsent(path, p -> new AtomicInteger()).incrementAndGet();
        Response response = responses.getOrDefault(path, new Response(404, "", 0));
        try (exchange) {
            Thread.sleep(response.delayMillis());
            byte[] body = response.body().getBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
