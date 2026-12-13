package com.only4.keel.plugin.pipeline.core.addon.validation

import com.only4.keel.plugin.pipeline.api.ArtifactAddonContext
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutConfig
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ArtifactModelInput
import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.PipelineContributionConfig
import com.only4.keel.plugin.pipeline.api.PipelineExtensionConfig
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.ProjectLayout
import com.only4.keel.plugin.pipeline.api.StrongIdKind
import com.only4.keel.plugin.pipeline.api.StrongIdModel
import com.only4.keel.plugin.pipeline.api.TemplateConfig
import com.only4.keel.plugin.pipeline.api.TypeRegistryConfig
import com.only4.keel.plugin.pipeline.api.TypeRegistryEntry
import com.only4.keel.plugin.pipeline.api.TypeRegistryModel
import com.only4.keel.plugin.pipeline.core.loadPipelineExtensionRuntime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OnlyEngineValidatorAddonProviderTest {

    @Test
    fun `reads model input and produces checked in application artifact`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "desc": "Valid author id",
                "message": "author is invalid",
                "targets": ["FIELD", "VALUE_PARAMETER"],
                "valueType": "AuthorId",
                "parameters": [
                  { "name": "minimumLength", "type": "Int", "defaultValue": "3" }
                ]
              }
            ]
            """.trimIndent()
        )

        val items = provider.plan(
            context(
                content = declaration,
                model = CanonicalModel(
                    strongIds = listOf(
                        StrongIdModel(
                            typeName = "AuthorId",
                            packageName = "com.acme.demo.domain.aggregates.author",
                            kind = StrongIdKind.OWN_ID,
                        )
                    )
                ),
            )
        )

        assertEquals(1, items.size)
        val item = items.single()
        assertEquals("only-engine-validator", item.generatorId)
        assertEquals("application", item.moduleRole)
        assertEquals("addons/only-engine-validator/validator.kt.peb", item.templateId)
        assertEquals(ArtifactOutputKind.CHECKED_IN_SOURCE, item.outputKind)
        assertEquals("demo-application/src/main/kotlin", item.resolvedOutputRoot)
        assertEquals(
            "demo-application/src/main/kotlin/com/acme/demo/application/validators/author/ValidAuthor.kt",
            item.outputPath,
        )
        assertEquals(ConflictPolicy.OVERWRITE, item.conflictPolicy)
        assertEquals("com.acme.demo.application.validators.author", item.context["packageName"])
        assertEquals("ValidAuthor", item.context["annotationName"])
        assertEquals("AuthorId", item.context["valueType"])
        assertEquals(listOf("com.acme.demo.domain.aggregates.author.AuthorId"), item.context["imports"])
        assertEquals(
            listOf(mapOf("name" to "minimumLength", "type" to "Int", "defaultValue" to "3")),
            item.context["parameters"],
        )
    }

    @Test
    fun `installed validator with no declarations plans nothing`() {
        assertTrue(OnlyEngineValidatorAddonProvider().plan(ArtifactAddonContext(ProjectConfig(), CanonicalModel())).isEmpty())
    }

    @Test
    fun `rejects private field typos with slice and entry`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            OnlyEngineValidatorAddonProvider().plan(context(listOf(mapOf("targtes" to listOf("FIELD")))))
        }
        assertEquals("test.model.yaml:extensions.keel.only-engine-validator: validator entry[0] unknown fields: [targtes]", error.message)
    }

    @Test
    fun `missing application module fails with required message`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(validInput())

        val error = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(
                context(
                    content = declaration,
                    modules = emptyMap(),
                )
            )
        }

        assertEquals(
            "project.applicationModulePath is required when only-engine validator addon is installed.",
            error.message,
        )
    }

    @Test
    fun `validator template resource is packaged under cap4k addon namespace`() {
        assertNotNull(
            javaClass.classLoader.getResource(
                "cap4k/addons/only-engine-validator/validator.kt.peb"
            )
        )
    }

    @Test
    fun `resolves type registry entry in value type while parameters use annotation scalar types`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(
            """
            [
              {
                "package": "com.acme.demo.application.custom",
                "name": "ValidMoney",
                "message": "money is invalid",
                "targets": ["FIELD"],
                "valueType": "Money",
                "parameters": [
                  { "name": "currency", "type": "String", "defaultValue": "\"USD\"" }
                ]
              }
            ]
            """.trimIndent()
        )

        val item = provider.plan(
            context(
                content = declaration,
                model = CanonicalModel(
                    typeRegistry = TypeRegistryModel(
                        entries = mapOf("Money" to TypeRegistryEntry("com.acme.shared.Money"))
                    )
                ),
            )
        ).single()

        assertEquals("com.acme.demo.application.custom", item.context["packageName"])
        assertEquals("demo-application/src/main/kotlin/com/acme/demo/application/custom/ValidMoney.kt", item.outputPath)
        assertEquals("Money", item.context["valueType"])
        assertEquals(
            listOf("com.acme.shared.Money"),
            item.context["imports"],
        )
        assertEquals(
            listOf(mapOf("name" to "currency", "type" to "String", "defaultValue" to "\"USD\"")),
            item.context["parameters"],
        )
    }

    @Test
    fun `unsupported annotation parameter custom type fails fast with parameter location`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "authorId", "type": "AuthorId" }
                ]
              }
            ]
            """.trimIndent()
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = declaration))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].parameters[0].type AuthorId is not a supported annotation parameter type",
            error.message,
        )
    }

    @Test
    fun `ambiguous strong id simple name fails fast for value type`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(validInput(valueType = "AuthorId"))

        val error = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(
                context(
                    content = declaration,
                    model = CanonicalModel(
                        strongIds = listOf(
                            StrongIdModel(
                                typeName = "AuthorId",
                                packageName = "com.acme.demo.domain.aggregates.author",
                                kind = StrongIdKind.OWN_ID,
                            ),
                            StrongIdModel(
                                typeName = "AuthorId",
                                packageName = "com.acme.demo.domain.aggregates.book",
                                kind = StrongIdKind.OWN_ID,
                            ),
                        )
                    ),
                )
            )
        }

        assertEquals("test.model.yaml:extensions.keel.only-engine-validator: Ambiguous validator type reference: AuthorId", error.message)
    }

    @Test
    fun `invalid targets and identifiers fail before rendering`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val invalidTarget = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["BOGUS"],
                "valueType": "String"
              }
            ]
            """.trimIndent()
        )

        val targetError = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = invalidTarget))
        }

        assertEquals("test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].targets[0] BOGUS is not a supported AnnotationTarget", targetError.message)

        val invalidAnnotationName = input(
            """
            [
              {
                "package": "author",
                "name": "Valid-Author",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String"
              }
            ]
            """.trimIndent()
        )

        val annotationNameError = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = invalidAnnotationName))
        }

        assertEquals("test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].name is not a valid Kotlin identifier", annotationNameError.message)

        val invalidIdentifier = input(
            """
            [
              {
                "package": "author.bad-name",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "min-length", "type": "Int" }
                ]
              }
            ]
            """.trimIndent()
        )

        val identifierError = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = invalidIdentifier))
        }

        assertEquals("test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].package segment bad-name is not a valid Kotlin identifier", identifierError.message)

        val invalidParameterName = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "min-length", "type": "Int" }
                ]
              }
            ]
            """.trimIndent()
        )

        val parameterNameError = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = invalidParameterName))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].parameters[0].name is not a valid Kotlin identifier",
            parameterNameError.message,
        )
    }

    @Test
    fun `package under base package is absolute and other package is relative`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val underBasePackage = input(
            """
            [
              {
                "package": "com.acme.demo.application.custom",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String"
              }
            ]
            """.trimIndent()
        )

        val absoluteItem = provider.plan(context(content = underBasePackage)).single()

        assertEquals("com.acme.demo.application.custom", absoluteItem.context["packageName"])

        val outsideBasePackage = input(
            """
            [
              {
                "package": "com.external.validators",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String"
              }
            ]
            """.trimIndent()
        )

        val relativeItem = provider.plan(context(content = outsideBasePackage)).single()

        assertEquals(
            "com.acme.demo.application.validators.com.external.validators",
            relativeItem.context["packageName"],
        )
    }

    @Test
    fun `non list declaration reports its source`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            OnlyEngineValidatorAddonProvider().plan(context(emptyMap<String, Any>()))
        }
        assertEquals("test.model.yaml:extensions.keel.only-engine-validator: validator must be a list", error.message)
    }

    @Test
    fun `default values are minimally validated for annotation scalar types`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "enabled", "type": "Boolean", "defaultValue": "yes" }
                ]
              }
            ]
            """.trimIndent()
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = declaration))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].parameters[0].defaultValue yes is not a valid Boolean literal",
            error.message,
        )
    }

    @Test
    fun `duplicate annotation parameter names fail fast before rendering`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "minimumLength", "type": "Int" },
                  { "name": "minimumLength", "type": "Int" }
                ]
              }
            ]
            """.trimIndent()
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = declaration))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].parameters[1].name minimumLength duplicates an earlier annotation parameter",
            error.message,
        )
    }

    @Test
    fun `reserved annotation parameter names fail fast before rendering`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "message", "type": "String", "defaultValue": "\"author is invalid\"" }
                ]
              }
            ]
            """.trimIndent()
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = declaration))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].parameters[0].name message is reserved by the validator annotation template",
            error.message,
        )
    }

    @Test
    fun `nullable value type fails fast because template adds nullability`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(validInput(valueType = "AuthorId?"))

        val error = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = declaration))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].valueType AuthorId? must be non-null because the validator template adds nullability",
            error.message,
        )
    }

    @Test
    fun `numeric default values reject misplaced underscores`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "minimumLength", "type": "Int", "defaultValue": "1_" }
                ]
              }
            ]
            """.trimIndent()
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = declaration))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].parameters[0].defaultValue 1_ is not a valid Int literal",
            error.message,
        )
    }

    @Test
    fun `integer default values reject values outside declared scalar range`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val intManifest = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "maximumLength", "type": "Int", "defaultValue": "2147483648" }
                ]
              }
            ]
            """.trimIndent()
        )

        val intError = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = intManifest))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].parameters[0].defaultValue 2147483648 is not a valid Int literal",
            intError.message,
        )

        val byteManifest = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "String",
                "parameters": [
                  { "name": "maximumLength", "type": "Byte", "defaultValue": "128" }
                ]
              }
            ]
            """.trimIndent()
        )

        val byteError = assertThrows(IllegalArgumentException::class.java) {
            provider.plan(context(content = byteManifest))
        }

        assertEquals(
            "test.model.yaml:extensions.keel.only-engine-validator: validator entry[0].parameters[0].defaultValue 128 is not a valid Byte literal",
            byteError.message,
        )
    }

    @Test
    fun `template and provider context keep annotation parameters separate from validator value type`() {
        val provider = OnlyEngineValidatorAddonProvider()
        val declaration = input(
            """
            [
              {
                "package": "author",
                "name": "ValidAuthor",
                "message": "author is invalid",
                "targets": ["FIELD"],
                "valueType": "AuthorId",
                "parameters": [
                  { "name": "minimumLength", "type": "Int", "defaultValue": "3" }
                ]
              }
            ]
            """.trimIndent()
        )

        val item = provider.plan(
            context(
                content = declaration,
                model = CanonicalModel(
                    strongIds = listOf(
                        StrongIdModel(
                            typeName = "AuthorId",
                            packageName = "com.acme.demo.domain.aggregates.author",
                            kind = StrongIdKind.OWN_ID,
                        )
                    )
                ),
            )
        ).single()
        val template = javaClass.classLoader
            .getResourceAsStream("cap4k/addons/only-engine-validator/validator.kt.peb")!!
            .bufferedReader()
            .use { it.readText() }

        assertTrue(template.contains("val {{ parameter.name }}: {{ parameter.type }}"))
        assertTrue(template.contains("ConstraintValidator<{{ annotationName }}, {{ valueType | raw }}>"))
        assertTrue(template.contains("value: {{ valueType | raw }}?"))
        assertEquals("AuthorId", item.context["valueType"])
        assertEquals(
            listOf(mapOf("name" to "minimumLength", "type" to "Int", "defaultValue" to "3")),
            item.context["parameters"],
        )
    }

    @Test
    fun `configured built in extension loads validator template without an external jar`() {
        val runtime = loadPipelineExtensionRuntime(
            files = emptyList(),
            parent = javaClass.classLoader,
            config = ProjectConfig(
                pipelineExtensions = mapOf(
                    "keel" to PipelineExtensionConfig(
                        id = "keel",
                        contributions = mapOf(
                            OnlyEngineValidatorAddonProvider.ID to PipelineContributionConfig(
                                id = OnlyEngineValidatorAddonProvider.ID,
                            ),
                        ),
                    ),
                ),
            ),
        )
        try {
            assertEquals(
                listOf(OnlyEngineValidatorAddonProvider.ID),
                runtime.artifactAddons.map { it.contribution.id },
            )
            val template = com.only4.keel.plugin.pipeline.renderer.pebble.PresetTemplateResolver(
                preset = "ddd-default",
                overrideDirs = emptyList(),
                addonTemplateClassLoaders = runtime.addonTemplateClassLoaders,
            ).resolve("addons/only-engine-validator/validator.kt.peb")
            assertTrue(template.contains("ConstraintValidator"))
        } finally {
            runtime.closeables.asReversed().forEach { it.close() }
        }
    }

    private fun input(content: String): Any = ObjectMapper().readValue(content, Any::class.java)

    private fun validInput(valueType: String = "String"): String =
        """
        [
          {
            "package": "author",
            "name": "ValidAuthor",
            "message": "author is invalid",
            "targets": ["FIELD"],
            "valueType": "$valueType"
          }
        ]
        """.trimIndent()

    private fun context(
        content: Any,
        modules: Map<String, String> = mapOf("application" to "demo-application"),
        model: CanonicalModel = CanonicalModel(),
        typeRegistry: Map<String, TypeRegistryEntry> = emptyMap(),
    ): ArtifactAddonContext =
        ArtifactAddonContext(
            config = ProjectConfig(
                basePackage = "com.acme.demo",
                layout = ProjectLayout.MULTI_MODULE,
                modules = modules,
                typeRegistry = TypeRegistryConfig(entries = typeRegistry),
                generators = emptyMap(),
                templates = TemplateConfig("ddd-default", emptyList(), ConflictPolicy.OVERWRITE),
                artifactLayout = ArtifactLayoutConfig(),
            ),
            model = model,
            modelInputs = listOf(ArtifactModelInput("test.model.yaml", "extensions.keel.only-engine-validator", content)),
        )
}
