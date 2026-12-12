package com.only4.keel.ddd.application

import com.only4.keel.ddd.core.application.context.ExecutionContextSnapshot

data class JpaAuditActor(
    val id: Long,
    val name: String,
) {
    init {
        require(id > 0) { "audit actor ID must be positive" }
        require(name.isNotBlank()) { "audit actor name must not be blank" }
    }
}

/**
 * Writes audit actor fields from one actor resolved from the physical UoW snapshot.
 * Projects own the resolver so authentication and system-actor policy stay outside the core.
 */
class JpaAuditActorPersistenceEnricher(
    private val actorFrom: (ExecutionContextSnapshot) -> JpaAuditActor?,
) : JpaPersistenceEnricher {
    override val qualifiers: Set<String> = setOf(QUALIFIER)

    override fun enrich(
        change: JpaAggregateChange,
        context: JpaPersistenceEnrichmentContext,
        fields: JpaManagedFieldSet,
    ) {
        if (fields.none { it.handles.isNotEmpty() }) return
        val actor = actorFrom(context.executionContext)
        fields.forEach { entityFields ->
            entityFields.handles.forEach { handle ->
                val value = when (handle.handlerSlot) {
                    CREATED_BY_ID -> {
                        check(entityFields.operation == JpaManagedOperation.CREATE) {
                            "audit created-by-id handle must only participate in CREATE"
                        }
                        actor?.id
                    }
                    CREATED_BY -> {
                        check(entityFields.operation == JpaManagedOperation.CREATE) {
                            "audit created-by handle must only participate in CREATE"
                        }
                        actor?.name
                    }
                    UPDATED_BY_ID -> {
                        check(entityFields.operation != JpaManagedOperation.DELETE) {
                            "audit updated-by-id handle must not participate in DELETE"
                        }
                        actor?.id
                    }
                    UPDATED_BY -> {
                        check(entityFields.operation != JpaManagedOperation.DELETE) {
                            "audit updated-by handle must not participate in DELETE"
                        }
                        actor?.name
                    }
                    DELETED_BY_ID -> {
                        check(entityFields.operation == JpaManagedOperation.DELETE) {
                            "audit deleted-by-id handle must only participate in DELETE"
                        }
                        actor?.id
                    }
                    DELETED_BY -> {
                        check(entityFields.operation == JpaManagedOperation.DELETE) {
                            "audit deleted-by handle must only participate in DELETE"
                        }
                        actor?.name
                    }
                    else -> error(
                        "unsupported audit-actor slot '${handle.handlerSlot}' for ${handle.policyKey}",
                    )
                }
                if (actor == null && !handle.nullable) {
                    error(
                        "audit actor is required for ${handle.fieldName}[${handle.policyKey}]",
                    )
                }
                handle.assignSemantic(value)
            }
        }
    }

    companion object {
        const val QUALIFIER = "enrichment.audit-actor"
        const val CREATED_BY_ID = "created-by-id"
        const val CREATED_BY = "created-by"
        const val UPDATED_BY_ID = "updated-by-id"
        const val UPDATED_BY = "updated-by"
        const val DELETED_BY_ID = "deleted-by-id"
        const val DELETED_BY = "deleted-by"
    }
}
