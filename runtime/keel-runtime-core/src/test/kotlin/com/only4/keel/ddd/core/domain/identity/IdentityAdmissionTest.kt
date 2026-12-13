package com.only4.keel.ddd.core.domain.identity

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class IdentityAdmissionTest {
    private data class Root(var id: String? = null)
    private class Child(var id: Long? = null)

    @Test
    fun `proxy uses base identifier and cannot change admission kind or mutate strong backing`() {
        class Id(override var value: String) : com.only4.keel.ddd.core.domain.id.StrongId<String>
        open class Entity(val id: Id)
        val proxy = object : Entity(Id("first")) {}
        val identity = EntityIdentity(Entity::class, Entity::id)
        val admission = DefaultIdentityAdmissionCoordinator(listOf(identity))
        admission.admit(proxy, IdentityAdmissionKind.AGGREGATE_ROOT)
        assertThrows(IllegalStateException::class.java) {
            admission.admit(proxy, IdentityAdmissionKind.OWNED_CHILD)
        }
        proxy.id.value = "second"
        assertThrows(IllegalStateException::class.java) { admission.validate(proxy) }
        assertThrows(IllegalArgumentException::class.java) {
            DefaultIdentityAdmissionCoordinator(listOf(identity, identity))
        }
    }

    @Test
    fun `allocate once preserve valid prefills and reject invalid or changed identity`() {
        var calls = 0
        val admission = DefaultIdentityAdmissionCoordinator(listOf(
            EntityIdentity(Root::class, Root::id, allocate = { it.id = "valid-${++calls}" },
                validate = { require(it.startsWith("valid-")) }),
        ))
        val root = Root()
        val kind = IdentityAdmissionKind.AGGREGATE_ROOT
        admission.admit(root, kind)
        admission.admit(root, kind)
        admission.validate(root)
        assertEquals("valid-1", root.id)
        val prefilled = Root("valid-2")
        admission.admit(prefilled, kind)
        assertEquals("valid-2", prefilled.id)
        assertThrows(IllegalArgumentException::class.java) { admission.admit(Root("invalid"), kind) }
        root.id = prefilled.id
        assertThrows(IllegalStateException::class.java) { admission.validate(root) }
        assertThrows(IllegalStateException::class.java) { admission.admit(root, kind) }
        assertThrows(IllegalStateException::class.java) { admission.validate(Root()) }
        assertEquals(1, calls)
    }

    @Test
    fun `assigned requires a value while database identity must remain absent until persistence`() {
        val admission = DefaultIdentityAdmissionCoordinator(listOf(
            EntityIdentity(Root::class, Root::id),
            EntityIdentity(Child::class, Child::id, databaseIdentity = true),
        ))
        val root = Root()
        val child = Child()
        assertThrows(IllegalStateException::class.java) { admission.admit(root, IdentityAdmissionKind.AGGREGATE_ROOT) }
        root.id = "caller"
        admission.admit(root, IdentityAdmissionKind.AGGREGATE_ROOT)
        admission.validate(root)
        admission.admit(child, IdentityAdmissionKind.OWNED_CHILD)
        assertNull(child.id)
        admission.validate(child)
        child.id = 1
        assertThrows(IllegalStateException::class.java) { admission.validate(child) }
        assertThrows(IllegalStateException::class.java) { admission.admit(Child(2), IdentityAdmissionKind.OWNED_CHILD) }
    }
}
