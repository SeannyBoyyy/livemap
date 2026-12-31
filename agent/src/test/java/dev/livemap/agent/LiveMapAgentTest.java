package dev.livemap.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LiveMapAgentTest {

    @Test
    void aPortThatCannotExistIsIgnored() {
        assertEquals(7071, LiveMapAgent.port("port=7071,repeats=10"));
        assertEquals(7070, LiveMapAgent.port("port=99999"));
        assertEquals(7070, LiveMapAgent.port("port=0"));
        assertEquals(7070, LiveMapAgent.port(null));
    }
}
