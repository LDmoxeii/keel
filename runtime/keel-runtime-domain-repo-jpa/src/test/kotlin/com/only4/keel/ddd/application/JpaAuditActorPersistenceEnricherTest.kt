package com.only4.keel.ddd.application

import com.only4.keel.ddd.core.application.context.ExecutionContextSnapshot
import com.only4.keel.ddd.core.domain.managed.ManagedFieldHandle
import com.only4.keel.ddd.core.domain.managed.ManagedFieldRuntimeSupport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.reflect.KClass

class JpaAuditActorPersistenceEnricherTest {
    @Test
    fun `create and update slots use one actor resolved from the same snapshot`() {
        val actor = JpaAuditActor(73L, "ada")
        var resolutions = 0
        val enricher = JpaAuditActorPersistenceEnricher {
            resolutions++
            actor
        }
        val root = Any()
        val createdById = RecordingHandle(JpaAuditActorPersistenceEnricher.CREATED_BY_ID)
        val createdBy = RecordingHandle(JpaAuditActorPersistenceEnricher.CREATED_BY)
        val updatedById = RecordingHandle(JpaAuditActorPersistenceEnricher.UPDATED_BY_ID)
        val updatedBy = RecordingHandle(JpaAuditActorPersistenceEnricher.UPDATED_BY)

        enricher.enrich(
            JpaAggregateChange(root, JpaAggregateRootOperation.CREATE, emptyList()),
            context(),
            DefaultJpaManagedFieldSet(
                listOf(
                    JpaManagedEntityFields(
                        root,
                        JpaManagedOperation.CREATE,
                        listOf(createdById, createdBy, updatedById, updatedBy),
                    ),
                ),
            ),
        )

        assertEquals(73L, createdById.value)
        assertEquals("ada", createdBy.value)
        assertEquals(73L, updatedById.value)
        assertEquals("ada", updatedBy.value)
        assertEquals(1, resolutions)

        val updateById = RecordingHandle(JpaAuditActorPersistenceEnricher.UPDATED_BY_ID)
        val updateBy = RecordingHandle(JpaAuditActorPersistenceEnricher.UPDATED_BY)
        enricher.enrich(
            JpaAggregateChange(root, JpaAggregateRootOperation.NONE, emptyList()),
            context(),
            DefaultJpaManagedFieldSet(
                listOf(
                    JpaManagedEntityFields(root, JpaManagedOperation.UPDATE, listOf(updateById, updateBy)),
                ),
            ),
        )

        assertEquals(73L, updateById.value)
        assertEquals("ada", updateBy.value)
        assertEquals(2, resolutions)
    }

    @Test
    fun `anonymous operation clears nullable fields and rejects required ones`() {
        val enricher = JpaAuditActorPersistenceEnricher { null }
        val root = Any()
        val nullable = RecordingHandle(JpaAuditActorPersistenceEnricher.UPDATED_BY).apply {
            value = "untrusted"
            nullable = true
        }

        enricher.enrich(
            JpaAggregateChange(root, JpaAggregateRootOperation.NONE, emptyList()),
            context(),
            DefaultJpaManagedFieldSet(
                listOf(JpaManagedEntityFields(root, JpaManagedOperation.UPDATE, listOf(nullable))),
            ),
        )

        assertEquals(null, nullable.value)
        val required = RecordingHandle(JpaAuditActorPersistenceEnricher.UPDATED_BY)
        val failure = assertThrows(IllegalStateException::class.java) {
            enricher.enrich(
                JpaAggregateChange(root, JpaAggregateRootOperation.NONE, emptyList()),
                context(),
                DefaultJpaManagedFieldSet(
                    listOf(JpaManagedEntityFields(root, JpaManagedOperation.UPDATE, listOf(required))),
                ),
            )
        }
        assertTrue(failure.message.orEmpty().contains("audit actor is required"))
    }

    @Test
    fun `created slots are rejected during update`() {
        val root = Any()
        val failure = assertThrows(IllegalStateException::class.java) {
            JpaAuditActorPersistenceEnricher { JpaAuditActor(1L, "ada") }.enrich(
                JpaAggregateChange(root, JpaAggregateRootOperation.NONE, emptyList()),
                context(),
                DefaultJpaManagedFieldSet(
                    listOf(
                        JpaManagedEntityFields(
                            root,
                            JpaManagedOperation.UPDATE,
                            listOf(RecordingHandle(JpaAuditActorPersistenceEnricher.CREATED_BY_ID)),
                        ),
                    ),
                ),
            )
        }
        assertTrue(failure.message.orEmpty().contains("created-by-id"))
    }

    @Test
    fun `actor requires valid numeric ID and name`() {
        assertThrows(IllegalArgumentException::class.java) { JpaAuditActor(0L, "ada") }
        assertThrows(IllegalArgumentException::class.java) { JpaAuditActor(1L, " ") }
    }

    @Test
    fun `delete actor slots use the operation snapshot and reject update participation`() {
        val root = Any()
        val deletedById = RecordingHandle(JpaAuditActorPersistenceEnricher.DELETED_BY_ID)
        val deletedBy = RecordingHandle(JpaAuditActorPersistenceEnricher.DELETED_BY)
        val enricher = JpaAuditActorPersistenceEnricher { JpaAuditActor(73L, "ada") }

        enricher.enrich(
            JpaAggregateChange(root, JpaAggregateRootOperation.DELETE, emptyList()),
            context(),
            DefaultJpaManagedFieldSet(
                listOf(
                    JpaManagedEntityFields(
                        root,
                        JpaManagedOperation.DELETE,
                        listOf(deletedById, deletedBy),
                    ),
                ),
            ),
        )

        assertEquals(73L, deletedById.value)
        assertEquals("ada", deletedBy.value)

        val failure = assertThrows(IllegalStateException::class.java) {
            enricher.enrich(
                JpaAggregateChange(root, JpaAggregateRootOperation.NONE, emptyList()),
                context(),
                DefaultJpaManagedFieldSet(
                    listOf(
                        JpaManagedEntityFields(
                            root,
                            JpaManagedOperation.UPDATE,
                            listOf(RecordingHandle(JpaAuditActorPersistenceEnricher.DELETED_BY)),
                        ),
                    ),
                ),
            )
        }
        assertTrue(failure.message.orEmpty().contains("deleted-by"))
    }

    private fun context() = JpaPersistenceEnrichmentContext(
        Instant.EPOCH,
        ExecutionContextSnapshot.EMPTY,
    )

    private class RecordingHandle(
        override val handlerSlot: String?,
    ) : ManagedFieldHandle {
        var value: Any? = null
        override var nullable: Boolean = false
        override val fieldName = handlerSlot.orEmpty()
        override val persistencePropertyName = fieldName
        override val policyKey = "enrichment.audit-actor.$fieldName"
        override val handlerQualifier = JpaAuditActorPersistenceEnricher.QUALIFIER
        override val semanticValueType: KClass<*> = Any::class
        override val targetType: KClass<*> = Any::class
        override val runtimeSupport: ManagedFieldRuntimeSupport? = null
        override val mutationFootprint: Set<String> = setOf(fieldName)
        override fun readTarget(): Any? = value
        override fun adaptSemantic(value: Any?): Any? = value
        override fun matchesSemantic(value: Any?): Boolean = this.value == value
        override fun assignSemantic(value: Any?) {
            this.value = value
        }
    }
}
