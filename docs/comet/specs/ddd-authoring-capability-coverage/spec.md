# DDD Authoring Capability Coverage

## Purpose

Keel MUST distinguish strategic DDD decisions from tactical implementation. An audit identifies which concerns are owned by people and their design process, supported by Keel, delegated to an external provider or still unresolved.

## Coverage Dimensions

Every audited DDD concept MUST be evaluated across the four Keel capability blocks and their handoffs:

1. Authoring assistance and translation of agreed domain decisions into tactical inputs.
2. Generator inputs, planning, ownership and structural projection.
3. Runtime tactical semantics and execution boundaries.
4. Analyzer observation, causal/structural evidence, drift detection and feedback to the skill.

Runnable or focused project evidence MUST be evaluated across the four blocks rather than treated as a fifth implementation block.

The audit MUST NOT treat handwritten expressibility as equivalent to first-class framework or generator support.

## Concept Groups

The mandatory benchmark is the complete core concept system of *Implementing Domain-Driven Design*:

- domains and subdomains;
- bounded contexts and context maps;
- architecture;
- entities, value objects, domain services, domain events, modules, aggregates, factories and repositories;
- bounded-context integration;
- the application layer.

The contract MUST cover:

- strategic design artifacts and decisions;
- tactical modeling building blocks;
- application/use-case orchestration;
- bounded-context integration patterns;
- persistence, reliability and long-running workflow boundaries;
- generation ownership and verification evidence.

Event Sourcing, independently persisted CQRS read models, Process Manager/Saga and module-runtime frameworks MUST be reported as a modern-extension appendix. Their absence MUST NOT by itself fail the core-book sufficiency decision.

## Status Vocabulary

Each concept MUST receive one of these primary statuses:

- `strong`: current Keel has coherent contracts and adequate evidence for the audited layer.
- `partial`: useful support exists, but an important contract, generator surface, runtime behavior, or proof is incomplete.
- `external/provider`: the concept is intentionally delegated outside Keel core, with a defined integration boundary.
- `missing/not-first-class`: no coherent first-class contract exists at the audited layer.

The report MAY add layer-specific qualifiers, but MUST preserve the difference between design-method support and technical support.

## Sufficiency Decision

The final audit MUST state separately:

- whether Keel is sufficient as a tactical implementation substrate for ordinary bounded-context applications;
- whether Keel plus the authoring skill is sufficient for the confirmed end-to-end DDD workflow;
- whether translating approved decisions into Keel tactical carriers has acceptably low cost and preserves traceability;
- which gaps block skill optimization now;
- which gaps can remain explicit non-goals or provider boundaries;
- which gaps require a Keel issue before the skill can claim complete coverage.

Strategic design decisions, including subdomain classification, bounded-context discovery, context-map relationships and organizational ownership, MAY be owned by human-and-skill collaboration without first-class Keel runtime types.

Tactical design MUST be evaluated as a Keel responsibility. The authoring skill MUST translate confirmed strategic decisions into Keel tactical carriers, generator input surfaces, expected skeletons, handwritten business-logic slots and verification evidence.

Framework quality MUST include translation friction. The audit MUST identify duplicate entry, manual reshaping, information loss, unsupported carriers and structural exceptions between the project’s design decisions and Keel inputs.

The accepted low-friction target is structured, traceable, semi-automatic projection. Human confirmation remains required for domain judgments. After confirmation, the skill SHOULD be able to project decisions into supported generator inputs without re-asking established business facts or forcing the author to guess Keel carriers.

## Four-Block Collaboration

- The [authoring skill](../complete-ddd-authoring-workflow/spec.md) assists with tactical translation and use of the framework. It does not own the project’s strategic artifacts, approval process or end-to-end orchestration.
- The generator owns deterministic projection from supported tactical inputs to planned and materialized structure with explicit ownership.
- The runtime owns tactical execution semantics, transactions, persistence, messaging and provider boundaries.
- The analyzer owns post-implementation observation and feedback. Its ability to expose structure, calls, causal flow and drift MUST be audited separately from compile/test evidence.

The final report MUST identify broken or high-friction handoffs between each adjacent block.

## Analyzer Authority Boundary

Analyzer outputs MUST be treated as observation, verification and drift-feedback evidence. They MAY show implemented structure, calls, causal edges, design projections and recovery hints. People use this evidence to interpret differences and decide whether to revise the design or implementation.

Analyzer output MUST NOT automatically become authoritative business truth or ordinary source-generation input. A proposed structural change requires human confirmation and translation into a supported model input. Project configuration, manifests and templates retain their own responsibilities.

The audit MUST separately report analyzer coverage gaps, including incomplete cross-entry process projection, limits of structural verification and missing runnable evidence.

## Required Audit Deliverable

The completed audit MUST include:

1. A concept-by-concept matrix for the mandatory book benchmark.
2. A four-block rating for skill, generator, runtime and analyzer.
3. A handoff-friction assessment for strategic-to-tactical translation, generation, execution and analysis feedback.
4. A direct sufficiency conclusion for ordinary bounded-context DDD delivery.
5. A separate conclusion on whether the existing authoring skill may now claim a complete DDD workflow.
6. A split of gaps into skill-only work, Keel framework/generator/analyzer work, explicit provider boundaries and optional modern extensions.
7. Current repository and backlog evidence plus explicit static-verification limitations.

## Traceability

Every material conclusion MUST trace to current repository evidence or current backlog state. Historical plans MAY explain intent but MUST NOT override current source, current contracts, or current issue state.

## Verification Limits

A static audit MUST be labelled static. It MUST identify missing runnable reference-project evidence, unrun tests, and open framework issues separately from concept coverage.
