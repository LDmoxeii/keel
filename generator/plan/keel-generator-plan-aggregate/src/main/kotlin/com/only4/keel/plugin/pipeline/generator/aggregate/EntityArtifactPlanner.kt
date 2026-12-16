package com.only4.keel.plugin.pipeline.generator.aggregate

import com.only4.keel.plugin.pipeline.api.ArtifactOrigin
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.AggregateIdPolicyKind
import com.only4.keel.plugin.pipeline.api.AggregateRelationType
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.EntityModel
import com.only4.keel.plugin.pipeline.api.FieldModel
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.StrongIdKind
import com.only4.keel.plugin.pipeline.api.StrongIdModel

internal class EntityArtifactPlanner : AggregateArtifactFamilyPlanner {
    override fun plan(config: ProjectConfig, model: CanonicalModel): List<ArtifactPlanItem> {
        val artifactLayout = ArtifactLayoutResolver(config.basePackage, config.artifactLayout)
        val planning = AggregateEnumPlanning.from(model, artifactLayout, config.typeRegistry.entries)
        val defaultProjector = AggregateEntityDefaultProjector()
        val generatedOwnIdsByEntity = GeneratedOwnIdPlanning.from(model).associateBy { it.entityFqn }

        return model.entities.map { entity ->
            val aggregateName = aggregateRootName(entity, model.entities)
            val entityJpa = model.aggregateEntityJpa.singleOrNull {
                it.entityName == entity.name && it.entityPackageName == entity.packageName
            }
            val scalarJpaByField = entityJpa?.columns.orEmpty().associateBy { it.fieldName }
            val idPolicyControl = model.aggregateIdPolicyControls.firstOrNull {
                it.entityName == entity.name && it.entityPackageName == entity.packageName
            }
            val relationPlan = AggregateRelationPlanning.planFor(
                entity = entity,
                relations = model.aggregateRelations,
            )
            val relationJoinColumns = relationPlan.relationFields
                .filter {
                    when (it["relationType"]) {
                        AggregateRelationType.MANY_TO_ONE.name,
                        AggregateRelationType.ONE_TO_ONE.name,
                        -> true
                        else -> false
                    }
                }
                .mapNotNull { it["joinColumn"] as? String }
                .toSet()
            fun jpaIdentifierKotlinStringLiteral(value: String) = value.toKotlinStringLiteral()
            val renderedRelationFields = relationPlan.relationFields.map { relation ->
                val joinColumn = relation["joinColumn"] as? String
                if (joinColumn == null) {
                    relation
                } else {
                    relation + mapOf(
                        "joinColumnKotlinStringLiteral" to jpaIdentifierKotlinStringLiteral(joinColumn)
                    )
                }
            }
            val qualified = model.qualifiedValues(entity.fields)
            val fieldContexts = entity.fields
                .mapNotNull { field ->
                    val jpa = requireNotNull(scalarJpaByField[field.name]) {
                        "missing aggregate JPA metadata for ${entity.packageName}.${entity.name}.${field.name}"
                    }
                    if (jpa.columnName in relationJoinColumns) {
                        null
                    } else {
                        val strongId = resolveStrongId(model, entity, field)
                        val fieldType = strongId?.typeName ?: planning.resolveFieldType(entity.packageName, field)
                        val renderedType = if (strongId != null) {
                            AggregateRenderedType(strongId.typeName, listOf(strongId.fqn()))
                        } else {
                            aggregateRenderedType(fieldType, qualified)
                        }
                        val typeRef = strongId?.fqn()
                        val embeddedId = strongId != null && isOwnIdField(entity, field, strongId)
                        val generatedOwnId =
                            generatedOwnIdsByEntity["${entity.packageName}.${entity.name}"] != null &&
                                field.name == entity.idField.name
                        val providerAssignedIdentity = jpa.isId &&
                            idPolicyControl?.kind == AggregateIdPolicyKind.DATABASE_SIDE
                        val generatedValueStrategy = if (providerAssignedIdentity) "IDENTITY" else null
                        val defaultValue = if (strongId != null) {
                            null
                        } else {
                            defaultProjector.project(
                                fieldPath = "${entity.packageName}.${entity.name}.${field.name}",
                                fieldType = fieldType,
                                nullable = field.nullable,
                                rawDefaultValue = field.defaultValue,
                                enumItems = planning.resolveEnumItems(entity.packageName, field),
                            )
                        }
                        val constructorIncluded = !generatedOwnId && !providerAssignedIdentity
                        val propertyNullable = providerAssignedIdentity || field.nullable
                        val propertyInitializer = if (providerAssignedIdentity) "null" else field.name
                        mapOf(
                            "fieldName" to field.name,
                            "fieldType" to fieldType,
                            "name" to field.name,
                            "type" to fieldType,
                            "renderedType" to renderedType.renderedType,
                            "typeImports" to renderedType.imports,
                            "nullable" to field.nullable,
                            "constructorNullable" to field.nullable,
                            "defaultValue" to defaultValue,
                            "propertyNullable" to propertyNullable,
                            "propertyInitializer" to propertyInitializer,
                            "constructorIncluded" to constructorIncluded,
                            "typeRef" to typeRef,
                            "strongId" to (strongId != null),
                            "embeddedId" to embeddedId,
                            "generatedOwnId" to generatedOwnId,
                            "typeBinding" to field.typeBinding,
                            "enumItems" to field.enumItems,
                            "comment" to field.comment
                                .takeIf { it.isNotBlank() }
                                ?.trim()
                                ?.toKDocCommentText()
                                .orEmpty(),
                            "columnName" to jpa.columnName,
                            "columnSize" to jpa.columnLength,
                            "columnNameKotlinStringLiteral" to
                                jpaIdentifierKotlinStringLiteral(jpa.columnName),
                            "isId" to jpa.isId,
                            "converterTypeRef" to jpa.converterTypeFqn,
                            "qualifiedConverter" to (fieldType in qualified),
                            "converterClassRef" to jpa.converterClassFqn,
                            "generatedValueStrategy" to generatedValueStrategy,
                            "providerAssignedIdentity" to providerAssignedIdentity,
                            "attributeOverrideNullable" to field.nullable,
                            "attributeOverrideUpdatable" to !embeddedId,
                            "attributeOverrideLength" to if (strongId?.valueType == "String") jpa.columnLength else null,
                        )
                    }
                }
            val scalarFields = fieldContexts
            validateScalarTypeImportCollisions(entity, scalarFields)
            val scalarTypeImports = scalarFields.flatMap { field ->
                (field["typeImports"] as? List<*>)?.filterIsInstance<String>().orEmpty()
            }
            val scalarImports = relationPlan.imports + scalarTypeImports
            checkedInKotlinArtifact(
                config = config,
                artifactLayout = artifactLayout,
                moduleRole = "domain",
                templateId = "aggregate/entity.kt.peb",
                origin = ArtifactOrigin.AggregateTable(entity.tableName),
                packageName = entity.packageName,
                typeName = entity.name,
                context = mapOf(
                    "packageName" to entity.packageName,
                    "typeName" to entity.name,
                    "comment" to entity.comment,
                    "aggregateElement" to aggregateElementContext(entity, aggregateName),
                    "aggregateName" to aggregateName,
                    "aggregateRoot" to entity.aggregateRoot,
                    "tableName" to entity.tableName,
                    "entityJpa" to mapOf(
                        "entityEnabled" to (entityJpa?.entityEnabled ?: true),
                        "uniqueConstraints" to entity.uniqueConstraints
                            .filter { it.complete && it.filterCondition.isNullOrBlank() }
                            .map { key ->
                                mapOf(
                                    "nameLiteral" to key.physicalName.toKotlinStringLiteral(),
                                    "columnLiterals" to key.columns.map { it.toKotlinStringLiteral() },
                                )
                            },
                        "tableName" to (entityJpa?.tableName ?: entity.tableName),
                        "tableNameKotlinStringLiteral" to jpaIdentifierKotlinStringLiteral(
                            entityJpa?.tableName ?: entity.tableName
                        ),
                    ),
                    "idField" to entity.idField,
                    "hasConverterFields" to scalarFields.any { it["converterClassRef"] != null },
                    "hasGeneratedValueFields" to scalarFields.any {
                        it["isId"] == true && it["generatedValueStrategy"] == "IDENTITY"
                    },
                    "hasEmbeddedIdFields" to scalarFields.any { it["embeddedId"] == true },
                    "hasStrongIdFields" to scalarFields.any { it["strongId"] == true },
                    "hasEmbeddedStrongIdFields" to scalarFields.any {
                        it["strongId"] == true && it["embeddedId"] != true
                    },
                    "jpaImports" to relationPlan.jpaImports,
                    "imports" to scalarImports.distinct(),
                    "fields" to fieldContexts,
                    "scalarFields" to scalarFields,
                    "constructorFields" to scalarFields.filter { it["constructorIncluded"] == true },
                    "relationFields" to renderedRelationFields,
                ),
            )
        }
    }

