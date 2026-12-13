package com.only4.keel.ddd.runtime.managedfield

import com.only4.keel.ddd.application.JpaAuditActor
import com.only4.keel.ddd.application.JpaAuditActorPersistenceEnricher
import com.only4.keel.ddd.application.JpaAuditTimePersistenceEnricher
import com.only4.keel.ddd.application.JpaUnitOfWork
import com.only4.keel.ddd.core.application.context.ExecutionContextAccessor
import com.only4.keel.ddd.core.application.context.ExecutionContextSnapshot
import com.only4.keel.ddd.core.domain.event.DomainEventManager
import com.only4.keel.ddd.core.domain.managed.DefaultManagedFieldRegistry
import com.only4.keel.ddd.core.domain.managed.ManagedExplicitValuePolicy
import com.only4.keel.ddd.core.domain.managed.ManagedFieldBinding
import com.only4.keel.ddd.core.domain.managed.ManagedFieldCatalog
import com.only4.keel.ddd.core.domain.managed.ManagedFieldLifecycle
import com.only4.keel.ddd.core.domain.managed.ManagedFieldRegistry
import com.only4.keel.ddd.core.domain.managed.ManagedFieldRole
import com.only4.keel.ddd.core.domain.managed.ManagedFieldRuntimeSupport
import com.only4.keel.ddd.core.domain.managed.ManagedValueAuthority
import com.only4.keel.ddd.core.domain.managed.PersistenceParticipation
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.OptimisticLockException
import jakarta.persistence.Table
import jakarta.persistence.Version
import org.hibernate.annotations.SQLDelete
import org.hibernate.annotations.Where
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.core.Ordered
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Instant

private val DELETION_TIME: Instant = Instant.parse("2026-10-31T10:30:00Z")
private const val DELETION_ACTOR_ID = 73L
private const val DELETION_ACTOR_NAME = "Ada Lovelace"

@DataJpaTest(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:managed-delete-provider-runtime;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.hibernate.naming.physical-strategy=org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl",
        "spring.jpa.open-in-view=false",
        "spring.jpa.show-sql=false",
        "logging.level.org.hibernate=WARN",
    ],
)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(ManagedDeleteProviderLifecycleH2RuntimeTest.TestConfig::class)
@org.springframework.transaction.annotation.Transactional(
    propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED,
)
class ManagedDeleteProviderLifecycleH2RuntimeTest {
    @Autowired
    private lateinit var repository: ManagedDeleteLifecycleRepository

    @Autowired
    private lateinit var entityManager: EntityManager

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var unitOfWork: JpaUnitOfWork

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @BeforeEach
    fun resetUnitOfWork() {
        JpaUnitOfWork.reset()
    }

    @Test
    fun `root delete writes tombstone and delete audit before provider soft delete`() {
        val entity = ManagedDeleteLifecycleEntity.create("delete-audit")
        unitOfWork.execute { unitOfWork.registerNew(entity) }

        val id = requireNotNull(entity.id)
        val createdVersion = requireNotNull(entity.version)
        assertEquals("db-default", entity.databaseGenerated)
        assertEquals(
            PhysicalManagedDeleteRow(
                id = id,
                deleted = 0L,
                version = createdVersion,
                deletedAt = null,
                deletedById = null,
                deletedBy = null,
                databaseGenerated = "db-default",
                name = "delete-audit",
            ),
            physicalRow(id),
        )

        unitOfWork.execute {
            unitOfWork.registerDelete(repository.findById(id).orElseThrow())
        }

        val deletedRow = physicalRow(id)
        assertEquals(id, deletedRow.deleted)
        assertEquals(DELETION_TIME, deletedRow.deletedAt)
        assertEquals(DELETION_ACTOR_ID, deletedRow.deletedById)
        assertEquals(DELETION_ACTOR_NAME, deletedRow.deletedBy)
        assertTrue(deletedRow.version > createdVersion)
        assertEquals("db-default", deletedRow.databaseGenerated)
        assertTrue(repository.findById(id).isEmpty)
    }

