package example.nativeproof

import example.nativeproof.domain.aggregates.region.Region
import example.nativeproof.domain.aggregates.ticket.Ticket
import jakarta.persistence.EntityManager
import jakarta.persistence.OptimisticLockException
import org.hibernate.cfg.Configuration
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class NativeTest {
    private val a = Identity("A", Actor("A", "Alice"))
    private val b = Identity("B", Actor("B", "Bob"))

    private fun database(test: (org.hibernate.SessionFactory) -> Unit) {
        Configuration()
            .addAnnotatedClass(Ticket::class.java)
            .addAnnotatedClass(Region::class.java)
            .setProperty("hibernate.connection.url", "jdbc:h2:mem:proof")
            .setProperty("hibernate.hbm2ddl.auto", "create-drop")
            .setProperty("hibernate.show_sql", "true")
            .setCurrentTenantIdentifierResolver(Access)
            .buildSessionFactory().use(test)
    }

    private fun insert(db: org.hibernate.SessionFactory, user: Identity) = Access.asUser(user) {
        Access.transaction(db) { session ->
            val row = Ticket("common")
            assertNull(row.tenant)
            session.persist(row)
            row.id!!
        }
    }

    @Test
    fun isolation() = database { db ->
        val first = insert(db, a)
        val second = insert(db, b)
        val tickets = Tickets(db)
        for ((user, own, other) in listOf(Triple(a, first, second), Triple(b, second, first))) {
            Access.asUser(user) {
                Access.transaction(db) { session ->
                    val em: EntityManager = session
                    assertEquals(own, em.find(Ticket::class.java, own).id)
                    assertNull(em.find(Ticket::class.java, other))
                    assertEquals(listOf(own), em.createQuery("from Ticket", Ticket::class.java).resultList.map { it.id })
                    assertEquals(1L, em.createQuery("select count(t) from Ticket t").singleResult)
                    val filtered = em.createQuery("from Ticket where title = :title", Ticket::class.java)
                    assertEquals(listOf(own), filtered.setParameter("title", "common").resultList.map { it.id })
                }
                assertThrows<NoSuchElementException> { tickets.rename(other, "bad") }
                assertThrows<NoSuchElementException> { tickets.delete(other) }
            }
        }
        Access.asUser(a) {
            tickets.rename(first, "accepted")
            Access.transaction(db) { session ->
                val row = session.find(Ticket::class.java, first)
                assertEquals("accepted", row.title)
                assertEquals(2, row.auditWrites)
                assertEquals(1L, row.revision)
            }
            tickets.delete(first)
            Access.transaction(db) { assertNull(it.find(Ticket::class.java, first)) }
        }
        Access.asUser(b) {
            Access.transaction(db) {
                val row = it.find(Ticket::class.java, second)
                assertEquals("common", row.title)
                assertEquals("B", row.tenant)
                assertEquals("Bob", row.editor)
                assertEquals(1, row.auditWrites)
            }
        }
    }

    @Test
    fun inheritedAuditAndOptimisticLock() = database { db ->
        val id = insert(db, a)
        Access.asUser(a) {
            Access.transaction(db) { session ->
                session.persist(Region("public"))
                val row = session.find(Ticket::class.java, id)
                assertEquals("Alice", row.editor)
                assertEquals(1, row.auditWrites)
                session.flush()
                session.flush()
            }
            assertThrows<OptimisticLockException> {
                // Independent writer commits between the first read and the stale flush.
                db.inTransaction { stale ->
                    val row = stale.find(Ticket::class.java, id)
                    Access.asUser(Identity("A", Actor("A", "Ann"))) {
                        Tickets(db).rename(id, "winner")
                    }
                    row.rename("loser")
                    stale.flush()
                }
            }
            Access.transaction(db) {
                val row = it.find(Ticket::class.java, id)
                assertEquals("winner", row.title)
                assertEquals("Ann", row.editor)
                assertEquals(2, row.auditWrites)
                assertEquals(1L, row.revision)
            }
        }
        Access.asUser(b) {
            Access.transaction(db) {
                val region = it.createQuery("from Region", Region::class.java).singleResult
                assertEquals("public", region.label)
                assertEquals("Alice", region.editor)
                assertThrows<IllegalArgumentException> { db.metamodel.entity(Region::class.java).getAttribute("tenant") }
            }
        }
    }

    @Test
    fun identityAndSessionBoundaries() = database { db ->
        assertThrows<IllegalStateException> { db.openSession().close() }
        assertThrows<IllegalArgumentException> { Access.visit(" ") { error("entered") } }
        assertThrows<IllegalArgumentException> { Access.asUser(a.copy(actor = b.actor)) { error("entered") } }
        val id = insert(db, a)
        Access.asUser(a) {
            Access.transaction(db) { outer ->
                val cached = outer.find(Ticket::class.java, id)
                Access.transaction(db) { nested ->
                    assertSame(outer, nested)
                    assertSame(cached, nested.find(Ticket::class.java, id))
                }
                assertThrows<IllegalStateException> {
                    Access.asUser(b) { Tickets(db).rename(id, "wrong session") }
                }
                assertThrows<IllegalStateException> { Access.visit("B") { fail<Unit>("entered") } }
                assertEquals(a, Access.current)
                assertEquals("common", cached.title)
            }
            assertThrows<org.hibernate.PropertyValueException> {
                Access.transaction(db) { session ->
                    val forged = Ticket("forged")
                    SharedRow::class.java.getDeclaredField("tenant").apply {
                        isAccessible = true
                        set(forged, "B")
                    }
                    session.persist(forged)
                }
            }
            assertThrows<UnsupportedOperationException> {
                Access.visit("B") {
                    assertNull(Access.current.actor)
                    Access.transaction(db) { session ->
                        assertEquals("B", session.tenantIdentifier)
                        assertNull(session.find(Ticket::class.java, id))
                        session.persist(Ticket("guest"))
                    }
                    assertThrows<IllegalStateException> { Tickets(db).delete(id) }
                    throw UnsupportedOperationException()
                }
            }
            assertEquals(a, Access.current)
        }
        assertThrows<IllegalStateException> { Access.current }
        Access.asUser(b) {
            Access.transaction(db) {
                val row = it.createQuery("from Ticket", Ticket::class.java).singleResult
                assertEquals("guest", row.title)
                assertNull(row.editor)
                assertEquals("B", row.tenant)
            }
        }
    }
}
