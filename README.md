# Destination PSP

**Destination Payment Service Provider** (2021 blueprint: Destination Bank). **Indirect participant, through its IPS operator.** Validates the account (not closed or frozen), confirms the payee's name, screens, accepts (step 10), credits the Recipient (step 12) and confirms (step 13). Any fee to the Recipient is a separate line; the amount quoted arrives in full.

> The Recipient's bank or wallet: confirms who owns the account, credits the Recipient and reports the result back within seconds.

Part of the **NexusPay** proof of concept: a multilateral instant cross-border payment scheme that implements the BIS Innovation Hub **Project Nexus** specification on **Hyperledger Fabric**. Each participant in a Nexus payment is a separate repository.

**Status:** specification, ready for implementation · **Owner:** NexusPay Technical Operator · **Contact:** teamnexuspay@gmail.com

---

## 1. Where this repo fits

| Repo | Participant |
|---|---|
| [`nexuspay-gateway`](https://github.com/teamnexuspay/nexuspay-gateway) | NexusPay hub: Drunix ledger platform (a Hyperledger Fabric fork), the `nexuspay` chaincode, the Source and Destination Gateways and the network configuration ([`nexuspay-network/`](https://github.com/teamnexuspay/nexuspay-gateway/tree/main/nexuspay-network)) |
| [`source-psp`](https://github.com/teamnexuspay/source-psp) | Source PSP |
| [`source-ips-operator`](https://github.com/teamnexuspay/source-ips-operator) | Source IPS Operator |
| [`fxp`](https://github.com/teamnexuspay/fxp) | FX Provider (FXP) |
| [`source-sap`](https://github.com/teamnexuspay/source-sap) | Source SAP |
| [`destination-ips-operator`](https://github.com/teamnexuspay/destination-ips-operator) | Destination IPS Operator |
| [`destination-sap`](https://github.com/teamnexuspay/destination-sap) | Destination SAP |
| [`destination-psp`](https://github.com/teamnexuspay/destination-psp) | Destination PSP **← this repo** |

**The 13-step payment** (2024 worked example in the spec: EUR → SGD, €100 debited, rate 1.3774, S$135 credited). NexusPay holds no funds: it coordinates two domestic instant payments (steps 3 and 11), and the chaincode confirms within 60 seconds or reverses.

```mermaid
sequenceDiagram
    participant SP as Source PSP
    participant SI as Source IPS
    participant SS as Source SAP (FXP's EUR a/c)
    participant N as NexusPay gateways (Fabric)
    participant FX as FXP
    participant DI as Destination IPS
    participant DS as Destination SAP (FXP's SGD a/c)
    participant DP as Destination PSP
    Note over SP,DP: Before step 1: reference data, quotes, acmt.023/acmt.024 proxy resolution, Sender confirms
    SP->>SP: 1. Debit Sender €100 (keeps €1.50 fee)
    SP->>SI: 2. pacs.008
    SI->>SS: 3. Settle €98.50: Source PSP → FXP's EUR account
    SI->>N: 4. Forward pacs.008 to the Source Gateway
    N->>N: 5. Look up quote, apply 1.3774 → S$135.67, transform agents
    N->>DI: 6. Forward pacs.008 to the Destination IPS
    DI->>DS: 7. Send to the Destination SAP for review
    DS-->>DI: 8. FXP has the funds: approve payout
    DI->>DP: 9. pacs.008 for acceptance
    DP-->>DI: 10. Accept
    DI->>DP: 11. Settle S$135.67: FXP's SGD account → Destination PSP
    DP->>DP: 12. Deduct S$0.67 fee, credit Recipient S$135
    DP-->>SP: 13. pacs.002 back via Destination IPS → NexusPay → Source IPS, Sender told
    N-->>FX: Payment notification (callback)
```

## 2. Role

The Destination PSP holds the **Recipient's account**. It answers account verification (when the IPS asks), receives the `pacs.008` from the Destination IPS, credits the Recipient immediately (net of any fee it declared in advance) and returns `pacs.002`. It never talks to NexusPay directly.

**How it connects:** through the **Destination IPS** only (`destination-ips-operator`).

## 3. Responsibilities

1. Answer account verification for `acmt.023` routed by the IPS: confirm the account exists and return the account holder name for masking.
2. **Step 10:** on the `pacs.008` (step 9), validate the account (exists, not closed or frozen), confirm the payee's name, screen for sanctions and fraud, then confirm acceptance to the Destination IPS.
3. **Step 12:** after the IPS settles (step 11), credit the Recipient **exactly the amount quoted to the Sender** (S$135 in the example). Its own fee (S$0.67) was declared in advance and is shown as a **separate line**; it is never taken from the quoted amount.
4. **Step 13:** return `pacs.002`: `ACCC` on success, or `ACWP` (5-leg only; Nexus does not pass `ACWP` to the source side), `BLCK`, `RJCT` (+ ISO reason, mandatory) or `PDNG` (**NORM payments only**).
5. Accept or reject payments without a purpose code when local rules require one; must not reject because one was included.
6. Handle returns (a new `pacs.008` in this release), status requests (`pacs.028`), investigations, and cancellations by Nexus of High-Priority payments that ran out of time (`camt.056`, default reason `DS24`).

## 4. Interfaces

| Direction | Interface | Purpose |
|---|---|---|
| Receives (via Destination IPS) | Account verification request (from `acmt.023`) | Confirm account and name |
| Sends | Verification response (to `acmt.024`) | Account found / not found |
| Receives | `pacs.008` | Incoming payment |
| Sends | `pacs.002` | ACCC / RJCT / ACWP |
| Receives / sends | `pacs.028`, `camt.056` | Status requests; cancellation by Nexus of an expired High-Priority payment |
| Exposes | Recipient UI or notification | Demo: show funds arriving |

## 5. Data contract

Source of truth: **Nexus Message Specifications** (`2026-10-29-Nexus-Message-Specifications-final.xlsx`, Nexus Message Guidelines, all messages in draft), extracted to [`contracts/`](contracts/): `CONTRACTS.md` (required fields and reject rules per message) and one CSV per message and direction. The guidelines govern **IPSO ↔ Nexus** messages; for this PoC every IPSO also applies them to its own PSPs and SAPs, so all repos share one data model. Status legend (CPMI): **M** mandatory · **RC** recommended · **C** conditional · **O** optional · **N** must not be present (rejected).

| Message / field | Meaning for the Destination PSP |
|---|---|
| `pacs.008` (Nexus to IPSO) | `InstdAgt` = Destination PSP; `CdtrAgt` = Destination PSP; `Cdtr` (name, town, country), `CdtrAcct`; `IntrBkSttlmAmt` in destination currency; **`ChrgsInf`** carries its own pre-declared fee (S$0.67) as a separate charge line |
| `pacs.002` (IPSO to Nexus) | Sets `TxSts`: `ACCC` after crediting, `ACWP` (5-leg only), `BLCK`, `RJCT` with `Rsn/Cd` (mandatory), `PDNG` only for **NORM** payments (optional reason). `FctvIntrBkSttlmDt/Dt` (booking date, UTC) mandatory when booked |
| `acmt.023` / `acmt.024` | Account verification: confirm the account exists and is not closed or frozen, return the name and a **case-sensitive** boolean |
| `camt.056` | A High-Priority payment that ran out of time is cancelled by Nexus via the Destination IPS (default reason `DS24`) |

**Schemas and samples for this repo** (in [`contracts/xsd/`](contracts/xsd/) and [`contracts/samples/`](contracts/samples/); check a message with `python contracts/tools/validate.py inbound|outbound file.xml`):

| Schema | Direction | Used for |
|---|---|---|
| [`pacs.008.001.13_Nexus_outbound.xsd`](contracts/xsd/pacs.008.001.13_Nexus_outbound.xsd) · [sample](contracts/samples/pacs.008.001.13_outbound.xml) | Nexus → IPSO | Leg 2 transformed instruction (destination currency, destination agents) |
| [`pacs.002.001.15_Nexus_inbound.xsd`](contracts/xsd/pacs.002.001.15_Nexus_inbound.xsd) · [sample](contracts/samples/pacs.002.001.15_inbound.xml) | IPSO → Nexus | Leg 3 status from the destination side |
| [`acmt.023.001.04_Nexus_outbound.xsd`](contracts/xsd/acmt.023.001.04_Nexus_outbound.xsd) · [sample](contracts/samples/acmt.023.001.04_outbound.xml) | Nexus → IPSO | Request forwarded to the destination side |
| [`acmt.024.001.04_Nexus_inbound.xsd`](contracts/xsd/acmt.024.001.04_Nexus_inbound.xsd) · [sample](contracts/samples/acmt.024.001.04_inbound.xml) | IPSO → Nexus | Answer from the destination side |
| [`camt.056.001.11_Nexus_outbound.xsd`](contracts/xsd/camt.056.001.11_Nexus_outbound.xsd) · [sample](contracts/samples/camt.056.001.11_outbound.xml) | Nexus → IPSO | Cancellation of an expired HIGH-priority payment (DS24) |

An XSD failure is refused at the gateway with **HTTP 400**; after **HTTP 202**, rule failures come back as `admi.002` (`FF02`, `AG09`, `DS28`) and business failures as `pacs.002 RJCT` (payments) or a negative `acmt.024` (resolution).

The IPS-to-PSP format is chosen by the IPSO; in this PoC the Destination IPS passes these Nexus formats through.

**Rules from the XSDs that matter here:**

- **Account verification answer:** return the account holder's name (masked for display per the masking rules in spec 11.2) and `true`/`false` in lower case; give a reason code when `false`.
- **Status you give:** `ACCC` once credited (with the booking date), `RJCT` with an ISO reason, `BLCK`, `ACWP` (5-leg only) or `PDNG` for NORM payments only. Nexus turns `ACWP` into `ACCC` for the source side and does not forward `PDNG`.
- **Leg 5:** for HIGH-priority payments Nexus sends you a confirming `pacs.002` (`InstgAgt` = Nexus Gateway, `InstdAgt` = you) once the source side has been told.

## 6. Flows to implement

1. **Verification:** IPS request → account lookup → response.
2. **Accept and credit:** `pacs.008` (step 9) → checks → accept (10) → IPS settles (11) → credit Recipient (12) → `pacs.002 ACCC` (13) → notify Recipient.
3. **Reject:** closed account, sanctions hit, wrong currency → `pacs.002 RJCT` with reason.
4. **Return / cancellation:** return funds with a new `pacs.008` when needed; if Nexus cancels a High-Priority payment (`camt.056`), do not credit it.

## 7. Data it owns

- Recipient accounts and balances (simulated core banking).
- Incoming payment records keyed by UETR.
- Fee schedule declared to NexusPay (used by `GET /fees-and-amounts`).

## 8. Errors, exceptions and timeouts

- Checks not finished in time → reject rather than leave the payment hanging.
- Duplicate UETR → acknowledge, never credit twice.
- Amount or currency mismatch with the message → reject.

## 9. On NexusPay (Hyperledger Fabric)

- Not a Fabric organisation; its `pacs.002` closes the payment on the ledger via the Destination IPSO.
- Its declared fee is stored as reference data so Source PSPs can show the exact credit amount up front.

## Shared rules (apply to every repo)

| Rule | Requirement |
|---|---|
| Message standard | ISO 20022 2025 release: `pacs.008.001.13`, `pacs.002.001.15`, `acmt.023.001.04`, `acmt.024.001.04`, `pacs.028.001.06`, `camt.054.001.13`, `camt.056.001.11`, `camt.029.001.13`, `admi.002.001.01`, `admi.004.001.02` (`pacs.004.001.14` defined for future use only). Validate against the Nexus inbound/outbound XSDs. |
| Message ID | 35 characters: `YYYYMMDD` + `N` + `X` + type (`PS08`, `PS02`, `PS28`, `AC23`, `AC24`, `CA54`, `CA56`, `CA29`) + purpose digit (`1` default / proxy, `2` account verification) + 8-char sender sequence + 11-char sender ID (BIC-11 or Nexus-assigned) + `X`; date today or yesterday (UTC); unique per sender. |
| Payment ID | Every payment carries a **UETR** (UUID v4, RFC 4122), unchanged end to end and repeated in every `pacs.002` and any return. |
| Time | **UTC** in all messages, logs and APIs, millisecond precision `YYYY-MM-DDThh:mm:ss.sssZ`; numeric offsets are rejected. |
| Codes | ISO 20022 External Code Set only, in `<Cd>` (status, reason, proxy type, purpose). `<Prtry>` is rejected. |
| One payment per message | `NbOfTxs` = 1; `ChrgBr` = `DEBT`; two `ChrgsInf` lines (Source PSP fee, Destination PSP fee). |
| Character set | Restricted Latin set (CPMI). Identifiers must not start/end with `/` or contain `//`. |
| Timing | The NexusPay chaincode enforces a **60-second** end-to-end window for a payment. Every hop must respond well inside it. |
| Fees | Fully transparent: debit amount, effective FX rate, Destination PSP deducted fee (computed in advance) and credit amount are known before the Sender confirms. |
| Security (direct connections) | mTLS with OAuth2 client credentials bound to the certificate, per-API scopes, RFC 9421 message signatures (`rsa-pss-sha512`), `Content-Digest: sha-512`. On NexusPay the client certificate maps to a Fabric MSP identity. |
| Async semantics | `202 Accepted` means "received for processing", never "payment succeeded". The business answer arrives later as its own message. An XSD failure is refused with **HTTP 400**. |
| Personal data | Keep it out of logs and reports; operations APIs never return personal data. |

## 10. Technology stack and repository layout

Java 25 service; an indirect participant reached through the Destination IPS. The stack is the same in every NexusPay participant repo, so code and people can move between them.

| Area | Choice |
|---|---|
| Language | **Java 25** (LTS); records, sealed types and virtual threads are fine to use. |
| Build | **Gradle 9.4** through the wrapper (`./gradlew`), Kotlin DSL, versions in `gradle/libs.versions.toml`. No Maven. |
| Framework | **Spring Boot 4.1** (Spring Framework 7): web, validation, actuator, security. |
| ISO 20022 | The `iso20022` package in the service (see below): Java classes generated from the 17 Nexus XSDs in `contracts/xsd` with JAXB 4, plus XSD validation and the Nexus rules. |
| Link to its IPS | Spring `RestClient` over mTLS to the Destination IPS operator (no Fabric: this participant is indirect). |
| Data | H2 for `local`, `mock`, and `demo`; PostgreSQL 18 with Flyway migrations for other profiles. |
| Tests | JUnit 5 and contract tests that replay `contracts/samples`; PostgreSQL Testcontainers are not required for the prototype modes. |
| Local run | `./buildAndRun.sh` without Docker or PostgreSQL. |

**Layout**

```text
destination-psp/
├── settings.gradle.kts        # include("service")
├── build.gradle.kts           # plugin versions and group; no code
├── gradle/libs.versions.toml  # one place for versions
├── gradlew, gradlew.bat, gradle/wrapper/
├── compose.yaml               # local PostgreSQL 18 (started by bootRun)
├── Dockerfile, .dockerignore  # container image of the service for the cloud
├── .gitignore, .gitattributes
├── contracts/                 # contract files only (no code)
│   ├── xsd/                   # the 17 Nexus XSDs
│   ├── samples/               # one valid sample message per XSD
│   ├── CONTRACTS.md, csv/, nexus_message_spec.json   # rules from the Nexus Message Specifications
│   └── tools/                 # Python: validate.py, gen_samples.py (no JDK needed)
├── service/                   # Spring Boot 4 application
│   ├── build.gradle.kts
│   ├── src/main/java/com/nexuspay/destpsp/
│   │   ├── DestinationPspApplication.java
│   │   ├── iso20022/      # Nexus ISO 20022 code (same in every repo): XsdValidator, IsoXml, MessageIds, ExchangeRates, ...
│   │   ├── config/        # XsdValidator bean
│   │   ├── nexus/         # GET /api/nexus/messages: wiring check
│   │   ├── core/          # recipient accounts, credits
│   │   ├── verification/  # account verification for acmt.023, builds acmt.024
│   │   ├── inbound/       # pacs.008 handler, screening, pacs.002 reply
│   │   └── ipsclient/     # connector to destination-ips-operator
│   ├── src/main/resources/
│   │   ├── application.yaml
│   │   └── db/migration/V1__message_log.sql   # audit log of every ISO 20022 message
│   └── src/test/java/...       # iso20022 tests over contracts/samples + full start with Testcontainers
└── docs/
```

No front end in the first version; a recipient view can reuse the React setup from source-psp.

**Build and run**

```bash
./buildAndRun.sh --profile local
./buildAndRun.sh --profile mock
./buildAndRun.sh --profile demo
./buildAndRun.sh --build-only
./buildAndRun.sh --run-only --profile mock
./gradlew :service:bootRun --args='--spring.profiles.active=mock'
```

## Modes

| Profile | Database | Next-service calls | Per-request headers |
|---|---|---|---|
| `local` | In-memory H2 | Stubbed inside this service | `X-Test-Mode: true` explicitly stubs a request; `X-Demo-Mode: true` calls the configured Destination IPS |
| `mock` | In-memory H2 | Stubbed inside this service | `X-Test-Mode: true` stubs a request; no header uses profile stubs |
| `demo` | In-memory H2 | Real Destination IPS URL | `X-Demo-Mode: true` is passed through; no header uses the live profile behavior |
| Other profiles (for example `prod`) | PostgreSQL 18 via Flyway | Real configured services | No header is live |

The local, mock and demo profiles require neither Docker nor PostgreSQL. `compose.yaml` is optional and is intended only for prod-like PostgreSQL runs.

Both modes echo `X-Test-Mode` and `X-Demo-Mode` in responses. The selected mode is stored with message records where record storage is used.

### Build and deploy

- CI builds and tests with Gradle, runs contract validation, smoke-tests `/actuator/health/readiness`, `/swagger-ui/index.html`, and `/v3/api-docs`, and runs CodeQL, dependency review, and ZAP.
- AWS CodeBuild builds the backend image as `135002446852.dkr.ecr.ap-southeast-2.amazonaws.com/nexuspay/destination-psp-backend:<commit>`; it does not push or build a UI.
- Kubernetes manifests are under [`k8s/destination-psp/`](k8s/destination-psp/). The deployment has one replica and routes traffic only to `destination-psp-backend`.

| Setting | Environment variable | Default |
|---|---|---|
| Active profile | `SPRING_PROFILES_ACTIVE` | `local` locally, `demo` in the container |
| HTTP port | `PORT` | `8087` |
| Destination IPS | `DESTINATION_IPS_URL` | `http://localhost:8086` |
| PostgreSQL URL | `DB_URL` | Used only outside local/mock/demo profiles |
| PostgreSQL user | `DB_USERNAME` | Secret-backed in Kubernetes |
| PostgreSQL password | `DB_PASSWORD` | Secret-backed in Kubernetes |

**Run in the cloud.** `compose.yaml` is for local work only. For the cloud, the `Dockerfile` builds the service (JDK 25 + Gradle) into a small JRE 25 image that runs as a non-root user; push it to your registry and deploy it on any container platform (Kubernetes, ECS, Azure Container Apps, Cloud Run, ...) with a managed PostgreSQL.

```bash
docker build -t destination-psp .
docker run -p 8087:8087 -e DB_URL=jdbc:postgresql://<host>:5432/destination_psp \
  -e DB_USERNAME=<user> -e DB_PASSWORD=<secret> destination-psp
```

| Setting | Environment variable | Default (local) |
|---|---|---|
| Database | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (password from a secret) | `compose.yaml` database on port 5439 |
| HTTP port | `PORT` (set by platforms such as Cloud Run) | `8087` |
| Health probes | liveness `/actuator/health/liveness`, readiness `/actuator/health/readiness` | on |

**Contract files and code.** `contracts/` holds only the contract files. The code that uses them is the `iso20022` package inside the service; the build generates Java classes from `contracts/xsd` and copies the XSDs into the jar. The package gives you:

- generated classes per XSD, e.g. `iso20022.pacs008.inbound.Document`, read and written with `IsoXml.read` / `IsoXml.write` (both validate against the XSD);
- `XsdValidator`: picks the XSD from the message namespace and direction (an invalid inbound message means HTTP 400);
- `MessageIds`, `VerificationIds`, `Uetrs`, `NexusTime`: the 35-character IDs, UUID v4 and UTC millisecond timestamps;
- `ExchangeRates`: exactly 8 decimals for `PreAgrdXchgRate`, and destination amount rounded half-up (EUR 98.50 × 1.37740000 = SGD 135.67);
- `PaymentStatus`: the pacs.002 statuses and how Nexus forwards them (ACWP becomes ACCC; PDNG is not forwarded).

The `contracts/` folder and the `iso20022` package are the same in every participant repo (only the package prefix differs). When the shared rules change, update all of them together.

## 11. Milestones

1. Simulated accounts and verification.
2. pacs.008 → credit → pacs.002 against a mocked IPS.
3. Full flow with `destination-ips-operator`.
4. Exceptions, returns and recall.

## 12. Acceptance criteria (definition of done)

- Recipient receives exactly the amount quoted to the Sender; any fee appears as a separate line.
- Every `pacs.008` gets a `pacs.002` inside the SLA.
- No double credit for a repeated UETR.

## 13. References

- NexusPay: Overview and Technical Specification (project document): https://claude.ai/artifact/K7BPGGMjGQBtAJqWFsUkBd
- Spec sections 11.2 (Addressing), 11.4 (Payment processing, exceptions), 11.6 (Messaging, purpose codes)
- Nexus Payments Docs: https://docs.nexusglobalpayments.org
- Message guidelines and XSDs: https://docs.nexusglobalpayments.org/messaging-and-translation/message-guidelines-excel
- Data contract extract: [`contracts/CONTRACTS.md`](contracts/CONTRACTS.md), from `2026-10-29-Nexus-Message-Specifications-final.xlsx`
