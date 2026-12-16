# 0010. Backend in Java with Spring Boot

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

The brief allows C#/.NET or Java/Spring Boot. The development machine has JDK 25 and Maven, and no .NET SDK.

## Decision

Java 25 with Spring Boot 4.2 and Maven:

- Spring Web MVC for the API
- Spring Data JPA
- Flyway for schema migrations
- Bean Validation
- Actuator for health checks
- built-in RFC 9457 problem details for errors
- scheduling for the background message sender
- Testcontainers for integration tests

## Alternatives considered

- **ASP.NET Core.** Equally suitable: EF Core, minimal APIs, built-in problem details and background services cover the same needs. It would mean installing a toolchain first, for no gain on this problem.

## Consequences

- The time goes into the claims domain, not into infrastructure code.
- JPA has known pitfalls (lazy loading outside transactions, N+1 queries). `open-in-view` is turned off so these show up during development.
- Integration tests need Docker.
