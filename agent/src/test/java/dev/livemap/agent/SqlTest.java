package dev.livemap.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SqlTest {

    @Test
    void valuesBecomeQuestionMarks() {
        assertEquals("select * from t1 where name = ? and age > ?",
                Sql.normalize("select *  from t1\n where name = 'O''Brien' and age > 30"));
    }

    @Test
    void listsOfAnyLengthLookTheSame() {
        assertEquals(Sql.normalize("delete from a where id in (?, ?)"),
                Sql.normalize("delete from a where id in (1,2,3)"));
    }

    @Test
    void textIsEscapedForJson() {
        assertEquals("\"a \\\"b\\\" \\\\ \\u000a\"", Collector.quote("a \"b\" \\ \n"));
    }

    @Test
    void agentOptionsAreRead() {
        assertEquals(7071, LiveMapAgent.option("port=7071,repeats=10", "port", 7070));
        assertEquals(5, LiveMapAgent.option(null, "repeats", 5));
    }
}
