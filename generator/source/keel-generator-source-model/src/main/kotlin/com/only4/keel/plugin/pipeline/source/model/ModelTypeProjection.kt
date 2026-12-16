package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.TypeKind
import com.only4.keel.model.loader.TypeSpec
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.EnumDeclarationSnapshot
import com.only4.keel.plugin.pipeline.api.EnumItemSnapshot
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SemanticFieldSnapshot
import com.only4.keel.plugin.pipeline.api.ValueObjectDeclarationSnapshot
import com.only4.keel.plugin.pipeline.api.ValueObjectPersistenceSnapshot

/**
 * `types.*` → 枚举 / 值对象声明快照。
 *
 * 局部值对象跟随聚合包，其余值对象落在共享包根。`read-model` 不产独立产物，由
 * [ModelDesignProjection] 在使用处展开。
 */
object ModelTypeProjection {

    fun enums(model: KeelModel): List<EnumDeclarationSnapshot> =
        model.types.values
            .filter { it.kind == TypeKind.ENUM }
            .sortedBy { it.name }
            .map { type -> enumDeclaration(type) }

    fun valueObjects(model: KeelModel, config: ProjectConfig): List<ValueObjectDeclarationSnapshot> {
        val values = ModelValueTypes(model, config)
        return values.identities.map { (key, identity) ->
            val type = model.types.getValue(key)
            ValueObjectDeclarationSnapshot(
                modelElementId = "types.${type.name}",
                name = identity.simpleName,
                packageName = identity.packageName,
                aggregates = listOfNotNull(identity.ownerAggregateName),
                persistence = model.persistence[type.name]?.let { ValueObjectPersistenceSnapshot(it.wire) },
                fields = type.fields.values.map { field ->
                    val path = "types.${type.name}.fields.${field.name}"
                    SemanticFieldSnapshot(
                        name = field.name,
                        typeExpression = values.expression(field.type, path).withModelNullability(field.required),
                        sourcePath = path,
                        description = field.description,
                    )
                },
                description = type.description,
            )
        }
    }

    fun sharedTypePackage(config: ProjectConfig): String {
        val layout = config.artifactLayout.aggregateSharedEnum
        return ArtifactLayoutResolver.joinPackage(
            config.basePackage,
            layout.packageRoot,
            layout.defaultPackage,
        )
    }

    private fun enumDeclaration(type: TypeSpec): EnumDeclarationSnapshot = EnumDeclarationSnapshot(
        typeName = type.name,
        packageName = "",
        items = type.values.map { value ->
            EnumItemSnapshot(
                value = value.value,
                name = value.name,
                description = value.description.orEmpty(),
                sourcePath = "types.${type.name}.values.${value.name}",
            )
        },
        sourcePath = "types.${type.name}",
    )
}
