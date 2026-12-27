package dev.livemap.agent;

import net.bytebuddy.asm.Advice;

/** A prepared statement's execute() receives no SQL, so note it when the statement is created. */
final class PrepareAdvice {

    @Advice.OnMethodExit(suppress = Throwable.class)
    static void exit(@Advice.Argument(0) String sql, @Advice.Return Object statement) {
        Recorder.prepared(statement, sql);
    }
}
