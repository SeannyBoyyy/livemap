package dev.livemap.agent;

import net.bytebuddy.asm.Advice;

/** Copied into the method that sends each RestTemplate or RestClient request. */
final class HttpCallAdvice {

    @Advice.OnMethodEnter(suppress = Throwable.class)
    static Object enter(@Advice.This Object request) {
        return Recorder.enterHttpCall(request);
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class, suppress = Throwable.class)
    static void exit(@Advice.Enter Object span, @Advice.Thrown Throwable thrown) {
        Recorder.exit(span, thrown);
    }
}
