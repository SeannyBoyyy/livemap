package dev.livemap.agent;

import net.bytebuddy.asm.Advice;

/** Copied into the execute methods of every JDBC statement class. */
final class ExecuteAdvice {

    @Advice.OnMethodEnter(suppress = Throwable.class)
    static Object enter(@Advice.This Object statement,
                        @Advice.Argument(value = 0, optional = true) Object sql) {
        return Recorder.enterQuery(statement, sql);
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class, suppress = Throwable.class)
    static void exit(@Advice.Enter Object span, @Advice.Thrown Throwable thrown) {
        Recorder.exit(span, thrown);
    }
}
