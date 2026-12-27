package dev.livemap.agent;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import net.bytebuddy.asm.Advice;

/**
 * Byte Buddy copies these two methods into every public method of the application's
 * controllers, services and repositories. "suppress" means an error here never reaches the app.
 */
final class MethodAdvice {

    /** The agent replaces this parameter with "controller", "service" or "repository". */
    @Retention(RetentionPolicy.RUNTIME)
    @interface Layer {
    }

    @Advice.OnMethodEnter(suppress = Throwable.class)
    static Object enter(@Layer String layer,
                        @Advice.Origin("#t") String type,
                        @Advice.Origin("#m") String method) {
        return Recorder.enter(layer, type, method);
    }

    // onThrowable: also record methods that throw an exception.
    @Advice.OnMethodExit(onThrowable = Throwable.class, suppress = Throwable.class)
    static void exit(@Advice.Enter Object span, @Advice.Thrown Throwable thrown) {
        Recorder.exit(span, thrown);
    }
}
