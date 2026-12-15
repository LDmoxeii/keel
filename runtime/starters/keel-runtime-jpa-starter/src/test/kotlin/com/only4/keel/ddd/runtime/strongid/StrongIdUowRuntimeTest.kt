package com.only4.keel.ddd.runtime.strongid

import com.only4.keel.ddd.application.JpaUnitOfWork
import com.only4.keel.ddd.application.JpaQueryExecution
import com.only4.keel.ddd.core.domain.aggregate.AggregateFactory
import com.only4.keel.ddd.core.domain.aggregate.AggregatePayload
import com.only4.keel.ddd.core.domain.aggregate.impl.DefaultAggregateFactorySupervisor
import com.only4.keel.ddd.core.domain.event.DomainEventManager
import com.only4.keel.ddd.core.application.invocation.InvocationKind
import com.only4.keel.ddd.core.application.invocation.InvocationScopeAccessor
import com.only4.keel.ddd.core.domain.identity.DefaultIdentityAdmissionCoordinator
import com.only4.keel.ddd.core.domain.identity.EntityIdentity
import com.only4.keel.ddd.core.domain.identity.IdentityAdmissionCoordinator
import com.only4.keel.ddd.core.domain.identity.IdentityAdmissionKind
import jakarta.persistence.EntityManager
import org.hibernate.Hibernate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

