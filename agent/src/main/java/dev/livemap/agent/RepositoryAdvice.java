package dev.livemap.agent;

import net.bytebuddy.asm.Advice;

/** A Spring Data repository has no class of its own, so this hooks the step every call goes through. */
final class RepositoryAdvice {

    @Advice.OnMethodEnter(suppress = Throwable.class)
    static Object enter(@Advice.Argument(0) Object invocation) {
        return Recorder.enterRepository(invocation);
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class, suppress = Throwable.class)
    static void exit(@Advice.Enter Object span, @Advice.Thrown Throwable thrown) {
        Recorder.exit(span, thrown);
    }
}
