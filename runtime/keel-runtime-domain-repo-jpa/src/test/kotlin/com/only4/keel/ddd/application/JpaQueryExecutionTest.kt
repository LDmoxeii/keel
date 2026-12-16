package com.only4.keel.ddd.application

import io.mockk.every
import io.mockk.mockk
import io.mockk.verifyOrder
import jakarta.persistence.EntityManager
import org.hibernate.FlushMode
import org.hibernate.internal.SessionImpl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JpaQueryExecutionTest {
    private val session = mockk<SessionImpl>(relaxed = true)
    private val entityManager = mockk<EntityManager>(relaxed = true)

    @Test
    fun `query execution retains snapshots under manual flush and restores read transaction defaults once`() {
        val execution = execution()

        val result = execution.requiredReadOnly {
            assertTrue(execution.active)
            execution.execute {
                assertTrue(execution.active)
                "nested"
            }
        }

        assertEquals("nested", result)
        assertFalse(execution.active)
        verifyOrder {
            session.hibernateFlushMode = FlushMode.MANUAL
            session.isDefaultReadOnly = false
            session.isDefaultReadOnly = true
            session.hibernateFlushMode = FlushMode.AUTO
        }
    }

    private fun execution(): JpaQueryExecution {
        every { entityManager.unwrap<Any>(any()) } returns session
        every { session.persistenceContextInternal.reentrantSafeEntityEntries() } returns emptyArray()
        every { session.hibernateFlushMode } returns FlushMode.AUTO
        every { session.isDefaultReadOnly } returns true
        return JpaQueryExecution().also { it.entityManager = entityManager }
    }
}
