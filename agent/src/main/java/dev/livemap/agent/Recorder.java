package dev.livemap.agent;

import java.lang.reflect.Method;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.regex.Pattern;

/**
 * Builds one call tree per web request, on the thread that handles the request.
 * Public because the copied code calls it from inside the application's classes.
 */
public final class Recorder {

    static final String REQUEST = "request";
    static final String CONTROLLER = "controller";
    static final String REPOSITORY = "repository";
    static final String HTTP = "http";
    static final String DATABASE = "database";

    /** Finished trees wait here for the collector. When it is full, new trees are dropped. */
    static final BlockingQueue<Span> FINISHED = new ArrayBlockingQueue<>(1_000);

    private static final int MAX_SPANS = 2_000;
    private static final ThreadLocal<Tree> CURRENT = new ThreadLocal<>();
    private static final Map<Object, String> PREPARED = Collections.synchronizedMap(new WeakHashMap<>());

    private static final class Tree {
        final Deque<Span> open = new ArrayDeque<>();
        int size;
    }

    private Recorder() {
    }

    // Spring's patterns can hold a regex, as in {id:[0-9]+}. Only the name is worth showing.
    private static final Pattern ROUTE_REGEX =
            Pattern.compile("\\{([^{}:]++):(?:[^{}]++|\\{[^{}]*+\\})*+\\}");

    public static Object enterRequest(Object request) {
        if (CURRENT.get() != null) {
            return null; // a forward or include inside a request that is already tracked
        }
        return open(REQUEST, "Requests", call(request, "getMethod") + " " + call(request, "getRequestURI"));
    }

    public static void exitRequest(Object token, Object request, Throwable thrown) {
        if (token != null) {
            // "/orders/{id}" says more than "/orders/17"
            Object route = call(request, "getAttribute",
                    "org.springframework.web.servlet.HandlerMapping.bestMatchingPattern");
            if (route != null) {
                ((Span) token).detail = call(request, "getMethod") + " "
                        + ROUTE_REGEX.matcher(route.toString()).replaceAll("{$1}");
            }
        }
        exit(token, thrown);
    }

    public static Object enter(String layer, String type, String method) {
        if (CURRENT.get() == null) {
            return null; // startup code, timers and event listeners are not web requests
        }
        return open(layer, type.substring(type.lastIndexOf('.') + 1), method);
    }

    public static Object enterQuery(Object statement, Object sqlArgument) {
        Tree tree = CURRENT.get();
        // A connection pool wraps the driver's statement, so execute() calls nest. Count the outer one.
        if (tree == null || DATABASE.equals(tree.open.peek().layer)) {
            return null;
        }
        String sql = sqlArgument instanceof String ? (String) sqlArgument : PREPARED.get(statement);
        return open(DATABASE, "Database", sql == null ? "(SQL not captured)" : sql);
    }

    public static Object enterRepository(Object invocation) {
        if (CURRENT.get() == null) {
            return null;
        }
        Object proxy = call(invocation, "getProxy");
        Object method = call(invocation, "getMethod");
        if (proxy == null || !(method instanceof Method)) {
            return null;
        }
        // The first interface of the proxy is the repository the application declared.
        String name = proxy.getClass().getInterfaces()[0].getSimpleName();
        return open(REPOSITORY, name, ((Method) method).getName());
    }

    public static Object enterHttpCall(Object request) {
        Tree tree = CURRENT.get();
        // Interceptors wrap a request in another one, so execute() calls nest. Count the outer one.
        if (tree == null || HTTP.equals(tree.open.peek().layer)) {
            return null;
        }
        Object uri = call(request, "getURI");
        if (!(uri instanceof URI)) {
            return null;
        }
        URI target = (URI) uri;
        // Not getHost(): Java returns null there for a name with "_" in it, such as "order_service".
        String authority = target.getRawAuthority(); // host and port, maybe with "user:password@" in front
        if (authority == null) {
            return null;
        }
        String host = authority.substring(authority.lastIndexOf('@') + 1);
        // The query string is left out: it often carries keys and personal data.
        return open(HTTP, host, call(request, "getMethod") + " " + UrlPath.template(target.getRawPath()));
    }

    public static void prepared(Object statement, String sql) {
        if (statement != null && sql != null) {
            PREPARED.put(statement, sql);
        }
    }

    public static void exit(Object token, Throwable thrown) {
        Tree tree = CURRENT.get();
        if (token == null || tree == null) {
            return;
        }
        Span span = (Span) token;
        span.nanos = System.nanoTime() - span.start;
        span.failed = thrown != null;
        while (!tree.open.isEmpty() && tree.open.pop() != span) {
            // also close anything that was left open below this span
        }
        if (tree.open.isEmpty()) {
            CURRENT.remove();
            // A request that never reached your code (a CSS file, say) is not worth showing.
            if (!span.children.isEmpty()) {
                FINISHED.offer(span); // never blocks the application
            }
        }
    }

    private static Span open(String layer, String name, String detail) {
        Tree tree = CURRENT.get();
        if (tree == null) {
            tree = new Tree();
            CURRENT.set(tree);
        }
        if (tree.size >= MAX_SPANS) {
            return null;
        }
        Span span = new Span(layer, name, detail);
        Span parent = tree.open.peek();
        if (parent != null) {
            parent.children.add(span);
        }
        tree.open.push(span);
        tree.size++;
        return span;
    }

    /** The servlet request is read by reflection, so the agent needs no servlet library. */
    private static Object call(Object target, String name, Object... args) {
        try {
            Class<?>[] types = args.length == 0 ? new Class<?>[0] : new Class<?>[] {String.class};
            Method method = target.getClass().getMethod(name, types);
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
