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
    void aBackslashBeforeAQuoteNeverShowsAValue() {
        // MySQL reads \' as a quote inside the text.
        assertEquals("select * from users where name = ?",
                Sql.normalize("select * from users where name = 'O\\'Brien' and token = 'abc-SECRET'"));
        // Other databases read the same two characters as a backslash and then the end of the text.
        assertEquals("select * from files where dir = ? order by id",
                Sql.normalize("select * from files where dir = 'C:\\' and token = 'abc-SECRET' order by id"));
    }

    @Test
    void listsOfAnyLengthLookTheSame() {
        assertEquals(Sql.normalize("delete from a where id in (?, ?)"),
                Sql.normalize("delete from a where id in (1,2,3)"));
    }

    @Test
    void lessCommonWaysOfWritingValuesAreHiddenToo() {
        assertEquals("select * from u where a = ? and b = ? and c = ?",
                Sql.normalize("select * from u where a = 0x41F and b = 1e5 and c = $$it's a secret$$"));
        // a numbered parameter such as $1 is not the start of a $$ text
        assertEquals("select ?, ? from u where id = $?",
                Sql.normalize("select $tag$abc$tag$, 'a $$ b' from u where id = $1"));
    }

    @Test
    void veryLongListsAndTextsDoNotCrash() {
        assertEquals("select * from a where id in (?)",
                Sql.normalize("select * from a where id in (" + "?, ".repeat(100_000) + "?)"));
        assertEquals("insert into t values (?)",
                Sql.normalize("insert into t values ('" + "it''s ".repeat(100_000) + "')"));
        assertEquals("insert into t values (?)",
                Sql.normalize("insert into t values ($$" + "word ".repeat(100_000) + "$$)"));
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
