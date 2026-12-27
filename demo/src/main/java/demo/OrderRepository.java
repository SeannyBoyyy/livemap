package demo;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class OrderRepository {

    public record Order(int id, String customer) {
    }

    private static final RowMapper<Order> ORDER =
            (row, n) -> new Order(row.getInt("id"), row.getString("customer"));

    private final JdbcTemplate jdbc;

    public OrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Order> findAll() {
        return jdbc.query("select id, customer from orders order by id", ORDER);
    }

    public Order find(int id) {
        return jdbc.queryForObject("select id, customer from orders where id = ?", ORDER, id);
    }

    public List<String> itemsOf(int orderId) {
        return jdbc.queryForList("select p.name from items i join products p on p.id = i.product_id "
                + "where i.order_id = ?", String.class, orderId);
    }
}
