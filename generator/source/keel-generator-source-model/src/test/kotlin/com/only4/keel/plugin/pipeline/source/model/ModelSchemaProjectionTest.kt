package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.ModelPaths
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModelSchemaProjectionTest {

    private fun examplesDir(): Path = Path.of("..", "..", "..", "model", "examples")
        .toAbsolutePath()
        .normalize()

    private fun load() = KeelModelLoader.load(
        ModelPaths(
            examplesDir(),
            listOf(
                "_shared.model.yaml",
                "website-customer.model.yaml",
                "website-demand.model.yaml",
                "website-demand.api.model.yaml",
            ),
        ),
    )

    @Test
    fun `aggregates become tables with primary key allocation and reference`() {
        val snapshot = ModelSchemaProjection.project(load())

        assertEquals(
            listOf("website_customer", "website_demand"),
            snapshot.tables.map { it.tableName }.sorted(),
        )
        val customer = snapshot.tables.single { it.tableName == "website_customer" }
        assertEquals(listOf("id"), customer.primaryKey)
        assertNull(customer.columns.single { it.name == "id" }.allocation)
        assertTrue(customer.uniqueConstraints.isEmpty())
        assertTrue(customer.columns.none { it.name == "tenant_id" })

        val demand = snapshot.tables.single { it.tableName == "website_demand" }
        val customerId = demand.columns.single { it.name == "customer_id" }
        assertEquals("WebsiteCustomer", customerId.references)
        assertEquals("VARCHAR", customerId.dbType)
        assertEquals(36, customerId.columnSize)
    }

    @Test
    fun `descriptions containing retired markers stay descriptive and structured fields remain authoritative`() {
        val source = load()
        val customer = source.aggregates.getValue("WebsiteCustomer")
        val demand = source.aggregates.getValue("WebsiteDemand")
        val tenantDescription = "Tenant scope @Managed=retired"
        val referenceDescription = "Customer reference @RefAggregate=Other @RefId=OtherId"
        val plainDescription = "Ordinary note @Managed=scope.tenant"
        val model = KeelModel(
            project = source.project,
            contexts = source.contexts,
            aggregates = source.aggregates + mapOf(
                customer.name to customer.copy(
                    fields = customer.fields + mapOf(
                        "tenantId" to com.only4.keel.model.loader.FieldSpec(
                            name = "tenantId",
                            type = com.only4.keel.model.loader.FieldType.Named("long"),
                            description = tenantDescription,
                        ),
                        "companyName" to customer.fields.getValue("companyName").copy(description = plainDescription),
                    ),
                    unique = listOf(com.only4.keel.model.loader.UniqueSpec(listOf("tenantId", "companyName"))),
                ),
                demand.name to demand.copy(
                    fields = demand.fields + mapOf(
                        "customerId" to demand.fields.getValue("customerId").copy(description = referenceDescription),
                    ),
                ),
            ),
            operations = source.operations,
            events = source.events,
            endpoints = source.endpoints,
            types = source.types,
            sources = source.sources,
        )

        val snapshot = ModelSchemaProjection.project(model)
        val columns = snapshot.tables.single { it.tableName == "website_customer" }.columns
        val tenant = columns.single { it.name == "tenant_id" }
        val plain = columns.single { it.name == "company_name" }
        val customerId = snapshot.tables.single { it.tableName == "website_demand" }
            .columns.single { it.name == "customer_id" }

        assertTrue(tenant.nullable)
        assertEquals(
            listOf("tenant_id", "company_name"),
            snapshot.tables.single { it.tableName == "website_customer" }.uniqueConstraints.single().columns,
        )
        assertEquals(tenantDescription, tenant.comment)
        assertNull(tenant.allocation)
        assertEquals(plainDescription, plain.comment)
        assertNull(plain.allocation)
        assertNull(plain.references)
        assertEquals(referenceDescription, customerId.comment)
        assertEquals("WebsiteCustomer", customerId.references)
    }

    @Test
    fun `enum field keeps declared type binding`() {
        val demand = ModelSchemaProjection.project(load())
            .tables.single { it.tableName == "website_demand" }

        val status = demand.columns.single { it.name == "status" }
        assertEquals("DemandStatus", status.typeBinding)
        assertEquals("DemandStatus", status.kotlinType)
    }
}
