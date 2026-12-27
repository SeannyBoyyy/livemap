package dev.livemap.agent;

import java.util.ArrayList;
import java.util.List;

/** One step of a request: a method call or a query, with the steps it made itself. */
final class Span {

    final String layer;
    final String name;      // the box on the map
    String detail;          // method name, request line or SQL
    final long start = System.nanoTime();
    final List<Span> children = new ArrayList<>();
    long nanos;
    boolean failed;

    Span(String layer, String name, String detail) {
        this.layer = layer;
        this.name = name;
        this.detail = detail;
    }
}
