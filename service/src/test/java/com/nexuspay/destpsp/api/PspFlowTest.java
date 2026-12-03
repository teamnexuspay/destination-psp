package com.nexuspay.destpsp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nexuspay.destpsp.iso20022.Direction;
import com.nexuspay.destpsp.iso20022.XsdValidator;
import com.nexuspay.destpsp.support.TestBase;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PspFlowTest extends TestBase {

    private static final XsdValidator XSD = XsdValidator.load();

    private static void assertStatus(HttpResponse<String> r, String status, String reason) {
        assertEquals(200, r.statusCode(), r.body());
        assertTrue(XSD.validate(r.body().getBytes(StandardCharsets.UTF_8), Direction.INBOUND).valid(), r.body());
        assertTrue(r.body().contains("<TxSts>" + status + "</TxSts>"), r.body());
        if (reason != null) {
            assertTrue(r.body().contains("<Cd>" + reason + "</Cd>"), r.body());
        }
    }

    private String balance(String account, boolean demo) throws Exception {
        HttpResponse<String> r = demo ? get("/v1/accounts/" + account, "X-Demo-Mode", "true") : get("/v1/accounts/" + account);
        assertEquals(200, r.statusCode());
        return r.body().replaceAll(".*\"balance\":([0-9.]+).*", "$1");
    }

    @Test
    void acceptedThenCreditedLessTheFee() throws Exception {
        int seq = nextSeq();
        UUID uetr = UUID.randomUUID();
        assertStatus(post("/iso20022/pacs008", pacs008(seq, uetr, "1234567890", "2234567890")), "ACCC", null);
        assertEquals("0.00", balance("2234567890", false));
        assertEquals(202, post("/iso20022/pacs002", pacs002(seq, uetr, "ACCC")).statusCode());
        assertEquals("135.00", balance("2234567890", false));
        assertEquals(202, post("/iso20022/pacs002", pacs002(seq, uetr, "ACCC")).statusCode());
        assertEquals("135.00", balance("2234567890", false));
        assertTrue(get("/v1/accounts/2234567890/transactions").body().contains("CREDITED"));
    }

    @Test
    void unknownAccountIsRefused() throws Exception {
        assertStatus(post("/iso20022/pacs008", pacs008(nextSeq(), UUID.randomUUID(), "1234567890", "5555555555")), "RJCT", "AC03");
    }

    @Test
    void closedAccountIsRefused() throws Exception {
        assertStatus(post("/iso20022/pacs008", pacs008(nextSeq(), UUID.randomUUID(), "1234567890", "9999999999")), "RJCT", "AC04");
    }

    @Test
    void blockedAccountIsRefused() throws Exception {
        assertStatus(post("/iso20022/pacs008", pacs008(nextSeq(), UUID.randomUUID(), "1234567890", "3234567890")), "RJCT", "AC06");
    }

    @Test
    void finalRejectionCreditsNothing() throws Exception {
        int seq = nextSeq();
        UUID uetr = UUID.randomUUID();
        assertStatus(post("/iso20022/pacs008", pacs008(seq, uetr)), "ACCC", null);
        assertEquals(202, post("/iso20022/pacs002", pacs002(seq, uetr, "RJCT")).statusCode());
        assertEquals("0.00", balance("1234567890", false));
        assertTrue(get("/v1/accounts/1234567890/transactions").body().contains("REJECTED"));
    }

    @Test
    void demoTrafficUsesItsOwnBook() throws Exception {
        int seq = nextSeq();
        UUID uetr = UUID.randomUUID();
        assertStatus(post("/iso20022/pacs008", pacs008(seq, uetr), "X-Demo-Mode", "true"), "ACCC", null);
        post("/iso20022/pacs002", pacs002(seq, uetr, "ACCC"), "X-Demo-Mode", "true");
        assertEquals("0.00", balance("1234567890", false));
    }
}
