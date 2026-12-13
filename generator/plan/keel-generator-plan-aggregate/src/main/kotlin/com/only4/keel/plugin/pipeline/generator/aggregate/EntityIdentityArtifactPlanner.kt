package com.only4.keel.plugin.pipeline.generator.aggregate

import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.ProjectConfig

internal class EntityIdentityArtifactPlanner : AggregateArtifactFamilyPlanner {
    override fun plan(config: ProjectConfig, model: CanonicalModel): List<ArtifactPlanItem> {
        if (model.aggregateIdPolicyControls.isEmpty()) return emptyList()
        val artifactLayout = ArtifactLayoutResolver(config.basePackage, config.artifactLayout)
        val generated = GeneratedOwnIdPlanning.from(model).associateBy { it.entityFqn }
        val bindings = model.aggregateIdPolicyControls.sortedBy { "${it.entityPackageName}.${it.entityName}" }
            .map { id ->
                val entity = "${id.entityPackageName}.${id.entityName}"
                val strongId = generated[entity]
                require(id.strategy != "uuid7" || strongId != null) { "Missing Strong ID for $entity" }
                mapOf(
                    "entity" to entity,
                    "field" to id.idFieldName,
                    "idType" to (strongId?.idTypeFqn ?: id.idFieldType),
                    "allocate" to strongId?.let(::applicationIdentifierAllocation),
                    "database" to (id.strategy == "identity"),
                )
            }
        val packageName = ArtifactLayoutResolver.joinPackage(config.basePackage, "domain._share.identity")
        val typeName = "EntityIdentityContribution"
        return listOf(
            generatedKotlinArtifact(
                config = config,
                artifactLayout = artifactLayout,
                moduleRole = "domain",
                packageName = packageName,
                typeName = typeName,
                templateId = "aggregate/entity_identity.kt.peb",
                context = mapOf(
                    "packageName" to packageName,
                    "typeName" to typeName,
                    "beanName" to "$packageName.entityIdentityContribution",
                    "bindings" to bindings,
                ),
            )
        )
    }

    private fun applicationIdentifierAllocation(descriptor: GeneratedOwnIdDescriptor): String {
        val backingType = when (descriptor.backingType) {
            "UUID" -> "java.util.UUID"
            "String" -> descriptor.backingType
            else -> error(
                "unsupported generated identifier backing for ${descriptor.entityFqn}: ${descriptor.backingType}"
            )
        }
        return "${descriptor.idTypeFqn}.of(" +
            "com.only4.keel.ddd.core.Mediator.identifiers.next(" +
            "${descriptor.strategy.toKotlinStringLiteral()}, $backingType::class))"
    }

}
