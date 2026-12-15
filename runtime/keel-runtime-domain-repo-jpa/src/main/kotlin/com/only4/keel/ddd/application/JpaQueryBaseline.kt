package com.only4.keel.ddd.application

import org.hibernate.collection.spi.PersistentCollection
import org.hibernate.engine.spi.CollectionEntry
import org.hibernate.engine.spi.SessionImplementor
import org.hibernate.engine.spi.Status
import org.hibernate.type.TypeHelper
import java.util.IdentityHashMap

/** A REQUIRED read can enter a write transaction with legitimate, unflushed changes. */
internal class JpaQueryBaseline(private val session: SessionImplementor) {
    private val context = session.persistenceContextInternal
    private val states = IdentityHashMap<Any, Array<Any?>>()
    private val changedCollections = IdentityHashMap<PersistentCollection<*>, List<Any?>>()

    init {
        context.reentrantSafeEntityEntries().forEach { (entity, entry) ->
            if (entry.status != Status.MANAGED) return@forEach
            val persister = entry.persister
            val values = persister.getValues(entity)
            val snapshot = arrayOfNulls<Any>(values.size)
            TypeHelper.deepCopy(values, persister.propertyTypes, BooleanArray(values.size) { true }, snapshot, session)
            states[entity] = snapshot
        }
        context.forEachCollectionEntry({ collection, entry ->
            if (collection.isDirty) changedCollections[collection] = members(collection, entry)
        }, true)
    }

    fun checkUnchanged() {
        context.reentrantSafeEntityEntries().forEach { (entity, entry) ->
            if (entry.status != Status.MANAGED) return@forEach
            val persister = entry.persister
            // For a first load inside the Query, Hibernate already took the snapshot.
            val before = checkNotNull(states[entity] ?: entry.loadedState) {
                "Query cannot verify read-only state of ${persister.entityName}"
            }
            val current = persister.getValues(entity)
            val dirty = persister.findDirty(current, before, entity, session)
            val sameId = persister.identifierType.isEqual(entry.id, persister.getIdentifier(entity, session))
            val replacedCollection = before.indices.any { before[it] is PersistentCollection<*> && before[it] !== current[it] }
            check(sameId && !replacedCollection && dirty?.isNotEmpty() != true) {
                "Read-only Query modified ${persister.entityName}"
            }
        }
        context.forEachCollectionEntry({ collection, entry ->
            if (!collection.isDirty) return@forEachCollectionEntry
            val before = changedCollections[collection]
            check(before != null && sameMembers(before, members(collection, entry))) {
                "Read-only Query modified collection ${collection.role}"
            }
        }, true)
    }

    // Only inspect pending changes. Never initialize an untouched lazy association.
    private fun members(collection: PersistentCollection<*>, entry: CollectionEntry): List<Any?> {
        if (!collection.wasInitialized()) return collection.queuedAdditionIterator().asSequence().toList()
        return collection.entries(entry.loadedPersister).asSequence().map(collection::getElement).toList()
    }

    private fun sameMembers(before: List<Any?>, after: List<Any?>): Boolean =
        before.size == after.size && before.indices.all { before[it] === after[it] }
}
