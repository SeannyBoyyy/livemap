package demo;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Asks the delivery company where a parcel is. */
@Component
public class ShippingClient {

    private final RestClient http = RestClient.create("http://localhost:8081");

    public String status(int orderId) {
        return http.get().uri("/tracking/{id}", orderId).retrieve().body(String.class);
    }
}
