package example.billing

import java.math.BigDecimal

data class Discount(val rate: BigDecimal) {
    fun apply(amount: BigDecimal) = amount * (BigDecimal.ONE - rate)
}
