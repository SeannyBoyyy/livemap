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
        private final String route;

        public FakeRequest() {
            this("/orders/{id}");
        }

        public FakeRequest(String route) {
            this.route = route;
        }

        public String getMethod() {
            return "GET";
        }

        public String getRequestURI() {
            return "/orders/7";
        }

        public Object getAttribute(String name) {
            return route;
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

    /** Runs "work" inside a controller method of a web request, and returns what the page would get. */
    private String inRequest(Runnable work) {
        FakeRequest request = new FakeRequest();
        Object root = Recorder.enterRequest(request);
        Object controller = Recorder.enter("controller", "demo.OrderController", "one");
        work.run();
        Recorder.exit(controller, null);
        Recorder.exitRequest(root, request, null);
        return collector.toJson(Recorder.FINISHED.remove());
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
        String json = inRequest(() -> {
            for (int id = 1; id <= 5; id++) {
                Recorder.exit(Recorder.enterQuery(new Object(), "select * from items where order_id = " + id), null);
            }
        });
        assertTrue(json.contains("\"warnings\":[{\"layer\":\"database\",\"name\":\"Database\","
                + "\"detail\":\"select * from items where order_id = ?\",\"count\":5}]"), json);
    }

    @Test
    void preparedStatementsKeepTheirSql() {
        Object statement = new Object();
        Recorder.prepared(statement, "select name from products");
        String json = inRequest(() -> Recorder.exit(Recorder.enterQuery(statement, null), null));
        assertTrue(json.contains("\"detail\":\"select name from products\""), json);
    }

    @Test
    void httpCallsShowNoSecretsAndAreCountedOnce() {
        String json = inRequest(() -> {
            Object outer = Recorder.enterHttpCall(new FakeHttpRequest());
            assertNull(Recorder.enterHttpCall(new FakeHttpRequest())); // an interceptor's inner request
            Recorder.exit(outer, null);
        });
        assertTrue(json.contains("\"name\":\"stock.example:8081\",\"detail\":\"GET /items/{id}\""), json);
        assertTrue(json.contains("\"calls\":1,"), json);
        assertFalse(json.contains("secret"), json);
    }

    @Test
    void aHostNameWithAnUnderscoreStaysOnTheMap() {
        FakeHttpRequest request = new FakeHttpRequest("http://user:secret@order_service:8080/items/42");
        String json = inRequest(() -> Recorder.exit(Recorder.enterHttpCall(request), null));
        assertTrue(json.contains("\"name\":\"order_service:8080\",\"detail\":\"GET /items/{id}\""), json);
        assertFalse(json.contains("secret"), json);
    }

    @Test
    void springDataCallsAreNamedAfterTheRepositoryInterface() {
        String json = inRequest(() -> Recorder.exit(Recorder.enterRepository(new FakeInvocation()), null));
        assertTrue(json.contains("\"layer\":\"repository\",\"name\":\"Orders\",\"detail\":\"toString\""), json);
    }

    @Test
    void workOutsideARequestIsIgnored() {
        assertNull(Recorder.enter("service", "demo.CleanupJob", "run"));
        assertNull(Recorder.enter("controller", "demo.EventController", "heartbeat")); // a timer in a controller
        assertNull(Recorder.enterQuery(new Object(), "delete from carts"));
        assertEquals(0, Recorder.FINISHED.size());
    }

    @Test
    void anExceptionMarksTheRequestAsFailed() {
        FakeRequest request = new FakeRequest();
        Object root = Recorder.enterRequest(request);
        Recorder.exit(Recorder.enter("controller", "demo.OrderController", "one"), new IllegalStateException());
        Recorder.exitRequest(root, request, null);

        assertTrue(collector.toJson(Recorder.FINISHED.remove()).contains("\"failed\":true,\"queries\""));
    }

    @Test
    void aRouteIsShownWithoutItsRegex() {
        FakeRequest request = new FakeRequest("/projects/{id:[0-9]+}/files/{code:\\w{3}}/{*rest}");
        Object root = Recorder.enterRequest(request);
        Recorder.exit(Recorder.enter("controller", "demo.FileController", "one"), null);
        Recorder.exitRequest(root, request, null);

        String json = collector.toJson(Recorder.FINISHED.remove());
        assertTrue(json.contains("\"name\":\"GET /projects/{id}/files/{code}/{*rest}\""), json);
    }
}
