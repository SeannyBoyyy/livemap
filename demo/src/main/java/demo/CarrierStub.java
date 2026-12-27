package demo;

import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.InetSocketAddress;
import org.springframework.stereotype.Component;

/** A pretend delivery company on port 8081, so the demo has another service to call. */
@Component
public class CarrierStub {

    private HttpServer server;

    @PostConstruct
    void start() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8081), 0);
            server.createContext("/tracking/", exchange -> {
                byte[] body = "on the way".getBytes();
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
        } catch (IOException e) {
            System.out.println("Port 8081 is busy, so the tracking pages of the demo will fail.");
        }
    }

    @PreDestroy   // also runs when the app fails to start; a running server would keep Java alive
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }
}
