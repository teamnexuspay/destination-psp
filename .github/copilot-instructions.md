# Destination PSP agent instructions

## Repository purpose

- This is a Java 25 Spring Boot 4.1 service for the Destination PSP participant in the NexusPay proof of concept.
- The service communicates with the Destination IPS, never directly with NexusPay or Fabric.
- Implement recipient account verification, inbound `pacs.008` handling, crediting, `pacs.002` responses, returns, status requests, and cancellation handling.
- Treat [README.md](../README.md) and [contracts/CONTRACTS.md](../contracts/CONTRACTS.md) as the domain and protocol source of truth. Keep contract behavior consistent with the XSDs and samples.

## Technology and layout

- Use Gradle 9.4 through `./gradlew`; dependency versions belong in `gradle/libs.versions.toml`.
- Use Java 25, records, sealed types, and virtual threads where appropriate. Follow Spring Boot and Spring Framework conventions already used by the repository.
- Keep application code under `service/src/main/java/com/nexuspay/destpsp/`.
- Put shared ISO 20022 support in `iso20022/`; put recipient and balance behavior in `core/`; account verification in `verification/`; payment handling in `inbound/`; and IPS connectivity in `ipsclient/`.
- Keep contract assets only under `contracts/`; generated JAXB classes belong under the Gradle build output and must not be committed.
- Add or update Flyway migrations in `service/src/main/resources/db/migration/`. Do not use ad hoc schema changes.
- Use `application.yaml` and environment variables for configuration. Preserve the existing `PORT`, `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` settings.

## Contract rules

- Preserve ISO 20022 2025 message versions and validate inbound and outbound XML against the matching XSD profile.
- Use `IsoXml.read` and `IsoXml.write` for generated JAXB documents. Do not bypass XSD validation or write raw XML as a substitute for a generated message.
- XSD failures return HTTP 400. HTTP 202 means received for processing, not payment success; business outcomes arrive later through the appropriate message.
- Preserve UETRs unchanged end to end and prevent duplicate credits for the same UETR.
- Use UTC timestamps in ISO 20022 messages and APIs: `YYYY-MM-DDThh:mm:ss.sssZ`. Reject numeric offsets.
- Use 35-character Nexus message IDs and UUID v4 UETRs. Use the existing `MessageIds`, `VerificationIds`, `Uetrs`, and `NexusTime` helpers instead of duplicating their logic.
- Use exactly eight decimal places for agreed exchange rates and round destination amounts half-up to the destination currency scale.
- Any Destination PSP fee must remain a separate charge line. Never subtract the fee from the Sender-quoted credit amount.
- Return `ACCC` only after crediting, with the booking date; use `RJCT` with a mandatory ISO reason, `BLCK`, `ACWP` only for 5-leg payments, or `PDNG` only for NORM payments as applicable.
- Reject purpose-code mismatches only according to local rules: do not reject a payment merely because a purpose code is present.
- Cancellation by Nexus of an expired HIGH-priority payment must leave the Recipient uncredited.
- Keep personal data out of logs and operations API responses. Do not add new PII fields to logging or audit output.
- Keep XML message audit data in the existing message log model unless the contract requires a different data-design change.

## Implementation expectations

- Make the smallest change that satisfies the requested behavior and preserve existing public APIs.
- Follow existing package names, records, naming, Java formatting, and Spring bean patterns.
- Add focused JUnit 5 tests for behavior changes. Prefer testing existing helper and contract boundaries over duplicating implementation details.
- For payment behavior, cover at least: duplicate UETR, amount or currency mismatch, success, rejection, cancellation, and exact quoted credit.
- Do not edit XSDs or samples unless the task explicitly changes the Nexus contract. If contract assets change, update affected Java mappings, tests, documentation, and generated-package assumptions together.
- Do not commit secrets, database credentials, or private keys. Use environment variables or secret-backed deployment configuration.
- Prefer standard Spring `RestClient`, JDBC, validation, and actuator components already represented in the stack.

## Build and validation

- Run `./gradlew build` for the complete build and test suite.
- Run a focused test with `./gradlew :service:test --tests 'fully.qualified.TestClass'`.
- Contract tests rely on Docker/Testcontainers; use `./gradlew :service:test --tests 'com.nexuspay.destpsp.iso20022.ContractsTest'` and `...IsoXmlTest` for ISO 20022 changes.
- Validate a contract sample with `python contracts/tools/validate.py inbound|outbound <file.xml>`.
- Start the service with `./buildAndRun.sh --profile mock` or `./buildAndRun.sh --profile demo`; these and `local` use H2 and require no Docker or PostgreSQL.
- Verify the wiring with `curl http://localhost:8087/api/nexus/messages`.
