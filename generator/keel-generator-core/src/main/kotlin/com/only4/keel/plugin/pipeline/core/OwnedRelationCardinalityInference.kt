package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.OwnedRelationCardinality
import java.util.Locale

internal object OwnedRelationCardinalityInference {
    fun infer(
        binding: OwnedParentBinding,
    ): OwnedRelationCardinality {
        val child = binding.childTable
        val parentRefKey = columnKey(binding.parentRefColumn.name)

        val hasOneProvingUniqueConstraint = child.uniqueConstraints.any { constraint ->
            val constraintColumnKeys = constraint.columns.mapTo(linkedSetOf(), ::columnKey)
            constraint.complete &&
                constraint.filterCondition.isNullOrBlank() &&
                constraintColumnKeys == setOf(parentRefKey)
        }

        return if (hasOneProvingUniqueConstraint) {
            OwnedRelationCardinality.ONE
        } else {
            OwnedRelationCardinality.MANY
        }
    }

    private fun columnKey(columnName: String): String = columnName.lowercase(Locale.ROOT)
}
