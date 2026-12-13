# Ownership Boundaries

- Edit inputs, not evidence. Review fresh generator/template, kind, root, path, policy and ownership. Fix missing structure in inputs; replan rather than duplicate.
- `CHECKED_IN_SOURCE`: `SKIP` protects initial materialization. Run `keelUpdate` after model/template edits; resolve conflicts before acceptance. Verify structure independently.
- `SHARED`: root/child entities, factories, Command and handlers. Put behavior in members. Keep ordinary business setters private, ID/association setters internal. Optional public no-arg `onCreate`/`onDeleted` members outrank extensions; migrate callers without duplication.
- Manifest Business Enums are shared domain source. Preserve FQN, methods, constants and converter numbers. Field-derived local enums are rebuilt.
- `ANNOTATED`: only add declaration annotations and safe imports to Endpoint, Query and Capability messages including nested payloads. Preserve operation identity, markers, field order, types, nullability and defaults. Never edit `OWNED`.
- `GENERATED_SOURCE` and resources are replaceable, including HTTP/RPC wiring. `endpoint-client` packages outbound adapters, not a layer.
- Declare business fields directly. Only keys take `allocation`: `uuid7` (default), `assigned`, `database-identity`. Use `templates.overrideDirs` (`aggregate/entity.kt.peb`) for company bases and native JPA audit/version/tenant mappings; Kotlin for exceptions.
- `S*` and `build/keel/views/schema.sql` omit project columns. Query them separately. Model intent and observed mappings are not database proof; test Hibernate writes and isolation.