@DataJpaTest(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:strong-id-uow-runtime;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.open-in-view=false",
        "spring.jpa.show-sql=false",
        "logging.level.org.hibernate=WARN",
    ]
)
@Import(StrongIdUowRuntimeTest.TestConfig::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class StrongIdUowRuntimeTest {
    @Autowired
    lateinit var testConfig: TestConfig

    @Autowired
    lateinit var entityManager: EntityManager

    @Autowired
    lateinit var repository: StrongIdJpaRepository

    @Autowired
    lateinit var unitOfWork: JpaUnitOfWork

    @Autowired
    lateinit var queryExecution: JpaQueryExecution

    @Autowired
    lateinit var admissionCoordinator: IdentityAdmissionCoordinator

    @Autowired
    lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    lateinit var domainEvents: RecordingDomainEventManager

    @BeforeEach
    fun reset() {
        JpaUnitOfWork.reset()
        domainEvents.reset()
    }

    @Test
    fun `outer execute completes and persists generated root and child ids`() {
        val content = StrongContent.unassigned("uow-create").also {
            it.items += StrongContentItem.unassigned("first-child")
            it.items += StrongContentItem.unassigned("second-child")
        }
        var expectedItemIds: List<StrongContentItemId> = emptyList()

        unitOfWork.execute {
            admitGraph(content)
            unitOfWork.registerNew(content)
            assertTrue(content.hasAssignedId())
            assertTrue(content.items.all { it.hasAssignedId() })
            expectedItemIds = content.items.map { it.id }
        }

        entityManager.clear()
        unitOfWork.execute {
            val loaded = repository.findById(content.id).orElseThrow()
            assertEquals(content.id, loaded.id)
            assertEquals(expectedItemIds, loaded.items.map { it.id })
        }
    }

    @Test
    fun `factory participates in active Unit of Work without explicit save`() {
        val factorySupervisor = DefaultAggregateFactorySupervisor(
            factories = listOf(StrongContentFactory(admissionCoordinator)),
            persistenceIntents = unitOfWork,
            invocationScopeAccessor = InvocationScopeAccessor { InvocationKind.COMMAND },
            identityAdmissionCoordinator = admissionCoordinator,
        ).apply { init() }
        lateinit var content: StrongContent
        var expectedItemIds: List<StrongContentItemId> = emptyList()

        unitOfWork.execute {
            content = factorySupervisor.create(
                StrongContentFactory.Payload(
                    title = "factory-create",
                    itemLabels = listOf("first-child", "second-child"),
                )
            )
            assertTrue(content.hasAssignedId())
            assertTrue(content.items.all { it.hasAssignedId() })
            expectedItemIds = content.items.map { it.id }
        }

        entityManager.clear()
        unitOfWork.execute {
            assertEquals(
                expectedItemIds,
                repository.findById(content.id).orElseThrow().items.map { it.id },
            )
        }
    }

    @Test
    fun `changing an admitted child identity aborts the entire write`() {
        val root = StrongContent.unassigned("tampered").apply {
            items += StrongContentItem.unassigned("original")
        }
        val error = assertThrows(IllegalStateException::class.java) {
            unitOfWork.execute {
                admitGraph(root)
                unitOfWork.registerNew(root)
                root.items.single().id = StrongContentItemId.parse("019c0000-0000-7000-8000-000000000999")
            }
        }
        assertTrue(error.message.orEmpty().contains("changed identity"))
        assertFalse(repository.existsById(root.id))
    }

    @Test
    fun `create followed by remove before synchronization folds to none and discards events`() {
        val content = StrongContent.unassigned("create-remove-none")

        unitOfWork.execute {
            create(content)
            create(content)
            domainEvents.attachFor(content)
            unitOfWork.registerDelete(content)
        }

        entityManager.clear()
        assertFalse(repository.existsById(content.id))
        assertEquals(listOf(content), domainEvents.discarded)
        assertEquals(1, content.creationCount)
        assertEquals(0, domainEvents.releaseCalls)
    }

    @Test
    fun `context clears after completion and same thread after commit Command reentry fails`() {
        val observations = mutableListOf<String>()
        var afterCommitCommandFailure: Throwable? = null

        unitOfWork.execute {
            TransactionSynchronizationManager.registerSynchronization(
                object : TransactionSynchronization {
                    override fun beforeCommit(readOnly: Boolean) {
                        observations += "beforeCommit:${unitOfWork.active}"
                    }

                    override fun afterCommit() {
                        observations += "afterCommit:${unitOfWork.active}"
                        afterCommitCommandFailure = runCatching {
                            unitOfWork.execute { Unit }
                        }.exceptionOrNull()
                    }

                    override fun afterCompletion(status: Int) {
                        observations += "afterCompletion:${unitOfWork.active}"
                    }
                },
            )
        }

        assertEquals(
            listOf(
                "beforeCommit:true",
                "afterCommit:true",
                "afterCompletion:false",
            ),
            observations,
        )
        assertTrue(afterCommitCommandFailure is IllegalStateException)
        assertTrue(afterCommitCommandFailure?.message.orEmpty().contains("STABLE"))
        assertFalse(unitOfWork.active)
    }

    @Test
    fun `before commit changes are stabilized by the outer coordinator`() {
        val content = StrongContent(
            id = StrongContentId.parse("019c0000-0000-7000-8000-000000000022"),
            title = "before-commit-original",
            authorId = StrongAuthorId("019c0000-0000-7000-8000-000000000023"),
            mediaProcessingTaskId = null,
        )
        repository.saveAndFlush(content)
        entityManager.clear()

        unitOfWork.execute {
            val loaded = repository.findById(content.id).orElseThrow()
            unitOfWork.observeRepositoryLoad(loaded)
            TransactionSynchronizationManager.registerSynchronization(
                object : TransactionSynchronization {
                    override fun beforeCommit(readOnly: Boolean) {
                        loaded.rename("changed-in-before-commit")
                    }
                },
            )
        }

        entityManager.clear()
        assertEquals("changed-in-before-commit", repository.findById(content.id).orElseThrow().title)
    }

    @Test
    fun `before completion mutation after stable is rejected and rolled back`() {
        val content = StrongContent(
            id = StrongContentId.parse("019c0000-0000-7000-8000-000000000024"),
            title = "before-completion-original",
            authorId = StrongAuthorId("019c0000-0000-7000-8000-000000000025"),
            mediaProcessingTaskId = null,
        )
        repository.saveAndFlush(content)
        entityManager.clear()

        val failure = assertThrows(RuntimeException::class.java) {
            unitOfWork.execute {
                val loaded = repository.findById(content.id).orElseThrow()
                unitOfWork.observeRepositoryLoad(loaded)
                TransactionSynchronizationManager.registerSynchronization(
                    object : TransactionSynchronization {
                        override fun beforeCompletion() {
                            loaded.rename("changed-in-before-completion")
                        }
                    },
                )
            }
        }

        assertTrue(
            generateSequence(failure as Throwable?) { it.cause }
                .mapNotNull(Throwable::message)
                .any { it.contains("Late persistence mutation after UnitOfWork stabilization") },
        )
        entityManager.clear()
        assertEquals(
            "before-completion-original",
            repository.findById(content.id).orElseThrow().title,
        )
    }

    @Test
    fun `before completion Domain Event after stable is rejected`() {
        val content = StrongContent.unassigned("late-domain-event")

        val failure = assertThrows(RuntimeException::class.java) {
            unitOfWork.execute {
                TransactionSynchronizationManager.registerSynchronization(
                    object : TransactionSynchronization {
                        override fun beforeCompletion() {
                            domainEvents.attachFor(content)
                        }
                    },
                )
            }
        }

        assertTrue(
            generateSequence(failure as Throwable?) { it.cause }
                .mapNotNull(Throwable::message)
                .any {
                    it.contains("Late persistence mutation after UnitOfWork stabilization") &&
                        it.contains("pendingDomainEvents=1")
                },
        )
    }

    @Test
    fun `query transaction supports lazy navigation and reports root child and collection mutations`() {
        val content = StrongContent.unassigned("query-read-only").also {
            it.items += StrongContentItem.unassigned("query-lazy-child")
        }
        unitOfWork.execute {
            admitGraph(content)
            unitOfWork.registerNew(content)
        }
        entityManager.clear()

        val labels = queryExecution.execute {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive())
            val loaded = repository.findById(content.id).orElseThrow()
            assertFalse(Hibernate.isInitialized(loaded.items))
            loaded.items.map { it.label }
        }

        assertEquals(listOf("query-lazy-child"), labels)
        val mutations = listOf<(StrongContent) -> Unit>(
            { it.rename("query-accidental-mutation") },
            { it.items.single().relabel("child-mutation") },
            { it.items.clear() },
        )
        mutations.forEach { mutate ->
            val error = assertThrows(IllegalStateException::class.java) {
                queryExecution.execute { mutate(repository.findById(content.id).orElseThrow()) }
            }
            assertTrue(error.message.orEmpty().contains("Read-only Query"), error.message)
            assertFalse(queryExecution.active)
        }
        assertEquals(labels, queryExecution.execute {
            repository.findById(content.id).orElseThrow().items.map { it.label }
        })
        assertFalse(queryExecution.active)
        entityManager.clear()
        assertEquals(
            "query-read-only",
            repository.findById(content.id).orElseThrow().title,
        )
    }

    @Test
    fun `query distinguishes an existing pending removal from another edit to that collection`() {
        val content = StrongContent.unassigned("query-pending").apply {
            items += StrongContentItem.unassigned("first")
            items += StrongContentItem.unassigned("second")
        }
        unitOfWork.execute {
            admitGraph(content)
            unitOfWork.registerNew(content)
        }
        val error = assertThrows(IllegalStateException::class.java) {
            unitOfWork.execute {
                val root = repository.findById(content.id).orElseThrow()
                unitOfWork.observeRepositoryLoad(root)
                root.items.removeAt(0)
                assertEquals(1, queryExecution.execute { root.items.size })
                queryExecution.execute { root.items.clear() }
            }
        }
        assertTrue(error.message.orEmpty().contains("Read-only Query modified collection"), error.message)
        assertEquals(2, queryExecution.execute { repository.findById(content.id).orElseThrow().items.size })
    }

    @Test
    fun `rollback completion clears Unit of Work context`() {
        val failure = assertThrows(IllegalStateException::class.java) {
            unitOfWork.execute {
                throw IllegalStateException("rollback-cleanup")
            }
        }

        assertEquals("rollback-cleanup", failure.message)
        assertFalse(unitOfWork.active)
    }

    @Test
    fun `synthetic collection backref is governed by topology`() {
        val content = repository.saveAndFlush(
            StrongContent(
                id = StrongContentId.parse("019c0000-0000-7000-8000-000000000002"),
                title = "existing-root",
                authorId = StrongAuthorId("019c0000-0000-7000-8000-000000000003"),
                mediaProcessingTaskId = null,
            )
        )
        entityManager.clear()
        lateinit var child: StrongContentItem

        unitOfWork.execute {
            val loaded = repository.findById(content.id).orElseThrow()
            unitOfWork.observeRepositoryLoad(loaded)
            child = StrongContentItem.unassigned("new-child")
            admissionCoordinator.admit(child, IdentityAdmissionKind.OWNED_CHILD)
            loaded.items += child
        }
        assertTrue(child.hasAssignedId())

        entityManager.clear()
        unitOfWork.execute {
            assertTrue(repository.findById(content.id).orElseThrow().items.any { it.id == child.id })
        }
    }

    @Test
    fun `clean loaded aggregate does not write audit fields`() {
        val content = repository.saveAndFlush(
            StrongContent(
                id = StrongContentId.parse("019c0000-0000-7000-8000-000000000042"),
                title = "clean-read",
                authorId = StrongAuthorId("019c0000-0000-7000-8000-000000000043"),
                mediaProcessingTaskId = null,
            )
        )
        entityManager.clear()

        unitOfWork.execute {
            val loaded = repository.findById(content.id).orElseThrow()
            unitOfWork.observeRepositoryLoad(loaded)
            assertEquals("clean-read", loaded.title)
        }

        val audit = jdbcTemplate.queryForMap(
            """select "updated_by_id", "updated_by_name"
                from "strong_content" where "id" = ?""",
            content.id.value,
        )
        assertNull(audit["updated_by_id"])
        assertNull(audit["updated_by_name"])
    }

    @Test
    fun `child-only update does not write root audit fields`() {
        val content = StrongContent.unassigned("child-only-audit").also {
            it.items += StrongContentItem.unassigned("before")
        }
        unitOfWork.execute {
            admitGraph(content)
            unitOfWork.registerNew(content)
        }
        entityManager.clear()

        unitOfWork.execute {
            val loaded = repository.findById(content.id).orElseThrow()
            unitOfWork.observeRepositoryLoad(loaded)
            loaded.items.single().relabel("after")
        }

        entityManager.clear()
        unitOfWork.execute {
            assertEquals("after", repository.findById(content.id).orElseThrow().items.single().label)
        }
        val audit = jdbcTemplate.queryForMap(
            """select "updated_by_id", "updated_by_name"
                from "strong_content" where "id" = ?""",
            content.id.value,
        )
        assertNull(audit["updated_by_id"])
        assertNull(audit["updated_by_name"])
    }

    @Test
    fun `delete-only change removes persisted root`() {
        val content = repository.saveAndFlush(
            StrongContent(
                id = StrongContentId.parse("019c0000-0000-7000-8000-000000000044"),
                title = "delete-only",
                authorId = StrongAuthorId("019c0000-0000-7000-8000-000000000045"),
                mediaProcessingTaskId = null,
            )
        )
        entityManager.clear()

        unitOfWork.execute {
            val loaded = repository.findById(content.id).orElseThrow()
            unitOfWork.observeRepositoryLoad(loaded)
            unitOfWork.registerDelete(loaded)
        }

        assertFalse(repository.existsById(content.id))
    }

    @Test
    fun `final stabilization detects orphan and later child update in one round`() {
        val content = StrongContent.unassigned("baseline-root").also {
            it.items += StrongContentItem.unassigned("baseline-remove")
            it.items += StrongContentItem.unassigned("baseline-update")
        }
        lateinit var removedId: StrongContentItemId
        lateinit var updatedId: StrongContentItemId
        unitOfWork.execute {
            admitGraph(content)
            unitOfWork.registerNew(content)
            removedId = content.items.first().id
            updatedId = content.items.last().id
        }
        entityManager.clear()

        unitOfWork.execute {
            val loaded = repository.findById(content.id).orElseThrow()
            unitOfWork.observeRepositoryLoad(loaded)
            loaded.items.removeAt(0)
            loaded.items.single().relabel("baseline-updated-after-flush")
        }

        entityManager.clear()
        unitOfWork.execute {
            val loaded = repository.findById(content.id).orElseThrow()
            assertFalse(loaded.items.any { it.id == removedId })
            assertEquals("baseline-updated-after-flush", loaded.items.single { it.id == updatedId }.label)
        }
    }

    @Test
    fun `uow rejects a new graph that bypassed admission without allocating ids`() {
        val content = StrongContent.unassigned("bypassed-admission")

        val failure = assertThrows(IllegalStateException::class.java) {
            unitOfWork.execute {
                unitOfWork.registerNew(content)
            }
        }

        assertTrue(failure.message.orEmpty().contains("requires an explicit identifier"))
        assertFalse(content.hasAssignedId())
    }

    private class ExistingInstanceFactory : AggregateFactory<ExistingInstanceFactory.Payload, StrongContent> {
        data class Payload(val root: StrongContent) : AggregatePayload<StrongContent>

        override fun create(entityPayload: Payload): StrongContent = entityPayload.root
    }

    private val supervisor by lazy {
        DefaultAggregateFactorySupervisor(
            factories = listOf(ExistingInstanceFactory()),
            persistenceIntents = unitOfWork,
            invocationScopeAccessor = InvocationScopeAccessor { InvocationKind.COMMAND },
            identityAdmissionCoordinator = admissionCoordinator,
        )
    }

    private fun create(root: StrongContent): StrongContent =
        supervisor.create(ExistingInstanceFactory.Payload(root))

    @Test
    fun `same instance across nested query has one allocation callback and committed row`() {
        val root = StrongContent.unassigned("first-admission")
        val before = testConfig.rootSequence
        unitOfWork.execute {
            assertSame(root, create(root))
            queryExecution.execute { repository.count() }
            assertSame(root, create(root))
        }
        assertEquals(before + 1, testConfig.rootSequence)
        assertEquals(1, root.creationCount)
        unitOfWork.execute {
            val rows = jdbcTemplate.queryForObject(
                """select count(*) from "strong_content" where "id" = ?""",
                Int::class.java,
                root.id.value,
            )
            assertEquals(1, rows)
            assertEquals(0, repository.findById(root.id).orElseThrow().creationCount)
        }
    }

    @Test
    fun `explicit registration after cancellation restores intent without a second birth`() {
        val root = StrongContent.unassigned("restored")
        unitOfWork.execute {
            create(root)
            unitOfWork.registerDelete(root)
            create(root)
        }
        assertEquals(1, root.creationCount)
        assertTrue(repository.existsById(root.id))
    }

    @Test
    fun `independent roots each get their own creation callback`() {
        val first = StrongContent.unassigned("first")
        val second = StrongContent.unassigned("second")
        unitOfWork.execute {
            create(first)
            create(second)
        }
        assertEquals(1, first.creationCount)
        assertEquals(1, second.creationCount)
        assertEquals(2, repository.findAllById(listOf(first.id, second.id)).size)
    }

    @Test
    fun `equal ids on distinct instances still conflict at synchronization`() {
        val first = StrongContent.unassigned("original")
        val second = StrongContent.unassigned("duplicate")
        val failure = assertThrows(IllegalStateException::class.java) {
            unitOfWork.execute {
                create(first)
                second.id = first.id
                create(second)
            }
        }
        assertTrue(failure.message.orEmpty().contains("conflicting UnitOfWork registrations"))
        assertFalse(repository.existsById(first.id))
    }

    @Test
    fun `callback failure rolls back and admission does not leak into a later command`() {
        val valid = StrongContent.unassigned("valid")
        val invalid = StrongContent.unassigned("")
        val failure = assertThrows(IllegalStateException::class.java) {
            unitOfWork.execute {
                create(valid)
                create(invalid)
            }
        }
        assertEquals("Blank content title", failure.message)
        assertFalse(repository.existsById(valid.id))
        assertFalse(repository.existsById(invalid.id))
        unitOfWork.execute { create(valid) }
        assertEquals(2, valid.creationCount)
        assertTrue(repository.existsById(valid.id))
    }

    private fun admitGraph(content: StrongContent) {
        admissionCoordinator.admit(content, IdentityAdmissionKind.AGGREGATE_ROOT)
        content.items.forEach { child ->
            admissionCoordinator.admit(child, IdentityAdmissionKind.OWNED_CHILD)
        }
    }

    @SpringBootApplication
    @EntityScan(basePackageClasses = [StrongContent::class])
    @EnableJpaRepositories(basePackageClasses = [StrongIdJpaRepository::class])
    class TestApplication

    class TestConfig {
        @Bean
        fun domainEventManager(): RecordingDomainEventManager = RecordingDomainEventManager()

        @Bean
        fun identityAdmissionCoordinator(): IdentityAdmissionCoordinator =
            DefaultIdentityAdmissionCoordinator(listOf(
                EntityIdentity(
                    StrongContent::class,
                    read = { if (it.hasAssignedId()) it.id else null },
                    allocate = { it.id = StrongContentId.parse("019c0000-0000-7000-8001-" + (++rootSequence).toString(16).padStart(12, '0')) },
                ),
                EntityIdentity(
                    StrongContentItem::class,
                    read = { if (it.hasAssignedId()) it.id else null },
                    allocate = { it.id = StrongContentItemId.parse("019c0000-0000-7000-8002-" + (++childSequence).toString(16).padStart(12, '0')) },
                ),
            ))

        @Bean
        fun jpaUnitOfWork(
            domainEventManager: DomainEventManager,
            identityAdmissionCoordinator: IdentityAdmissionCoordinator,
        ): JpaUnitOfWork = JpaUnitOfWork(
            domainEventManager = domainEventManager,
            identityAdmissionCoordinator = identityAdmissionCoordinator,
        )

        @Bean
        fun jpaQueryExecution(): JpaQueryExecution = JpaQueryExecution()

        var rootSequence = 0L
            private set
        private var childSequence = 0L
    }
}

