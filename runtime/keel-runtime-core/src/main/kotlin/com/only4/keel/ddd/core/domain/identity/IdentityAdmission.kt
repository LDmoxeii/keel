package com.only4.keel.ddd.core.domain.identity

import com.only4.keel.ddd.core.ProviderSlot
import com.only4.keel.ddd.core.domain.id.StrongId
import java.lang.ref.ReferenceQueue
import java.lang.ref.WeakReference
import kotlin.reflect.KClass

enum class IdentityAdmissionKind {
    AGGREGATE_ROOT,
    OWNED_CHILD,
}

/** Generated identity access, scoped to one entity and its primary key. */
class EntityIdentity<E : Any, I : Any>(
    val type: KClass<E>,
    private val read: (E) -> I?,
    private val allocate: ((E) -> Unit)? = null,
    private val databaseIdentity: Boolean = false,
    private val validate: (I) -> Unit = {},
) {
    internal fun checkId(entity: Any, admit: Boolean): Any? {
        val target = type.java.cast(entity)
        if (databaseIdentity) {
            check(read(target) == null) { "${type.qualifiedName} forbids explicit database identity" }
            return null
        }
        if (admit && read(target) == null) allocate?.invoke(target)
        val id = checkNotNull(read(target)) { "${type.qualifiedName} requires an explicit identifier" }
        validate(id)
        return if (id is StrongId<*>) id.value else id
    }
}

interface IdentityAdmissionCoordinator {
    fun admit(entity: Any, kind: IdentityAdmissionKind)

    fun validate(entity: Any)

    companion object {
        @JvmField
        val NO_OP: IdentityAdmissionCoordinator = object : IdentityAdmissionCoordinator {
            override fun admit(entity: Any, kind: IdentityAdmissionKind) = Unit
            override fun validate(entity: Any) = Unit
        }
    }
}

class DefaultIdentityAdmissionCoordinator(identities: List<EntityIdentity<*, *>>) : IdentityAdmissionCoordinator {
    private val byType = identities.associateBy { it.type.java }
    // Admission belongs to the object, not to its mutable equals/hashCode or a particular UoW.
    private val queue = ReferenceQueue<Any>()
    private val admissions = HashMap<IdentityWeakReference, AdmissionRecord>()

    init {
        require(byType.size == identities.size) { "Duplicate entity identity registration" }
    }

    private fun identity(entity: Any): EntityIdentity<*, *>? =
        generateSequence<Class<*>>(entity.javaClass) { it.superclass }.firstNotNullOfOrNull(byType::get)

    @Synchronized
    override fun admit(entity: Any, kind: IdentityAdmissionKind) {
        val identity = identity(entity) ?: return
        val previous = find(entity)
        if (previous != null) {
            check(previous.kind == kind) { "Entity already admitted as ${previous.kind}" }
            validate(entity)
            return
        }
        val value = identity.checkId(entity, admit = true)
        admissions[IdentityWeakReference(entity, queue)] = AdmissionRecord(kind, value)
    }

    @Synchronized
    override fun validate(entity: Any) {
        val identity = identity(entity) ?: return
        val current = identity.checkId(entity, admit = false)
        val admission = checkNotNull(find(entity)) { "${entity.javaClass.name} was not admitted" }
        check(admission.id == current) { "${entity.javaClass.name} changed identity after admission" }
    }

    private fun find(entity: Any): AdmissionRecord? {
        while (true) {
            val stale = queue.poll() as IdentityWeakReference? ?: break
            admissions.remove(stale)
        }
        return admissions[IdentityWeakReference(entity)]
    }
}

object IdentityAdmissionCoordinatorSupport {
    private val slot = ProviderSlot<IdentityAdmissionCoordinator>(
        "identity-admission",
        "keel-runtime-core-starter",
    )

    @JvmStatic
    fun configure(coordinator: IdentityAdmissionCoordinator) {
        slot.configure(coordinator)
    }

    @JvmStatic
    fun admit(entity: Any, kind: IdentityAdmissionKind) {
        slot.getOrNull()?.admit(entity, kind)
    }

    @JvmStatic
    fun release(coordinator: IdentityAdmissionCoordinator) {
        slot.release(coordinator)
    }

    @JvmStatic
    fun reset() {
        slot.reset()
    }
}

private data class AdmissionRecord(
    val kind: IdentityAdmissionKind,
    val id: Any?,
)

private class IdentityWeakReference(
    referent: Any,
    queue: ReferenceQueue<Any>? = null,
) : WeakReference<Any>(referent, queue) {
    private val identityHash = System.identityHashCode(referent)

    override fun hashCode(): Int = identityHash

    override fun equals(other: Any?): Boolean =
        this === other || other is IdentityWeakReference && identityHash == other.identityHash && get() === other.get()
}
