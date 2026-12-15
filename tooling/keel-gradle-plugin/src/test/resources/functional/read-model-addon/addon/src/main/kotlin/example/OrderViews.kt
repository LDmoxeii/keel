package example

import com.only4.keel.plugin.pipeline.api.*

class OrderViews : PipelineExtensionProvider {
    override val descriptor = PipelineExtensionDescriptor("order-views", PIPELINE_EXTENSION_SPI_VERSION)
    override val contributions = listOf(OrderCard())
}

class OrderCard : LocalInputArtifactAddonProvider {
    override val id = "order-card"
    override fun localInputPaths(options: Map<String, String>) = listOf("read-field.txt")

    override fun plan(context: ArtifactAddonContext): List<ArtifactPlanItem> {
        val entity = context.model.entities.single { it.name == "Order" }
        val name = context.localInputs.getValue("read-field.txt").decodeToString().trim()
        val field = requireNotNull(entity.fields.singleOrNull { it.name == name }) { "Unknown Order field: $name" }
        require(!field.nullable && field.type == "String") { "Expected a required String field: $name" }

        val config = context.config
        val root = ArtifactLayoutResolver(config.basePackage, config.artifactLayout)
            .generatedKotlinSourceRoot(requireNotNull(config.moduleRootOrNull("adapter")))
        val pkg = "${config.basePackage}.adapter.views"
        val type = "${entity.name}Card"
        return listOf(ArtifactPlanItem(
            generatorId = id,
            moduleRole = "adapter",
            templateId = "addons/$id/card.kt.peb",
            outputPath = "$root/${pkg.replace('.', '/')}/$type.kt",
            outputKind = ArtifactOutputKind.GENERATED_SOURCE,
            conflictPolicy = ConflictPolicy.OVERWRITE,
            context = mapOf("packageName" to pkg, "typeName" to type, "fieldName" to field.name, "fieldType" to field.type),
        ))
    }
}
