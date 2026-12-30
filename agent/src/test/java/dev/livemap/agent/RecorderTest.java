package dev.livemap.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecorderTest {

    /** What the recorder needs from a servlet request. */
    public static final class FakeRequest {
        public String getMethod() {
            return "GET";
        }

        public String getRequestURI() {
            return "/orders/7";
        }

        public Object getAttribute(String name) {
            return "/orders/{id}";
        }
    }

    /** What the recorder needs from a RestTemplate or RestClient request. */
    public static final class FakeHttpRequest {
        private final String url;

        public FakeHttpRequest() {
            this("http://user:secret@stock.example:8081/items/42?key=secret");
        }

        public FakeHttpRequest(String url) {
            this.url = url;
        }

        public URI getURI() {
            return URI.create(url);
        }

        public String getMethod() {
            return "GET";
        }
    }

    /** Stands for a Spring Data repository and for the call that its proxy receives. */
    public interface Orders {
    }

    public static final class FakeInvocation {
        public Object getProxy() {
            return Proxy.newProxyInstance(Orders.class.getClassLoader(), new Class<?>[] {Orders.class}, (p, m, a) -> null);
        }

        public Method getMethod() throws NoSuchMethodException {
            return Object.class.getMethod("toString");
        }
    }

    private final Collector collector = new Collector(5);

    @BeforeEach
    void emptyQueue() {
        Recorder.FINISHED.clear();
    }

    @Test
    void aConnectionPoolAroundTheDriverCountsAsOneQuery() {
        FakeRequest request = new FakeRequest();
        Object root = Recorder.enterRequest(request);
        Object controller = Recorder.enter("controller", "demo.OrderController", "one");
        Object pool = Recorder.enterQuery(new Object(), "select 1");
        Object driver = Recorder.enterQuery(new Object(), "select 1");
        assertNull(driver);
        Recorder.exit(driver, null);
        Recorder.exit(pool, null);
        Recorder.exit(controller, null);
        Recorder.exitRequest(root, request, null);

        String json = collector.toJson(Recorder.FINISHED.remove());
        assertTrue(json.contains("\"name\":\"GET /orders/{id}\""), json);
        assertTrue(json.contains("\"queries\":1,"), json);
    }

    @Test
    void theSameQueryFiveTimesIsAWarning() {
        Object controller = Recorder.enter("controller", "demo.OrderController", "report");
        for (int id = 1; id <= 5; id++) {
            Recorder.exit(Recorder.enterQuery(new Object(), "select * from items where order_id = " + id), null);
        }
        Recorder.exit(controller, null);

        String json = collector.toJson(Recorder.FINISHED.remove());
        assertTrue(json.contains("\"warnings\":[{\"layer\":\"database\",\"name\":\"Database\","
                + "\"detail\":\"select * from items where order_id = ?\",\"count\":5}]"), json);
    }

    @Test
    void preparedStatementsKeepTheirSql() {
        Object statement = new Object();
        Recorder.prepared(statement, "select name from products");
        Object controller = Recorder.enter("controller", "demo.ProductController", "list");
        Recorder.exit(Recorder.enterQuery(statement, null), null);
        Recorder.exit(controller, null);

        String json = collector.toJson(Recorder.FINISHED.remove());
        assertTrue(json.contains("\"detail\":\"select name from products\""), json);
    }

    @Test
    void httpCallsShowNoSecretsAndAreCountedOnce() {
        Object controller = Recorder.enter("controller", "demo.StockController", "check");
        Object outer = Recorder.enterHttpCall(new FakeHttpRequest());
        assertNull(Recorder.enterHttpCall(new FakeHttpRequest())); // an interceptor's inner request
        Recorder.exit(outer, null);
        Recorder.exit(controller, null);

        String json = collector.toJson(Recorder.FINISHED.remove());
        assertTrue(json.contains("\"name\":\"stock.example:8081\",\"detail\":\"GET /items/{id}\""), json);
        assertTrue(json.contains("\"calls\":1,"), json);
        assertFalse(json.contains("secret"), json);
    }

    @Test
    void aHostNameWithAnUnderscoreStaysOnTheMap() {
        FakeHttpRequest request = new FakeHttpRequest("http://user:secret@order_service:8080/items/42");
        Object controller = Recorder.enter("controller", "demo.StockController", "check");
        Recorder.exit(Recorder.enterHttpCall(request), null);
        Recorder.exit(controller, null);

        String json = collector.toJson(Recorder.FINISHED.remove());
        assertTrue(json.contains("\"name\":\"order_service:8080\",\"detail\":\"GET /items/{id}\""), json);
        assertFalse(json.contains("secret"), json);
    }

    @Test
    void springDataCallsAreNamedAfterTheRepositoryInterface() {
        Object controller = Recorder.enter("controller", "demo.OrderController", "list");
        Recorder.exit(Recorder.enterRepository(new FakeInvocation()), null);
        Recorder.exit(controller, null);

        String json = collector.toJson(Recorder.FINISHED.remove());
        assertTrue(json.contains("\"layer\":\"repository\",\"name\":\"Orders\",\"detail\":\"toString\""), json);
    }

    @Test
    void workOutsideARequestIsIgnored() {
        assertNull(Recorder.enter("service", "demo.CleanupJob", "run"));
        assertNull(Recorder.enterQuery(new Object(), "delete from carts"));
        assertEquals(0, Recorder.FINISHED.size());
    }

    @Test
    void anExceptionMarksTheRequestAsFailed() {
        Object controller = Recorder.enter("controller", "demo.OrderController", "one");
        Recorder.exit(controller, new IllegalStateException());

        assertTrue(collector.toJson(Recorder.FINISHED.remove()).contains("\"failed\":true,\"queries\""));
    }
}
