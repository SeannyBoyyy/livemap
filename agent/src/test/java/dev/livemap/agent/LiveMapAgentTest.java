package dev.livemap.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import net.bytebuddy.description.type.TypeDescription;
import org.junit.jupiter.api.Test;

class LiveMapAgentTest {

    @Test
    void aPortThatCannotExistIsIgnored() {
        assertEquals(7071, LiveMapAgent.port("port=7071,repeats=10"));
        assertEquals(7070, LiveMapAgent.port("port=99999"));
        assertEquals(7070, LiveMapAgent.port("port=0"));
        assertEquals(7070, LiveMapAgent.port(null));
    }

    // stand-ins for @Controller, @RestController and an app's own annotation
    @Retention(RetentionPolicy.RUNTIME)
    @interface Controller {}

    @Retention(RetentionPolicy.RUNTIME)
    @Controller
    @interface RestController {}

    @Retention(RetentionPolicy.RUNTIME)
    @RestController
    @interface ApiController {}

    @ApiController
    static class OrderApi {}

    @Test
    void anAnnotationThatHoldsTheRightOneCounts() {
        var controller = LiveMapAgent.stereotype(Controller.class.getName());

        assertTrue(controller.matches(TypeDescription.ForLoadedType.of(OrderApi.class)));
        assertFalse(controller.matches(TypeDescription.ForLoadedType.of(LiveMapAgentTest.class)));
    }
}
