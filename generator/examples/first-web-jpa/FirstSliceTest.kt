package example.slice

import com.only4.keel.ddd.core.Mediator
import example.slice.application.commands.catalog.LinkItemCmd
import example.slice.domain.aggregates.catalog_item.CatalogItemId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.dao.DataIntegrityViolationException
import java.sql.SQLException
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = ["spring.datasource.url=jdbc:h2:mem:firstSlice"])
class FirstSliceTest {
    @org.springframework.beans.factory.annotation.Autowired
    lateinit var jdbc: org.springframework.jdbc.core.JdbcTemplate

    @LocalServerPort
    private var port: Int = 0

    @Test
    fun hibernateCreatesModelConstraints() {
        val columns = jdbc.query(
            """select column_name, character_maximum_length, is_nullable
               from information_schema.columns where table_name = 'CATALOG_LISTING'""",
        ) { row, _ -> row.getString(1) to (row.getInt(2) to row.getString(3)) }.toMap()
        assertEquals(1000 to "NO", columns["PUBLIC_CODE"])
        assertEquals(12 to "NO", columns["AREA_CODE"])
        assertEquals("NO", columns.getValue("LOCAL_NUMBER").second)
        assertEquals(1000000 to "YES", columns["LISTING_TEXT"])
        val keys = jdbc.query(
            """select k.constraint_name, k.column_name from information_schema.key_column_usage k
               join information_schema.table_constraints t using (constraint_schema, constraint_name)
               where k.table_name = 'CATALOG_LISTING' and t.constraint_type = 'UNIQUE'
               order by k.ordinal_position""",
        ) { row, _ -> row.getString(1) to row.getString(2) }
        assertEquals(
            setOf(listOf("PUBLIC_CODE"), listOf("AREA_CODE", "LOCAL_NUMBER")),
            keys.groupBy({ it.first }, { it.second }).values.toSet(),
        )

        // Bypass application validation; each insert receives a fresh database identity.
        fun insert(code: String?, region: String, number: Int, details: String? = null) {
            assertEquals(1, jdbc.update(
                "insert into catalog_listing(public_code, area_code, local_number, listing_text) values (?, ?, ?, ?)",
                code, region, number, details,
            ))
        }
        fun rejected(state: String, write: () -> Unit) {
            val error = assertThrows<DataIntegrityViolationException> { write() }
            assertEquals(state, (error.mostSpecificCause as SQLException).sqlState)
        }
        val code = "x".repeat(1000)
        val details = "文".repeat(1000000)
        insert(code, "east", 1, details)
        assertEquals(code, jdbc.queryForObject("select public_code from catalog_listing", String::class.java))
        assertEquals(details, jdbc.queryForObject("select listing_text from catalog_listing", String::class.java))
        insert("second", "east", 2)
        insert("third", "west", 1)
        rejected("23505") { insert(code, "west", 2) }
        rejected("23505") { insert("fourth", "east", 1) }
        rejected("23502") { insert(null, "west", 2) }
        rejected("22001") { insert("y" + code, "west", 2) }
        rejected("22001") { insert("fourth", "west", 2, details + "!") }
        assertEquals(3, jdbc.queryForObject("select count(*) from catalog_listing", Int::class.java))
    }

    @Test
    fun postReachesRegisteredHandler() {
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/catalog/items"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("""{"code":"probe"}"""))
            .build()
        val response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode(), response.body())
        assertEquals(17L, jdbc.queryForObject("select id from voucher", Long::class.java))
        val receiptId = jdbc.queryForObject("select id from receipt", Long::class.java)!!
        check(receiptId > 0)
        val itemId = CatalogItemId.of(jdbc.queryForObject("select id from catalog_item", String::class.java)!!)
        assertEquals("created:probe", jdbc.queryForObject("select code from catalog_item", String::class.java))
        val linked = Mediator.commands.send(LinkItemCmd.Request(receiptId, 17L, itemId))
        assertEquals(receiptId, linked.receiptId)
        assertEquals(17L, linked.voucherId)
        assertEquals(1, jdbc.queryForObject(
            "select count(*) from link_record where receipt_id = ? and voucher_id = ? and item_id = ?",
            Int::class.java, receiptId, 17L, itemId.value,
        ))
        assertEquals("""{"code":"handler:command:probe"}""", response.body())
    }
}