    private fun validateScalarTypeImportCollisions(
        entity: EntityModel,
        scalarFields: List<Map<String, Any?>>,
    ) {
        val candidates = scalarFields.mapNotNull { field ->
            val imports = (field["typeImports"] as? List<*>)?.filterIsInstance<String>().orEmpty()
            if (imports.isEmpty()) return@mapNotNull null
            val renderedType = field["renderedType"] as? String ?: return@mapNotNull null
            ScalarImportCandidate(
                fieldName = field["fieldName"] as? String ?: field["name"] as? String ?: "<unknown>",
                simpleName = renderedType.substringBefore("<").substringAfterLast("."),
                imports = imports,
            )
        }

        val collisions = candidates
            .groupBy { it.simpleName }
            .filterValues { group -> group.flatMap { it.imports }.distinct().size > 1 }

        require(collisions.isEmpty()) {
            val simpleNames = collisions.keys.joinToString(", ")
            val details = collisions.entries.joinToString("; ") { (simpleName, group) ->
                val imports = group.flatMap { it.imports }.distinct().joinToString()
                val fields = group.map { it.fieldName }.distinct().joinToString()
                "$simpleName used by [$fields]: $imports"
            }
            val label = if (collisions.size == 1) {
                "ambiguous scalar type name $simpleNames"
            } else {
                "ambiguous scalar type names $simpleNames"
            }
            "$label for ${entity.packageName}.${entity.name}: $details"
        }
    }

