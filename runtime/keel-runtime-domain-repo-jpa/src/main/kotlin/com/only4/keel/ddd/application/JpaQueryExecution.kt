package com.only4.keel.ddd.application

import com.only4.keel.ddd.core.application.query.QueryExecution
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import org.hibernate.FlushMode
import org.hibernate.engine.spi.SessionImplementor
import org.springframework.transaction.annotation.Transactional
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Lazy

/** Hibernate-backed Handler-wide read-only Query boundary. */
open class JpaQueryExecution : QueryExecution {
    @PersistenceContext
    lateinit var entityManager: EntityManager

    private val activeDepth = ThreadLocal<Int>()
    @Autowired
    @Lazy
    private lateinit var self: JpaQueryExecution

    override val active: Boolean
        get() = (activeDepth.get() ?: 0) > 0

    override fun <RESULT> execute(block: () -> RESULT): RESULT {
        if (active) return checkedRead(entityManager.unwrap(SessionImplementor::class.java), block)
        return self.requiredReadOnly(block)
    }

    @Transactional(readOnly = true, rollbackFor = [Exception::class])
    open fun <RESULT> requiredReadOnly(block: () -> RESULT): RESULT {
        check(!active) { "Only the outer QueryExecution may create a read transaction" }
        val session = entityManager.unwrap(SessionImplementor::class.java)
        val previousFlushMode = session.hibernateFlushMode
        val previousReadOnly = session.isDefaultReadOnly
        session.hibernateFlushMode = FlushMode.MANUAL
        return try {
            // Read-only instances have no dirty-check snapshot and stay read-only after
            // restoring the Session default. Keep snapshots even in a read-only transaction.
            session.isDefaultReadOnly = false
            checkedRead(session, block)
        } finally {
            session.isDefaultReadOnly = previousReadOnly
            session.hibernateFlushMode = previousFlushMode
        }
    }

    private fun <RESULT> checkedRead(session: SessionImplementor, block: () -> RESULT): RESULT {
        val baseline = JpaQueryBaseline(session)
        val previous = activeDepth.get() ?: 0
        activeDepth.set(previous + 1)
        return try {
            block().also { baseline.checkUnchanged() }
        } finally {
            if (previous == 0) activeDepth.remove() else activeDepth.set(previous)
        }
    }
}