    @Test
    fun `new entity cancellation and ordinary update never populate delete audit`() {
        val cancelled = ManagedDeleteLifecycleEntity.create("cancelled")
        unitOfWork.execute {
            unitOfWork.registerNew(cancelled)
            unitOfWork.registerDelete(cancelled)
        }
        assertNull(cancelled.id)

        val persisted = ManagedDeleteLifecycleEntity.create("ordinary-update")
        unitOfWork.execute { unitOfWork.registerNew(persisted) }
        val id = requireNotNull(persisted.id)
        val previousVersion = requireNotNull(persisted.version)

        unitOfWork.execute {
            repository.findById(id).orElseThrow().rename("ordinary-update-complete")
        }

        val row = physicalRow(id)
        assertEquals(0L, row.deleted)
        assertNull(row.deletedAt)
        assertNull(row.deletedById)
        assertNull(row.deletedBy)
        assertTrue(row.version > previousVersion)
        assertEquals("ordinary-update-complete", row.name)
        assertEquals(
            0,
            requireNotNull(
                jdbcTemplate.queryForObject(
                    "select count(*) from managed_delete_lifecycle where name = ?",
                    Int::class.java,
                    "cancelled",
                ),
            ),
        )
    }

    @Test
    fun `optimistic version conflict rolls back delete audit and tombstone`() {
        val entity = ManagedDeleteLifecycleEntity.create("stale")
        unitOfWork.execute { unitOfWork.registerNew(entity) }
        val id = requireNotNull(entity.id)
        val initialVersion = requireNotNull(entity.version)
        val requiresNew = TransactionTemplate(transactionManager).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }

        val failure = assertThrows(Exception::class.java) {
            unitOfWork.execute {
                val stale = repository.findById(id).orElseThrow()
                requiresNew.executeWithoutResult {
                    jdbcTemplate.update(
                        "update managed_delete_lifecycle set name = ?, version = version + 1 where id = ?",
                        "concurrent-update",
                        id,
                    )
                }
                unitOfWork.registerDelete(stale)
            }
        }
        assertTrue(
            generateSequence<Throwable>(failure) { it.cause }
                .any { it is OptimisticLockingFailureException || it is OptimisticLockException },
        )

        val row = physicalRow(id)
        assertEquals(0L, row.deleted)
        assertNull(row.deletedAt)
        assertNull(row.deletedById)
        assertNull(row.deletedBy)
        assertEquals("concurrent-update", row.name)
        assertTrue(row.version > initialVersion)
    }

    @Test
    fun `transaction rollback after delete flush leaves no audit or tombstone`() {
        val entity = ManagedDeleteLifecycleEntity.create("rollback")
        unitOfWork.execute { unitOfWork.registerNew(entity) }
        val id = requireNotNull(entity.id)
        val transaction = TransactionTemplate(transactionManager)

        assertThrows(DeleteRollbackAfterFlush::class.java) {
            transaction.executeWithoutResult {
                unitOfWork.required {
                    unitOfWork.registerDelete(repository.findById(id).orElseThrow())
                }
                TransactionSynchronizationManager.registerSynchronization(
                    object : TransactionSynchronization {
                        override fun getOrder(): Int = Ordered.LOWEST_PRECEDENCE

                        override fun beforeCommit(readOnly: Boolean) {
                            assertEquals(id, physicalRow(id).deleted)
                            assertEquals(DELETION_TIME, physicalRow(id).deletedAt)
                            throw DeleteRollbackAfterFlush()
                        }
                    },
                )
            }
        }

        val row = physicalRow(id)
        assertEquals(0L, row.deleted)
        assertNull(row.deletedAt)
        assertNull(row.deletedById)
        assertNull(row.deletedBy)
        assertEquals("rollback", row.name)
    }

    private fun physicalRow(id: Long): PhysicalManagedDeleteRow =
        jdbcTemplate.queryForObject(
            """
            select id, deleted, version, deleted_at, deleted_by_id, deleted_by, database_generated, name
            from managed_delete_lifecycle where id = ?
            """.trimIndent(),
            { resultSet, _ ->
                PhysicalManagedDeleteRow(
                    id = resultSet.getLong("id"),
                    deleted = resultSet.getLong("deleted"),
                    version = resultSet.getLong("version"),
                    deletedAt = resultSet.getTimestamp("deleted_at")?.toInstant(),
                    deletedById = resultSet.getObject("deleted_by_id")?.let { resultSet.getLong("deleted_by_id") },
                    deletedBy = resultSet.getString("deleted_by"),
                    databaseGenerated = resultSet.getString("database_generated"),
                    name = resultSet.getString("name"),
                )
            },
            id,
        ) ?: error("managed delete row was not retained")

    @SpringBootApplication
    @EntityScan(basePackageClasses = [ManagedDeleteLifecycleEntity::class])
    @EnableJpaRepositories(basePackageClasses = [ManagedDeleteLifecycleRepository::class])
    class TestApplication

    class TestConfig {
        @Bean
        fun domainEventManager(): DomainEventManager = object : DomainEventManager {
            override fun release(entities: Set<Any>) = Unit
        }

        @Bean
        fun managedFieldCatalog(): ManagedFieldCatalog = ManagedDeleteLifecycleManagedFieldCatalog()

        @Bean
        fun managedFieldRegistry(catalog: ManagedFieldCatalog): ManagedFieldRegistry =
            DefaultManagedFieldRegistry(listOf(catalog))

        @Bean
        fun jpaUnitOfWork(
            domainEventManager: DomainEventManager,
            managedFieldRegistry: ManagedFieldRegistry,
        ): JpaUnitOfWork = JpaUnitOfWork(
            domainEventManager = domainEventManager,
            managedFieldRegistry = managedFieldRegistry,
            persistenceEnrichers = listOf(
                JpaAuditTimePersistenceEnricher(),
                JpaAuditActorPersistenceEnricher { JpaAuditActor(DELETION_ACTOR_ID, DELETION_ACTOR_NAME) },
            ),
            clock = Clock.fixed(DELETION_TIME, java.time.ZoneOffset.UTC),
            executionContextAccessor = ExecutionContextAccessor { ExecutionContextSnapshot.EMPTY },
        )
    }
}

