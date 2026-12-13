package com.only4.keel.ddd.core.application.context

class MediatorExecutionContext(
    private val accessor: ExecutionContextAccessor,
    private val scopeManager: ExecutionContextScopeManager,
) {
    fun current(): ExecutionContextSnapshot = accessor.current()

    fun derive(configure: ExecutionContextSnapshot.Builder.() -> Unit): ExecutionContextSnapshot =
        current().toBuilder().apply(configure).build()

    fun fromEmpty(
        configure: ExecutionContextSnapshot.Builder.() -> Unit = {},
    ): ExecutionContextSnapshot =
        ExecutionContextSnapshot.builder().apply(configure).build()

    fun install(snapshot: ExecutionContextSnapshot): AutoCloseable =
        scopeManager.install(snapshot)

    fun <RESULT> withSnapshot(
        snapshot: ExecutionContextSnapshot,
        block: () -> RESULT,
    ): RESULT = install(snapshot).use { block() }

    fun <RESULT> withDerived(
        configure: ExecutionContextSnapshot.Builder.() -> Unit,
        block: () -> RESULT,
    ): RESULT = withSnapshot(derive(configure), block)

    fun <RESULT> withEmpty(
        configure: ExecutionContextSnapshot.Builder.() -> Unit = {},
        block: () -> RESULT,
    ): RESULT = withSnapshot(fromEmpty(configure), block)
}
