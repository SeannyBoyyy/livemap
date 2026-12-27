package demo;

import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private final OrderRepository repository;
    private final ShippingClient shipping;

    public OrderService(OrderRepository repository, ShippingClient shipping) {
        this.repository = repository;
        this.shipping = shipping;
    }

    public List<OrderRepository.Order> all() {
        return repository.findAll();
    }

    public OrderRepository.Order find(int id) {
        return repository.find(id);
    }

    /** The deliberate bug: one query for the orders, then one more for every order. */
    public List<String> report() {
        return repository.findAll().stream()
                .map(order -> order.customer() + ": " + repository.itemsOf(order.id()))
                .toList();
    }

    public String tracking(int id) {
        return shipping.status(repository.find(id).id());
    }

    /** The same mistake with another service: one HTTP call for every order. */
    public List<String> trackRecent() {
        return repository.findAll().stream()
                .limit(6)
                .map(order -> shipping.status(order.id()))
                .toList();
    }

    public String slowExport() throws InterruptedException {
        Thread.sleep(300); // pretend something slow happens here
        return "exported";
    }
}
