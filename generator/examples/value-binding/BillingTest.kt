package example.billing

import example.billing.domain.aggregates.bill.Bill
import example.billing.domain.aggregates.bill.Money
import example.billing.domain.aggregates.bill.Quote
import example.billing.domain.aggregates.refund.Money as RefundMoney
import example.billing.domain.aggregates.refund.Refund
import example.billing.domain.shared.Money as SharedMoney
import org.hibernate.cfg.Configuration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.sql.DriverManager
import java.time.Instant

class BillingTest {
    @Test
    fun roundTripAgainstRenderedSchema() {
        val url = "jdbc:h2:mem:billing"
        val quote = Quote(Money("12345678901234.50".toBigDecimal(), null, "CNY"), Discount("0.10".toBigDecimal()), Instant.EPOCH)
        assertEquals("11111111011111.0500".toBigDecimal(), quote.discount.apply(quote.price.amount))
        val bill = Bill(quote.price, SharedMoney(6))
        val refund = Refund(RefundMoney(123))
        DriverManager.getConnection(url).use { jdbc ->
            val sql = checkNotNull(javaClass.getResource("/schema.sql")).readText()
            jdbc.createStatement().use { statement -> statement.execute(sql) }
            Configuration()
                .addAnnotatedClass(Bill::class.java)
                .addAnnotatedClass(Refund::class.java)
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.hbm2ddl.auto", "validate")
                .buildSessionFactory().use { factory ->
                    factory.inTransaction { session ->
                        session.persist(bill)
                        session.persist(refund)
                    }
                    jdbc.createStatement().use { statement ->
                        statement.executeQuery("select total from bill").use { rows ->
                            check(rows.next())
                            val json = rows.getString(1)
                            check("\"amount\":12345678901234.50" in json && "\"currency\":\"CNY\"" in json) { json }
                        }
                    }
                    factory.inTransaction { session ->
                        val loaded = session.find(Bill::class.java, bill.id)
                        assertEquals(quote.price, loaded.total)
                        assertEquals("CNY 12345678901234.50", loaded.total.label())
                        assertEquals(SharedMoney(6), loaded.tax)
                        val returned = session.find(Refund::class.java, refund.id)
                        assertEquals(RefundMoney(123), returned.total)
                        assertNull(returned.tax)
                    }
                }
        }
    }
}
