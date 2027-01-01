package dev.livemap.agent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.BlockingQueue;

/**
 * Runs on its own thread: turns finished call trees into JSON, spots repeated queries
 * and hands the result to every open browser.
 */
final class Collector {

    private static final int BACKLOG = 100;

    private final int repeats;
    private final long run = System.currentTimeMillis(); // lets the page notice an app restart
    private final Deque<String> backlog = new ArrayDeque<>();
    private final Set<BlockingQueue<String>> viewers = new HashSet<>();
    private final Set<String> announced = new HashSet<>();
    private long lastId;

    Collector(int repeats) {
        this.repeats = Math.max(2, repeats);
    }

    void start() {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    publish(Recorder.FINISHED.take());
                } catch (InterruptedException e) {
                    return;
                } catch (Throwable e) { // even an Error: one bad request must not stop the map
                    System.err.println("[livemap] " + e);
                }
            }
        }, "livemap-collector");
        thread.setDaemon(true);
        thread.start();
    }

    private synchronized void publish(Span root) {
        String json = toJson(root);
        backlog.add(json);
        if (backlog.size() > BACKLOG) {
            backlog.remove();
        }
        viewers.forEach(viewer -> viewer.offer(json)); // a slow browser misses events, nothing waits
    }

    /** A new browser first gets the recent requests, then everything that follows. */
    synchronized void subscribe(BlockingQueue<String> viewer) {
        backlog.forEach(viewer::offer);
        viewers.add(viewer);
    }

    synchronized void unsubscribe(BlockingQueue<String> viewer) {
        viewers.remove(viewer);
    }

    /** A query or HTTP call, and how often one request made it. */
    private static final class Outside {
        final String layer;
        final String name;
        final String detail;
        int count;

        Outside(String layer, String name, String detail) {
            this.layer = layer;
            this.name = name;
            this.detail = detail;
        }
    }

    String toJson(Span root) {
        Map<String, Outside> outside = new LinkedHashMap<>();
        StringBuilder tree = new StringBuilder();
        boolean failed = append(tree, root, outside);
        String title = Recorder.REQUEST.equals(root.layer) ? root.detail : root.name + "." + root.detail;

        int queries = 0;
        int calls = 0;
        StringJoiner warnings = new StringJoiner(",", "[", "]");
        for (Outside work : outside.values()) {
            boolean query = Recorder.DATABASE.equals(work.layer);
            queries += query ? work.count : 0;
            calls += query ? 0 : work.count;
            if (work.count >= repeats) {
                warnings.add("{\"layer\":" + quote(work.layer) + ",\"name\":" + quote(work.name)
                        + ",\"detail\":" + quote(work.detail) + ",\"count\":" + work.count + "}");
                announce(title, work);
            }
        }
        return "{\"run\":" + run + ",\"id\":" + ++lastId + ",\"at\":" + System.currentTimeMillis()
                + ",\"name\":" + quote(title) + ",\"ms\":" + millis(root.nanos)
                + ",\"failed\":" + failed + ",\"queries\":" + queries + ",\"calls\":" + calls
                + ",\"warnings\":" + warnings + ",\"root\":" + tree + "}";
    }

    /** Prints each warning once, so the terminal is not flooded. */
    private void announce(String title, Outside work) {
        if (announced.size() < 100 && announced.add(title + " " + work.name + " " + work.detail)) {
            String what = Recorder.DATABASE.equals(work.layer)
                    ? " ran the same query " + work.count + " times: " + work.detail
                    : " made the same HTTP call " + work.count + " times: " + work.detail + " at " + work.name;
            System.out.println("[livemap] " + title + what);
        }
    }

    /** Writes one span and its children; returns true if any of them threw. */
    private static boolean append(StringBuilder json, Span span, Map<String, Outside> outside) {
        boolean database = Recorder.DATABASE.equals(span.layer);
        String detail = database ? Sql.normalize(span.detail, span.failed) : span.detail;
        if (database || Recorder.HTTP.equals(span.layer)) {
            outside.computeIfAbsent(span.name + " " + detail,
                    key -> new Outside(span.layer, span.name, detail)).count++;
        }
        json.append("{\"layer\":").append(quote(span.layer))
                .append(",\"name\":").append(quote(span.name))
                .append(",\"detail\":").append(quote(detail))
                .append(",\"ms\":").append(millis(span.nanos))
                .append(",\"failed\":").append(span.failed)
                .append(",\"children\":[");
        boolean failed = span.failed;
        for (int i = 0; i < span.children.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            failed |= append(json, span.children.get(i), outside);
        }
        json.append("]}");
        return failed;
    }

    private static double millis(long nanos) {
        return Math.round(nanos / 10_000.0) / 100.0;
    }

    static String quote(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c < 0x20) {
                out.append(String.format("\\u%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        return out.append('"').toString();
    }
}
