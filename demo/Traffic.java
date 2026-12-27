import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.Random;

/** Sends a mix of requests to the demo so the map has something to show: java demo/Traffic.java */
public class Traffic {

    public static void main(String[] args) throws InterruptedException {
        String base = args.length > 0 ? args[0] : "http://localhost:8080";
        List<String> paths = List.of("/orders", "/orders", "/orders/3", "/products", "/products",
                "/orders/report", "/slow", "/orders/7/tracking", "/orders/tracking");
        HttpClient client = HttpClient.newHttpClient();
        Random random = new Random();
        System.out.println("Sending requests to " + base + " (press Ctrl+C to stop)");
        while (true) {
            String path = paths.get(random.nextInt(paths.size()));
            try {
                client.send(HttpRequest.newBuilder(URI.create(base + path)).build(), BodyHandlers.discarding());
            } catch (java.io.IOException e) {
                System.out.println("No answer from " + base + ". Is the demo running?");
                Thread.sleep(2000);
            }
            Thread.sleep(700);
        }
    }
}
