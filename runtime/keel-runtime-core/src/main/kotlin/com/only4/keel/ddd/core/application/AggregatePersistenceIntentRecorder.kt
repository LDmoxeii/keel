package com.only4.keel.ddd.core.application

/**
 * Internal bridge between aggregate factories/repositories and the active
 * persistence runtime. Existing managed aggregates are discovered through
 * dirty checking and therefore have no persistence intent operation.
 */
interface AggregatePersistenceIntentRecorder {
    /** True only for the first CREATE registration of this instance in the active write UoW. */
    fun registerNew(root: Any): Boolean

    fun registerDelete(root: Any)
}
