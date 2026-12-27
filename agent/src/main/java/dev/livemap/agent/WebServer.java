package dev.livemap.agent;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Serves the map page and a live stream of requests, to this computer only. */
final class WebServer {

    private final int port;
    private final Collector collector;

    private WebServer(int port, Collector collector) {
        this.port = port;
        this.collector = collector;
    }

    static void start(int port, Collector collector) {
        // Threads inherit "daemon" from their creator, so starting from a daemon thread
        // means the map can never keep your application running after it wants to exit.
        Thread starter = new Thread(() -> new WebServer(port, collector).listen(), "livemap-start");
        starter.setDaemon(true);
        starter.start();
        try {
            starter.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void listen() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
            server.createContext("/", this::page);
            server.createContext("/events", this::events);
            // Without an executor, one open event stream would block every other request.
            server.setExecutor(Executors.newCachedThreadPool(task -> {
                Thread thread = new Thread(task, "livemap-web");
                thread.setDaemon(true);
                return thread;
            }));
            server.start();
            System.out.println("[livemap] live map at http://localhost:" + port);
        } catch (IOException e) {
            System.err.println("[livemap] can't open port " + port + " (" + e.getMessage()
                    + "), so there is no map. Choose another with =port=7071 after the jar name.");
        }
    }

    /** Refuses other host names, so a web page cannot reach the map by pointing its domain here. */
    private boolean allowed(HttpExchange exchange) throws IOException {
        String host = exchange.getRequestHeaders().getFirst("Host");
        if (("localhost:" + port).equals(host) || ("127.0.0.1:" + port).equals(host)) {
            return true;
        }
        exchange.sendResponseHeaders(403, -1);
        exchange.close();
        return false;
    }

    private void page(HttpExchange exchange) throws IOException {
        if (!allowed(exchange)) {
            return;
        }
        if (!"/".equals(exchange.getRequestURI().getPath())) {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
            return;
        }
        try (InputStream in = WebServer.class.getResourceAsStream("ui.html")) {
            byte[] page = in.readAllBytes();
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
        }
        exchange.close();
    }

    /** Server-Sent Events: the response stays open and gets one line for each request. */
    private void events(HttpExchange exchange) throws IOException {
        if (!allowed(exchange)) {
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, 0);
        BlockingQueue<String> queue = new ArrayBlockingQueue<>(1_000);
        collector.subscribe(queue);
        try (OutputStream out = exchange.getResponseBody()) {
            while (true) {
                String json = queue.poll(15, TimeUnit.SECONDS);
                String message = json == null ? ": still here\n\n" : "data: " + json + "\n\n";
                out.write(message.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
        } catch (IOException e) {
            // the browser tab was closed
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            collector.unsubscribe(queue);
        }
    }
}
