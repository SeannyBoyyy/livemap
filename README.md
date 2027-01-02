# livemap

**Watch your Spring Boot app work.** Requests move live through your controllers, services, repositories, database and the other services you call. Repeated (N+1) queries and HTTP calls light up in red. One Java agent, no code changes.

![Requests flowing through a Spring Boot app, with a repeated query and a repeated HTTP call marked in red](docs/demo.gif)

## Try the demo

You need JDK 17 or newer and Maven 3.6.3 or newer.

```bash
mvn package
java -javaagent:agent/target/livemap-agent.jar -jar demo/target/demo.jar
```

Open http://localhost:7070, then send some traffic from a second terminal:

```bash
java demo/Traffic.java
```

`/orders/report` repeats a database query and `/orders/tracking` repeats an HTTP call, both on purpose. Watch what happens when they are called. The demo uses ports 8080 and 8081.

## Use it on your own app

Each [release](../../releases) has a ready-built `livemap-agent.jar`, so you don't have to build it yourself.

```bash
# a packaged app
java -javaagent:/path/to/livemap-agent.jar -jar your-app.jar

# with the Spring Boot Maven plugin
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-javaagent:/path/to/livemap-agent.jar"
```

In an IDE, add `-javaagent:/path/to/livemap-agent.jar` to the VM options of your run configuration.

Options go after the jar name: `-javaagent:livemap-agent.jar=port=7071,repeats=10` uses another port and warns from 10 repeats (the default is 5).

## What you see

- A map of your classes by layer. A dot follows each call, and each box is green (under 50 ms on average), amber (under 250 ms) or red.
- Spring Data repositories under their own names, such as `OrderRepository`.
- Calls to other services, one dashed box for each host.
- A warning when one request runs the same query, or makes the same HTTP call, 5 or more times.
- The call tree of any request, with timings and SQL. **Copy for a bug report** puts it on your clipboard as Markdown.
- Click a request or a box to light up only that part of the map, and to replay the request.
- Click a box to see its slowest methods, queries or calls.

## Privacy

The map is served to your own computer only (127.0.0.1). Values written in SQL as `'text'` or as numbers are replaced with `?`. Text in `"double quotes"` is not replaced, even though MySQL accepts it for values, because other databases use it for table and column names. SQL comments are left out. A query that failed, or that can't be read safely (one with `\'`, for example), is shown only up to its first value. URLs lose their query string, and numbers and long codes in their paths become `{id}`. Use livemap while developing, not on a production server.

## Limits

- Only Spring MVC web requests are tracked. WebFlux, WebSocket messages, `@Async` work and timers are not.
- Your own methods appear only if they are public and their class is a `@Controller`, `@RestController`, `@Service` or `@Repository`.
- HTTP calls are tracked for `RestTemplate`, `RestClient` and HTTP interfaces built on them, not for `WebClient`, Feign or `java.net.http`.
- A single request is cut off after 2,000 steps.
- With more than 7 boxes in one column, the boxes get smaller. Big apps are easier to read one request at a time.
- Nothing is saved to disk. The agent keeps the last 100 requests in memory.
- Docker is not tested. The map only listens on 127.0.0.1 inside the container, so you probably can't open it from your computer.

## Overhead

Measured on a 1-CPU Linux machine with the demo (Spring Boot 4.1, in-memory H2) and the map open. Each figure is the middle of 4 runs.

| | Without livemap | With livemap |
|---|---|---|
| Request with 1 query (median) | 0.69 ms | 0.74 ms |
| Request with 21 queries (median) | 1.09 ms | 1.32 ms |
| App startup | 5.8 s | 7.4 s |

Bigger apps lose more time at startup. In tests, Komga and Tolgee took several seconds longer to start.

## How it works

1. As classes load, [Byte Buddy](https://bytebuddy.net) adds a few lines to your controllers, services and repositories, to the JDBC driver, and to the places in Spring where web requests, Spring Data calls and HTTP calls pass through.
2. Each request builds a call tree on its own thread, then puts it in a bounded queue. If the queue is full, the tree is dropped, so your app never waits.
3. A background thread looks for repeats, then streams each request to the browser with Server-Sent Events, using the web server built into the JDK.

## Tested with

[Spring PetClinic](https://github.com/spring-projects/spring-petclinic), where it shows that drawing the new-pet page runs the same query 7 times; [Komga](https://github.com/gotson/komga) (jOOQ and SQLite); [Tolgee](https://github.com/tolgee/tolgee-platform) (Spring Boot 4.2); [Stirling-PDF](https://github.com/Stirling-Tools/Stirling-PDF); [Apollo](https://github.com/apolloconfig/apollo) (MySQL, services calling each other); Spring Boot 3.5 (Tomcat) and 4.1 (Jetty); Java 17, 21 and 25; H2, PostgreSQL 16 and MySQL 8.0 with HikariCP; Hibernate with Spring Data JPA; `RestTemplate` and `RestClient`.

## Roadmap

- [x] One call tree per request, down to the SQL
- [x] Live animated map and repeated-query warnings
- [x] Calls to other services, Spring Data repository names, copy for a bug report
- [x] Tested on PostgreSQL, MySQL and Spring PetClinic
- [x] Focus on one request or box, and a compact layout for bigger apps
- [ ] Follow work handed to `@Async` and other threads
- [ ] `WebClient` and Feign calls

## Built with AI help

livemap was written with help from AI (Claude).

## License

[MIT](LICENSE). The jar also contains [Byte Buddy](https://bytebuddy.net), which has the Apache 2.0 license.
