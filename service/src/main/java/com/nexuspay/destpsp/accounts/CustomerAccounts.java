package com.nexuspay.destpsp.accounts;

import com.nexuspay.destpsp.config.ParticipantProperties;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * The recipients' accounts at this PSP, in memory, with a separate book for demo traffic.
 *
 * <p>Step 10: a payment the PSP accepts is recorded as PENDING. Step 12: the final ACCC credits the recipient, less
 * this PSP's fee; any other final status marks it REJECTED. Credits happen once, however often a status is repeated.
 */
@Component
public class CustomerAccounts {

    /** Why a payment is accepted or refused. */
    public enum Check { OK, NO_SUCH_ACCOUNT, CLOSED, BLOCKED }

    /** A payment to one of this PSP's customers. */
    public record Payment(String uetr, String account, BigDecimal amount, BigDecimal fee, BigDecimal credited, String status) { }

    /** One book (live or demo). */
    public static final class Book {
        private final Map<String, ParticipantProperties.Account> accounts = new ConcurrentHashMap<>();
        private final Map<String, BigDecimal> balances = new ConcurrentHashMap<>();
        private final Map<String, Payment> payments = new ConcurrentHashMap<>();
        private final List<String> order = new ArrayList<>();
        private final BigDecimal fee;

        Book(List<ParticipantProperties.Account> seed, BigDecimal fee) {
            for (ParticipantProperties.Account a : seed) {
                accounts.put(a.account(), a);
                balances.put(a.account(), BigDecimal.ZERO.setScale(2));
            }
            this.fee = fee;
        }

        public Check check(String account) {
            ParticipantProperties.Account a = account == null ? null : accounts.get(account);
            if (a == null) {
                return Check.NO_SUCH_ACCOUNT;
            }
            return switch (a.status() == null ? "OPEN" : a.status().toUpperCase()) {
                case "CLOSED" -> Check.CLOSED;
                case "BLOCKED" -> Check.BLOCKED;
                default -> Check.OK;
            };
        }

        /** Step 10: accepted, awaiting the final status. Repeating it changes nothing. */
        public synchronized void accept(String uetr, String account, BigDecimal amount) {
            if (payments.putIfAbsent(uetr, new Payment(uetr, account, amount, fee, BigDecimal.ZERO, "PENDING")) == null) {
                order.add(uetr);
            }
        }

        /** Step 12: credit the recipient, once. */
        public synchronized boolean credit(String uetr) {
            Payment p = payments.get(uetr);
            if (p == null || !"PENDING".equals(p.status())) {
                return false;
            }
            BigDecimal credited = p.amount().subtract(p.fee()).max(BigDecimal.ZERO);
            balances.merge(p.account(), credited, BigDecimal::add);
            payments.put(uetr, new Payment(uetr, p.account(), p.amount(), p.fee(), credited, "CREDITED"));
            return true;
        }

        public synchronized boolean reject(String uetr) {
            Payment p = payments.get(uetr);
            if (p == null || !"PENDING".equals(p.status())) {
                return false;
            }
            payments.put(uetr, new Payment(uetr, p.account(), p.amount(), p.fee(), BigDecimal.ZERO, "REJECTED"));
            return true;
        }

        public Optional<ParticipantProperties.Account> account(String account) {
            return Optional.ofNullable(accounts.get(account));
        }

        public BigDecimal balance(String account) {
            return balances.get(account);
        }

        public synchronized List<Payment> transactions(String account) {
            return order.stream().map(payments::get).filter(p -> p.account().equals(account)).toList();
        }
    }

    private final Book live;
    private final Book demo;

    public CustomerAccounts(ParticipantProperties properties) {
        this.live = new Book(properties.accounts(), properties.fee());
        this.demo = new Book(properties.accounts(), properties.fee());
    }

    public Book book(boolean demoMode) {
        return demoMode ? demo : live;
    }
}
