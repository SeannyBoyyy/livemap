package dev.livemap.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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
        assertEquals("select * from files where dir = ?",
                Sql.normalize("select * from files where dir = 'C:\\' and token = 'abc-SECRET' order by id"));
        // nor may a value from a comment come back
        assertEquals("select * from t where a = ?",
                Sql.normalize("select * from t where a = 'x\\'y' /* it's bob@example.com */"));
        // MySQL also allows \" inside "text"
        assertFalse(Sql.normalize(
                "select * from t where a = \"say \\\"hi\" and pw = 'abc-SECRET' and b = \"x\"").contains("SECRET"));
    }

    @Test
    void anApostropheInACommentShowsNoValue() {
        assertEquals("select * from users where email = ?",
                Sql.normalize("select * from users -- don't list deleted\n where email = 'bob@example.com'"));
        assertEquals("select * from users where name = ?",
                Sql.normalize("/* user's report */ select * from users where name = 'Bob'"));
        // two of them can look like the start and the end of a text
        assertEquals("select * from users where name = ?",
                Sql.normalize("/* don't */ select * from users where name = 'Bob' /* can't */"));
        assertEquals("select * from users where name = ?",
                Sql.normalize("-- don't\nselect * from users where name = 'Bob' # can't"));
    }

    @Test
    void valuesInCommentsStayHidden() {
        assertEquals("select ? from users",
                Sql.normalize("select 1 /* 'abc-SECRET' 41111111 bob@example.com */ from users -- 'pw' abc123"));
        // a comment that is never closed
        assertEquals("select ?", Sql.normalize("select 1 /* bob@example.com"));
        // -- and /* inside a text start no comment, and #>> is a PostgreSQL operator
        assertEquals("select * from t where a = ? and b = ? and c #>> ? = ?",
                Sql.normalize("select * from t where a = '--' and b = '/*' and c #>> '{x}' = 'y'"));
    }

    @Test
    void anApostropheInAQuotedNameShowsNoValue() {
        assertEquals("select \"it's\" from t where token = ?",
                Sql.normalize("select \"it's\" from t where token = 'abc-SECRET'"));
        assertEquals("select `it's` from t where token = ?",
                Sql.normalize("select `it's` from t where token = 'abc-SECRET'"));
    }

    @Test
    void aBrokenQueryIsShownOnlyUpToItsFirstValue() {
        // O'Brien pasted into a query as it is leaves one quote too many
        assertEquals("select * from users where name = ?",
                Sql.normalize("select * from users where name = 'O'Brien' and token = 'abc-SECRET'"));
        assertEquals("select * from users where name = O?",
                Sql.normalize("select * from users where name = O'Brien"));
        assertEquals("select ?", Sql.normalize("select $$abc-SECRET from t"));
        // with two such names the quotes are even again, so only the failure gives it away
        assertEquals("select * from users where name = ?",
                Sql.normalize("select * from users where name = 'O'Brien' and city = 'D'Arcy'", true));
        // a stray " takes a value with it
        assertEquals("select * from users where a = ?",
                Sql.normalize("select * from users where a = \"x and b = 'abc-SECRET' and c = \"y\"", true));
        // or swallows the start of a comment
        assertEquals("select ?", Sql.normalize("select \" /* \"abc-SECRET */", true));
        // a one-word name is still shown
        assertEquals("insert into \"users\" (name) values (?",
                Sql.normalize("insert into \"users\" (name) values ('Bob')", true));
        // a failed query without any text stays whole
        assertEquals("select * from nowhere where id = ?",
                Sql.normalize("select * from nowhere where id = 7", true));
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
        assertEquals("select ? from a", Sql.normalize("select /* " + "word ".repeat(100_000) + "*/ 1 from a"));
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
