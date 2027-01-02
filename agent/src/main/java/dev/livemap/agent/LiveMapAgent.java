package dev.livemap.agent;

import static net.bytebuddy.matcher.ElementMatchers.any;
import static net.bytebuddy.matcher.ElementMatchers.hasSuperType;
import static net.bytebuddy.matcher.ElementMatchers.isAnnotatedWith;
import static net.bytebuddy.matcher.ElementMatchers.isBootstrapClassLoader;
import static net.bytebuddy.matcher.ElementMatchers.isExtensionClassLoader;
import static net.bytebuddy.matcher.ElementMatchers.isMethod;
import static net.bytebuddy.matcher.ElementMatchers.isPublic;
import static net.bytebuddy.matcher.ElementMatchers.isStatic;
import static net.bytebuddy.matcher.ElementMatchers.isSynthetic;
import static net.bytebuddy.matcher.ElementMatchers.nameContains;
import static net.bytebuddy.matcher.ElementMatchers.nameStartsWith;
import static net.bytebuddy.matcher.ElementMatchers.named;
import static net.bytebuddy.matcher.ElementMatchers.namedOneOf;
import static net.bytebuddy.matcher.ElementMatchers.none;
import static net.bytebuddy.matcher.ElementMatchers.not;
import static net.bytebuddy.matcher.ElementMatchers.takesArgument;
import static net.bytebuddy.matcher.ElementMatchers.takesNoArguments;

import java.lang.instrument.Instrumentation;
import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.asm.Advice;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.matcher.ElementMatcher;

/** The JVM calls premain() before the application's own main() method. */
public final class LiveMapAgent {

    private static final String SPRING_DATA_CALL =
            "org.springframework.data.repository.core.support.QueryExecutorMethodInterceptor";
    private static final String HTTP_REQUEST = "org.springframework.http.client.AbstractClientHttpRequest";

    // Libraries that hold nothing livemap looks for. They are skipped by name, without reading
    // their bytes, which keeps the application's startup fast. It also leaves Spring's own
    // classes, such as the controller behind the /error page, off the map.
    private static final String[] SKIPPED = {
        "dev.livemap.", "jakarta.", "javax.", "org.springframework.aop.", "org.springframework.beans.",
        "org.springframework.boot.", "org.springframework.context.", "org.springframework.core.",
        "org.springframework.data.", "org.springframework.http.", "org.springframework.util.",
        "org.apache.catalina.", "org.apache.coyote.", "org.apache.juli.", "org.apache.logging.",
        "org.apache.tomcat.", "org.eclipse.jetty.", "io.netty.", "io.undertow.", "org.hibernate.",
        "org.jboss.logging.", "ch.qos.logback.", "org.slf4j.", "com.fasterxml.", "tools.jackson.",
        "org.yaml.snakeyaml.", "io.micrometer.", "org.antlr."
    };

    public static void premain(String args, Instrumentation instrumentation) {
        Collector collector = new Collector(option(args, "repeats", 5));
        collector.start();
        WebServer.start(port(args), collector);
        instrument(instrumentation);
    }

    static int port(String args) {
        int port = option(args, "port", 7070);
        if (port < 1 || port > 65535) {
            System.err.println("[livemap] ignoring port=" + port + " (a port is 1 to 65535), using 7070");
            return 7070;
        }
        return port;
    }

    /** Reads one number from agent arguments such as "port=7071,repeats=10". */
    static int option(String args, String name, int fallback) {
        if (args != null) {
            for (String part : args.split(",")) {
                if (part.startsWith(name + "=")) {
                    try {
                        return Integer.parseInt(part.substring(name.length() + 1).trim());
                    } catch (NumberFormatException e) {
                        System.err.println("[livemap] ignoring bad option: " + part);
                    }
                }
            }
        }
        return fallback;
    }

    // A class can have one of these annotations itself, or have an annotation that has it. Spring treats both
    // the same, so an app's own @ApiController that holds @RestController must count too (up to two steps).
    static ElementMatcher.Junction<TypeDescription> stereotype(String... names) {
        ElementMatcher.Junction<TypeDescription> wanted = namedOneOf(names);
        return isAnnotatedWith(wanted.or(isAnnotatedWith(wanted.or(isAnnotatedWith(wanted)))));
    }

