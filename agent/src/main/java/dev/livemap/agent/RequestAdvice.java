package dev.livemap.agent;

import net.bytebuddy.asm.Advice;

/** Copied into Spring's DispatcherServlet.doDispatch(), which runs once for each request. */
final class RequestAdvice {

    @Advice.OnMethodEnter(suppress = Throwable.class)
    static Object enter(@Advice.Argument(0) Object request) {
        return Recorder.enterRequest(request);
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class, suppress = Throwable.class)
    static void exit(@Advice.Enter Object span,
                     @Advice.Argument(0) Object request,
                     @Advice.Thrown Throwable thrown) {
        Recorder.exitRequest(span, request, thrown);
    }
}
