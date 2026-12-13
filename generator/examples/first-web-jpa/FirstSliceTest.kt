package example.slice

import com.only4.keel.ddd.core.Mediator
import example.slice.application.commands.catalog.LinkItemCmd
import example.slice.domain.aggregates.catalog_item.CatalogItemId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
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
