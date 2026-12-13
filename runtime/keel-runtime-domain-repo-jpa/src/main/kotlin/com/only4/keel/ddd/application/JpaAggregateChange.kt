package com.only4.keel.ddd.application

enum class JpaAggregateRootOperation {
    NONE,
    CREATE,
    DELETE,
}

enum class JpaEntityChangeType {
    CREATE,
    UPDATE,
    DELETE,
}

data class JpaEntityChange(
    val entity: Any,
    val type: JpaEntityChangeType,
)

/** Net persistent effect for one aggregate in the current stabilization round. */
data class JpaAggregateChange(
    val root: Any,
    val rootOperation: JpaAggregateRootOperation,
    val entityChanges: List<JpaEntityChange>,
)
