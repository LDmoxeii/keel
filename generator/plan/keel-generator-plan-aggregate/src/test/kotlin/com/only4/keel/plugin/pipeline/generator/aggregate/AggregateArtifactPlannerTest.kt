package com.only4.keel.plugin.pipeline.generator.aggregate

import com.only4.keel.plugin.pipeline.api.AggregateFetchType
import com.only4.keel.plugin.pipeline.api.AggregateCreationGraphModel
import com.only4.keel.plugin.pipeline.api.AggregateColumnJpaModel
import com.only4.keel.plugin.pipeline.api.AggregateEntityJpaModel
import com.only4.keel.plugin.pipeline.api.AggregateCascadeType
import com.only4.keel.plugin.pipeline.api.AggregateIdPolicyControl
import com.only4.keel.plugin.pipeline.api.AggregateIdPolicyKind
import com.only4.keel.plugin.pipeline.api.AggregateRelationModel
import com.only4.keel.plugin.pipeline.api.AggregateRelationType
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutConfig
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.CanonicalTypeIdentity
import com.only4.keel.plugin.pipeline.api.CanonicalTypeKind
import com.only4.keel.plugin.pipeline.api.DbColumnSnapshot
import com.only4.keel.plugin.pipeline.api.DbSchemaSnapshot
import com.only4.keel.plugin.pipeline.api.DbTableSnapshot
import com.only4.keel.plugin.pipeline.api.DatabaseConfig
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.EntityModel
import com.only4.keel.plugin.pipeline.api.EnumItemModel
import com.only4.keel.plugin.pipeline.api.EnumPropertyModel
import com.only4.keel.plugin.pipeline.api.FieldModel
import com.only4.keel.plugin.pipeline.api.GeneratorConfig
import com.only4.keel.plugin.pipeline.api.OwnedRelationCardinality
import com.only4.keel.plugin.pipeline.api.OwnedRelationPersistenceShape
import com.only4.keel.plugin.pipeline.api.PackageLayout
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.ProjectLayout
import com.only4.keel.plugin.pipeline.api.RepositoryModel
import com.only4.keel.plugin.pipeline.api.SchemaModel
import com.only4.keel.plugin.pipeline.api.SemanticBuiltinType
import com.only4.keel.plugin.pipeline.api.SemanticBuiltinTypeRef
import com.only4.keel.plugin.pipeline.api.SemanticEnumValue
import com.only4.keel.plugin.pipeline.api.SemanticNamedTypeRef
import com.only4.keel.plugin.pipeline.api.SemanticTypeRef
import com.only4.keel.plugin.pipeline.api.SemanticValueDefinition
import com.only4.keel.plugin.pipeline.api.SemanticValueField
import com.only4.keel.plugin.pipeline.api.SemanticValueRole
import com.only4.keel.plugin.pipeline.api.SharedEnumDefinition
import com.only4.keel.plugin.pipeline.api.StrongIdKind
import com.only4.keel.plugin.pipeline.api.StrongIdModel
import com.only4.keel.plugin.pipeline.api.TemplateConfig
import com.only4.keel.plugin.pipeline.api.UniqueConstraintModel
import com.only4.keel.plugin.pipeline.api.ValueObjectModel
import com.only4.keel.plugin.pipeline.core.DefaultCanonicalAssembler
import java.math.BigDecimal
import java.math.BigInteger
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.sql.Types

class AggregateArtifactPlannerTest {

    @Test
    fun `model aggregate references use target aggregate id consistently`() {
        val config = aggregateConfig()
        val model = DefaultCanonicalAssembler().assemble(
            config = config,
            snapshots = listOf(
                DbSchemaSnapshot(
                    tables = listOf(
                        DbTableSnapshot(
                            tableName = "author",
                            comment = "author",
                            columns = listOf(
                                DbColumnSnapshot(
                                    name = "id",
                                    dbType = "VARCHAR",
                                    kotlinType = "String",
                                    nullable = false,
                                    isPrimaryKey = true,
                                    allocation = "uuid7",
                                    jdbcType = Types.VARCHAR,
                                    columnSize = 36,
                                )
                            ),
                            primaryKey = listOf("id"),
                            uniqueConstraints = emptyList(),
                            aggregateRoot = true,
                        ),
                        DbTableSnapshot(
                            tableName = "article",
                            comment = "article",
                            columns = listOf(
                                DbColumnSnapshot(
                                    name = "id",
                                    dbType = "VARCHAR",
                                    kotlinType = "String",
                                    nullable = false,
                                    isPrimaryKey = true,
                                    allocation = "uuid7",
                                    jdbcType = Types.VARCHAR,
                                    columnSize = 36,
                                ),
                                DbColumnSnapshot(
                                    name = "author_id",
                                    dbType = "VARCHAR",
                                    kotlinType = "String",
                                    nullable = false,
                                    references = "Author",
                                    jdbcType = Types.VARCHAR,
                                    columnSize = 36,
                                ),
                            ),
                            primaryKey = listOf("id"),
                            uniqueConstraints = emptyList(),
                            aggregateRoot = true,
                        ),
                        DbTableSnapshot(
                            tableName = "review",
                            comment = "review",
                            columns = listOf(
                                DbColumnSnapshot(
                                    name = "id",
                                    dbType = "VARCHAR",
                                    kotlinType = "String",
                                    nullable = false,
                                    isPrimaryKey = true,
                                    allocation = "uuid7",
                                    jdbcType = Types.VARCHAR,
                                    columnSize = 36,
                                ),
                                DbColumnSnapshot(
                                    name = "reviewer_id",
                                    dbType = "VARCHAR",
                                    kotlinType = "String",
                                    nullable = false,
                                    references = "Author",
                                    jdbcType = Types.VARCHAR,
                                    columnSize = 36,
                                ),
                            ),
                            primaryKey = listOf("id"),
                            uniqueConstraints = emptyList(),
                            aggregateRoot = true,
                        ),
                    )
                )
            ),
        ).model

        val items = planAggregate(config, model)
        val articleEntity = items.first {
            it.templateId == "aggregate/entity.kt.peb" &&
                it.context["typeName"] == "Article"
        }.context
        @Suppress("UNCHECKED_CAST")
        val entityFields = articleEntity["scalarFields"] as List<Map<String, Any?>>
        val reviewEntity = items.first {
            it.templateId == "aggregate/entity.kt.peb" &&
                it.context["typeName"] == "Review"
        }.context
        @Suppress("UNCHECKED_CAST")
        val reviewEntityFields = reviewEntity["scalarFields"] as List<Map<String, Any?>>
        val articleFactory = items.first {
            it.templateId == "aggregate/factory.kt.peb" &&
                it.context["entityName"] == "Article"
        }.context
        @Suppress("UNCHECKED_CAST")
        val factoryFields = articleFactory["payloadFields"] as List<Map<String, Any?>>
        val reviewFactory = items.first {
            it.templateId == "aggregate/factory.kt.peb" &&
                it.context["entityName"] == "Review"
        }.context
        @Suppress("UNCHECKED_CAST")
        val reviewFactoryFields = reviewFactory["payloadFields"] as List<Map<String, Any?>>

        assertAll(
            {
                assertEquals(
                    "com.acme.demo.domain.aggregates.author.AuthorId",
                    entityFields.single { it["name"] == "authorId" }["typeRef"],
                )
            },
            {
                assertEquals(
                    "com.acme.demo.domain.aggregates.author.AuthorId",
                    reviewEntityFields.single { it["name"] == "reviewerId" }["typeRef"],
                )
            },
            {
                assertEquals(
                    listOf("com.acme.demo.domain.aggregates.author.AuthorId"),
                    factoryFields.single { it["name"] == "authorId" }["typeImports"],
                )
            },
            {
                assertEquals(
                    listOf("com.acme.demo.domain.aggregates.author.AuthorId"),
                    reviewFactoryFields.single { it["name"] == "reviewerId" }["typeImports"],
                )
            },
        )
    }

    @Test
    fun `aggregate planner always includes factory when optional artifacts are disabled`() {
        val entity = EntityModel(
            name = "UserMessage",
            packageName = "com.acme.demo.domain.aggregates.user_message",
            tableName = "user_message",
            comment = "user message",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("tenantId", "Long", columnName = "tenant_id"),
                FieldModel("slug", "String", columnName = "slug"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
            uniqueConstraints = listOf(uniqueConstraint("uk_v_tenant_slug", "tenant_id", "slug")),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                schemas = listOf(
                    SchemaModel(
                        name = "SUserMessage",
                        packageName = "com.acme.demo.domain._share.meta.user_message",
                        entityName = "UserMessage",
                        comment = "user message",
                        fields = entity.fields,
                    )
                ),
                repositories = listOf(
                    RepositoryModel(
                        name = "UserMessageRepository",
                        packageName = "com.acme.demo.adapter.domain.repositories",
                        entityName = "UserMessage",
                        idType = "Long",
                    )
                ),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        assertTrue(plan.any { it.templateId == "aggregate/entity.kt.peb" })
        assertTrue(plan.any { it.templateId == "aggregate/schema.kt.peb" })
        assertTrue(plan.any { it.templateId == "aggregate/repository.kt.peb" })
        assertTrue(plan.any { it.templateId == "aggregate/factory.kt.peb" })
    }

    @Test
    fun `aggregate planner classifies pure derived families as generated source`() {
        val enumItems = listOf(
            EnumItemModel(value = 1, name = "PUBLIC", description = "public"),
            EnumItemModel(value = 2, name = "PRIVATE", description = "private"),
        )
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video \"post\" \\source ${'$'}status",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("slug", "String", columnName = "slug"),
                FieldModel("visibility", "Int", typeBinding = "VideoPostVisibility", enumItems = enumItems, columnName = "visibility"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                schemas = listOf(
                    SchemaModel(
                        name = "SVideoPost",
                        packageName = "com.acme.demo.domain._share.meta.video_post",
                        entityName = "VideoPost",
                        comment = "video \"post\" \\source ${'$'}status",
                        fields = entity.fields,
                    )
                ),
                repositories = listOf(
                    RepositoryModel(
                        name = "VideoPostRepository",
                        packageName = "com.acme.demo.adapter.domain.repositories",
                        entityName = "VideoPost",
                        idType = "Long",
                    )
                ),
                sharedEnums = listOf(
                    SharedEnumDefinition(
                        typeName = "SharedStatus",
                        packageName = "shared",
                        items = enumItems,
                    )
                ),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val shared = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        assertEquals(ArtifactOutputKind.CHECKED_IN_SOURCE, shared.outputKind)
        assertEquals("SHARED", shared.ownership.name)
        assertTrue(shared.outputPath.contains("/src/main/kotlin/"))
        val generatedItems = listOf(
            plan.single { it.templateId == "aggregate/schema.kt.peb" },
            plan.single { it.templateId == "aggregate/repository.kt.peb" },
            plan.single { it.templateId == "aggregate/enum.kt.peb" && it.context["typeName"] == "VideoPostVisibility" },
        )

        generatedItems.forEach { item ->
            assertEquals(ArtifactOutputKind.GENERATED_SOURCE, item.outputKind, item.templateId)
            assertEquals(ConflictPolicy.OVERWRITE, item.conflictPolicy, item.templateId)
            assertTrue(item.outputPath.contains("/build/generated/keel/main/kotlin/"), item.outputPath)
            assertTrue(item.resolvedOutputRoot.endsWith("build/generated/keel/main/kotlin"), item.resolvedOutputRoot)
        }
        assertEquals(ArtifactOutputKind.CHECKED_IN_SOURCE, plan.single { it.templateId == "aggregate/factory.kt.peb" }.outputKind)
        assertAggregateElement(
            plan.single { it.templateId == "aggregate/entity.kt.peb" },
            aggregate = "VideoPost",
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            description = "video \"post\" \\source ${'$'}status",
            type = "entity",
            root = true,
        )
        assertAggregateElement(
            plan.single { it.templateId == "aggregate/schema.kt.peb" },
            aggregate = "VideoPost",
            name = "SVideoPost",
            packageName = "com.acme.demo.domain._share.meta.video_post",
            description = "video \"post\" \\source ${'$'}status",
            type = "schema",
            root = false,
        )
        assertAggregateElement(
            plan.single { it.templateId == "aggregate/repository.kt.peb" },
            aggregate = "VideoPost",
            name = "VideoPostRepository",
            packageName = "com.acme.demo.adapter.domain.repositories",
            description = "",
            type = "repository",
            root = false,
        )
        assertAggregateElement(
            plan.single { it.templateId == "aggregate/factory.kt.peb" },
            aggregate = "VideoPost",
            name = "VideoPostFactory",
            packageName = "com.acme.demo.domain.aggregates.video_post.factory",
            description = "video \"post\" \\source ${'$'}status",
            type = "factory",
            root = false,
        )
        assertFalse(
            plan.single { it.templateId == "aggregate/enum.kt.peb" && it.context["typeName"] == "VideoPostVisibility" }
                .context.containsKey("aggregateElement")
        )
    }

    @Test
    fun `aggregate planner does not emit legacy generated own id accessors or catalog`() {
        val packageName = "com.acme.demo.domain.aggregates.orders"
        val entities = listOf(
            EntityModel(
                name = "Line",
                packageName = packageName,
                tableName = "line",
                comment = "",
                fields = listOf(FieldModel("lineId", "LineId", columnName = "line_id")),
                idField = FieldModel("lineId", "LineId", columnName = "line_id"),
            ),
            EntityModel(
                name = "Order",
                packageName = packageName,
                tableName = "orders",
                comment = "",
                fields = listOf(FieldModel("orderId", "OrderId", columnName = "order_id")),
                idField = FieldModel("orderId", "OrderId", columnName = "order_id"),
            ),
            EntityModel(
                name = "Payment",
                packageName = packageName,
                tableName = "payment",
                comment = "",
                fields = listOf(FieldModel("paymentId", "PaymentId", columnName = "payment_id")),
                idField = FieldModel("paymentId", "PaymentId", columnName = "payment_id"),
            ),
            EntityModel(
                name = "Shipment",
                packageName = packageName,
                tableName = "shipment",
                comment = "",
                fields = listOf(FieldModel("shipmentId", "ShipmentId", columnName = "shipment_id")),
                idField = FieldModel("shipmentId", "ShipmentId", columnName = "shipment_id"),
            ),
            EntityModel(
                name = "DatabaseIdentity",
                packageName = packageName,
                tableName = "database_identity",
                comment = "",
                fields = listOf(FieldModel("id", "Long", columnName = "id")),
                idField = FieldModel("id", "Long", columnName = "id"),
            ),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = entities,
                aggregateEntityJpa = entities.map(::defaultAggregateEntityJpa),
                strongIds = listOf(
                    generatedOwnId("LineId", packageName, "UUID", "Line", "uuid7"),
                    generatedOwnId("OrderId", packageName, "String", "Order", "uuid7"),
                    generatedOwnId("PaymentId", packageName, "String", "Payment", "uuid7"),
                    generatedOwnId("ShipmentId", packageName, "UUID", "Shipment", "uuid7"),
                    StrongIdModel(
                        typeName = "OrderReferenceId",
                        packageName = packageName,
                        kind = StrongIdKind.AGGREGATE_REFERENCE,
                    ),
                    StrongIdModel(
                        typeName = "ExternalReferenceId",
                        packageName = packageName,
                        kind = StrongIdKind.REFERENCE,
                    ),
                ),
            ),
        )

        val accessors = plan.filter { it.templateId == "aggregate/generated_own_id_accessor.kt.peb" }
        val catalogs = plan.filter { it.templateId == "aggregate/managed_field_catalog.kt.peb" }

        assertTrue(accessors.isEmpty())
        assertTrue(catalogs.isEmpty())
    }

    @Test
    fun `aggregate planner omits managed field catalog without resolved policies`() {
        val databaseIdentity = EntityModel(
            name = "DatabaseIdentity",
            packageName = "com.acme.demo.domain.aggregates.orders",
            tableName = "database_identity",
            comment = "",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(databaseIdentity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(databaseIdentity)),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "OrderReferenceId",
                        packageName = "com.acme.demo.domain.aggregates.orders",
                        kind = StrongIdKind.AGGREGATE_REFERENCE,
                    ),
                    StrongIdModel(
                        typeName = "ExternalReferenceId",
                        packageName = "com.acme.demo.domain.aggregates.orders",
                        kind = StrongIdKind.REFERENCE,
                    ),
                ),
            ),
        )

