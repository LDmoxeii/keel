# DB Schema

Physical database schema describes persistence shape. Logical field semantics belong to the model slice; generator behavior is not inferred from database comments.

## Physical Schema Facts

DDL or database metadata can supply the physical facts used for persistence mapping:

- Table and column names, SQL/JDBC types, nullability, and defaults.
- Primary keys, foreign keys, unique constraints, and indexes.
- The physical column selected by a model field's optional `column` property.

The model slice declares aggregates, fields, logical types, and field behavior. For example:

```yaml
contexts:
  publishing: {}
aggregates:
  Author:
    context: publishing
    table: author
    fields:
      id:
        type: uuid
        managed: identifier.uuid7
  Content:
    context: publishing
    table: content
    fields:
      id:
        type: uuid
        managed: identifier.uuid7
      authorId:
        type: uuid
        column: author_id
        references: Author
        required: true
        description: Content author
      title:
        type: string
        required: true
    unique:
      - columns: [authorId, title]
```

Unique constraint field names are mapped through each field's physical column name. The model's `id` field identifies aggregate identity; physical schema metadata retains its actual column and constraint evidence.

## Field Semantics

- `type` identifies the field's scalar, enum, or Value Object type.
- `references` names the logical aggregate target for an aggregate reference. A database foreign key alone does not establish that model reference or grant cross-aggregate write access.
- `managed` selects an exact managed-field policy for the declared field. Keys use lowercase dot-separated segments, such as `identifier.uuid7`, `scope.tenant`, or `enrichment.audit-time.updated-at`.
- `description` is ordinary human-readable text. Text that resembles a former machine marker has no effect on type, reference, or policy resolution.

Model fields can also declare `required`, `default`, length/precision, and an explicit physical `column`. These declarations do not replace primary-key, foreign-key, unique-constraint, or index facts.

Built-in `managed` keys include:

| Key | Behavior |
| --- | --- |
| `identifier.uuid7` | Preserve a valid explicit ID or allocate at root/owned-child admission. |
| `identifier.assigned` | Require the caller to supply an ID before admission. |
| `identifier.database-identity` | Leave identity assignment to the database/provider; it is not application-side allocation. |
| `version` | Delegate optimistic-lock versioning to the persistence provider. |
| `soft-delete` | Initialize the active sentinel at admission and delegate tombstone transition to the provider. |
| `database.generated-on-insert` | Delegate value generation to the database on INSERT. |
| `database.generated-always` | Delegate value generation to the database on INSERT and UPDATE. |
| `scope.tenant` | Bind and validate the tenant context during admission. |
| `initialization.request-context` | Bind a project-defined value during admission. |
| `enrichment.audit-time.created-at` | Enrich creation time during persistence stabilization. |
| `enrichment.audit-time.updated-at` | Enrich update time during persistence stabilization. |
| `enrichment.audit-actor.created-by` | Enrich the creating actor during persistence stabilization. |
| `enrichment.audit-actor.updated-by` | Enrich the updating actor during persistence stabilization. |

## Managed Policy Resolution

Policy selection uses this precedence:

1. The field's explicit `managed` key.
2. An exact physical-column entry in `managedFields.columnPolicyDefaults`.
3. `managedFields.identifierDefaultPolicy` for the physical primary-key field.

An explicitly selected policy must be installed and compatible with the field's role, lifecycle, value type, and persistence participation. Pipeline extensions may provide custom policies; duplicate ownership or an unavailable policy fails validation instead of silently falling back.

An `identifier.*` policy applies only to the single physical primary-key field. `identifier.uuid7` preserves a valid explicit ID or allocates one during root or owned-child admission; `identifier.assigned` requires an ID before admission; `identifier.database-identity` remains unavailable until provider persistence. Loaded entities are not reinitialized.

Managed behavior does not erase the field's physical JDBC type, nullability, default, generated-value, key, unique-constraint, or relation evidence. Scope policies bind and validate context values; they do not implicitly install query filters or database routing. Persistence enrichment applies only after a candidate change is recognized, so a clean loaded aggregate does not receive audit-only writes.

For the `SELF_ID` soft-delete strategy, the soft-delete column must be wide enough for the identifier and its active sentinel is written on INSERT.

## Gradle Defaults

Repeated fields may select policy keys through Gradle configuration:

```kotlin
managedFields {
    identifierDefaultPolicy.set("identifier.uuid7")
    columnPolicyDefaults.put("created_at", "enrichment.audit-time.created-at")
    columnPolicyDefaults.put("updated_at", "enrichment.audit-time.updated-at")
    columnPolicyDefaults.put("tenant_id", "scope.tenant")
}
```

Defaults supplement model field declarations; they do not change the physical schema or give description text machine semantics.
