package dev.livemap.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class UrlPathTest {

    @Test
    void idsAndTokensBecomePlaceholders() {
        assertEquals("/users/{id}/orders/{id}", UrlPath.template("/users/42/orders/3f2b8c1e-9a4d-4e7b-b1c2-5d6e7f8a9b0c"));
        assertEquals("/{id}/send", UrlPath.template("/bot123456:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw/send"));
    }

    @Test
    void ordinaryWordsStay() {
        assertEquals("/v2/shipping-information-lookup/", UrlPath.template("/v2/shipping-information-lookup/"));
        assertEquals("/", UrlPath.template(""));
    }
}