private data class PhysicalManagedDeleteRow(
    val id: Long,
    val deleted: Long,
    val version: Long,
    val deletedAt: Instant?,
    val deletedById: Long?,
    val deletedBy: String?,
    val databaseGenerated: String?,
    val name: String,
)

private class DeleteRollbackAfterFlush : RuntimeException()

private class ManagedDeleteLifecycleManagedFieldCatalog : ManagedFieldCatalog {
    override val bindings: List<ManagedFieldBinding> = listOf(
        ManagedFieldBinding(
            entityType = ManagedDeleteLifecycleEntity::class,
            fieldName = "version",
            persistencePropertyName = "version",
            columnName = "version",
            targetType = Long::class,
            nullable = false,
            policyKey = "version",
            role = ManagedFieldRole.VERSION,
            explicitValue = ManagedExplicitValuePolicy.FORBID,
            lifecycles = setOf(ManagedFieldLifecycle.PERSISTENCE_PROVIDER),
            handlerQualifier = null,
            handlerSlot = null,
            semanticValueType = Long::class,
            valueAdapterQualifier = null,
            persistence = PersistenceParticipation(
                insert = ManagedValueAuthority.PERSISTENCE_PROVIDER,
                update = ManagedValueAuthority.PERSISTENCE_PROVIDER,
                delete = ManagedValueAuthority.PERSISTENCE_PROVIDER,
            ),
            runtimeSupport = ManagedFieldRuntimeSupport.ForbiddenExplicitValue { value ->
                value == null || (value as? Number)?.toLong() == 0L
            },
        ),
        ManagedFieldBinding(
            entityType = ManagedDeleteLifecycleEntity::class,
            fieldName = "databaseGenerated",
            persistencePropertyName = "databaseGenerated",
            columnName = "database_generated",
            targetType = String::class,
            nullable = true,
            policyKey = "database.generated-on-insert",
            role = ManagedFieldRole.DATABASE_GENERATED,
            explicitValue = ManagedExplicitValuePolicy.FORBID,
            lifecycles = setOf(ManagedFieldLifecycle.DATABASE),
            handlerQualifier = null,
            handlerSlot = null,
            semanticValueType = String::class,
            valueAdapterQualifier = null,
            persistence = PersistenceParticipation(
                insert = ManagedValueAuthority.DATABASE,
                update = ManagedValueAuthority.NONE,
            ),
            runtimeSupport = ManagedFieldRuntimeSupport.ForbiddenExplicitValue { value -> value == null },
        ),
        ManagedFieldBinding(
            entityType = ManagedDeleteLifecycleEntity::class,
            fieldName = "deletedAt",
            persistencePropertyName = "deletedAt",
            columnName = "deleted_at",
            targetType = Instant::class,
            nullable = true,
            policyKey = "enrichment.audit-time.deleted-at",
            role = ManagedFieldRole.ENRICHMENT,
            explicitValue = ManagedExplicitValuePolicy.OVERWRITE,
            lifecycles = setOf(ManagedFieldLifecycle.PERSISTENCE_ENRICHMENT),
            handlerQualifier = JpaAuditTimePersistenceEnricher.QUALIFIER,
            handlerSlot = JpaAuditTimePersistenceEnricher.DELETED_AT,
            semanticValueType = Instant::class,
            valueAdapterQualifier = null,
            persistence = PersistenceParticipation(
                insert = ManagedValueAuthority.NONE,
                update = ManagedValueAuthority.NONE,
                delete = ManagedValueAuthority.MANAGED_HANDLER,
            ),
        ),
        ManagedFieldBinding(
            entityType = ManagedDeleteLifecycleEntity::class,
            fieldName = "deletedById",
            persistencePropertyName = "deletedById",
            columnName = "deleted_by_id",
            targetType = Long::class,
            nullable = true,
            policyKey = "enrichment.audit-actor.deleted-by-id",
            role = ManagedFieldRole.ENRICHMENT,
            explicitValue = ManagedExplicitValuePolicy.OVERWRITE,
            lifecycles = setOf(ManagedFieldLifecycle.PERSISTENCE_ENRICHMENT),
            handlerQualifier = JpaAuditActorPersistenceEnricher.QUALIFIER,
            handlerSlot = JpaAuditActorPersistenceEnricher.DELETED_BY_ID,
            semanticValueType = Long::class,
            valueAdapterQualifier = null,
            persistence = PersistenceParticipation(
                insert = ManagedValueAuthority.NONE,
                update = ManagedValueAuthority.NONE,
                delete = ManagedValueAuthority.MANAGED_HANDLER,
            ),
        ),
        ManagedFieldBinding(
            entityType = ManagedDeleteLifecycleEntity::class,
            fieldName = "deletedBy",
            persistencePropertyName = "deletedBy",
            columnName = "deleted_by",
            targetType = String::class,
            nullable = true,
            policyKey = "enrichment.audit-actor.deleted-by",
            role = ManagedFieldRole.ENRICHMENT,
            explicitValue = ManagedExplicitValuePolicy.OVERWRITE,
            lifecycles = setOf(ManagedFieldLifecycle.PERSISTENCE_ENRICHMENT),
            handlerQualifier = JpaAuditActorPersistenceEnricher.QUALIFIER,
            handlerSlot = JpaAuditActorPersistenceEnricher.DELETED_BY,
            semanticValueType = String::class,
            valueAdapterQualifier = null,
            persistence = PersistenceParticipation(
                insert = ManagedValueAuthority.NONE,
                update = ManagedValueAuthority.NONE,
                delete = ManagedValueAuthority.MANAGED_HANDLER,
            ),
        ),
    )
}