    // Everything is matched by name, so the agent does not depend on Spring or on a JDBC driver.
    private static void instrument(Instrumentation instrumentation) {
        ElementMatcher.Junction<TypeDescription> controller = stereotype(
                "org.springframework.stereotype.Controller", "org.springframework.web.bind.annotation.RestController");
        ElementMatcher.Junction<TypeDescription> service = stereotype("org.springframework.stereotype.Service");
        ElementMatcher.Junction<TypeDescription> repository = stereotype("org.springframework.stereotype.Repository");
        ElementMatcher.Junction<TypeDescription> skipped = none();
        for (String prefix : SKIPPED) {
            skipped = skipped.or(nameStartsWith(prefix));
        }

        new AgentBuilder.Default()
                // Only method bodies change, so classes can be processed the cheap way.
                .disableClassFormatChanges()
                .with(AgentBuilder.PoolStrategy.Default.FAST)
                .with(AgentBuilder.Listener.StreamWriting.toSystemError().withErrorsOnly())
                // The order matters: the checks that need only a name or a class loader come first.
                .ignore(any(), isBootstrapClassLoader().or(isExtensionClassLoader()))
                .or(skipped.and(not(named(SPRING_DATA_CALL).or(named(HTTP_REQUEST)))))
                .or(nameContains("$Hibernate")) // classes that Hibernate makes up while the app runs
                .or(isSynthetic())
                // Each web request handled by Spring MVC.
                .type(named("org.springframework.web.servlet.DispatcherServlet"))
                .transform((builder, type, loader, module, domain) ->
                        builder.visit(Advice.to(RequestAdvice.class).on(named("doDispatch"))))
                // The application's controllers, services and repositories.
                .type(controller.or(service).or(repository))
                .transform((builder, type, loader, module, domain) -> {
                    String layer = controller.matches(type) ? Recorder.CONTROLLER
                            : service.matches(type) ? "service" : "repository";
                    return builder.visit(Advice.withCustomMapping()
                            .bind(MethodAdvice.Layer.class, layer)
                            .to(MethodAdvice.class)
                            // not synthetic: compiler-generated bridge methods would count twice
                            // not @InitBinder: form setup that runs again and again and only adds noise
                            .on(isMethod().and(isPublic()).and(not(isStatic())).and(not(isSynthetic()))
                                    .and(not(isAnnotatedWith(
                                            named("org.springframework.web.bind.annotation.InitBinder"))))));
                })
                // Calls on Spring Data repositories (interfaces such as JpaRepository).
                .type(named(SPRING_DATA_CALL))
                .transform((builder, type, loader, module, domain) ->
                        builder.visit(Advice.to(RepositoryAdvice.class).on(named("invoke"))))
                // Calls to other services through RestTemplate or RestClient.
                .type(named(HTTP_REQUEST))
                .transform((builder, type, loader, module, domain) ->
                        builder.visit(Advice.to(HttpCallAdvice.class).on(named("execute").and(takesNoArguments()))))
                // JDBC: remember the SQL when a statement is prepared...
                .type(nameContains("Connection").and(hasSuperType(named("java.sql.Connection"))))
                .transform((builder, type, loader, module, domain) ->
                        builder.visit(Advice.to(PrepareAdvice.class).on(isMethod()
                                .and(named("prepareStatement").or(named("prepareCall")))
                                .and(takesArgument(0, String.class)))))
                // ...and time every query.
                .type(nameContains("Statement").and(hasSuperType(named("java.sql.Statement"))))
                .transform((builder, type, loader, module, domain) ->
                        builder.visit(Advice.to(ExecuteAdvice.class).on(isMethod()
                                .and(nameStartsWith("execute"))
                                .and(isPublic())
                                .and(takesNoArguments().or(takesArgument(0, String.class))))))
                .installOn(instrumentation);
    }
}
