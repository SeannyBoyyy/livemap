package demo;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/orders")
    public List<OrderRepository.Order> list() {
        return orders.all();
    }

    @GetMapping("/orders/{id}")
    public OrderRepository.Order one(@PathVariable("id") int id) {
        return orders.find(id);
    }

    @GetMapping("/orders/report")
    public List<String> report() {
        return orders.report();
    }

    @GetMapping("/orders/{id}/tracking")
    public String tracking(@PathVariable("id") int id) {
        return orders.tracking(id);
    }

    @GetMapping("/orders/tracking")
    public List<String> trackRecent() {
        return orders.trackRecent();
    }

    @GetMapping("/slow")
    public String slow() throws InterruptedException {
        return orders.slowExport();
    }
}