class RecordingDomainEventManager : DomainEventManager {
    private val pendingByRoot = java.util.IdentityHashMap<Any, Int>()
    val discarded = mutableListOf<Any>()
    var releaseCalls: Int = 0
        private set

    fun attachFor(root: Any) {
        pendingByRoot[root] = (pendingByRoot[root] ?: 0) + 1
    }

    override fun release(entities: Set<Any>) {
        releaseCalls++
        entities.forEach(pendingByRoot::remove)
    }

    override fun pendingCount(): Int = pendingByRoot.values.sum()

    override fun discard(entity: Any) {
        pendingByRoot.remove(entity)
        discarded += entity
    }

    fun reset() {
        pendingByRoot.clear()
        discarded.clear()
        releaseCalls = 0
    }
}

private class StrongContentFactory(
    private val admissionCoordinator: IdentityAdmissionCoordinator,
) : AggregateFactory<StrongContentFactory.Payload, StrongContent> {
    override fun create(entityPayload: Payload): StrongContent =
        StrongContent.unassigned(entityPayload.title).also { content ->
            entityPayload.itemLabels.forEach { label ->
                val child = StrongContentItem.unassigned(label)
                admissionCoordinator.admit(child, IdentityAdmissionKind.OWNED_CHILD)
                content.items += child
            }
        }

    data class Payload(
        val title: String,
        val itemLabels: List<String>,
    ) : AggregatePayload<StrongContent>
}
