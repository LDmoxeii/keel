package example.nativeproof

import example.nativeproof.domain.aggregates.ticket.Ticket
import jakarta.persistence.*
import org.hibernate.Session
import org.hibernate.SessionFactory
import org.hibernate.annotations.TenantId
import org.hibernate.context.spi.CurrentTenantIdentifierResolver

@MappedSuperclass
abstract class AuditedRow {
    @Version
    var revision: Long = 0
        private set

    var editor: String? = null
        private set

    var auditWrites: Int = 0
        private set

    @PrePersist
    private fun created() = record(Access.current.actor)

    @PreUpdate
    private fun changed() = record(checkNotNull(Access.current.actor))

    private fun record(actor: Actor?) {
        editor = actor?.name
        auditWrites++
    }
}

@MappedSuperclass
abstract class SharedRow : AuditedRow() {
    @TenantId
    @Column(nullable = false, updatable = false)
    var tenant: String? = null
        protected set
}

data class Actor(val tenant: String, val name: String)
data class Identity(val tenant: String, val actor: Actor?)

object Access : CurrentTenantIdentifierResolver<Any> {
    private val active = ThreadLocal<Session>()
    private val local = ThreadLocal<Identity>()
    val current: Identity get() = checkNotNull(local.get()) { "Missing tenant" }

    override fun resolveCurrentTenantIdentifier() = current.tenant
    override fun validateExistingCurrentSessions() = true

    fun <T> asUser(identity: Identity, block: () -> T): T {
        require(identity.tenant.isNotBlank())
        require(identity.actor == null || identity.actor.tenant == identity.tenant)
        check(active.get() == null || identity == current) { "Cannot switch identity in a transaction" }
        val previous = local.get()
        local.set(identity)
        return try {
            block()
        } finally {
            if (previous == null) local.remove() else local.set(previous)
        }
    }

    // One entry point for this synchronous project. Nested calls reuse the physical transaction.
    fun <T> transaction(db: SessionFactory, block: (Session) -> T): T {
        val tenant = current.tenant
        active.get()?.let { session ->
            check(session.sessionFactory === db && session.tenantIdentifier == tenant)
            return block(session)
        }
        try {
            return db.fromTransaction { session ->
                check(session.tenantIdentifier == tenant)
                active.set(session)
                block(session)
            }
        } finally {
            active.remove()
        }
    }

    fun <T> visit(tenant: String, block: () -> T) = asUser(Identity(tenant, null), block)
}

// Only mutate rows loaded by ID in this transaction. No detached merge, native SQL or bulk DML.
class Tickets(private val db: SessionFactory) {
    fun rename(id: Long, title: String) = change(id) { _, ticket -> ticket.rename(title) }
    fun delete(id: Long) = change(id) { session, ticket -> session.remove(ticket) }

    private fun change(id: Long, action: (Session, Ticket) -> Unit) {
        checkNotNull(Access.current.actor)
        Access.transaction(db) { session ->
            val ticket = session.find(Ticket::class.java, id) ?: throw NoSuchElementException()
            action(session, ticket)
        }
    }
}