        assertTrue(plan.none { it.templateId == "aggregate/managed_field_catalog.kt.peb" })
    }

    @Test
    fun `aggregate planner fails generated own id planning when owner metadata is incomplete`() {
        val incompleteId = StrongIdModel(
            typeName = "IncompleteId",
            packageName = "com.acme.demo.domain.aggregates.orders",
            kind = StrongIdKind.OWN_ID,
            idStrategy = "uuid7",
            isEmbeddedId = true,
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            planAggregate(
                aggregateConfig(),
                CanonicalModel(strongIds = listOf(incompleteId)),
            )
        }

        assertTrue(error.message!!.contains("com.acme.demo.domain.aggregates.orders.IncompleteId"))
    }

    @Test
    fun `aggregate planner emits aggregate and reference strong id artifacts`() {
        val content = EntityModel(
            name = "Content",
            packageName = "com.acme.demo.domain.aggregates.content",
            tableName = "content",
            comment = "",
            fields = listOf(FieldModel("id", "ContentId", columnName = "id")),
            idField = FieldModel("id", "ContentId", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(content),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(content)),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "ContentId",
                        packageName = "com.acme.demo.domain.aggregates.content",
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = "Content",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.content",
                        ownerAggregateName = "Content",
                        ownerAggregatePackageName = "com.acme.demo.domain.aggregates.content",
                        idStrategy = "uuid7",
                        isEmbeddedId = true,
                    ),
                    StrongIdModel(
                        typeName = "AuthorId",
                        packageName = "com.acme.demo.domain.shared.ids",
                        kind = StrongIdKind.REFERENCE,
                    ),
                    StrongIdModel(
                        typeName = "ContentRefId",
                        packageName = "com.acme.demo.domain.aggregates.content",
                        kind = StrongIdKind.AGGREGATE_REFERENCE,
                        ownerAggregateName = "Content",
                        ownerAggregatePackageName = "com.acme.demo.domain.aggregates.content",
                    ),
                ),
            )
        )

        val strongIdItems = plan.filter { it.templateId == "aggregate/strong_id.kt.peb" }
        val itemsByType = strongIdItems.associateBy { it.context["typeName"] }

        assertEquals(3, strongIdItems.size)
        assertAll(
            {
                val contentId = itemsByType.getValue("ContentId")
                assertEquals("domain", contentId.moduleRole)
                assertEquals(
                    "demo-domain/build/generated/keel/main/kotlin/com/acme/demo/domain/aggregates/content/ContentId.kt",
                    contentId.outputPath,
                )
                assertEquals("com.acme.demo.domain.aggregates.content", contentId.context["packageName"])
                assertEquals(StrongIdKind.OWN_ID.name, contentId.context["kind"])
                assertEquals(ArtifactOutputKind.GENERATED_SOURCE, contentId.outputKind)
                assertEquals(ConflictPolicy.OVERWRITE, contentId.conflictPolicy)
                assertEquals("demo-domain/build/generated/keel/main/kotlin", contentId.resolvedOutputRoot)
                assertAggregateElement(
                    contentId,
                    aggregate = "Content",
                    name = "ContentId",
                    packageName = "com.acme.demo.domain.aggregates.content",
                    description = "",
                    type = "strong-id",
                    root = true,
                )
            },
            {
                val authorId = itemsByType.getValue("AuthorId")
                assertEquals("domain", authorId.moduleRole)
                assertEquals(
                    "demo-domain/build/generated/keel/main/kotlin/com/acme/demo/domain/shared/ids/AuthorId.kt",
                    authorId.outputPath,
                )
                assertEquals("com.acme.demo.domain.shared.ids", authorId.context["packageName"])
                assertEquals(StrongIdKind.REFERENCE.name, authorId.context["kind"])
                assertEquals(ArtifactOutputKind.GENERATED_SOURCE, authorId.outputKind)
                assertEquals(ConflictPolicy.OVERWRITE, authorId.conflictPolicy)
                assertEquals("demo-domain/build/generated/keel/main/kotlin", authorId.resolvedOutputRoot)
                assertAggregateElement(
                    authorId,
                    aggregate = "",
                    name = "AuthorId",
                    packageName = "com.acme.demo.domain.shared.ids",
                    description = "",
                    type = "strong-id",
                    root = false,
                )
            },
            {
                val contentRefId = itemsByType.getValue("ContentRefId")
                assertEquals("domain", contentRefId.moduleRole)
                assertEquals(
                    "demo-domain/build/generated/keel/main/kotlin/com/acme/demo/domain/aggregates/content/ContentRefId.kt",
                    contentRefId.outputPath,
                )
                assertEquals("com.acme.demo.domain.aggregates.content", contentRefId.context["packageName"])
                assertEquals(StrongIdKind.AGGREGATE_REFERENCE.name, contentRefId.context["kind"])
                assertAggregateElement(
                    contentRefId,
                    aggregate = "Content",
                    name = "ContentRefId",
                    packageName = "com.acme.demo.domain.aggregates.content",
                    description = "",
                    type = "strong-id",
                    root = false,
                )
            },
        )
    }

    @Test
    fun `strong id planner projects all resolved backing contexts without allocation flag`() {
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "UuidTextId",
                        packageName = "com.acme.demo.domain.aggregates.example",
                        valueType = "String",
                        kind = StrongIdKind.OWN_ID,
                        idStrategy = "uuid7",
                    ),
                    StrongIdModel(
                        typeName = "UuidNativeId",
                        packageName = "com.acme.demo.domain.aggregates.example",
                        valueType = "UUID",
                        kind = StrongIdKind.OWN_ID,
                        idStrategy = "uuid7",
                    ),
                ),
            ),
        )

        val strongIds = plan
            .filter { it.templateId == "aggregate/strong_id.kt.peb" }
            .associateBy { it.context.getValue("typeName") }
        val uuidText = strongIds.getValue("UuidTextId")
        val uuidNative = strongIds.getValue("UuidNativeId")
        val allocationContextKey = "can" + "GenerateNew"

        assertEquals("String", uuidText.context["valueType"])
        assertEquals("UUID7", uuidText.context["validationKind"])
        assertEquals(true, uuidText.context["stringBacked"])

        assertEquals("UUID", uuidNative.context["valueType"])
        assertEquals(true, uuidNative.context["uuidBacked"])

        assertTrue(strongIds.values.all { allocationContextKey !in it.context })
    }

    @Test
    fun `strong id planner rejects retired snowflake strategy without substitution`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            StrongIdArtifactPlanner().plan(
                aggregateConfig(),
                CanonicalModel(
                    strongIds = listOf(
                        StrongIdModel(
                            typeName = "RetiredId",
                            packageName = "com.acme.demo.domain.aggregates.example",
                            valueType = "Long",
                            kind = StrongIdKind.OWN_ID,
                            idStrategy = "snowflake",
                        ),
                    ),
                ),
            )
        }

        assertTrue(error.message!!.contains("rejected value 'snowflake'"), error.message)
        assertTrue(error.message!!.contains("supported application-side strategy: uuid7"), error.message)
    }

    @Test
    fun `entity planner projects authoritative strong id override lengths by backing`() {
        val entity = EntityModel(
            name = "StrongIdMatrix",
            packageName = "com.acme.demo.domain.aggregates.strong_id_matrix",
            tableName = "strong_id_matrix",
            comment = "",
            fields = listOf(
                FieldModel("uuidText", "UuidTextId", nullable = false, columnName = "uuid_text"),
                FieldModel("uuidNative", "UuidNativeId", nullable = false, columnName = "uuid_native"),
            ),
            idField = FieldModel("uuidText", "UuidTextId", nullable = false, columnName = "uuid_text"),
        )
        val entityContext = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = entity.name,
                        entityPackageName = entity.packageName,
                        entityEnabled = true,
                        tableName = entity.tableName,
                        columns = listOf(
                            AggregateColumnJpaModel("uuidText", "uuid_text", isId = true, columnLength = 40),
                            AggregateColumnJpaModel("uuidNative", "uuid_native", isId = false, columnLength = 36),
                        ),
                    )
                ),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "UuidTextId",
                        packageName = entity.packageName,
                        valueType = "String",
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = entity.name,
                        ownerEntityPackageName = entity.packageName,
                        ownerAggregateName = entity.name,
                        ownerAggregatePackageName = entity.packageName,
                        idStrategy = "uuid7",
                        isEmbeddedId = true,
                    ),
                    StrongIdModel(
                        typeName = "UuidNativeId",
                        packageName = entity.packageName,
                        valueType = "UUID",
                        kind = StrongIdKind.REFERENCE,
                        idStrategy = "uuid7",
                    ),
                ),
            ),
        ).single { it.templateId == "aggregate/entity.kt.peb" }.context
        @Suppress("UNCHECKED_CAST")
        val fields = (entityContext["scalarFields"] as List<Map<String, Any?>>)
            .associateBy { it.getValue("fieldName") }

        assertEquals(40, fields.getValue("uuidText")["attributeOverrideLength"])
        assertNull(fields.getValue("uuidNative")["attributeOverrideLength"])
    }

    @Test
    fun `strong id planner rejects invalid strategy backing pairs`() {
        listOf(
            StrongIdModel(
                typeName = "UuidLongId",
                packageName = "com.acme.demo.domain.aggregates.example",
                valueType = "Long",
                kind = StrongIdKind.OWN_ID,
                idStrategy = "uuid7",
            ),
        ).forEach { strongId ->
            val error = assertThrows(IllegalArgumentException::class.java) {
                StrongIdArtifactPlanner().plan(
                    aggregateConfig(),
                    CanonicalModel(strongIds = listOf(strongId)),
                )
            }

            assertTrue(error.message!!.contains("unsupported Strong ID backing"))
        }
    }

    @Test
    fun `aggregate planner emits own strong id artifacts for roots and owned children`() {
        val order = EntityModel(
            name = "Order",
            packageName = "com.demo.domain.order",
            tableName = "orders",
            comment = "",
            aggregateRoot = true,
            fields = listOf(FieldModel("id", "OrderId", nullable = false, columnName = "id")),
            idField = FieldModel("id", "OrderId", nullable = false, columnName = "id"),
        )
        val orderLine = EntityModel(
            name = "OrderLine",
            packageName = "com.demo.domain.order",
            tableName = "order_line",
            comment = "",
            aggregateRoot = false,
            parentEntityName = "Order",
            fields = listOf(
                FieldModel("id", "OrderLineId", nullable = false, columnName = "id"),
            ),
            idField = FieldModel("id", "OrderLineId", nullable = false, columnName = "id"),
        )

        val artifacts = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(order, orderLine),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(order),
                    defaultAggregateEntityJpa(orderLine),
                ),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "OrderId",
                        packageName = "com.demo.domain.order",
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = "Order",
                        ownerEntityPackageName = "com.demo.domain.order",
                        ownerAggregateName = "Order",
                        ownerAggregatePackageName = "com.demo.domain.order",
                        idStrategy = "uuid7",
                        isEmbeddedId = true,
                    ),
                    StrongIdModel(
                        typeName = "OrderLineId",
                        packageName = "com.demo.domain.order",
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = "OrderLine",
                        ownerEntityPackageName = "com.demo.domain.order",
                        ownerAggregateName = "Order",
                        ownerAggregatePackageName = "com.demo.domain.order",
                        idStrategy = "uuid7",
                        valueType = "String",
                        isEmbeddedId = true,
                    ),
                ),
            )
        )

        val strongIds = artifacts
            .filter { it.templateId == "aggregate/strong_id.kt.peb" }
            .associateBy { it.context["typeName"] }
        val rootId = strongIds.getValue("OrderId")
        val childId = strongIds.getValue("OrderLineId")
        val rootEntity = artifacts.single {
            it.templateId == "aggregate/entity.kt.peb" && it.context["typeName"] == "Order"
        }.context
        val childEntity = artifacts.single {
            it.templateId == "aggregate/entity.kt.peb" && it.context["typeName"] == "OrderLine"
        }.context
        @Suppress("UNCHECKED_CAST")
        val rootScalarFields = rootEntity["scalarFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val rootConstructorFields = rootEntity["constructorFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val scalarFields = childEntity["scalarFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val constructorFields = childEntity["constructorFields"] as List<Map<String, Any?>>
        val childIdField = scalarFields.single { it["name"] == "id" }
        val factoryContext = artifacts.single { it.templateId == "aggregate/factory.kt.peb" }.context
        @Suppress("UNCHECKED_CAST")
        val payloadFields = factoryContext["payloadFields"] as List<Map<String, Any?>>
        val allocationContextKeys = listOf(
            "ownId" + "Initializer",
            "ownId" + "FieldName",
            "ownId" + "TypeRef",
        )

        assertAll(
            { assertEquals(StrongIdKind.OWN_ID.name, rootId.context["kind"]) },
            {
                assertAggregateElement(
                    rootId,
                    aggregate = "Order",
                    name = "OrderId",
                    packageName = "com.demo.domain.order",
                    description = "",
                    type = "strong-id",
                    root = true,
                )
            },
            { assertEquals(StrongIdKind.OWN_ID.name, childId.context["kind"]) },
            {
                assertAggregateElement(
                    childId,
                    aggregate = "Order",
                    name = "OrderLineId",
                    packageName = "com.demo.domain.order",
                    description = "",
                    type = "strong-id",
                    root = false,
                )
            },
            { assertEquals(true, childIdField["strongId"]) },
            { assertEquals(true, childIdField["embeddedId"]) },
            { assertEquals("OrderLineId", childIdField["type"]) },
            { assertFalse(rootConstructorFields.any { it["name"] == "id" }) },
            { assertEquals(true, rootScalarFields.single { it["name"] == "id" }["generatedOwnId"]) },
            { assertFalse(constructorFields.any { it["name"] == "id" }) },
            { assertEquals(true, childIdField["generatedOwnId"]) },
            { assertFalse(payloadFields.any { it["name"] == "id" }) },
            { assertTrue(allocationContextKeys.none(factoryContext::containsKey)) },
        )
    }

    @Test
    fun `aggregate planner renders strong id entity factory and repository context`() {
        val entity = EntityModel(
            name = "Content",
            packageName = "com.acme.demo.domain.aggregates.content",
            tableName = "content",
            comment = "content",
            fields = listOf(
                FieldModel("id", "ContentId", columnName = "id"),
                FieldModel("title", "String", columnName = "title"),
                FieldModel("authorId", "AuthorId", columnName = "author_id"),
                FieldModel("mediaProcessingTaskId", "MediaProcessingTaskId", nullable = true, columnName = "media_processing_task_id"),
            ),
            idField = FieldModel("id", "ContentId", columnName = "id"),
        )

        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                repositories = listOf(
                    RepositoryModel(
                        name = "ContentRepository",
                        packageName = "com.acme.demo.adapter.domain.repositories",
                        entityName = "Content",
                        idType = "String",
                    )
                ),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = entity.name,
                        entityPackageName = entity.packageName,
                        entityEnabled = true,
                        tableName = entity.tableName,
                        columns = entity.fields.map { field ->
                            AggregateColumnJpaModel(
                                fieldName = field.name,
                                columnName = field.columnName ?: field.name,
                                isId = field.name == entity.idField.name,
                            )
                        },
                    )
                ),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "ContentId",
                        packageName = "com.acme.demo.domain.aggregates.content",
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = "Content",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.content",
                        ownerAggregateName = "Content",
                        ownerAggregatePackageName = "com.acme.demo.domain.aggregates.content",
                        idStrategy = "uuid7",
                        isEmbeddedId = true,
                    ),
                    StrongIdModel(
                        typeName = "AuthorId",
                        packageName = "com.acme.demo.domain.shared.ids",
                        kind = StrongIdKind.REFERENCE,
                    ),
                    StrongIdModel(
                        typeName = "MediaProcessingTaskId",
                        packageName = "com.acme.demo.domain.aggregates.media_processing_task",
                        kind = StrongIdKind.AGGREGATE_REFERENCE,
                        ownerAggregateName = "MediaProcessingTask",
                        ownerAggregatePackageName = "com.acme.demo.domain.aggregates.media_processing_task",
                        idStrategy = "uuid7",
                    ),
                ),
            )
        )

        val entityContext = plan.single { it.outputPath.endsWith("/Content.kt") }.context
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityContext["scalarFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val constructorFields = entityContext["constructorFields"] as List<Map<String, Any?>>
        val idField = scalarFields.single { it["fieldName"] == "id" }
        val authorIdField = scalarFields.single { it["fieldName"] == "authorId" }
        val mediaProcessingTaskIdField = scalarFields.single { it["fieldName"] == "mediaProcessingTaskId" }

        val factoryContext = plan.single { it.templateId == "aggregate/factory.kt.peb" }.context
        @Suppress("UNCHECKED_CAST")
        val payloadFields = (factoryContext["payloadFields"] as? List<Map<String, Any?>>).orEmpty()
        @Suppress("UNCHECKED_CAST")
        val constructorPayloadFields =
            (factoryContext["rootConstructorFields"] as? List<Map<String, Any?>>).orEmpty()

        val repositoryContext = plan.single { it.templateId == "aggregate/repository.kt.peb" }.context
        val allocationContextKeys = listOf(
            "ownId" + "Initializer",
            "ownId" + "FieldName",
            "ownId" + "TypeRef",
        )

        assertAll(
            { assertEquals("ContentId", idField["type"]) },
            { assertEquals("ContentId", idField["fieldType"]) },
            { assertEquals("com.acme.demo.domain.aggregates.content.ContentId", idField["typeRef"]) },
            { assertEquals(null, idField["defaultValue"]) },
            { assertEquals(true, idField["strongId"]) },
            { assertEquals(true, idField["embeddedId"]) },
            { assertEquals(true, idField["generatedOwnId"]) },
            { assertFalse(constructorFields.any { it["name"] == "id" }) },
            { assertEquals(false, idField["attributeOverrideNullable"]) },
            { assertEquals(null, idField["attributeOverrideInsertable"]) },
            { assertEquals(false, idField["attributeOverrideUpdatable"]) },
            { assertEquals("AuthorId", authorIdField["type"]) },
            { assertEquals("com.acme.demo.domain.shared.ids.AuthorId", authorIdField["typeRef"]) },
            { assertEquals(true, authorIdField["strongId"]) },
            { assertEquals(false, authorIdField["embeddedId"]) },
            { assertEquals("author_id", authorIdField["columnName"]) },
            { assertEquals(false, authorIdField["attributeOverrideNullable"]) },
            { assertEquals(null, authorIdField["attributeOverrideInsertable"]) },
            { assertEquals(true, authorIdField["attributeOverrideUpdatable"]) },
            { assertEquals(true, mediaProcessingTaskIdField["strongId"]) },
            { assertEquals(false, mediaProcessingTaskIdField["embeddedId"]) },
            { assertEquals("media_processing_task_id", mediaProcessingTaskIdField["columnName"]) },
            { assertEquals(true, mediaProcessingTaskIdField["attributeOverrideNullable"]) },
            { assertEquals(null, mediaProcessingTaskIdField["attributeOverrideInsertable"]) },
            { assertEquals(true, mediaProcessingTaskIdField["attributeOverrideUpdatable"]) },
            {
                assertEquals(
                    listOf(
                        "com.acme.demo.domain.aggregates.content.ContentId",
                        "com.acme.demo.domain.shared.ids.AuthorId",
                        "com.acme.demo.domain.aggregates.media_processing_task.MediaProcessingTaskId",
                    ),
                    entityContext["imports"],
                )
            },
            { assertFalse(payloadFields.any { it["name"] == "id" }) },
            { assertEquals(listOf("title", "authorId", "mediaProcessingTaskId"), payloadFields.map { it["name"] }) },
            { assertTrue(allocationContextKeys.none(factoryContext::containsKey)) },
            { assertEquals(listOf("title", "authorId", "mediaProcessingTaskId"), constructorPayloadFields.map { it["name"] }) },
            { assertEquals("ContentId", repositoryContext["idType"]) },
            {
                assertEquals(
                    "com.acme.demo.domain.aggregates.content.ContentId",
                    repositoryContext["idTypeFqn"],
                )
            },
        )
    }

    @Test
    fun `factory planner selects reference strong id when own and reference ids share a simple name`() {
        val entity = EntityModel(
            name = "Content",
            packageName = "com.acme.demo.domain.aggregates.content",
            tableName = "content",
            comment = "content",
            fields = listOf(
                FieldModel("id", "ContentId", columnName = "id"),
                FieldModel("authorId", "AuthorId", columnName = "author_id"),
            ),
            idField = FieldModel("id", "ContentId", columnName = "id"),
        )
        val author = EntityModel(
            name = "Author",
            packageName = "com.acme.demo.domain.aggregates.author",
            tableName = "author",
            comment = "author",
            fields = listOf(FieldModel("id", "AuthorId", columnName = "id")),
            idField = FieldModel("id", "AuthorId", columnName = "id"),
        )

        val planItems = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity, author),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(entity),
                    defaultAggregateEntityJpa(author),
                ),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "ContentId",
                        packageName = entity.packageName,
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = entity.name,
                        ownerEntityPackageName = entity.packageName,
                        ownerAggregateName = entity.name,
                        ownerAggregatePackageName = entity.packageName,
                        idStrategy = "uuid7",
                        isEmbeddedId = true,
                    ),
                    StrongIdModel(
                        typeName = "AuthorId",
                        packageName = "com.acme.demo.domain.aggregates.author",
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = author.name,
                        ownerEntityPackageName = author.packageName,
                        ownerAggregateName = author.name,
                        ownerAggregatePackageName = author.packageName,
                        idStrategy = "uuid7",
                        isEmbeddedId = true,
                    ),
                    StrongIdModel(
                        typeName = "AuthorId",
                        packageName = "com.acme.demo.domain.shared.ids",
                        kind = StrongIdKind.REFERENCE,
                    ),
                ),
            )
        )

        val factoryContext = planItems.single {
            it.templateId == "aggregate/factory.kt.peb" && it.context["entityName"] == entity.name
        }.context
        @Suppress("UNCHECKED_CAST")
        val payloadFields = (factoryContext["payloadFields"] as? List<Map<String, Any?>>).orEmpty()
        @Suppress("UNCHECKED_CAST")
        val constructorPayloadFields =
            (factoryContext["rootConstructorFields"] as? List<Map<String, Any?>>).orEmpty()

        assertAll(
            {
                assertEquals(
                    listOf("com.acme.demo.domain.shared.ids.AuthorId"),
                    payloadFields.single { it["name"] == "authorId" }["typeImports"],
                )
            },
            {
                assertEquals(
                    listOf("com.acme.demo.domain.shared.ids.AuthorId"),
                    constructorPayloadFields.single { it["name"] == "authorId" }["typeImports"],
                )
            },
        )
    }

    @Test
    fun `aggregate planner emits checked in behavior scaffold per aggregate root only`() {
        val root = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
            aggregateRoot = true,
        )
        val child = EntityModel(
            name = "VideoFile",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_file",
            comment = "video file",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
            aggregateRoot = false,
            parentEntityName = "VideoPost",
        )

        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(root, child),
                schemas = listOf(
                    SchemaModel(
                        name = "SVideoPost",
                        packageName = "com.acme.demo.domain._share.meta.video_post",
                        entityName = "VideoPost",
                        comment = "video post",
                        fields = root.fields,
                    ),
                    SchemaModel(
                        name = "SVideoFile",
                        packageName = "com.acme.demo.domain._share.meta.video_post",
                        entityName = "VideoFile",
                        comment = "video file",
                        fields = child.fields,
                    ),
                ),
                repositories = listOf(
                    RepositoryModel(
                        name = "VideoPostRepository",
                        packageName = "com.acme.demo.adapter.domain.repositories",
                        entityName = "VideoPost",
                        idType = "Long",
                    )
                ),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(root), defaultAggregateEntityJpa(child)),
            )
        )

        val behavior = plan.single { it.templateId == "aggregate/behavior.kt.peb" }

        assertEquals("demo-domain/src/main/kotlin/com/acme/demo/domain/aggregates/video_post/VideoPostBehavior.kt", behavior.outputPath)
        assertEquals("demo-domain/src/main/kotlin", behavior.resolvedOutputRoot)
        assertEquals(ArtifactOutputKind.CHECKED_IN_SOURCE, behavior.outputKind)
        assertEquals(ConflictPolicy.SKIP, behavior.conflictPolicy)
        assertEquals("com.acme.demo.domain.aggregates.video_post", behavior.context["packageName"])
        assertEquals("VideoPost", behavior.context["rootName"])
        assertFalse(plan.any { it.outputPath.endsWith("VideoFileBehavior.kt") })
    }


    @Test
    fun `aggregate planner routes custom canonical layout through artifact layout`() {
        val artifactLayout = ArtifactLayoutConfig(
            aggregate = PackageLayout("domain.model"),
            aggregateSchema = PackageLayout("domain.meta"),
            aggregateRepository = PackageLayout("adapter.persistence.repositories"),
        )
        val entity = EntityModel(
            name = "UserMessage",
            packageName = "com.acme.demo.domain.model.user_message",
            tableName = "user_message",
            comment = "user message",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("tenantId", "Long", columnName = "tenant_id"),
                FieldModel("slug", "String", columnName = "slug"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val schema = SchemaModel(
            name = "SUserMessage",
            packageName = "com.acme.demo.domain.meta.user_message",
            entityName = "UserMessage",
            comment = "user message",
            fields = entity.fields,
        )
        val repository = RepositoryModel(
            name = "UserMessageRepository",
            packageName = "com.acme.demo.adapter.persistence.repositories",
            entityName = "UserMessage",
            idType = "Long",
        )

        val plan = planAggregate(
            aggregateConfig(artifactLayout = artifactLayout),
            CanonicalModel(
                entities = listOf(entity),
                schemas = listOf(schema),
                repositories = listOf(repository),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        val factory = plan.single { it.templateId == "aggregate/factory.kt.peb" }
        val repositoryItem = plan.single { it.templateId == "aggregate/repository.kt.peb" }
        val schemaItem = plan.single { it.templateId == "aggregate/schema.kt.peb" }

        assertFalse(plan.any { it.templateId == "aggregate/schema_base.kt.peb" })
        assertEquals(
            "demo-domain/src/main/kotlin/com/acme/demo/domain/model/user_message/UserMessage.kt",
            entityItem.outputPath,
        )
        assertEquals(
            "demo-domain/src/main/kotlin/com/acme/demo/domain/model/user_message/factory/UserMessageFactory.kt",
            factory.outputPath,
        )
        assertEquals(
            "demo-adapter/build/generated/keel/main/kotlin/com/acme/demo/adapter/persistence/repositories/UserMessageRepository.kt",
            repositoryItem.outputPath,
        )
        assertEquals("com.only4.keel.ddd.domain.repo.schema", schemaItem.context["schemaRuntimePackage"])
        assertEquals(false, schemaItem.context.containsKey("schemaBasePackage"))
        assertEquals("com.acme.demo.domain.model.user_message", entityItem.context["packageName"])
        assertEquals("com.acme.demo.domain.model.user_message.factory", factory.context["packageName"])
        assertEquals("com.acme.demo.adapter.persistence.repositories", repositoryItem.context["packageName"])
    }

    @Test
    fun `aggregate planner uses framework schema runtime instead of project schema base artifact`() {
        val entity = EntityModel(
            name = "UserMessage",
            packageName = "com.acme.demo.domain.aggregates.user_message",
            tableName = "user_message",
            comment = "user message",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                schemas = listOf(
                    SchemaModel(
                        name = "SUserMessage",
                        packageName = "com.acme.demo.domain._share.meta.user_message",
                        entityName = "UserMessage",
                        comment = "user message",
                        fields = entity.fields,
                    )
                ),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val schema = plan.single { it.templateId == "aggregate/schema.kt.peb" }

        assertFalse(plan.any { it.templateId == "aggregate/schema_base.kt.peb" })
        assertEquals("com.only4.keel.ddd.domain.repo.schema", schema.context["schemaRuntimePackage"])
        assertEquals(false, schema.context.containsKey("schemaBasePackage"))
        assertEquals(
            "com.acme.demo.domain.aggregates.user_message.UserMessage",
            schema.context["entityTypeFqn"],
        )
        assertFalse(schema.context.containsKey("qEntityTypeFqn"))
        assertFalse(schema.context.containsKey("repositorySupportQuerydsl"))
    }

    @Test
    fun `schema planner omits wrapper specific render model keys`() {
        val entity = EntityModel(
            name = "UserMessage",
            packageName = "com.acme.demo.domain.aggregates.user_message",
            tableName = "user_message",
            comment = "user message",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                schemas = listOf(
                    SchemaModel(
                        name = "SUserMessage",
                        packageName = "com.acme.demo.domain._share.meta.user_message",
                        entityName = "UserMessage",
                        comment = "user message",
                        fields = entity.fields,
                    )
                ),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val schema = plan.single { it.templateId == "aggregate/schema.kt.peb" }

        assertFalse(schema.context.containsKey("wrapperEnabled"))
        assertFalse(schema.context.containsKey("aggregateTypeFqn"))
    }

    @Test
    fun `repository planner exposes JPA repository adapter render model`() {
        val entity = EntityModel(
            name = "UserMessage",
            packageName = "com.acme.demo.domain.aggregates.user_message",
            tableName = "user_message",
            comment = "user message",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = RepositoryArtifactPlanner().plan(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                repositories = listOf(
                    RepositoryModel(
                        name = "UserMessageRepository",
                        packageName = "com.acme.demo.adapter.domain.repositories",
                        entityName = "UserMessage",
                        idType = "Long",
                    )
                ),
            )
        )

        val repository = plan.single()

        assertEquals("UserMessageRepository", repository.context["typeName"])
        assertEquals("UserMessageJpaRepositoryAdapter", repository.context["carrierTypeName"])
        assertEquals("UserMessage", repository.context["entityName"])
        assertEquals(
            "com.acme.demo.domain.aggregates.user_message.UserMessage",
            repository.context["entityTypeFqn"],
        )
        assertEquals("Long", repository.context["idType"])
        assertFalse(repository.context.containsKey("supportQuerydsl"))
    }

    @Test
    fun `repository planner fails fast when repository entity is missing`() {
        val ex = assertThrows(IllegalStateException::class.java) {
            RepositoryArtifactPlanner().plan(
                aggregateConfig(),
                CanonicalModel(
                    repositories = listOf(
                        RepositoryModel(
                            name = "UserMessageRepository",
                            packageName = "com.acme.demo.adapter.domain.repositories",
                            entityName = "UserMessage",
                            idType = "Long",
                        )
                    ),
                )
            )
        }

        assertEquals(
            "repository UserMessageRepository requires exactly one entity named UserMessage, but found 0",
            ex.message,
        )
    }

    @Test
    fun `repository planner fails fast when repository entity is ambiguous`() {
        val ex = assertThrows(IllegalStateException::class.java) {
            RepositoryArtifactPlanner().plan(
                aggregateConfig(),
                CanonicalModel(
                    entities = listOf(
                        EntityModel(
                            name = "UserMessage",
                            packageName = "com.acme.demo.domain.aggregates.primary_user_message",
                            tableName = "primary_user_message",
                            comment = "primary user message",
                            fields = listOf(FieldModel("id", "Long")),
                            idField = FieldModel("id", "Long"),
                        ),
                        EntityModel(
                            name = "UserMessage",
                            packageName = "com.acme.demo.domain.aggregates.secondary_user_message",
                            tableName = "secondary_user_message",
                            comment = "secondary user message",
                            fields = listOf(FieldModel("id", "Long")),
                            idField = FieldModel("id", "Long"),
                        ),
                    ),
                    repositories = listOf(
                        RepositoryModel(
                            name = "UserMessageRepository",
                            packageName = "com.acme.demo.adapter.domain.repositories",
                            entityName = "UserMessage",
                            idType = "Long",
                        )
                    ),
                )
            )
        }

        assertEquals(
            "repository UserMessageRepository requires exactly one entity named UserMessage, but found 2",
            ex.message,
        )
    }

    @Test
    fun `entity planner surfaces bounded aggregate JPA metadata`() {
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(
                    EntityModel(
                        name = "VideoPost",
                        packageName = "com.acme.demo.domain.aggregates.video_post",
                        tableName = "video_post",
                        comment = "video post",
                        fields = listOf(
                            FieldModel("id", "Long"),
                            FieldModel("title", "String"),
                            FieldModel("status", "Status"),
                        ),
                        idField = FieldModel("id", "Long"),
                    )
                ),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = "VideoPost",
                        entityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        entityEnabled = false,
                        tableName = "video_post_override",
                        columns = listOf(
                            AggregateColumnJpaModel("id", "id", true, null),
                            AggregateColumnJpaModel("title", "title", false, null),
                            AggregateColumnJpaModel(
                                "status",
                                "status",
                                false,
                                "com.acme.demo.domain.shared.enums.Status",
                            ),
                        ),
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val entityJpa = entityItem.context["entityJpa"] as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityItem.context["scalarFields"] as List<Map<String, Any?>>

        assertEquals(false, entityJpa["entityEnabled"])
        assertEquals("video_post_override", entityJpa["tableName"])
        assertEquals(false, entityItem.context["hasConverterFields"])
        assertEquals(true, scalarFields.single { it["name"] == "id" }["isId"])
        assertEquals("id", scalarFields.single { it["name"] == "id" }["columnName"])
        assertEquals(
            "com.acme.demo.domain.shared.enums.Status",
            scalarFields.single { it["name"] == "status" }["converterTypeRef"]
        )
    }

    @Test
    fun `entity planner keeps nested value object converter refs usable for template imports`() {
        val entity = EntityModel(
            name = "Content",
            packageName = "com.acme.demo.domain.aggregates.content",
            tableName = "content",
            comment = "content",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("publishWindow", "String", typeBinding = "PublishWindow", columnName = "publish_window"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                valueObjects = listOf(
                    valueObject(
                        name = "PublishWindow",
                        packageName = "com.acme.demo.domain.aggregates.content.values",
                        aggregates = listOf("Content"),
                    )
                ),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = "Content",
                        entityPackageName = "com.acme.demo.domain.aggregates.content",
                        entityEnabled = true,
                        tableName = "content",
                        columns = listOf(
                            AggregateColumnJpaModel("id", "id", true, null),
                            AggregateColumnJpaModel(
                                fieldName = "publishWindow",
                                columnName = "publish_window",
                                isId = false,
                                converterTypeFqn = "com.acme.demo.domain.aggregates.content.values.PublishWindow",
                                converterClassFqn =
                                    "com.acme.demo.domain.aggregates.content.values.PublishWindowJsonAttributeConverter",
                            ),
                        ),
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityItem.context["scalarFields"] as List<Map<String, Any?>>
        val publishWindow = scalarFields.single { it["name"] == "publishWindow" }

        assertEquals(true, entityItem.context["hasConverterFields"])
        assertEquals("PublishWindow", publishWindow["renderedType"])
        assertEquals(
            listOf("com.acme.demo.domain.aggregates.content.values.PublishWindow"),
            publishWindow["typeImports"],
        )
        assertEquals("com.acme.demo.domain.aggregates.content.values.PublishWindow", publishWindow["converterTypeRef"])
        assertEquals(
            "com.acme.demo.domain.aggregates.content.values.PublishWindowJsonAttributeConverter",
            publishWindow["converterClassRef"],
        )
    }

    @Test
    fun `entity planner renders shared value object before local enum for matching type binding`() {
        val enumItems = listOf(EnumItemModel(0, "OPEN", "Open"))
        val entity = EntityModel(
            name = "Content",
            packageName = "com.acme.demo.domain.aggregates.content",
            tableName = "content",
            comment = "content",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("publishWindow", "String", typeBinding = "PublishWindow", columnName = "publish_window"),
                FieldModel("legacyState", "Int", typeBinding = "PublishWindow", enumItems = enumItems, columnName = "legacy_state"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                valueObjects = listOf(
                    valueObject(
                        name = "PublishWindow",
                        packageName = "com.acme.demo.domain.shared.values",
                    )
                ),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = "Content",
                        entityPackageName = "com.acme.demo.domain.aggregates.content",
                        entityEnabled = true,
                        tableName = "content",
                        columns = listOf(
                            AggregateColumnJpaModel("id", "id", true, null),
                            AggregateColumnJpaModel(
                                fieldName = "publishWindow",
                                columnName = "publish_window",
                                isId = false,
                                converterTypeFqn = "com.acme.demo.domain.shared.values.PublishWindow",
                                converterClassFqn =
                                    "com.acme.demo.domain.shared.values.PublishWindowJsonAttributeConverter",
                            ),
                            AggregateColumnJpaModel(
                                fieldName = "legacyState",
                                columnName = "legacy_state",
                                isId = false,
                                converterTypeFqn = "com.acme.demo.domain.shared.values.PublishWindow",
                                converterClassFqn =
                                    "com.acme.demo.domain.shared.values.PublishWindowJsonAttributeConverter",
                            ),
                        ),
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityItem.context["scalarFields"] as List<Map<String, Any?>>
        val publishWindow = scalarFields.single { it["name"] == "publishWindow" }
        val legacyState = scalarFields.single { it["name"] == "legacyState" }

        assertEquals("PublishWindow", publishWindow["renderedType"])
        assertEquals("PublishWindow", legacyState["renderedType"])
        assertEquals(
            listOf("com.acme.demo.domain.shared.values.PublishWindow"),
            publishWindow["typeImports"],
        )
        assertEquals(
            listOf("com.acme.demo.domain.shared.values.PublishWindow"),
            legacyState["typeImports"],
        )
        assertEquals("com.acme.demo.domain.shared.values.PublishWindow", legacyState["converterTypeRef"])
        assertEquals(
            "com.acme.demo.domain.shared.values.PublishWindowJsonAttributeConverter",
            legacyState["converterClassRef"],
        )
        assertFalse(
            plan.any {
                it.templateId == "aggregate/enum.kt.peb" &&
                    it.context["packageName"] == "com.acme.demo.domain.shared.values" &&
                    it.context["typeName"] == "PublishWindow"
            }
        )
    }

    @Test
    fun `entity planner renders aggregate local value object for child in root package`() {
        val root = EntityModel(
            name = "Content",
            packageName = "com.acme.demo.domain.aggregates.content",
            tableName = "content",
            comment = "content",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
            aggregateRoot = true,
        )
        val child = EntityModel(
            name = "ContentSchedule",
            packageName = "com.acme.demo.domain.aggregates.content",
            tableName = "content_schedule",
            comment = "content schedule",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("publishWindow", "String", typeBinding = "PublishWindow", columnName = "publish_window"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
            aggregateRoot = false,
            parentEntityName = "Content",
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(root, child),
                valueObjects = listOf(
                    valueObject(
                        name = "PublishWindow",
                        packageName = "com.acme.demo.domain.aggregates.content.values",
                        aggregates = listOf("Content"),
                    )
                ),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = "Content",
                        entityPackageName = "com.acme.demo.domain.aggregates.content",
                        entityEnabled = true,
                        tableName = "content",
                        columns = listOf(AggregateColumnJpaModel("id", "id", true, null)),
                    ),
                    AggregateEntityJpaModel(
                        entityName = "ContentSchedule",
                        entityPackageName = "com.acme.demo.domain.aggregates.content",
                        entityEnabled = true,
                        tableName = "content_schedule",
                        columns = listOf(
                            AggregateColumnJpaModel("id", "id", true, null),
                            AggregateColumnJpaModel(
                                fieldName = "publishWindow",
                                columnName = "publish_window",
                                isId = false,
                                converterTypeFqn = "com.acme.demo.domain.aggregates.content.values.PublishWindow",
                                converterClassFqn =
                                    "com.acme.demo.domain.aggregates.content.values.PublishWindowJsonAttributeConverter",
                            ),
                        ),
                    ),
                )
            )
        )

        val entityItem = plan.single {
            it.templateId == "aggregate/entity.kt.peb" &&
                it.context["typeName"] == "ContentSchedule"
        }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityItem.context["scalarFields"] as List<Map<String, Any?>>
        val publishWindow = scalarFields.single { it["name"] == "publishWindow" }

        assertEquals("PublishWindow", publishWindow["renderedType"])
        assertEquals(
            listOf("com.acme.demo.domain.aggregates.content.values.PublishWindow"),
            publishWindow["typeImports"],
        )
        assertEquals("com.acme.demo.domain.aggregates.content.values.PublishWindow", publishWindow["converterTypeRef"])
        assertEquals(
            "com.acme.demo.domain.aggregates.content.values.PublishWindowJsonAttributeConverter",
            publishWindow["converterClassRef"],
        )
    }

    @Test
    fun `entity planner keeps ordinary scalar fields without inheritance metadata`() {
        val entity = EntityModel(
            name = "Content",
            packageName = "com.acme.demo.domain.content",
            tableName = "content",
            comment = "",
            fields = listOf(
                FieldModel("id", "ContentId", columnName = "id"),
                FieldModel("title", "String", columnName = "title"),
                FieldModel("createdAt", "java.time.Instant", columnName = "created_at"),
            ),
            idField = FieldModel("id", "ContentId", columnName = "id"),
        )
        val model = CanonicalModel(
            entities = listOf(entity),
            aggregateEntityJpa = listOf(
                AggregateEntityJpaModel(
                    entityName = "Content",
                    entityPackageName = "com.acme.demo.domain.content",
                    entityEnabled = true,
                    tableName = "content",
                    columns = listOf(
                        AggregateColumnJpaModel("id", "id", isId = true),
                        AggregateColumnJpaModel("title", "title", isId = false),
                        AggregateColumnJpaModel("createdAt", "created_at", isId = false),
                    ),
                )
            ),
        )

        val item = EntityArtifactPlanner().plan(aggregateConfig(), model).single()
        @Suppress("UNCHECKED_CAST")
        val scalarFields = item.context["scalarFields"] as List<Map<String, Any?>>

        assertEquals(listOf("id", "title", "createdAt"), scalarFields.map { it["name"] })
    }

    @Test
    fun `entity planner fails fast when scalar aggregate JPA metadata is missing`() {
        val ex = assertThrows(IllegalArgumentException::class.java) {
            planAggregate(
                aggregateConfig(),
                CanonicalModel(
                    entities = listOf(
                        EntityModel(
                            name = "VideoPost",
                            packageName = "com.acme.demo.domain.aggregates.video_post",
                            tableName = "video_post",
                            comment = "video post",
                            fields = listOf(
                                FieldModel("id", "Long"),
                                FieldModel("title", "String"),
                            ),
                            idField = FieldModel("id", "Long"),
                        )
                    ),
                    aggregateEntityJpa = listOf(
                        AggregateEntityJpaModel(
                            entityName = "VideoPost",
                            entityPackageName = "com.acme.demo.domain.aggregates.video_post",
                            entityEnabled = true,
                            tableName = "video_post",
                            columns = listOf(
                                AggregateColumnJpaModel("id", "id", true, null),
                            ),
                        )
                    )
                )
            )
        }

        assertEquals(
            "missing aggregate JPA metadata for com.acme.demo.domain.aggregates.video_post.VideoPost.title",
            ex.message,
        )
    }

    @Test
    fun `entity planner omits application side uuid7 render keys on id field`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "VideoPostId"),
                FieldModel("title", "String"),
            ),
            idField = FieldModel("id", "VideoPostId"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                strongIds = listOf(generatedOwnId("VideoPostId", entity.packageName, "UUID", entity.name, "uuid7")),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(entity)
                ),
                aggregateIdPolicyControls = listOf(
                    AggregateIdPolicyControl(
                        entityName = "VideoPost",
                        entityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        tableName = "video_post",
                        idFieldName = "id",
                        idFieldType = "VideoPostId",
                        strategy = "uuid7",
                        kind = AggregateIdPolicyKind.APPLICATION_SIDE,
                    )
                ),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["scalarFields"] as List<Map<String, Any?>>
        val idField = scalarFields.single { it["fieldName"] == "id" }

        assertEquals(null, idField["defaultValue"])
        assertEquals(null, idField["updatable"])
        assertEquals(null, idField["generatedValueStrategy"])
        assertFalse(idField.containsKey("generatedValue" + "Generator"))
        assertFalse(idField.containsKey("genericGenerator" + "Name"))
        assertFalse(idField.containsKey("genericGenerator" + "Strategy"))
        assertEquals(false, entityArtifact.context["hasGeneratedValueFields"])
        assertTrue(idField["generatedOwnId"] == true)
        val identity = plan.single { it.templateId == "aggregate/entity_identity.kt.peb" }
        assertTrue(identity.context.getValue("bindings").toString().contains("VideoPostId.of("))
    }

    @Test
    fun `entity planner omits sentinel default for qualified UUID type`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "java.util.UUID"),
                FieldModel("title", "String"),
            ),
            idField = FieldModel("id", "java.util.UUID"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(entity)
                ),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["fields"] as List<Map<String, Any?>>
        val idField = scalarFields.single { it["fieldName"] == "id" }

        assertEquals("java.util.UUID", idField["fieldType"])
        assertEquals(null, idField["defaultValue"])
        assertEquals(emptyList<String>(), entityArtifact.context["imports"])
    }

    @Test
    fun `entity planner exposes database identity render keys on id field`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("title", "String"),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(entity)
                ),
                aggregateIdPolicyControls = listOf(
                    AggregateIdPolicyControl(
                        entityName = "VideoPost",
                        entityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        tableName = "video_post",
                        idFieldName = "id",
                        idFieldType = "Long",
                        strategy = "database-identity",
                        kind = AggregateIdPolicyKind.DATABASE_SIDE,
                    )
                ),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["fields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val constructorFields = entityArtifact.context["constructorFields"] as List<Map<String, Any?>>
        val idField = scalarFields.single { it["fieldName"] == "id" }

        assertEquals("IDENTITY", idField["generatedValueStrategy"])
        assertEquals(false, idField["generatedOwnId"])
        assertEquals(listOf("title"), constructorFields.map { it["name"] })
        assertEquals(true, idField["propertyNullable"])
        assertEquals("null", idField["propertyInitializer"])
        assertEquals(true, entityArtifact.context["hasGeneratedValueFields"])
    }

    @Test
    fun `entity planner excludes relation backed join columns from scalar JPA fields while preserving fields alias`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("title", "String"),
                FieldModel("author_id", "Long", nullable = true),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(entity)
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "author",
                        targetEntityName = "UserProfile",
                        targetEntityPackageName = "com.acme.demo.domain.identity.user",
                        relationType = AggregateRelationType.MANY_TO_ONE,
                        joinColumn = "author_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityItem.context["scalarFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val fields = entityItem.context["fields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val imports = entityItem.context["imports"] as List<String>
        @Suppress("UNCHECKED_CAST")
        val jpaImports = entityItem.context["jpaImports"] as List<String>

        assertEquals(listOf("id", "title"), scalarFields.map { it["name"] })
        assertEquals(listOf("id", "title"), fields.map { it["name"] })
        assertEquals(listOf("author"), relationFields.map { it["name"] })
        assertEquals("MANY_TO_ONE", relationFields.single()["relationType"])
        assertEquals("author_id", relationFields.single()["joinColumn"])
        assertEquals("UserProfile", relationFields.single()["targetType"])
        assertEquals("com.acme.demo.domain.identity.user", relationFields.single()["targetPackageName"])
        assertEquals(false, relationFields.single()["nullable"])
        assertEquals(listOf("com.acme.demo.domain.identity.user.UserProfile"), imports)
        assertEquals(
            listOf(
                "jakarta.persistence.FetchType",
                "jakarta.persistence.JoinColumn",
                "jakarta.persistence.ManyToOne",
            ),
            jpaImports,
        )
        assertEquals(false, entityItem.context["hasConverterFields"])
    }

    @Test
    fun `entity planner excludes relation backed scalar fields when field name differs from JPA column name`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("title", "String"),
                FieldModel("authorId", "Long", nullable = true),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = entity.name,
                        entityPackageName = entity.packageName,
                        entityEnabled = true,
                        tableName = entity.tableName,
                        columns = listOf(
                            AggregateColumnJpaModel("id", "id", true, null),
                            AggregateColumnJpaModel("title", "title", false, null),
                            AggregateColumnJpaModel("authorId", "author_id", false, null),
                        ),
                    )
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "author",
                        targetEntityName = "UserProfile",
                        targetEntityPackageName = "com.acme.demo.domain.identity.user",
                        relationType = AggregateRelationType.MANY_TO_ONE,
                        joinColumn = "author_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityItem.context["scalarFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val fields = entityItem.context["fields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>

        assertEquals(listOf("id", "title"), scalarFields.map { it["name"] })
        assertEquals(listOf("id", "title"), fields.map { it["name"] })
        assertEquals(listOf("id", "title"), scalarFields.map { it["columnName"] })
        assertEquals("author_id", relationFields.single()["joinColumn"])
        assertEquals("author", relationFields.single()["name"])
    }

    @Test
    fun `entity planner keeps parent forward relation without child inverse relation`() {
        val parent = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(FieldModel("id", "Long")),
            idField = FieldModel("id", "Long"),
        )
        val child = EntityModel(
            name = "VideoPostItem",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post_item",
            comment = "video post item",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("label", "String"),
            ),
            idField = FieldModel("id", "Long"),
            aggregateRoot = false,
            parentEntityName = "VideoPost",
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(parent, child),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(parent),
                    AggregateEntityJpaModel(
                        entityName = child.name,
                        entityPackageName = child.packageName,
                        entityEnabled = true,
                        tableName = child.tableName,
                        columns = listOf(
                            AggregateColumnJpaModel("id", "id", true, null),
                            AggregateColumnJpaModel("label", "label", false, null),
                        ),
                    )
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "items",
                        targetEntityName = "VideoPostItem",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "video_post_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        owned = true,
                        parentRefColumn = "video_post_id",
                        ownedCardinality = OwnedRelationCardinality.MANY,
                        persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
                        backingCollectionName = "items",
                    )
                ),
            )
        )

        val parentItem = plan.single {
            it.templateId == "aggregate/entity.kt.peb" && it.context["typeName"] == "VideoPost"
        }
        val childItem = plan.single {
            it.templateId == "aggregate/entity.kt.peb" && it.context["typeName"] == "VideoPostItem"
        }
        @Suppress("UNCHECKED_CAST")
        val childScalarFields = childItem.context["scalarFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val parentRelationFields = parentItem.context["relationFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val childRelationFields = childItem.context["relationFields"] as List<Map<String, Any?>>

        assertEquals(listOf("id", "label"), childScalarFields.map { it["name"] })
        assertEquals(listOf("items"), parentRelationFields.map { it["name"] })
        assertEquals("ONE_TO_MANY", parentRelationFields.single()["relationType"])
        assertEquals("video_post_id", parentRelationFields.single()["parentRefColumn"])
        assertEquals(emptyList<Map<String, Any?>>(), childRelationFields)
    }

    @Test
    fun `entity planner still drops scalar field for owner side relation join columns`() {
        val entity = EntityModel(
            name = "VideoPostItem",
            packageName = "com.acme.demo.domain.aggregates.video_post_item",
            tableName = "video_post_item",
            comment = "video post item",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("label", "String"),
                FieldModel("videoPostId", "Long"),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = entity.name,
                        entityPackageName = entity.packageName,
                        entityEnabled = true,
                        tableName = entity.tableName,
                        columns = listOf(
                            AggregateColumnJpaModel("id", "id", true, null),
                            AggregateColumnJpaModel("label", "label", false, null),
                            AggregateColumnJpaModel("videoPostId", "video_post_id", false, null),
                        ),
                    )
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPostItem",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post_item",
                        fieldName = "videoPost",
                        targetEntityName = "VideoPost",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        relationType = AggregateRelationType.MANY_TO_ONE,
                        joinColumn = "video_post_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                    )
                ),
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityItem.context["scalarFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>

        assertEquals(listOf("id", "label"), scalarFields.map { it["name"] })
        assertEquals(listOf("id", "label"), scalarFields.map { it["columnName"] })
        assertEquals(listOf("videoPost"), relationFields.map { it["name"] })
        assertEquals("video_post_id", relationFields.single()["joinColumn"])
    }

    @Test
    fun `entity planner keeps persistence import flags false when explicit controls are absent`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("title", "String"),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }

        assertEquals(false, entityArtifact.context["hasGeneratedValueFields"])
        assertFalse(entityArtifact.context.containsKey("hasVersionFields"))
    }

    @Test
    fun `entity planner normalizes database defaults into Kotlin constructor defaults`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("published", "Boolean", defaultValue = "FALSE"),
                FieldModel("score", "Float", defaultValue = "0.5"),
                FieldModel("sortWeight", "Float", defaultValue = "1."),
                FieldModel("ratio", "Double", defaultValue = ".25"),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["scalarFields"] as List<Map<String, Any?>>

        assertEquals("false", scalarFields.single { it["name"] == "published" }["defaultValue"])
        assertEquals("0.5f", scalarFields.single { it["name"] == "score" }["defaultValue"])
        assertEquals("1.0f", scalarFields.single { it["name"] == "sortWeight" }["defaultValue"])
        assertEquals("0.25", scalarFields.single { it["name"] == "ratio" }["defaultValue"])
    }

    @Test
    fun `entity planner projects only explicit scalar defaults and nullable null`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("customerId", "Long"),
                FieldModel("title", "String"),
                FieldModel("description", "String", nullable = true),
                FieldModel("deleted", "Long", defaultValue = "0"),
                FieldModel("sort", "Int", defaultValue = "'1'"),
                FieldModel("enabled", "Boolean", defaultValue = "1"),
                FieldModel("score", "Float", defaultValue = "(.5)"),
                FieldModel("ratio", "Double", defaultValue = "(1.)"),
                FieldModel("rating", "Double", defaultValue = "1"),
                FieldModel("displayName", "String", nullable = true, defaultValue = "''"),
                FieldModel("priceLabel", "String", defaultValue = "'\$name'"),
                FieldModel("controlCode", "String", defaultValue = "'a\u0000b'"),
                FieldModel("createdAt", "String", defaultValue = "CURRENT_TIMESTAMP"),
            ),
            idField = FieldModel("id", "Long"),
        )

        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["scalarFields"] as List<Map<String, Any?>>

        assertEquals(null, scalarFields.single { it["name"] == "id" }["defaultValue"])
        assertEquals(null, scalarFields.single { it["name"] == "customerId" }["defaultValue"])
        assertEquals(null, scalarFields.single { it["name"] == "title" }["defaultValue"])
        assertEquals("null", scalarFields.single { it["name"] == "description" }["defaultValue"])
        assertEquals("0L", scalarFields.single { it["name"] == "deleted" }["defaultValue"])
        assertEquals("1", scalarFields.single { it["name"] == "sort" }["defaultValue"])
        assertEquals("true", scalarFields.single { it["name"] == "enabled" }["defaultValue"])
        assertEquals("0.5f", scalarFields.single { it["name"] == "score" }["defaultValue"])
        assertEquals("1.0", scalarFields.single { it["name"] == "ratio" }["defaultValue"])
        assertEquals("1.0", scalarFields.single { it["name"] == "rating" }["defaultValue"])
        assertEquals("\"\"", scalarFields.single { it["name"] == "displayName" }["defaultValue"])
        assertEquals("\"\\\$name\"", scalarFields.single { it["name"] == "priceLabel" }["defaultValue"])
        assertEquals("\"a\\u0000b\"", scalarFields.single { it["name"] == "controlCode" }["defaultValue"])
        assertEquals(null, scalarFields.single { it["name"] == "createdAt" }["defaultValue"])
    }

    @Test
    fun `entity planner keeps SQL function scalar defaults constructor required`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("sequence", "Long", defaultValue = "nextval('video_post_seq'::regclass)"),
            ),
            idField = FieldModel("id", "Long"),
        )

        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["scalarFields"] as List<Map<String, Any?>>

        assertEquals(null, scalarFields.single { it["name"] == "sequence" }["defaultValue"])
    }

    @Test
    fun `entity planner keeps computed scalar defaults constructor required`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("computed", "Long", defaultValue = "(1 + 2)"),
            ),
            idField = FieldModel("id", "Long"),
        )

        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["scalarFields"] as List<Map<String, Any?>>

        assertEquals(null, scalarFields.single { it["name"] == "computed" }["defaultValue"])
    }

    @Test
    fun `entity planner projects quoted numeric boolean defaults`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("enabled", "Boolean", defaultValue = "'1'"),
                FieldModel("disabled", "Boolean", defaultValue = "'0'"),
            ),
            idField = FieldModel("id", "Long"),
        )

        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["scalarFields"] as List<Map<String, Any?>>

        assertEquals("true", scalarFields.single { it["name"] == "enabled" }["defaultValue"])
        assertEquals("false", scalarFields.single { it["name"] == "disabled" }["defaultValue"])
    }

    @Test
    fun `entity planner projects numeric enum database defaults`() {
        val visibilityItems = listOf(
            EnumItemModel(0, "HIDDEN", "Hidden"),
            EnumItemModel(1, "PUBLIC", "Public"),
        )
        val statusItems = listOf(
            EnumItemModel(0, "DRAFT", "Draft"),
            EnumItemModel(1, "PUBLISHED", "Published"),
        )
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel(
                    name = "visibility",
                    type = "Int",
                    defaultValue = "'1'",
                    typeBinding = "Visibility",
                    enumItems = visibilityItems,
                ),
                FieldModel(
                    name = "status",
                    type = "Int",
                    defaultValue = "0",
                    typeBinding = "Status",
                ),
            ),
            idField = FieldModel("id", "Long"),
        )

        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                sharedEnums = listOf(
                    SharedEnumDefinition(
                        typeName = "Status",
                        packageName = "shared",
                        items = statusItems,
                    )
                ),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityArtifact = plan.single { it.outputPath.endsWith("/VideoPost.kt") }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityArtifact.context["scalarFields"] as List<Map<String, Any?>>

        assertEquals(
            "com.acme.demo.domain.aggregates.video_post.enums.Visibility.valueOfOrNull(1)!!",
            scalarFields.single { it["name"] == "visibility" }["defaultValue"],
        )
        assertEquals(
            "com.acme.demo.domain.shared.enums.Status.valueOfOrNull(0)!!",
            scalarFields.single { it["name"] == "status" }["defaultValue"],
        )
    }

    @Test
    fun `entity planner fails when enum database default is not numeric`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel(
                    name = "visibility",
                    type = "Int",
                    defaultValue = "'PUBLIC'",
                    typeBinding = "Visibility",
                    enumItems = listOf(
                        EnumItemModel(0, "HIDDEN", "Hidden"),
                        EnumItemModel(1, "PUBLIC", "Public"),
                    ),
                ),
            ),
            idField = FieldModel("id", "Long"),
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            planAggregate(
                aggregateConfig(),
                CanonicalModel(
                    entities = listOf(entity),
                    aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                )
            )
        }

        assertEquals(
            "aggregate enum field com.acme.demo.domain.aggregates.video_post.VideoPost.visibility default 'PUBLIC' is not numeric; enum defaults must use numeric values",
            error.message,
        )
    }

    @Test
    fun `entity planner fails when enum database default value is not declared`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel(
                    name = "visibility",
                    type = "Int",
                    defaultValue = "9",
                    typeBinding = "Visibility",
                    enumItems = listOf(
                        EnumItemModel(0, "HIDDEN", "Hidden"),
                        EnumItemModel(1, "PUBLIC", "Public"),
                    ),
                ),
            ),
            idField = FieldModel("id", "Long"),
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            planAggregate(
                aggregateConfig(),
                CanonicalModel(
                    entities = listOf(entity),
                    aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                )
            )
        }

        assertEquals(
            "aggregate enum field com.acme.demo.domain.aggregates.video_post.VideoPost.visibility default 9 does not match any enum item value",
            error.message,
        )
    }

    @Test
    fun `entity planner fails when scalar database default cannot be projected`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("priority", "Long", defaultValue = "1.0"),
            ),
            idField = FieldModel("id", "Long"),
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            planAggregate(
                aggregateConfig(),
                CanonicalModel(
                    entities = listOf(entity),
                    aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                )
            )
        }

        assertEquals(
            "aggregate field com.acme.demo.domain.aggregates.video_post.VideoPost.priority default 1.0 cannot be projected to Long",
            error.message,
        )
    }

    @Test
    fun `entity planner keeps scalar fields when one to many join column matches owner column name`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("videoPostId", "Long"),
                FieldModel("title", "String"),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    AggregateEntityJpaModel(
                        entityName = entity.name,
                        entityPackageName = entity.packageName,
                        entityEnabled = true,
                        tableName = entity.tableName,
                        columns = listOf(
                            AggregateColumnJpaModel("id", "id", true, null),
                            AggregateColumnJpaModel("videoPostId", "video_post_id", false, null),
                            AggregateColumnJpaModel("title", "title", false, null),
                        ),
                    )
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "items",
                        targetEntityName = "VideoPostItem",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post_item",
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "video_post_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val scalarFields = entityItem.context["scalarFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>

        assertEquals(listOf("id", "videoPostId", "title"), scalarFields.map { it["name"] })
        assertEquals(listOf("id", "video_post_id", "title"), scalarFields.map { it["columnName"] })
        assertEquals("ONE_TO_MANY", relationFields.single()["relationType"])
        assertEquals("video_post_id", relationFields.single()["joinColumn"])
    }

    @Test
    fun `entity planner exposes owned one relation metadata while keeping one to many relation type`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("title", "String", columnName = "title"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "files",
                        targetEntityName = "VideoPostFile",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "video_post_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        cascadeTypes = listOf(AggregateCascadeType.PERSIST, AggregateCascadeType.MERGE, AggregateCascadeType.REMOVE),
                        orphanRemoval = true,
                        joinColumnNullable = false,
                        owned = true,
                        parentRefColumn = "video_post_id",
                        ownedCardinality = OwnedRelationCardinality.ONE,
                        persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
                        backingCollectionName = "files",
                        singleAccessorName = "file",
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val jpaImports = entityItem.context["jpaImports"] as List<String>
        val relation = relationFields.single()

        assertEquals("ONE_TO_MANY", relation["relationType"])
        assertEquals(true, relation["owned"])
        assertEquals("video_post_id", relation["parentRefColumn"])
        assertEquals("ONE", relation["ownedCardinality"])
        assertEquals("ONE_TO_MANY_JOIN_COLUMN", relation["persistenceShape"])
        assertEquals("files", relation["name"])
        assertEquals("file", relation["domainName"])
        assertEquals("_files", relation["backingCollectionName"])
        assertEquals("_files", relation["persistencePathName"])
        assertEquals("file", relation["singleAccessorName"])
        assertTrue(jpaImports.contains("jakarta.persistence.OneToMany"))
        assertTrue(jpaImports.contains("jakarta.persistence.JoinColumn"))
        assertTrue(jpaImports.contains("jakarta.persistence.Transient"))
        assertFalse(jpaImports.contains("jakarta.persistence.OneToOne"))
    }

    @Test
    fun `entity planner keeps owned many relation public collection metadata`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "items",
                        targetEntityName = "VideoPostItem",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "video_post_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        owned = true,
                        parentRefColumn = "video_post_id",
                        ownedCardinality = OwnedRelationCardinality.MANY,
                        persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
                        backingCollectionName = "items",
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val imports = entityItem.context["imports"] as List<String>
        @Suppress("UNCHECKED_CAST")
        val jpaImports = entityItem.context["jpaImports"] as List<String>
        val relation = relationFields.single()

        assertEquals(true, relation["owned"])
        assertEquals("MANY", relation["ownedCardinality"])
        assertEquals("items", relation["name"])
        assertEquals("items", relation["domainName"])
        assertEquals("_items", relation["backingCollectionName"])
        assertEquals("_items", relation["persistencePathName"])
        assertEquals(null, relation["singleAccessorName"])
        assertTrue(imports.contains("com.only4.keel.ddd.core.domain.aggregate.OwnedEntityList"))
        assertTrue(jpaImports.contains("jakarta.persistence.Transient"))
    }

    @Test
    fun `entity planner exposes generated own id accessors for eligible owned relations`() {
        val packageName = "com.acme.demo.domain.aggregates.order"
        val order = EntityModel(
            name = "Order",
            packageName = packageName,
            tableName = "orders",
            comment = "order",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val orderLine = EntityModel(
            name = "OrderLine",
            packageName = packageName,
            tableName = "order_line",
            comment = "order line",
            fields = listOf(FieldModel("id", "OrderLineId", columnName = "id")),
            idField = FieldModel("id", "OrderLineId", columnName = "id"),
        )
        val shippingAddress = EntityModel(
            name = "ShippingAddress",
            packageName = packageName,
            tableName = "shipping_address",
            comment = "shipping address",
            fields = listOf(FieldModel("id", "ShippingAddressId", columnName = "id")),
            idField = FieldModel("id", "ShippingAddressId", columnName = "id"),
        )
        val entities = listOf(order, orderLine, shippingAddress)
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = entities,
                aggregateEntityJpa = entities.map(::defaultAggregateEntityJpa),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = order.name,
                        ownerEntityPackageName = packageName,
                        fieldName = "lines",
                        targetEntityName = orderLine.name,
                        targetEntityPackageName = packageName,
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "order_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        owned = true,
                        ownedCardinality = OwnedRelationCardinality.MANY,
                        persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
                        backingCollectionName = "lines",
                    ),
                    AggregateRelationModel(
                        ownerEntityName = order.name,
                        ownerEntityPackageName = packageName,
                        fieldName = "shippingAddresses",
                        targetEntityName = shippingAddress.name,
                        targetEntityPackageName = packageName,
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "order_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        owned = true,
                        ownedCardinality = OwnedRelationCardinality.ONE,
                        persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
                        backingCollectionName = "shippingAddresses",
                        singleAccessorName = "shippingAddress",
                    ),
                ),
                strongIds = listOf(
                    generatedOwnId("OrderLineId", packageName, "String", orderLine.name, "uuid7"),
                    generatedOwnId("ShippingAddressId", packageName, "String", shippingAddress.name, "uuid7"),
                ),
            ),
        )

        val orderArtifact = plan.single {
            it.templateId == "aggregate/entity.kt.peb" && it.context["typeName"] == order.name
        }
        @Suppress("UNCHECKED_CAST")
        val relations = orderArtifact.context["relationFields"] as List<Map<String, Any?>>

        assertNull(relations.single { it["name"] == "lines" }["generatedOwnIdAccessorFqn"])
        assertNull(relations.single { it["name"] == "shippingAddresses" }["generatedOwnIdAccessorFqn"])
    }

    @Test
    fun `entity planner omits generated own id accessors outside eligible owned relations`() {
        val packageName = "com.acme.demo.domain.aggregates.order"
        fun entity(name: String, idType: String = "Long"): EntityModel {
            val id = FieldModel("id", idType, columnName = "id")
            return EntityModel(
                name = name,
                packageName = packageName,
                tableName = name.lowercase(),
                comment = name,
                fields = listOf(id),
                idField = id,
            )
        }
        fun ownedMany(fieldName: String, target: EntityModel) = AggregateRelationModel(
            ownerEntityName = "Order",
            ownerEntityPackageName = packageName,
            fieldName = fieldName,
            targetEntityName = target.name,
            targetEntityPackageName = packageName,
            relationType = AggregateRelationType.ONE_TO_MANY,
            joinColumn = "order_id",
            fetchType = AggregateFetchType.LAZY,
            nullable = false,
            owned = true,
            ownedCardinality = OwnedRelationCardinality.MANY,
            persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
            backingCollectionName = fieldName,
        )

        val order = entity("Order")
        val eligibleChild = entity("EligibleChild", "EligibleChildId")
        val databaseIdentityChild = entity("DatabaseIdentityChild")
        val aggregateReferenceChild = entity("AggregateReferenceChild", "ExternalOrderId")
        val unregisteredChild = entity("UnregisteredChild", "UnregisteredChildId")
        val entities = listOf(
            order,
            eligibleChild,
            databaseIdentityChild,
            aggregateReferenceChild,
            unregisteredChild,
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = entities,
                aggregateEntityJpa = entities.map(::defaultAggregateEntityJpa),
                aggregateRelations = listOf(
                    ownedMany("nonOwnedChildren", eligibleChild).copy(
                        owned = false,
                        ownedCardinality = null,
                        persistenceShape = null,
                        backingCollectionName = null,
                    ),
                    AggregateRelationModel(
                        ownerEntityName = order.name,
                        ownerEntityPackageName = packageName,
                        fieldName = "ownedManyToOneChild",
                        targetEntityName = eligibleChild.name,
                        targetEntityPackageName = packageName,
                        relationType = AggregateRelationType.MANY_TO_ONE,
                        joinColumn = "eligible_child_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        owned = true,
                    ),
                    ownedMany("databaseIdentityChildren", databaseIdentityChild),
                    ownedMany("aggregateReferenceChildren", aggregateReferenceChild),
                    ownedMany("unregisteredChildren", unregisteredChild),
                ),
                aggregateIdPolicyControls = listOf(
                    AggregateIdPolicyControl(
                        entityName = databaseIdentityChild.name,
                        entityPackageName = packageName,
                        tableName = databaseIdentityChild.tableName,
                        idFieldName = databaseIdentityChild.idField.name,
                        idFieldType = databaseIdentityChild.idField.type,
                        strategy = "identity",
                        kind = AggregateIdPolicyKind.DATABASE_SIDE,
                    ),
                ),
                strongIds = listOf(
                    generatedOwnId("EligibleChildId", packageName, "String", eligibleChild.name, "uuid7"),
                    StrongIdModel(
                        typeName = "ExternalOrderId",
                        packageName = packageName,
                        kind = StrongIdKind.AGGREGATE_REFERENCE,
                    ),
                ),
            ),
        )

        val orderArtifact = plan.single {
            it.templateId == "aggregate/entity.kt.peb" && it.context["typeName"] == order.name
        }
        @Suppress("UNCHECKED_CAST")
        val relations = orderArtifact.context["relationFields"] as List<Map<String, Any?>>
        val excludedRelationNames = listOf(
            "nonOwnedChildren",
            "ownedManyToOneChild",
            "databaseIdentityChildren",
            "aggregateReferenceChildren",
            "unregisteredChildren",
        )

        excludedRelationNames.forEach { relationName ->
            val relation = relations.single { it["name"] == relationName }
            assertFalse(relation["generatedOwnIdAccessorFqn"] != null, relationName)
        }
    }

    @Test
    fun `entity planner relation nullability is sourced from canonical relation model`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("author_id", "Long", nullable = false),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(entity)
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "author",
                        targetEntityName = "UserProfile",
                        targetEntityPackageName = "com.acme.demo.domain.identity.user",
                        relationType = AggregateRelationType.MANY_TO_ONE,
                        joinColumn = "author_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = true,
                    )
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>

        assertEquals(true, relationFields.single()["nullable"])
    }

    @Test
    fun `entity planner exposes bounded relation side controls across supported relation types`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("author_id", "Long"),
                FieldModel("cover_profile_id", "Long"),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(entity)
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "author",
                        targetEntityName = "Author",
                        targetEntityPackageName = "com.acme.demo.domain.identity.author",
                        relationType = AggregateRelationType.MANY_TO_ONE,
                        joinColumn = "author_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        joinColumnNullable = false,
                    ),
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "coverProfile",
                        targetEntityName = "CoverProfile",
                        targetEntityPackageName = "com.acme.demo.domain.media.cover",
                        relationType = AggregateRelationType.ONE_TO_ONE,
                        joinColumn = "cover_profile_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        joinColumnNullable = true,
                    ),
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "items",
                        targetEntityName = "VideoPostItem",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post_item",
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "video_post_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        cascadeTypes = listOf(
                            AggregateCascadeType.PERSIST,
                            AggregateCascadeType.MERGE,
                            AggregateCascadeType.REMOVE,
                        ),
                        orphanRemoval = true,
                        joinColumnNullable = false,
                    ),
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val jpaImports = entityItem.context["jpaImports"] as List<String>

        val author = relationFields.single { it["name"] == "author" }
        val coverProfile = relationFields.single { it["name"] == "coverProfile" }
        val items = relationFields.single { it["name"] == "items" }

        assertEquals(emptyList<String>(), author["cascadeTypes"])
        assertFalse(author.containsKey("cascadeAll"))
        assertEquals(false, author["orphanRemoval"])
        assertEquals(false, author["joinColumnNullable"])
        assertEquals(emptyList<String>(), coverProfile["cascadeTypes"])
        assertFalse(coverProfile.containsKey("cascadeAll"))
        assertEquals(false, coverProfile["orphanRemoval"])
        assertEquals(true, coverProfile["joinColumnNullable"])
        assertEquals(
            listOf("PERSIST", "MERGE", "REMOVE"),
            items["cascadeTypes"]
        )
        assertFalse(items.containsKey("cascadeAll"))
        assertEquals(true, items["orphanRemoval"])
        assertEquals(false, items["joinColumnNullable"])
        assertTrue(jpaImports.contains("jakarta.persistence.CascadeType"))
    }

    @Test
    fun `entity planner skips cascade type import when only direct relations are planned`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long"),
                FieldModel("author_id", "Long"),
                FieldModel("cover_profile_id", "Long"),
            ),
            idField = FieldModel("id", "Long"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(entity)
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "author",
                        targetEntityName = "Author",
                        targetEntityPackageName = "com.acme.demo.domain.identity.author",
                        relationType = AggregateRelationType.MANY_TO_ONE,
                        joinColumn = "author_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        joinColumnNullable = false,
                    ),
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "coverProfile",
                        targetEntityName = "CoverProfile",
                        targetEntityPackageName = "com.acme.demo.domain.media.cover",
                        relationType = AggregateRelationType.ONE_TO_ONE,
                        joinColumn = "cover_profile_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        joinColumnNullable = true,
                    ),
                )
            )
        )

        val entityItem = plan.single { it.templateId == "aggregate/entity.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val relationFields = entityItem.context["relationFields"] as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val jpaImports = entityItem.context["jpaImports"] as List<String>

        val author = relationFields.single { it["name"] == "author" }
        val coverProfile = relationFields.single { it["name"] == "coverProfile" }

        assertTrue(author.containsKey("joinColumnNullable"))
        assertTrue(author.containsKey("cascadeTypes"))
        assertFalse(author.containsKey("cascadeAll"))
        assertTrue(author.containsKey("orphanRemoval"))
        assertEquals(false, author["joinColumnNullable"])
        assertEquals(emptyList<String>(), author["cascadeTypes"])
        assertEquals(false, author["orphanRemoval"])
        assertTrue(coverProfile.containsKey("joinColumnNullable"))
        assertTrue(coverProfile.containsKey("cascadeTypes"))
        assertFalse(coverProfile.containsKey("cascadeAll"))
        assertTrue(coverProfile.containsKey("orphanRemoval"))
        assertEquals(true, coverProfile["joinColumnNullable"])
        assertEquals(emptyList<String>(), coverProfile["cascadeTypes"])
        assertEquals(false, coverProfile["orphanRemoval"])
        assertEquals(false, jpaImports.contains("jakarta.persistence.CascadeType"))
    }

    @Test
    fun `plans schema entity and repository artifacts into domain and adapter modules`() {
        val config = ProjectConfig(
            basePackage = "com.acme.demo",
            layout = ProjectLayout.MULTI_MODULE,
            modules = mapOf(
                "domain" to "demo-domain",
                "application" to "demo-application",
                "adapter" to "demo-adapter",
            ),
            generators = mapOf("aggregate" to GeneratorConfig()),
            templates = TemplateConfig("ddd-default", emptyList(), ConflictPolicy.SKIP),
        )

        val model = CanonicalModel(
            schemas = listOf(
                SchemaModel(
                    name = "SVideoPost",
                    packageName = "com.acme.demo.domain._share.meta.video_post",
                    entityName = "VideoPost",
                    comment = "Video post schema",
                    fields = listOf(FieldModel("id", "Long")),
                )
            ),
            entities = listOf(
                EntityModel(
                    name = "VideoPost",
                    packageName = "com.acme.demo.domain.aggregates.video_post",
                    tableName = "video_post",
                    comment = "Video post entity",
                    fields = listOf(FieldModel("id", "Long")),
                    idField = FieldModel("id", "Long"),
                )
            ),
            aggregateEntityJpa = listOf(
                AggregateEntityJpaModel(
                    entityName = "VideoPost",
                    entityPackageName = "com.acme.demo.domain.aggregates.video_post",
                    entityEnabled = true,
                    tableName = "video_post",
                    columns = listOf(
                        AggregateColumnJpaModel("id", "id", true, null),
                    ),
                )
            ),
            repositories = listOf(
                RepositoryModel(
                    name = "VideoPostRepository",
                    packageName = "com.acme.demo.adapter.domain.repositories",
                    entityName = "VideoPost",
                    idType = "Long",
                )
            ),
        )

        val planItems = planAggregate(config, model)

        assertEquals(5, planItems.size)
        assertFalse(planItems.any { it.templateId == "aggregate/schema_base.kt.peb" })
        assertEquals(
            "demo-domain/build/generated/keel/main/kotlin/com/acme/demo/domain/_share/meta/video_post/SVideoPost.kt",
            planItems.first { it.templateId == "aggregate/schema.kt.peb" }.outputPath,
        )
        assertEquals(
            "Video post schema",
            planItems.first { it.templateId == "aggregate/schema.kt.peb" }.context["comment"],
        )
        assertEquals(
            "com.acme.demo.domain.aggregates.video_post.VideoPost",
            planItems.first { it.templateId == "aggregate/schema.kt.peb" }.context["entityTypeFqn"],
        )
        assertEquals(
            "com.only4.keel.ddd.domain.repo.schema",
            planItems.first { it.templateId == "aggregate/schema.kt.peb" }.context["schemaRuntimePackage"],
        )
        assertEquals(
            false,
            planItems.first { it.templateId == "aggregate/schema.kt.peb" }.context.containsKey("qEntityTypeFqn"),
        )
        assertEquals(
            false,
            planItems.first { it.templateId == "aggregate/schema.kt.peb" }.context.containsKey("repositorySupportQuerydsl"),
        )
        assertEquals(
            "demo-domain/src/main/kotlin/com/acme/demo/domain/aggregates/video_post/VideoPost.kt",
            planItems.first { it.templateId == "aggregate/entity.kt.peb" }.outputPath,
        )
        val entityContext = planItems.first { it.templateId == "aggregate/entity.kt.peb" }.context
        assertEquals(false, entityContext.containsKey("entityTypeFqn"))
        assertEquals(false, entityContext.containsKey("qEntityTypeFqn"))
        assertEquals(
            "Video post entity",
            entityContext["comment"],
        )
        assertEquals(
            FieldModel("id", "Long"),
            entityContext["idField"],
        )
        assertEquals(
            "demo-adapter/build/generated/keel/main/kotlin/com/acme/demo/adapter/domain/repositories/VideoPostRepository.kt",
            planItems.first { it.templateId == "aggregate/repository.kt.peb" }.outputPath,
        )
        val repositoryContext = planItems.first { it.templateId == "aggregate/repository.kt.peb" }.context
        assertEquals("com.acme.demo.domain.aggregates.video_post.VideoPost", repositoryContext["entityTypeFqn"])
        assertEquals("VideoPost", repositoryContext["aggregateName"])
        assertFalse(repositoryContext.containsKey("supportQuerydsl"))
        assertEquals(false, repositoryContext.containsKey("qEntityTypeFqn"))
        assertEquals(
            "demo-domain/src/main/kotlin/com/acme/demo/domain/aggregates/video_post/factory/VideoPostFactory.kt",
            planItems.first { it.templateId == "aggregate/factory.kt.peb" }.outputPath,
        )
        val factoryContext = planItems.first { it.templateId == "aggregate/factory.kt.peb" }.context
        assertEquals("com.acme.demo.domain.aggregates.video_post.factory", factoryContext["packageName"])
        assertEquals("VideoPostFactory", factoryContext["typeName"])
        assertEquals("Payload", factoryContext["payloadTypeName"])
        assertEquals("VideoPost", factoryContext["entityName"])
        assertEquals("com.acme.demo.domain.aggregates.video_post.VideoPost", factoryContext["entityTypeFqn"])
        assertEquals("VideoPost", factoryContext["aggregateName"])
    }

    @Test
    fun `planner keeps child entities and schemas in root aggregate package without root only artifacts`() {
        val rootEntity = EntityModel(
            name = "Video",
            packageName = "com.acme.demo.domain.aggregates.video",
            tableName = "video",
            comment = "video aggregate",
            fields = listOf(FieldModel("id", "Long")),
            idField = FieldModel("id", "Long"),
            aggregateRoot = true,
        )
        val childEntity = EntityModel(
            name = "VideoFile",
            packageName = "com.acme.demo.domain.aggregates.video",
            tableName = "video_file",
            comment = "video file entity",
            fields = listOf(FieldModel("id", "Long"), FieldModel("videoId", "Long", columnName = "video_id")),
            idField = FieldModel("id", "Long"),
            aggregateRoot = false,
            parentEntityName = "Video",
        )
        val model = CanonicalModel(
            schemas = listOf(
                SchemaModel(
                    name = "SVideo",
                    packageName = "com.acme.demo.domain._share.meta.video",
                    entityName = "Video",
                    comment = "video schema",
                    fields = rootEntity.fields,
                ),
                SchemaModel(
                    name = "SVideoFile",
                    packageName = "com.acme.demo.domain._share.meta.video",
                    entityName = "VideoFile",
                    comment = "video file schema",
                    fields = childEntity.fields,
                ),
            ),
            entities = listOf(rootEntity, childEntity),
            aggregateEntityJpa = listOf(
                defaultAggregateEntityJpa(rootEntity),
                defaultAggregateEntityJpa(childEntity),
            ),
            repositories = listOf(
                RepositoryModel(
                    name = "VideoRepository",
                    packageName = "com.acme.demo.adapter.domain.repositories",
                    entityName = "Video",
                    idType = "Long",
                )
            ),
        )

        val planItems = planAggregate(aggregateConfig(), model)

        assertTrue(planItems.any {
            it.outputPath == "demo-domain/src/main/kotlin/com/acme/demo/domain/aggregates/video/VideoFile.kt"
        })
        assertTrue(planItems.any {
            it.outputPath == "demo-domain/build/generated/keel/main/kotlin/com/acme/demo/domain/_share/meta/video/SVideoFile.kt"
        })
        assertFalse(planItems.any { it.outputPath.endsWith("/VideoFileRepository.kt") })
        assertFalse(planItems.any { it.outputPath.endsWith("/VideoFileFactory.kt") })
        assertFalse(planItems.any { it.outputPath.endsWith("/VideoFileSpecification.kt") })
        assertFalse(planItems.any { it.outputPath.endsWith("/AggVideoFile.kt") })

        val rootSchemaContext = planItems.single {
            it.templateId == "aggregate/schema.kt.peb" && it.context["typeName"] == "SVideo"
        }.context
        val childSchemaContext = planItems.single {
            it.templateId == "aggregate/schema.kt.peb" && it.context["typeName"] == "SVideoFile"
        }.context
        assertEquals(true, rootSchemaContext["isAggregateRoot"])
        assertFalse(rootSchemaContext.containsKey("aggregateTypeFqn"))
        assertEquals(false, childSchemaContext["isAggregateRoot"])
        assertFalse(childSchemaContext.containsKey("aggregateTypeFqn"))
    }

    @Test
    fun `planner fails fast when child entity cannot resolve aggregate root`() {
        val childEntity = EntityModel(
            name = "VideoFile",
            packageName = "com.acme.demo.domain.aggregates.video",
            tableName = "video_file",
            comment = "video file entity",
            fields = listOf(FieldModel("id", "Long")),
            idField = FieldModel("id", "Long"),
            aggregateRoot = false,
            parentEntityName = "MissingVideo",
        )
        val model = CanonicalModel(
            schemas = listOf(
                SchemaModel(
                    name = "SVideoFile",
                    packageName = "com.acme.demo.domain._share.meta.video",
                    entityName = "VideoFile",
                    comment = "video file schema",
                    fields = childEntity.fields,
                )
            ),
            entities = listOf(childEntity),
            aggregateEntityJpa = listOf(defaultAggregateEntityJpa(childEntity)),
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            planAggregate(aggregateConfig(), model)
        }

        assertEquals(
            "Cannot resolve aggregate root for child entity VideoFile: parent entity MissingVideo was not found.",
            error.message,
        )
    }

    @Test
    fun `schema metadata does not fail unresolved child aggregate ownership`() {
        val childEntity = EntityModel(
            name = "VideoFile",
            packageName = "com.acme.demo.domain.aggregates.video",
            tableName = "video_file",
            comment = "video file entity",
            fields = listOf(FieldModel("id", "Long")),
            idField = FieldModel("id", "Long"),
            aggregateRoot = false,
            parentEntityName = null,
        )
        val model = CanonicalModel(
            schemas = listOf(
                SchemaModel(
                    name = "SVideoFile",
                    packageName = "com.acme.demo.domain._share.meta.video",
                    entityName = "VideoFile",
                    comment = "video file schema",
                    fields = childEntity.fields,
                )
            ),
            entities = listOf(childEntity),
            aggregateEntityJpa = listOf(defaultAggregateEntityJpa(childEntity)),
        )

        val item = SchemaArtifactPlanner().plan(aggregateConfig(), model).single()

        assertEquals("aggregate/schema.kt.peb", item.templateId)
        assertEquals("SVideoFile", item.context["typeName"])
        assertEquals(false, item.context["isAggregateRoot"])
        assertFalse(item.context.containsKey("aggregateElement"))
    }


    @Test
    fun `aggregate planner emits shared enum and local enum artifacts with stable ownership`() {
        val planner = AggregateArtifactPlanner()
        val config = aggregateConfig()
        val model = CanonicalModel(
            sharedEnums = listOf(
                SharedEnumDefinition(
                    typeName = "Status",
                    packageName = "shared",
                    items = listOf(
                        EnumItemModel(0, "DRAFT", "Draft"),
                        EnumItemModel(1, "PUBLISHED", "Published"),
                    ),
                )
            ),
            schemas = listOf(
                SchemaModel(
                    name = "VideoPostSchema",
                    packageName = "com.acme.demo.domain._share.meta.video_post",
                    entityName = "VideoPost",
                    comment = "video post schema",
                    fields = listOf(
                        FieldModel(name = "status", type = "Int", typeBinding = "Status"),
                        FieldModel(
                            name = "visibility",
                            type = "Int",
                            typeBinding = "VideoPostVisibility",
                            enumItems = listOf(EnumItemModel(0, "HIDDEN", "Hidden")),
                        ),
                    ),
                )
            ),
            entities = listOf(
                EntityModel(
                    name = "VideoPost",
                    packageName = "com.acme.demo.domain.aggregates.video_post",
                    tableName = "video_post",
                    comment = "video post",
                    fields = listOf(
                        FieldModel(name = "status", type = "Int", typeBinding = "Status"),
                        FieldModel(
                            name = "visibility",
                            type = "Int",
                            typeBinding = "VideoPostVisibility",
                            enumItems = listOf(EnumItemModel(0, "HIDDEN", "Hidden")),
                        ),
                    ),
                    idField = FieldModel(name = "id", type = "Long"),
                )
            ),
            aggregateEntityJpa = listOf(
                AggregateEntityJpaModel(
                    entityName = "VideoPost",
                    entityPackageName = "com.acme.demo.domain.aggregates.video_post",
                    entityEnabled = true,
                    tableName = "video_post",
                    columns = listOf(
                        AggregateColumnJpaModel("status", "status", false, null),
                        AggregateColumnJpaModel("visibility", "visibility", false, null),
                    ),
                )
            ),
            repositories = listOf(
                RepositoryModel(
                    name = "VideoPostRepository",
                    packageName = "com.acme.demo.domain.aggregates.video_post.repo",
                    entityName = "VideoPost",
                    idType = "Long",
                )
            )
        )

        val items = planAggregate(config, model)

        assertTrue(items.any { it.templateId == "aggregate/enum.kt.peb" && it.outputPath.endsWith("/domain/aggregates/video_post/enums/VideoPostVisibility.kt") })
        val localEnumPlan = items.single { it.templateId == "aggregate/enum.kt.peb" && it.context["typeName"] == "VideoPostVisibility" }
        val entityPlan = items.single { it.templateId == "aggregate/entity.kt.peb" }
        val schemaPlan = items.single { it.templateId == "aggregate/schema.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val entityFields = entityPlan.context.getValue("scalarFields") as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val entityImports = entityPlan.context.getValue("imports") as List<String>
        @Suppress("UNCHECKED_CAST")
        val schemaFields = schemaPlan.context.getValue("fields") as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val schemaImports = schemaPlan.context.getValue("imports") as List<String>
        assertEquals(
            listOf(
                "com.acme.demo.domain.shared.enums.Status",
                "com.acme.demo.domain.aggregates.video_post.enums.VideoPostVisibility",
            ),
            entityImports,
        )
        assertEquals(
            listOf(
                "com.acme.demo.domain.shared.enums.Status",
                "com.acme.demo.domain.aggregates.video_post.enums.VideoPostVisibility",
            ),
            schemaImports,
        )
        assertEquals("com.acme.demo.domain.shared.enums.Status", entityFields.single { it["name"] == "status" }["type"])
        assertEquals("Status", entityFields.single { it["name"] == "status" }["renderedType"])
        assertEquals(
            "com.acme.demo.domain.aggregates.video_post.enums.VideoPostVisibility",
            entityFields.single { it["name"] == "visibility" }["type"]
        )
        assertEquals("VideoPostVisibility", entityFields.single { it["name"] == "visibility" }["renderedType"])
        assertEquals("com.acme.demo.domain.shared.enums.Status", schemaFields.single { it["name"] == "status" }["type"])
        assertEquals("Status", schemaFields.single { it["name"] == "status" }["renderedType"])
        assertEquals(
            listOf("com.acme.demo.domain.shared.enums.Status"),
            schemaFields.single { it["name"] == "status" }["typeImports"],
        )
        assertEquals(
            "com.acme.demo.domain.aggregates.video_post.enums.VideoPostVisibility",
            schemaFields.single { it["name"] == "visibility" }["type"]
        )
        assertEquals("VideoPostVisibility", schemaFields.single { it["name"] == "visibility" }["renderedType"])
        assertEquals(
            listOf("com.acme.demo.domain.aggregates.video_post.enums.VideoPostVisibility"),
            schemaFields.single { it["name"] == "visibility" }["typeImports"],
        )
        assertFalse(localEnumPlan.context.containsKey("buildingBlock"))
    }

    @Test
    fun `enum manifest planner emits building block metadata without aggregate generator config`() {
        val videoPostEntity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val dbEnumEntity = EntityModel(
            name = "Review",
            packageName = "com.acme.demo.domain.aggregates.review",
            tableName = "review",
            comment = "review",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel(
                    name = "reviewState",
                    type = "ReviewState",
                    typeBinding = "ReviewState",
                    enumItems = listOf(EnumItemModel(0, "PENDING", "Pending")),
                    columnName = "review_state",
                ),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val items = EnumManifestArtifactPlanner().plan(
            aggregateConfig().copy(generators = emptyMap()),
            CanonicalModel(
                entities = listOf(videoPostEntity, dbEnumEntity),
                sharedEnums = listOf(
                    SharedEnumDefinition(
                        typeName = "Status",
                        packageName = "shared",
                        items = listOf(
                            EnumItemModel(0, "DRAFT", "Draft"),
                            EnumItemModel(1, "PUBLISHED", "Published"),
                        ),
                    ),
                    SharedEnumDefinition(
                        typeName = "Visibility",
                        packageName = "ignored",
                        aggregates = listOf("VideoPost"),
                        items = listOf(EnumItemModel(0, "HIDDEN", "Hidden")),
                    ),
                ),
            ),
        )

        assertEquals(2, items.size)
        val sharedEnum = items.single { it.context["typeName"] == "Status" }
        val ownedEnum = items.single { it.context["typeName"] == "Visibility" }
        assertFalse(items.any { it.context["typeName"] == "ReviewState" })

        assertEquals("enum", sharedEnum.generatorId)
        assertEquals(
            "demo-domain/src/main/kotlin/com/acme/demo/domain/shared/enums/Status.kt",
            sharedEnum.outputPath,
        )
        assertBuildingBlock(
            sharedEnum,
            tag = "enum",
            name = "Status",
            packageName = "shared",
            aggregates = emptyList(),
            family = "enum",
            variant = "",
        )
        assertEquals("enum", ownedEnum.generatorId)
        assertEquals(
            "demo-domain/src/main/kotlin/com/acme/demo/domain/aggregates/video_post/enums/Visibility.kt",
            ownedEnum.outputPath,
        )
        assertBuildingBlock(
            ownedEnum,
            tag = "enum",
            name = "Visibility",
            packageName = "ignored",
            aggregates = listOf("VideoPost"),
            family = "enum",
            variant = "",
        )
    }

    @Test
    fun `entity planner fails fast when imported scalar types share simple name`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel(name = "id", type = "Long"),
                FieldModel(name = "primaryStatus", type = "com.acme.one.Status"),
                FieldModel(name = "secondaryStatus", type = "com.acme.two.Status"),
            ),
            idField = FieldModel(name = "id", type = "Long"),
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            planAggregate(
                aggregateConfig(),
                CanonicalModel(
                    entities = listOf(entity),
                    aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                ),
            )
        }

        assertTrue(error.message!!.contains("ambiguous scalar type name Status"))
        assertTrue(error.message!!.contains("com.acme.one.Status"))
        assertTrue(error.message!!.contains("com.acme.two.Status"))
    }

    @Test
    fun `aggregate planner routes custom enum layouts through artifact layout`() {
        val artifactLayout = ArtifactLayoutConfig(
            aggregate = PackageLayout("domain.model"),
            aggregateSchema = PackageLayout("domain.meta"),
            aggregateSharedEnum = PackageLayout(
                packageRoot = "domain.catalog",
                defaultPackage = "shared",
                packageSuffix = "types",
            ),
        )
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.model.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel(name = "id", type = "Long"),
                FieldModel(name = "status", type = "Int", typeBinding = "Status"),
                FieldModel(
                    name = "visibility",
                    type = "Int",
                    typeBinding = "Visibility",
                    enumItems = listOf(EnumItemModel(0, "HIDDEN", "Hidden")),
                ),
            ),
            idField = FieldModel(name = "id", type = "Long"),
        )
        val model = CanonicalModel(
            sharedEnums = listOf(
                SharedEnumDefinition(
                    typeName = "Status",
                    packageName = "",
                    items = listOf(
                        EnumItemModel(0, "DRAFT", "Draft"),
                        EnumItemModel(1, "PUBLISHED", "Published"),
                    ),
                )
            ),
            schemas = listOf(
                SchemaModel(
                    name = "SVideoPost",
                    packageName = "com.acme.demo.domain.meta.video_post",
                    entityName = "VideoPost",
                    comment = "video post schema",
                    fields = entity.fields,
                )
            ),
            entities = listOf(entity),
            aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
        )

        val config = aggregateConfig(artifactLayout = artifactLayout)
        val items = planAggregate(config, model) + EnumManifestArtifactPlanner().plan(config, model)

        val localEnum = items.single {
            it.templateId == "aggregate/enum.kt.peb" &&
                it.context["typeName"] == "Visibility"
        }
        val manifestEnum = items.single {
            it.templateId == "aggregate/enum.kt.peb" &&
                it.context["typeName"] == "Status"
        }
        val entityPlan = items.single { it.templateId == "aggregate/entity.kt.peb" }
        val schemaPlan = items.single { it.templateId == "aggregate/schema.kt.peb" }
        @Suppress("UNCHECKED_CAST")
        val entityFields = entityPlan.context.getValue("scalarFields") as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val schemaFields = schemaPlan.context.getValue("fields") as List<Map<String, Any?>>

        assertEquals(
            "demo-domain/build/generated/keel/main/kotlin/com/acme/demo/domain/model/video_post/enums/Visibility.kt",
            localEnum.outputPath,
        )
        assertEquals(
            "demo-domain/src/main/kotlin/com/acme/demo/domain/catalog/shared/types/Status.kt",
            manifestEnum.outputPath,
        )
        assertEquals(ArtifactOutputKind.CHECKED_IN_SOURCE, manifestEnum.outputKind)
        assertEquals(ConflictPolicy.SKIP, manifestEnum.conflictPolicy)
        assertEquals("com.acme.demo.domain.model.video_post.enums", localEnum.context["packageName"])
        assertEquals(
            "com.acme.demo.domain.catalog.shared.types.Status",
            entityFields.single { it["name"] == "status" }["type"],
        )
        assertEquals(
            "com.acme.demo.domain.model.video_post.enums.Visibility",
            entityFields.single { it["name"] == "visibility" }["type"],
        )
        assertEquals(
            "com.acme.demo.domain.catalog.shared.types.Status",
            schemaFields.single { it["name"] == "status" }["type"],
        )
        assertEquals(
            "com.acme.demo.domain.model.video_post.enums.Visibility",
            schemaFields.single { it["name"] == "visibility" }["type"],
        )
    }

    @Test
    fun `enum manifest planner emits checked in typed property render model`() {
        val channelType = CanonicalTypeIdentity("com.acme.channel", listOf("Channel"), CanonicalTypeKind.ENUM)
        val otherChannelType = CanonicalTypeIdentity("com.vendor.channel", listOf("Channel"), CanonicalTypeKind.ENUM)
        val definition = SharedEnumDefinition(
            typeName = "Disposition",
            packageName = "shared",
            properties = listOf(
                EnumPropertyModel("group", SemanticBuiltinTypeRef(SemanticBuiltinType.STRING)),
                EnumPropertyModel("terminal", SemanticBuiltinTypeRef(SemanticBuiltinType.BOOLEAN)),
                EnumPropertyModel("small", SemanticBuiltinTypeRef(SemanticBuiltinType.BYTE)),
                EnumPropertyModel("medium", SemanticBuiltinTypeRef(SemanticBuiltinType.SHORT)),
                EnumPropertyModel("count", SemanticBuiltinTypeRef(SemanticBuiltinType.INT)),
                EnumPropertyModel("large", SemanticBuiltinTypeRef(SemanticBuiltinType.LONG)),
                EnumPropertyModel("ratio", SemanticBuiltinTypeRef(SemanticBuiltinType.FLOAT)),
                EnumPropertyModel("score", SemanticBuiltinTypeRef(SemanticBuiltinType.DOUBLE)),
                EnumPropertyModel("units", SemanticBuiltinTypeRef(SemanticBuiltinType.BIG_INTEGER)),
                EnumPropertyModel("amount", SemanticBuiltinTypeRef(SemanticBuiltinType.BIG_DECIMAL, nullable = true)),
                EnumPropertyModel("channel", SemanticNamedTypeRef(channelType)),
                EnumPropertyModel("fallback", SemanticNamedTypeRef(otherChannelType, nullable = true)),
            ),
            items = listOf(
                EnumItemModel(
                    value = 1,
                    name = "ACCEPTED",
                    description = "accepted \"now\" ${'$'}value",
                    propertyValues = listOf(
                        SemanticEnumValue.StringValue("pay\n${'$'}group"),
                        SemanticEnumValue.BooleanValue(true),
                        SemanticEnumValue.ByteValue(1),
                        SemanticEnumValue.ShortValue(2),
                        SemanticEnumValue.IntValue(3),
                        SemanticEnumValue.LongValue(4),
                        SemanticEnumValue.FloatValue(1.5f),
                        SemanticEnumValue.DoubleValue(2.5),
                        SemanticEnumValue.BigIntegerValue(BigInteger("123456789012345678901234567890")),
                        SemanticEnumValue.Null,
                        SemanticEnumValue.EnumConstantValue(channelType, "API"),
                        SemanticEnumValue.EnumConstantValue(otherChannelType, "BACKUP"),
                    ),
                )
            ),
        )

        val item = EnumManifestArtifactPlanner().plan(
            aggregateConfig(),
            CanonicalModel(sharedEnums = listOf(definition)),
        ).single()

        assertAll(
            { assertEquals("enum", item.generatorId) },
            { assertEquals(ArtifactOutputKind.CHECKED_IN_SOURCE, item.outputKind) },
            { assertEquals(ConflictPolicy.SKIP, item.conflictPolicy) },
            { assertEquals("demo-domain/src/main/kotlin", item.resolvedOutputRoot) },
            { assertEquals("demo-domain/src/main/kotlin/com/acme/demo/domain/shared/enums/Disposition.kt", item.outputPath) },
            {
                @Suppress("UNCHECKED_CAST")
                val properties = item.context.getValue("properties") as List<Map<String, Any?>>
                assertEquals(
                    listOf("String", "Boolean", "Byte", "Short", "Int", "Long", "Float", "Double", "BigInteger", "BigDecimal?", "com.acme.channel.Channel", "com.vendor.channel.Channel?"),
                    properties.map { it["renderedType"] },
                )
            },
            {
                @Suppress("UNCHECKED_CAST")
                val renderedItems = item.context.getValue("items") as List<Map<String, Any?>>
                assertEquals("\"accepted \\\"now\\\" \\${'$'}value\"", renderedItems.single()["descriptionKotlinExpression"])
                assertEquals(
                    listOf(
                        "\"pay\\n\\${'$'}group\"", "true", "1.toByte()", "2.toShort()", "3", "4L", "1.5f", "2.5",
                        "BigInteger(\"123456789012345678901234567890\")", "null", "com.acme.channel.Channel.API", "com.vendor.channel.Channel.BACKUP",
                    ),
                    renderedItems.single()["propertyExpressions"],
                )
            },
            { assertEquals(listOf("java.math.BigDecimal", "java.math.BigInteger"), item.context["imports"]) },
        )
    }
    @Test
    fun `enum manifest planner fully qualifies names that collide with visible enum symbols`() {
        val attributeConverter = CanonicalTypeIdentity("com.vendor.persistence", listOf("AttributeConverter"), CanonicalTypeKind.ENUM)
        val designMetadata = CanonicalTypeIdentity("com.vendor.metadata", listOf("DesignMetadata"), CanonicalTypeKind.ENUM)
        val externalBigInteger = CanonicalTypeIdentity("com.vendor.numbers", listOf("BigInteger"), CanonicalTypeKind.ENUM)
        val sameAsDeclaration = CanonicalTypeIdentity("com.vendor.status", listOf("Disposition"), CanonicalTypeKind.ENUM)
        val definition = SharedEnumDefinition(
            typeName = "Disposition",
            packageName = "shared",
            properties = listOf(
                EnumPropertyModel("converter", SemanticNamedTypeRef(attributeConverter)),
                EnumPropertyModel("metadata", SemanticNamedTypeRef(designMetadata)),
                EnumPropertyModel("externalNumber", SemanticNamedTypeRef(externalBigInteger)),
                EnumPropertyModel("units", SemanticBuiltinTypeRef(SemanticBuiltinType.BIG_INTEGER)),
                EnumPropertyModel("sameName", SemanticNamedTypeRef(sameAsDeclaration)),
            ),
            items = listOf(
                EnumItemModel(
                    value = 1,
                    name = "ONLY",
                    description = "only",
                    propertyValues = listOf(
                        SemanticEnumValue.EnumConstantValue(attributeConverter, "VALUE"),
                        SemanticEnumValue.EnumConstantValue(designMetadata, "VALUE"),
                        SemanticEnumValue.EnumConstantValue(externalBigInteger, "VALUE"),
                        SemanticEnumValue.BigIntegerValue(BigInteger.ONE),
                        SemanticEnumValue.EnumConstantValue(sameAsDeclaration, "VALUE"),
                    ),
                ),
            ),
        )

        val item = EnumManifestArtifactPlanner().plan(
            aggregateConfig(),
            CanonicalModel(sharedEnums = listOf(definition)),
        ).single()
        @Suppress("UNCHECKED_CAST")
        val properties = item.context.getValue("properties") as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val renderedItems = item.context.getValue("items") as List<Map<String, Any?>>

        assertEquals(
            listOf(
                "com.vendor.persistence.AttributeConverter",
                "DesignMetadata",
                "com.vendor.numbers.BigInteger",
                "java.math.BigInteger",
                "com.vendor.status.Disposition",
            ),
            properties.map { it["renderedType"] },
        )
        assertEquals(
            listOf(
                "com.vendor.persistence.AttributeConverter.VALUE",
                "DesignMetadata.VALUE",
                "com.vendor.numbers.BigInteger.VALUE",
                "java.math.BigInteger(\"1\")",
                "com.vendor.status.Disposition.VALUE",
            ),
            renderedItems.single()["propertyExpressions"],
        )
        assertEquals(listOf("com.vendor.metadata.DesignMetadata"), item.context["imports"])

        val currentBigInteger = EnumManifestArtifactPlanner().plan(
            aggregateConfig(),
            CanonicalModel(
                sharedEnums = listOf(
                    SharedEnumDefinition(
                        typeName = "BigInteger",
                        packageName = "shared",
                        properties = listOf(EnumPropertyModel("units", SemanticBuiltinTypeRef(SemanticBuiltinType.BIG_INTEGER))),
                        items = listOf(
                            EnumItemModel(
                                value = 1,
                                name = "ONE",
                                description = "one",
                                propertyValues = listOf(SemanticEnumValue.BigIntegerValue(BigInteger.ONE)),
                            ),
                        ),
                    ),
                ),
            ),
        ).single()
        @Suppress("UNCHECKED_CAST")
        val currentBigIntegerProperties = currentBigInteger.context.getValue("properties") as List<Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val currentBigIntegerItems = currentBigInteger.context.getValue("items") as List<Map<String, Any?>>
        assertEquals(listOf("java.math.BigInteger"), currentBigIntegerProperties.map { it["renderedType"] })
        assertEquals(listOf("java.math.BigInteger(\"1\")"), currentBigIntegerItems.single()["propertyExpressions"])
        assertEquals(emptyList<String>(), currentBigInteger.context["imports"])
    }

    @Test
    fun `shared enum planning stays stable when no entities are present`() {
        val config = aggregateConfig()
        val items = EnumManifestArtifactPlanner().plan(
            config,
            CanonicalModel(
                sharedEnums = listOf(
                    SharedEnumDefinition(
                        typeName = "Status",
                        packageName = "shared",
                        items = listOf(
                            EnumItemModel(0, "DRAFT", "Draft"),
                            EnumItemModel(1, "PUBLISHED", "Published"),
                        ),
                    )
                )
            )
        )

        val enumPlan = items.single { it.templateId == "aggregate/enum.kt.peb" }

        assertEquals(
            "demo-domain/src/main/kotlin/com/acme/demo/domain/shared/enums/Status.kt",
            enumPlan.outputPath,
        )
        assertEquals("com.acme.demo.domain.shared.enums", enumPlan.context["packageName"])
    }


    @Test
    fun `derived aggregate references are exposed only to schema entity factory and repository contexts`() {
        val config = aggregateConfig()
        val model = CanonicalModel(
            schemas = listOf(
                SchemaModel(
                    name = "SVideoPost",
                    packageName = "com.acme.demo.domain._share.meta.video_post",
                    entityName = "VideoPost",
                    comment = "Video post schema",
                    fields = listOf(FieldModel("id", "Long")),
                )
            ),
            entities = listOf(
                EntityModel(
                    name = "VideoPost",
                    packageName = "com.acme.demo.domain.aggregates.video_post",
                    tableName = "video_post",
                    comment = "Video post entity",
                    fields = listOf(FieldModel("id", "Long")),
                    idField = FieldModel("id", "Long"),
                )
            ),
            aggregateEntityJpa = listOf(
                AggregateEntityJpaModel(
                    entityName = "VideoPost",
                    entityPackageName = "com.acme.demo.domain.aggregates.video_post",
                    entityEnabled = true,
                    tableName = "video_post",
                    columns = listOf(
                        AggregateColumnJpaModel("id", "id", true, null),
                    ),
                )
            ),
            repositories = listOf(
                RepositoryModel(
                    name = "VideoPostRepository",
                    packageName = "com.acme.demo.adapter.domain.repositories",
                    entityName = "VideoPost",
                    idType = "Long",
                )
            ),
        )

        val planItems = planAggregate(config, model)
        val schemaContext = planItems.first { it.templateId == "aggregate/schema.kt.peb" }.context
        val factoryContext = planItems.first { it.templateId == "aggregate/factory.kt.peb" }.context
        val entityContext = planItems.first { it.templateId == "aggregate/entity.kt.peb" }.context
        val repositoryContext = planItems.first { it.templateId == "aggregate/repository.kt.peb" }.context

        assertEquals("com.acme.demo.domain.aggregates.video_post.VideoPost", schemaContext["entityTypeFqn"])
        assertFalse(schemaContext.containsKey("qEntityTypeFqn"))
        assertFalse(schemaContext.containsKey("repositorySupportQuerydsl"))
        assertEquals("com.acme.demo.domain.aggregates.video_post.VideoPost", factoryContext["entityTypeFqn"])
        assertEquals(false, entityContext.containsKey("entityTypeFqn"))
        assertEquals("com.acme.demo.domain.aggregates.video_post.VideoPost", repositoryContext["entityTypeFqn"])
        assertFalse(repositoryContext.containsKey("supportQuerydsl"))
    }

    @Test
    fun `factory planner imports rendered payload field types from strong ids and qualified model types`() {
        val entity = EntityModel(
            name = "MediaProcessingTask",
            packageName = "com.acme.demo.domain.aggregates.media_processing_task",
            tableName = "media_processing_task",
            comment = "media processing task",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("contentId", "ContentId", columnName = "content_id"),
                FieldModel(
                    "processingStatus",
                    "com.acme.demo.domain.aggregates.media_processing_task.enums.MediaProcessingStatus",
                    columnName = "processing_status",
                ),
                FieldModel(
                    "resultSnapshot",
                    "com.acme.demo.domain.aggregates.media_processing_task.values.MediaProcessingResultSnapshot",
                    nullable = true,
                    columnName = "result_snapshot",
                ),
                FieldModel("dbUpdatedAt", "java.time.LocalDateTime", columnName = "db_updated_at"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )

        val planItems = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                aggregateIdPolicyControls = listOf(
                    AggregateIdPolicyControl(
                        entityName = entity.name,
                        entityPackageName = entity.packageName,
                        tableName = entity.tableName,
                        idFieldName = "id",
                        idFieldType = "Long",
                        strategy = "database-identity",
                        kind = AggregateIdPolicyKind.DATABASE_SIDE,
                    )
                ),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "ContentId",
                        packageName = "com.acme.demo.domain.aggregates.content",
                        kind = StrongIdKind.AGGREGATE_REFERENCE,
                        ownerAggregateName = "Content",
                        ownerAggregatePackageName = "com.acme.demo.domain.aggregates.content",
                    )
                ),
            )
        )

        val factoryContext = planItems.first { it.templateId == "aggregate/factory.kt.peb" }.context
        @Suppress("UNCHECKED_CAST")
        val payloadFields = (factoryContext["payloadFields"] as? List<Map<String, Any?>>).orEmpty()

        assertAll(
            { assertEquals(listOf("contentId", "processingStatus", "resultSnapshot", "dbUpdatedAt"), payloadFields.map { it["name"] }) },
            { assertEquals("ContentId", payloadFields.single { it["name"] == "contentId" }["renderedType"]) },
            {
                assertEquals(
                    listOf("com.acme.demo.domain.aggregates.content.ContentId"),
                    payloadFields.single { it["name"] == "contentId" }["typeImports"],
                )
            },
            { assertEquals("MediaProcessingStatus", payloadFields.single { it["name"] == "processingStatus" }["renderedType"]) },
            {
                assertEquals(
                    listOf("com.acme.demo.domain.aggregates.media_processing_task.enums.MediaProcessingStatus"),
                    payloadFields.single { it["name"] == "processingStatus" }["typeImports"],
                )
            },
            { assertEquals("MediaProcessingResultSnapshot?", payloadFields.single { it["name"] == "resultSnapshot" }["renderedType"]) },
            { assertEquals("LocalDateTime", payloadFields.single { it["name"] == "dbUpdatedAt" }["renderedType"]) },
            {
                assertEquals(
                    listOf(
                        "com.acme.demo.domain.aggregates.content.ContentId",
                        "com.acme.demo.domain.aggregates.media_processing_task.MediaProcessingTask",
                        "com.acme.demo.domain.aggregates.media_processing_task.enums.MediaProcessingStatus",
                        "com.acme.demo.domain.aggregates.media_processing_task.values.MediaProcessingResultSnapshot",
                        "java.time.LocalDateTime",
                    ),
                    factoryContext["imports"],
                )
            },
        )
    }

    @Test
    fun `entity planner omits domain parent ref and legacy managed field context`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel(
                    name = "tenantId",
                    type = "Long",
                    columnName = "tenant_id",
                    comment = "租户标识",
                ),
                FieldModel(
                    name = "createdBy",
                    type = "String",
                    columnName = "created_by",
                ),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )

        val planItems = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            )
        )

        val entityContext = planItems.single { it.templateId == "aggregate/entity.kt.peb" }.context
        @Suppress("UNCHECKED_CAST")
        val fields = entityContext["fields"] as List<Map<String, Any?>>
        val tenantId = fields.single { it["name"] == "tenantId" }

        assertAll(
            { assertEquals("租户标识", tenantId["comment"]) },
            { assertTrue(fields.all { "parentRef" !in it }) },
            { assertTrue(fields.all { "structural" + "ParentRef" !in it }) },
            { assertTrue(fields.all { "writePolicy" !in it }) },
            { assertTrue(fields.all { "managedRole" !in it }) },
            { assertTrue(fields.all { "inherited" !in it }) },
        )
    }

    @Test
    fun `factory planner consumes canonical payload instead of reconstructing excluded entity fields`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "VideoPostId", columnName = "id"),
                FieldModel(
                    name = "externalCode",
                    type = "Long",
                    columnName = "external_code",
                ),
                FieldModel("title", "String", columnName = "title"),
            ),
            idField = FieldModel("id", "VideoPostId", columnName = "id"),
        )

        val factoryContext = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "VideoPostId",
                        packageName = "com.acme.demo.domain.aggregates.video_post",
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        ownerAggregateName = "VideoPost",
                        ownerAggregatePackageName = "com.acme.demo.domain.aggregates.video_post",
                        idStrategy = "uuid7",
                        isEmbeddedId = true,
                    ),
                ),
            ),
            payloadNames = setOf("title"),
        ).first { it.templateId == "aggregate/factory.kt.peb" }.context
        @Suppress("UNCHECKED_CAST")
        val payloadFields = factoryContext["payloadFields"] as List<Map<String, Any?>>

        assertEquals(listOf("title"), payloadFields.map { it["name"] })
        assertFalse(payloadFields.any { it["name"] == "externalCode" })
    }

    @Test
    fun `factory planner uses explicit empty canonical payload without a resolved write surface`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "Long", columnName = "id"),
                FieldModel("title", "String", columnName = "title"),
            ),
            idField = FieldModel("id", "Long", columnName = "id"),
        )

        val planItems = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
            ),
            payloadNames = emptySet(),
        )

        val factoryContext = planItems.first { it.templateId == "aggregate/factory.kt.peb" }.context

        assertAll(
            { assertEquals("VideoPostPayload", factoryContext["payloadMetadataName"]) },
            { assertEquals(emptyList<Map<String, Any?>>(), factoryContext["payloadFields"]) },
            { assertFalse(factoryContext.containsKey("payloadWriteSurfaceResolved")) },
        )
    }

    @Test
    fun `factory planner does not reconstruct unresolved constructor inputs outside canonical graph`() {
        val entity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(
                FieldModel("id", "VideoPostId", columnName = "id"),
                FieldModel("title", "String", columnName = "title"),
                FieldModel(
                    name = "parentId",
                    type = "Long",
                    columnName = "parent_id",
                ),
            ),
            idField = FieldModel("id", "VideoPostId", columnName = "id"),
        )

        val planItems = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(entity),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(entity)),
                strongIds = listOf(
                    StrongIdModel(
                        typeName = "VideoPostId",
                        packageName = "com.acme.demo.domain.aggregates.video_post",
                        kind = StrongIdKind.OWN_ID,
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        ownerAggregateName = "VideoPost",
                        ownerAggregatePackageName = "com.acme.demo.domain.aggregates.video_post",
                        idStrategy = "uuid7",
                        isEmbeddedId = true,
                    ),
                ),
            ),
            payloadNames = emptySet(),
        )

        val factoryContext = planItems.first { it.templateId == "aggregate/factory.kt.peb" }.context

        assertAll(
            { assertEquals(emptyList<Map<String, Any?>>(), factoryContext["payloadFields"]) },
            { assertEquals(emptyList<Map<String, Any?>>(), factoryContext["rootConstructorFields"]) },
            { assertFalse(factoryContext.containsKey("constructorMappingResolved")) },
            { assertFalse(factoryContext.containsKey("constructorUnresolvedFields")) },
        )
    }

    @Test
    fun `schema planner emits relation joins for owned many and owned one relations`() {
        val rootEntity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
            aggregateRoot = true,
        )
        val itemEntity = EntityModel(
            name = "VideoPostItem",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post_item",
            comment = "video post item",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
            aggregateRoot = false,
            parentEntityName = "VideoPost",
        )
        val fileEntity = EntityModel(
            name = "VideoPostFile",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post_file",
            comment = "video post file",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
            aggregateRoot = false,
            parentEntityName = "VideoPost",
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(rootEntity, itemEntity, fileEntity),
                schemas = listOf(
                    SchemaModel(
                        name = "SVideoPost",
                        packageName = "com.acme.demo.domain._share.meta.video_post",
                        entityName = "VideoPost",
                        comment = "video post schema",
                        fields = rootEntity.fields,
                    ),
                    SchemaModel(
                        name = "SVideoPostItem",
                        packageName = "com.acme.demo.domain._share.meta.video_post",
                        entityName = "VideoPostItem",
                        comment = "video post item schema",
                        fields = itemEntity.fields,
                    ),
                    SchemaModel(
                        name = "SVideoPostFile",
                        packageName = "com.acme.demo.domain._share.meta.video_post",
                        entityName = "VideoPostFile",
                        comment = "video post file schema",
                        fields = fileEntity.fields,
                    ),
                ),
                aggregateEntityJpa = listOf(
                    defaultAggregateEntityJpa(rootEntity),
                    defaultAggregateEntityJpa(itemEntity),
                    defaultAggregateEntityJpa(fileEntity),
                ),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "items",
                        targetEntityName = "VideoPostItem",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "video_post_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        owned = true,
                        parentRefColumn = "video_post_id",
                        ownedCardinality = OwnedRelationCardinality.MANY,
                        persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
                        backingCollectionName = "items",
                    ),
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "files",
                        targetEntityName = "VideoPostFile",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        relationType = AggregateRelationType.ONE_TO_MANY,
                        joinColumn = "video_post_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                        owned = true,
                        parentRefColumn = "video_post_id",
                        ownedCardinality = OwnedRelationCardinality.ONE,
                        persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
                        backingCollectionName = "files",
                        singleAccessorName = "file",
                    ),
                ),
            )
        )

        val schema = plan.single {
            it.templateId == "aggregate/schema.kt.peb" && it.context["typeName"] == "SVideoPost"
        }
        @Suppress("UNCHECKED_CAST")
        val relationJoins = schema.context.getValue("relationJoins") as List<Map<String, Any?>>
        val items = relationJoins.single { it["domainName"] == "items" }
        val file = relationJoins.single { it["domainName"] == "file" }

        assertEquals(listOf("items", "file"), relationJoins.map { it["domainName"] })
        assertAll(
            {
                assertEquals("_items", items["persistencePathName"])
                assertEquals("joinItems", items["methodName"])
                assertEquals("OWNED_MANY", items["relationKind"])
                assertEquals("VideoPostItem", items["targetEntityName"])
                assertEquals("com.acme.demo.domain.aggregates.video_post.VideoPostItem", items["targetEntityTypeFqn"])
                assertEquals("SVideoPostItem", items["targetSchemaName"])
                assertEquals("com.acme.demo.domain._share.meta.video_post.SVideoPostItem", items["targetSchemaFqn"])
                assertEquals("RelationCollectionField", items["relationFieldType"])
                assertEquals("MANY", items["ownedCardinality"])
                assertEquals("ONE_TO_MANY_JOIN_COLUMN", items["persistenceShape"])
            },
            {
                assertEquals("_files", file["persistencePathName"])
                assertEquals("joinFile", file["methodName"])
                assertEquals("OWNED_ONE", file["relationKind"])
                assertEquals("VideoPostFile", file["targetEntityName"])
                assertEquals("com.acme.demo.domain.aggregates.video_post.VideoPostFile", file["targetEntityTypeFqn"])
                assertEquals("SVideoPostFile", file["targetSchemaName"])
                assertEquals("com.acme.demo.domain._share.meta.video_post.SVideoPostFile", file["targetSchemaFqn"])
                assertEquals("RelationOptionalField", file["relationFieldType"])
                assertEquals("ONE", file["ownedCardinality"])
                assertEquals("ONE_TO_MANY_JOIN_COLUMN", file["persistenceShape"])
            },
        )
    }

    @Test
    fun `schema planner omits ordinary relations from owned relation joins`() {
        val rootEntity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val profileEntity = EntityModel(
            name = "UserProfile",
            packageName = "com.acme.demo.domain.aggregates.user_profile",
            tableName = "user_profile",
            comment = "user profile",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val plan = planAggregate(
            aggregateConfig(),
            CanonicalModel(
                entities = listOf(rootEntity, profileEntity),
                schemas = listOf(
                    SchemaModel(
                        name = "SVideoPost",
                        packageName = "com.acme.demo.domain._share.meta.video_post",
                        entityName = "VideoPost",
                        comment = "video post schema",
                        fields = rootEntity.fields,
                    ),
                    SchemaModel(
                        name = "SUserProfile",
                        packageName = "com.acme.demo.domain._share.meta.user_profile",
                        entityName = "UserProfile",
                        comment = "user profile schema",
                        fields = profileEntity.fields,
                    ),
                ),
                aggregateEntityJpa = listOf(defaultAggregateEntityJpa(rootEntity), defaultAggregateEntityJpa(profileEntity)),
                aggregateRelations = listOf(
                    AggregateRelationModel(
                        ownerEntityName = "VideoPost",
                        ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                        fieldName = "author",
                        targetEntityName = "UserProfile",
                        targetEntityPackageName = "com.acme.demo.domain.aggregates.user_profile",
                        relationType = AggregateRelationType.MANY_TO_ONE,
                        joinColumn = "author_id",
                        fetchType = AggregateFetchType.LAZY,
                        nullable = false,
                    ),
                ),
            )
        )

        val schema = plan.single {
            it.templateId == "aggregate/schema.kt.peb" && it.context["typeName"] == "SVideoPost"
        }
        @Suppress("UNCHECKED_CAST")
        val relationJoins = schema.context.getValue("relationJoins") as List<Map<String, Any?>>

        assertEquals(emptyList<Map<String, Any?>>(), relationJoins)
    }

    @Test
    fun `schema planner fails fast when an eligible owned relation target schema is missing`() {
        val rootEntity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post",
            comment = "video post",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
        )
        val itemEntity = EntityModel(
            name = "VideoPostItem",
            packageName = "com.acme.demo.domain.aggregates.video_post",
            tableName = "video_post_item",
            comment = "video post item",
            fields = listOf(FieldModel("id", "Long", columnName = "id")),
            idField = FieldModel("id", "Long", columnName = "id"),
            aggregateRoot = false,
            parentEntityName = "VideoPost",
        )
        val model = CanonicalModel(
            entities = listOf(rootEntity, itemEntity),
            schemas = listOf(
                SchemaModel(
                    name = "SVideoPost",
                    packageName = "com.acme.demo.domain._share.meta.video_post",
                    entityName = "VideoPost",
                    comment = "video post schema",
                    fields = rootEntity.fields,
                ),
            ),
            aggregateEntityJpa = listOf(defaultAggregateEntityJpa(rootEntity), defaultAggregateEntityJpa(itemEntity)),
            aggregateRelations = listOf(
                AggregateRelationModel(
                    ownerEntityName = "VideoPost",
                    ownerEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                    fieldName = "items",
                    targetEntityName = "VideoPostItem",
                    targetEntityPackageName = "com.acme.demo.domain.aggregates.video_post",
                    relationType = AggregateRelationType.ONE_TO_MANY,
                    joinColumn = "video_post_id",
                    fetchType = AggregateFetchType.LAZY,
                    nullable = false,
                    owned = true,
                    parentRefColumn = "video_post_id",
                    ownedCardinality = OwnedRelationCardinality.MANY,
                    persistenceShape = OwnedRelationPersistenceShape.ONE_TO_MANY_JOIN_COLUMN,
                    backingCollectionName = "items",
                ),
            ),
        )

        val ex = assertThrows(IllegalStateException::class.java) {
            planAggregate(aggregateConfig(), model)
        }

        assertEquals(
            "schema SVideoPost relation items requires exactly one target schema for com.acme.demo.domain.aggregates.video_post.VideoPostItem, but found 0",
            ex.message,
        )
    }

    @Test
    fun `schema planner fails fast when schema entity is ambiguous`() {
        val config = aggregateConfig()
        val primaryEntity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.primary_video_post",
            tableName = "primary_video_post",
            comment = "Primary video post entity",
            fields = listOf(FieldModel("id", "Long")),
            idField = FieldModel("id", "Long"),
        )
        val secondaryEntity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.secondary_video_post",
            tableName = "secondary_video_post",
            comment = "Secondary video post entity",
            fields = listOf(FieldModel("id", "Long")),
            idField = FieldModel("id", "Long"),
        )
        val model = CanonicalModel(
            schemas = listOf(
                SchemaModel(
                    name = "SVideoPost",
                    packageName = "com.acme.demo.domain._share.meta.video_post",
                    entityName = "VideoPost",
                    comment = "Video post schema",
                    fields = listOf(FieldModel("id", "Long")),
                )
            ),
            entities = listOf(primaryEntity, secondaryEntity),
            aggregateEntityJpa = listOf(
                defaultAggregateEntityJpa(primaryEntity),
                defaultAggregateEntityJpa(secondaryEntity),
            ),
            repositories = emptyList(),
        )

        val ex = assertThrows(IllegalStateException::class.java) {
            planAggregate(config, model)
        }

        assertEquals(
            "schema SVideoPost requires exactly one entity named VideoPost, but found 2",
            ex.message,
        )
    }

    @Test
    fun `factory planner uses the current entity when names collide`() {
        val config = aggregateConfig()
        val primaryEntity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.primary_video_post",
            tableName = "primary_video_post",
            comment = "Primary video post entity",
            fields = listOf(FieldModel("id", "Long")),
            idField = FieldModel("id", "Long"),
        )
        val secondaryEntity = EntityModel(
            name = "VideoPost",
            packageName = "com.acme.demo.domain.aggregates.secondary_video_post",
            tableName = "secondary_video_post",
            comment = "Secondary video post entity",
            fields = listOf(FieldModel("id", "Long")),
            idField = FieldModel("id", "Long"),
        )
        val model = CanonicalModel(
            schemas = emptyList(),
            entities = listOf(primaryEntity, secondaryEntity),
            aggregateEntityJpa = listOf(
                defaultAggregateEntityJpa(primaryEntity),
                defaultAggregateEntityJpa(secondaryEntity),
            ),
            repositories = emptyList(),
        )

        val planItems = planAggregate(config, model)
        val primaryFactoryContext = planItems.first {
            it.templateId == "aggregate/factory.kt.peb" &&
                it.context["packageName"] == "com.acme.demo.domain.aggregates.primary_video_post.factory"
        }.context
        val secondaryFactoryContext = planItems.first {
            it.templateId == "aggregate/factory.kt.peb" &&
                it.context["packageName"] == "com.acme.demo.domain.aggregates.secondary_video_post.factory"
        }.context
        assertEquals(
            "com.acme.demo.domain.aggregates.primary_video_post.VideoPost",
            primaryFactoryContext["entityTypeFqn"],
        )
        assertEquals(
            "com.acme.demo.domain.aggregates.secondary_video_post.VideoPost",
            secondaryFactoryContext["entityTypeFqn"],
        )
    }

    @Test
    fun `schema planner fails fast when schema entity is missing`() {
        val config = aggregateConfig()
        val model = CanonicalModel(
            schemas = listOf(
                SchemaModel(
                    name = "SUnknown",
                    packageName = "com.acme.demo.domain._share.meta.unknown",
                    entityName = "Unknown",
                    comment = "Unknown schema",
                    fields = listOf(FieldModel("id", "Long")),
                )
            ),
            entities = emptyList(),
            repositories = emptyList(),
        )

        val ex = assertThrows(IllegalStateException::class.java) {
            planAggregate(config, model)
        }

        assertEquals(
            "schema SUnknown requires exactly one entity named Unknown, but found 0",
            ex.message,
        )
    }

    @Test
    fun `rejects missing required module`() {
        val config = aggregateConfig(domainModule = null)

        val ex = assertThrows(IllegalStateException::class.java) {
            requireRelativeModule(config, "domain")
        }

        assertEquals("domain module is required", ex.message)
    }

    @Test
    fun `rejects invalid shared module paths`() {
        val invalidPaths = listOf(
            "" to "domain module must be a valid relative filesystem path: ",
            ":demo-domain" to "domain module must be a valid relative filesystem path: :demo-domain",
            "../demo-domain" to "domain module must be a valid relative filesystem path: ../demo-domain",
        )

        invalidPaths.forEach { (modulePath, message) ->
            val config = aggregateConfig(domainModule = modulePath)

            val ex = assertThrows(IllegalArgumentException::class.java) {
                requireRelativeModule(config, "domain")
            }

            assertEquals(message, ex.message)
        }

        val absolutePath = Path.of("absolute-demo-domain").toAbsolutePath().toString()
        val absoluteConfig = aggregateConfig(domainModule = absolutePath)

        val absoluteEx = assertThrows(IllegalArgumentException::class.java) {
            requireRelativeModule(absoluteConfig, "domain")
        }

        assertEquals("domain module must be a valid relative filesystem path: $absolutePath", absoluteEx.message)

        val rootedRelativePath = Path.of("\\demo-domain")
        if (rootedRelativePath.root != null && !rootedRelativePath.isAbsolute) {
            val rootedPath = rootedRelativePath.toString()
            val rootedConfig = aggregateConfig(domainModule = rootedPath)

            val rootedEx = assertThrows(IllegalArgumentException::class.java) {
                requireRelativeModule(rootedConfig, "domain")
            }

            assertEquals("domain module must be a valid relative filesystem path: $rootedPath", rootedEx.message)
        }
    }

    private fun aggregateConfig(
        domainModule: String? = "demo-domain",
        applicationModule: String? = "demo-application",
        adapterModule: String? = "demo-adapter",
        artifactLayout: ArtifactLayoutConfig = ArtifactLayoutConfig(),
        database: DatabaseConfig = DatabaseConfig(),
        options: Map<String, Any?> = emptyMap(),
    ): ProjectConfig =
        ProjectConfig(
            basePackage = "com.acme.demo",
            layout = ProjectLayout.MULTI_MODULE,
            modules = buildMap {
                domainModule?.let { put("domain", it) }
                applicationModule?.let { put("application", it) }
                adapterModule?.let { put("adapter", it) }
            },
            database = database,
            generators = mapOf("aggregate" to GeneratorConfig(options = options)),
            templates = TemplateConfig("ddd-default", emptyList(), ConflictPolicy.SKIP),
            artifactLayout = artifactLayout,
        )

    private fun generatedOwnId(
        typeName: String,
        packageName: String,
        valueType: String,
        entityName: String,
        strategy: String,
    ): StrongIdModel =
        StrongIdModel(
            typeName = typeName,
            packageName = packageName,
            valueType = valueType,
            kind = StrongIdKind.OWN_ID,
            ownerEntityName = entityName,
            ownerEntityPackageName = packageName,
            ownerAggregateName = entityName,
            ownerAggregatePackageName = packageName,
            idStrategy = strategy,
            isEmbeddedId = true,
        )

    private fun valueObject(
        name: String,
        packageName: String,
        aggregates: List<String> = emptyList(),
    ): ValueObjectModel = ValueObjectModel(
        definition = SemanticValueDefinition(
            identity = CanonicalTypeIdentity(
                packageName = packageName,
                typePath = listOf(name),
                kind = CanonicalTypeKind.VALUE_OBJECT,
            ),
            role = SemanticValueRole.VALUE_OBJECT,
        ),
        aggregates = aggregates,
    )

    /**
     * Most tests in this class exercise non-Factory aggregate families with deliberately minimal hand-built models.
     * Production planning now requires a canonical creation graph for every aggregate root, so those fixtures receive
     * an explicit semantic root payload here instead of reintroducing production fallback synthesis.
     */
    private fun planAggregate(
        config: ProjectConfig,
        model: CanonicalModel,
        payloadNames: Set<String>? = null,
    ): List<ArtifactPlanItem> {
        val existingGraphRoots = model.aggregateCreationGraphs.map { it.rootEntity.fqn }.toSet()
        val artifactLayout = ArtifactLayoutResolver(config.basePackage, config.artifactLayout)
        val missingGraphs = model.entities
            .filter { it.aggregateRoot }
            .filterNot { entity -> "${entity.packageName}.${entity.name}" in existingGraphRoots }
            .map { entity ->
                val payloadFields = entity.fields
                    .filter { payloadNames == null || it.name in payloadNames }
                    .filterNot { it.name == entity.idField.name }
                    .map { field ->
                        SemanticValueField(
                            name = field.name,
                            type = semanticTestType(model, entity, field),
                        )
                    }
                AggregateCreationGraphModel(
                    rootEntity = CanonicalTypeIdentity(
                        packageName = entity.packageName,
                        typePath = listOf(entity.name),
                        kind = CanonicalTypeKind.ENTITY,
                    ),
                    factoryPayload = SemanticValueDefinition(
                        identity = CanonicalTypeIdentity(
                            packageName = artifactLayout.aggregateFactoryPackage(entity.packageName),
                            typePath = listOf("${entity.name}Factory", "Payload"),
                            kind = CanonicalTypeKind.NESTED_VALUE,
                        ),
                        role = SemanticValueRole.FACTORY_PAYLOAD,
                        fields = payloadFields,
                    ),
                    rootConstructorFieldNames = payloadFields.map { it.name },
                    ownedNodes = emptyList(),
                    relations = emptyList(),
                )
            }
        return AggregateArtifactPlanner().plan(
            config,
            model.copy(aggregateCreationGraphs = model.aggregateCreationGraphs + missingGraphs),
        )
    }

    private fun semanticTestType(
        model: CanonicalModel,
        entity: EntityModel,
        field: FieldModel,
    ): SemanticTypeRef {
        val rawType = (field.typeBinding ?: field.type).removeSuffix("?")
        val builtin = when (rawType) {
            "Any" -> SemanticBuiltinType.ANY
            "Boolean" -> SemanticBuiltinType.BOOLEAN
            "Byte" -> SemanticBuiltinType.BYTE
            "Char" -> SemanticBuiltinType.CHAR
            "Double" -> SemanticBuiltinType.DOUBLE
            "Float" -> SemanticBuiltinType.FLOAT
            "Int" -> SemanticBuiltinType.INT
            "Long" -> SemanticBuiltinType.LONG
            "Nothing" -> SemanticBuiltinType.NOTHING
            "Number" -> SemanticBuiltinType.NUMBER
            "Short" -> SemanticBuiltinType.SHORT
            "String" -> SemanticBuiltinType.STRING
            "Unit" -> SemanticBuiltinType.UNIT
            else -> null
        }
        if (builtin != null) {
            return SemanticBuiltinTypeRef(builtin, nullable = field.nullable)
        }

        val strongIdMatches = model.strongIds.filter {
            rawType == it.typeName || rawType == "${it.packageName}.${it.typeName}"
        }
        val strongId = strongIdMatches
            .filter { it.kind != StrongIdKind.OWN_ID }
            .takeIf { it.isNotEmpty() }
            ?.singleOrNull()
            ?: strongIdMatches.singleOrNull()
        val valueObject = model.valueObjects.singleOrNull { rawType == it.name || rawType == it.definition.identity.fqn }
        val sharedEnum = model.sharedEnums.singleOrNull { rawType == it.typeName || rawType == "${it.packageName}.${it.typeName}" }
        val identity = when {
            strongId != null -> CanonicalTypeIdentity(
                packageName = strongId.packageName,
                typePath = listOf(strongId.typeName),
                kind = CanonicalTypeKind.STRONG_ID,
            )
            valueObject != null -> valueObject.definition.identity
            sharedEnum != null -> CanonicalTypeIdentity(
                packageName = sharedEnum.packageName,
                typePath = listOf(sharedEnum.typeName),
                kind = CanonicalTypeKind.ENUM,
            )
            rawType.contains('.') -> CanonicalTypeIdentity(
                packageName = rawType.substringBeforeLast('.'),
                typePath = listOf(rawType.substringAfterLast('.')),
                kind = CanonicalTypeKind.EXTERNAL,
            )
            else -> CanonicalTypeIdentity(
                packageName = entity.packageName,
                typePath = listOf(rawType),
                kind = CanonicalTypeKind.EXTERNAL,
            )
        }
        return SemanticNamedTypeRef(identity, nullable = field.nullable)
    }

    private fun defaultAggregateEntityJpa(entity: EntityModel): AggregateEntityJpaModel =
        AggregateEntityJpaModel(
            entityName = entity.name,
            entityPackageName = entity.packageName,
            entityEnabled = true,
            tableName = entity.tableName,
            columns = entity.fields.map { field ->
                AggregateColumnJpaModel(
                    fieldName = field.name,
                    columnName = field.name,
                    isId = field.name == entity.idField.name,
                    converterTypeFqn = null,
                )
            },
        )

    private fun uniqueConstraint(physicalName: String, vararg columns: String): UniqueConstraintModel =
        UniqueConstraintModel(
            physicalName = physicalName,
            columns = columns.toList(),
        )

    private fun assertAggregateElement(
        item: ArtifactPlanItem,
        aggregate: String,
        name: String,
        packageName: String,
        description: String,
        type: String,
        root: Boolean,
    ) {
        @Suppress("UNCHECKED_CAST")
        val aggregateElement = item.context["aggregateElement"] as? Map<String, Any?>

        assertEquals(aggregate, aggregateElement?.get("aggregate"), item.templateId)
        assertEquals(name, aggregateElement?.get("name"), item.templateId)
        assertEquals(packageName, aggregateElement?.get("packageName"), item.templateId)
        assertEquals(description, aggregateElement?.get("description"), item.templateId)
        assertEquals(description.toTestKotlinStringLiteral(), aggregateElement?.get("descriptionKotlinStringLiteral"), item.templateId)
        assertEquals(type, aggregateElement?.get("type"), item.templateId)
        assertEquals(root, aggregateElement?.get("root"), item.templateId)
    }

    private fun assertBuildingBlock(
        item: ArtifactPlanItem,
        tag: String,
        name: String,
        packageName: String,
        aggregates: List<String>,
        family: String,
        variant: String,
    ) {
        @Suppress("UNCHECKED_CAST")
        val buildingBlock = item.context["buildingBlock"] as? Map<String, Any?>

        assertEquals(tag, buildingBlock?.get("tag"), item.templateId)
        assertEquals(name, buildingBlock?.get("name"), item.templateId)
        assertEquals(packageName, buildingBlock?.get("packageName"), item.templateId)
        assertEquals(aggregates, buildingBlock?.get("aggregates"), item.templateId)
        assertEquals(family, buildingBlock?.get("family"), item.templateId)
        assertEquals(variant, buildingBlock?.get("variant"), item.templateId)
    }

    @Test
    fun `kdoc text escapes closing delimiters and keeps multiline content`() {
        val source = "第一行\n第二行 */ \$"

        val rendered = source.toKDocCommentText()

        assertEquals("第一行\n * 第二行 * / \$", rendered)
        assertFalse(rendered.contains("*/"))
    }

    private fun String.toTestKotlinStringLiteral(): String {
        val escaped = buildString {
            this@toTestKotlinStringLiteral.forEach { char ->
                when (char) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '$' -> append("\\$")
                    else -> {
                        if (char.code in 0x00..0x1F) {
                            append("\\u")
                            append(char.code.toString(16).padStart(4, '0'))
                        } else {
                            append(char)
                        }
                    }
                }
            }
        }
        return "\"$escaped\""
    }
}