    private fun resolveStrongId(
        model: CanonicalModel,
        entity: EntityModel,
        field: FieldModel,
    ): StrongIdModel? {
        val ownId = model.strongIds.firstOrNull {
            it.kind == StrongIdKind.OWN_ID &&
                it.ownerEntityName == entity.name &&
                it.ownerEntityPackageName == entity.packageName &&
                it.typeName == field.type.shortTypeName() &&
                field.name == entity.idField.name
        }
        if (ownId != null) return ownId

        val matches = model.strongIds.filter { strongId ->
            field.type == strongId.typeName || field.type == strongId.fqn()
        }
        val selectedMatches = matches
            .filter { it.kind != StrongIdKind.OWN_ID }
            .takeIf { it.isNotEmpty() }
            ?: matches
        require(selectedMatches.size <= 1) {
            "ambiguous strong id type ${field.type} for ${entity.packageName}.${entity.name}.${field.name}"
        }
        return selectedMatches.singleOrNull()
    }

    private fun isOwnIdField(
        entity: EntityModel,
        field: FieldModel,
        strongId: StrongIdModel,
    ): Boolean =
        field.name == entity.idField.name &&
            strongId.kind == StrongIdKind.OWN_ID &&
            strongId.ownerEntityName == entity.name &&
            strongId.ownerEntityPackageName == entity.packageName

    private fun StrongIdModel.fqn(): String = "${packageName}.${typeName}"

    private fun String.shortTypeName(): String = removeSuffix("?").substringAfterLast('.')

}

private data class ScalarImportCandidate(
    val fieldName: String,
    val simpleName: String,
    val imports: List<String>,
)
