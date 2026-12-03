# destination-psp

The **Destination PSP**: the recipient's bank (Nexus payment steps 9, 10 and 12).

Part of **NexusPay**, the DRUNIX Hackathon 2026 prototype by Team BNS Workflow — one hub linking domestic instant
payment systems, based on the BIS Innovation Hub's Project Nexus blueprint. Organisation: https://github.com/teamnexuspay

## Where it sits

```
Destination IPS operator ──POST /iso20022/pacs008──▶ destination-psp   (synchronous: pacs.002 ACCC or RJCT)
Destination IPS operator ──POST /iso20022/pacs002──▶ destination-psp   (final status)
```

`destination-ips-operator` calls this service when its `DESTINATION_PSP_URL` points here, for example
`http://destination-psp-backend.destination-psp:8087`. Left empty, the operator simulates this participant itself.

## Behaviour

- **pacs.008:** the creditor account is `CdtrAcct`. The PSP answers **ACCC** and records the payment as pending, or
  **RJCT** with `AGNT` (another PSP named as `CdtrAgt`), `AC03` (no such account), `AC04` (closed) or `AC06` (blocked).
- **pacs.002:** ACCC credits the recipient, less this PSP's fee (`PSP_FEE`, default SGD 0.67), exactly once;
  any other status marks the payment rejected.
- Prototype accounts: `1234567890` Tan Wei Ling, `2234567890` Lim Ah Kow (open), `3234567890` (blocked),
  `9999999999` Closed Account Pte Ltd (closed) — the same people destination-ips-operator's proxy directory knows.

Modes, as in every NexusPay service: `X-Test-Mode: true` (mock) answers ACCC without changing any account;
`X-Demo-Mode: true` uses a separate demo book; no header is live. Data is in memory in every profile.

## API

The contract is `service/src/main/resources/static/openapi.yaml` (Swagger at `/swagger-ui.html`). Every XML example in
it is validated against the Nexus XSDs in `contracts/xsd` by `OpenApiContractTest`.

| Endpoint | Purpose |
|---|---|
| `POST /iso20022/pacs008` | Check and accept a payment; answers a pacs.002 at once |
| `POST /iso20022/pacs002` | Final status from the Destination IPS operator |
| `GET /v1/accounts/{account}` | Name, status, balance |
| `GET /v1/accounts/{account}/transactions` | Payments received |
| `GET /v1/connectivity/heartbeat` | Liveness |

## Run

```bash
./gradlew build                 # compile, tests, contract checks
./gradlew :service:bootRun      # http://localhost:8087
curl -X POST -H 'Content-Type: application/xml' --data-binary @contracts/samples/pacs.008.001.13_outbound.xml \
  localhost:8087/iso20022/pacs008
```

Container: `docker build -t destination-psp .` · Kubernetes: `k8s/destination-psp/` (one replica; in-memory data) · AWS CodeBuild: `buildspec.yml`.

## Stack

Java 25, Spring Boot 4, Gradle, Jackson 3, springdoc; JAXB classes generated from the Nexus XSDs. CI: build and tests,
CodeQL, dependency review, OWASP ZAP baseline; Dependabot.

Contact: [teamnexuspay@gmail.com](mailto:teamnexuspay@gmail.com) · Licence: Apache 2.0.
