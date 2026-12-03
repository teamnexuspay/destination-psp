package com.nexuspay.destpsp.config;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * This Destination PSP: its BIC, currency, its fee per incoming payment and its customers' accounts (prototype seed).
 *
 * @param bic      this PSP's BIC (the pacs.008's CdtrAgt must name it)
 * @param currency the account currency
 * @param fee      deducted from each credited payment (step 12)
 * @param accounts the recipient accounts held here
 */
@ConfigurationProperties("participant")
public record ParticipantProperties(String bic, String currency, BigDecimal fee, List<Account> accounts) {

    /** A customer account. {@code status} is OPEN, CLOSED or BLOCKED. */
    public record Account(String account, String name, String status) { }

    public ParticipantProperties {
        fee = fee == null ? BigDecimal.ZERO : fee;
        accounts = accounts == null ? List.of() : List.copyOf(accounts);
    }
}