@Entity
@Table(name = "managed_delete_lifecycle")
@SQLDelete(
    sql = "update managed_delete_lifecycle set deleted = id where id = ? and version = ?",
)
@Where(clause = "deleted = 0")
open class ManagedDeleteLifecycleEntity protected constructor() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    open var id: Long? = null
        protected set

    @Column(nullable = false)
    open lateinit var name: String
        protected set

    @Column(nullable = false)
    open var deleted: Long = 0L
        protected set

    @Version
    @Column(nullable = false)
    open var version: Long? = null
        protected set

    @Column(name = "deleted_at")
    open var deletedAt: Instant? = null
        protected set

    @Column(name = "deleted_by_id")
    open var deletedById: Long? = null
        protected set

    @Column(name = "deleted_by")
    open var deletedBy: String? = null
        protected set

    @Column(
        name = "database_generated",
        columnDefinition = "varchar(32) default 'db-default'",
        insertable = false,
        updatable = false,
    )
    open var databaseGenerated: String? = null
        protected set

    fun rename(value: String) {
        name = value
    }

    companion object {
        fun create(name: String): ManagedDeleteLifecycleEntity =
            ManagedDeleteLifecycleEntity().apply { this.name = name }
    }
}

private interface ManagedDeleteLifecycleRepository : JpaRepository<ManagedDeleteLifecycleEntity, Long>
