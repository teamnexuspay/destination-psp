package com.nexuspay.destpsp.api;

import com.nexuspay.destpsp.accounts.CustomerAccounts;
import com.nexuspay.destpsp.config.ParticipantProperties;
import com.nexuspay.destpsp.iso20022.Direction;
import com.nexuspay.destpsp.iso20022.ValidationResult;
import com.nexuspay.destpsp.iso20022.XsdValidator;
import com.nexuspay.destpsp.translation.PaymentFacts;
import com.nexuspay.destpsp.translation.StatusMessages;
import com.nexuspay.destpsp.translation.XmlDoc;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * What the Destination IPS operator calls (its DESTINATION_PSP_URL):
 * <ul>
 *   <li>{@code POST /iso20022/pacs008}: check the creditor account and accept; answers a pacs.002 at once, ACCC or RJCT
 *       (AGNT not this PSP, AC03 no such account, AC04 closed, AC06 blocked);</li>
 *   <li>{@code POST /iso20022/pacs002}: the final status; ACCC credits the recipient less the fee, anything else rejects.</li>
 * </ul>
 * X-Test-Mode answers ACCC without touching any account; X-Demo-Mode uses the separate demo book.
 */
@RestController
public class PspController {

    private static final Logger log = LoggerFactory.getLogger(PspController.class);

    private final XsdValidator validator;
    private final StatusMessages messages;
    private final CustomerAccounts accounts;
    private final ParticipantProperties properties;

    public PspController(XsdValidator validator, StatusMessages messages, CustomerAccounts accounts, ParticipantProperties properties) {
        this.validator = validator;
        this.messages = messages;
        this.accounts = accounts;
        this.properties = properties;
    }

    @PostMapping(path = "/iso20022/pacs008", consumes = {"application/xml", "text/xml"}, produces = "application/xml")
    public ResponseEntity<byte[]> pacs008(@RequestBody byte[] xml,
                                          @RequestHeader(name = "X-Test-Mode", required = false) String testMode,
                                          @RequestHeader(name = "X-Demo-Mode", required = false) String demoMode) {
        ValidationResult v = validator.validate(xml, Direction.OUTBOUND);
        if (!v.valid()) {
            return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN).body(v.errors().toString().getBytes());
        }
        PaymentFacts f = PaymentFacts.read(xml);
        String reason = null;
        if (!Modes.on(testMode)) {
            CustomerAccounts.Book book = accounts.book(Modes.on(demoMode));
            if (!properties.bic().equals(f.pspBic())) {
                reason = "AGNT";
            } else {
                reason = switch (book.check(f.creditorAccount())) {
                    case OK -> null;
                    case NO_SUCH_ACCOUNT -> "AC03";
                    case CLOSED -> "AC04";
                    case BLOCKED -> "AC06";
                };
                if (reason == null) {
                    book.accept(f.uetr(), f.creditorAccount(), f.amount());
                }
            }
        }
        log.info("Payment {} of {} {} to {}: {}", f.uetr(), f.amount(), f.currency(), f.creditorAccount(), reason == null ? "ACCC" : reason);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML)
                .body(messages.pacs002(f, reason == null ? "ACCC" : "RJCT", reason));
    }

    @PostMapping(path = "/iso20022/pacs002", consumes = {"application/xml", "text/xml"})
    public ResponseEntity<Void> pacs002(@RequestBody byte[] xml,
                                        @RequestHeader(name = "X-Test-Mode", required = false) String testMode,
                                        @RequestHeader(name = "X-Demo-Mode", required = false) String demoMode) {
        ValidationResult v = validator.validate(xml, Direction.INBOUND);
        if (!v.valid()) {
            return ResponseEntity.badRequest().build();
        }
        XmlDoc d = XmlDoc.parse(xml);
        String uetr = d.text("TxInfAndSts", "OrgnlUETR");
        String status = d.text("TxInfAndSts", "TxSts");
        if (!Modes.on(testMode) && uetr != null) {
            CustomerAccounts.Book book = accounts.book(Modes.on(demoMode));
            boolean done = "ACCC".equals(status) ? book.credit(uetr) : book.reject(uetr);
            log.info("Final status {} for {}: {}", status, uetr, done ? "applied" : "nothing pending");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
    }

    @GetMapping("/v1/accounts/{account}")
    public ResponseEntity<Map<String, Object>> account(@PathVariable String account,
                                                       @RequestHeader(name = "X-Demo-Mode", required = false) String demoMode) {
        CustomerAccounts.Book book = accounts.book(Modes.on(demoMode));
        return book.account(account).map(a -> {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("account", a.account());
            body.put("name", a.name());
            body.put("status", a.status() == null ? "OPEN" : a.status());
            body.put("currency", properties.currency());
            body.put("balance", book.balance(a.account()));
            return ResponseEntity.ok(body);
        }).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/v1/accounts/{account}/transactions")
    public ResponseEntity<List<CustomerAccounts.Payment>> transactions(@PathVariable String account,
                                                                       @RequestHeader(name = "X-Demo-Mode", required = false) String demoMode) {
        CustomerAccounts.Book book = accounts.book(Modes.on(demoMode));
        if (book.account(account).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(book.transactions(account));
    }

    @GetMapping("/v1/connectivity/heartbeat")
    public Map<String, String> heartbeat() {
        return Map.of("status", "UP", "participant", properties.bic());
    }
}
