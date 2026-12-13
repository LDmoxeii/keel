package com.only4.keel.plugin.pipeline.core

internal object ApplicationIdentifierPolicyContract {
    fun rejectRetired(value: String, location: String) {
        if (value.trim().equals("identifier.snowflake", ignoreCase = true) ||
            value.trim().equals("snowflake", ignoreCase = true)
        ) {
            throw IllegalArgumentException(
                "unsupported application-side Strong ID strategy: rejected value '$value' at $location; " +
                    "supported application-side strategy: uuid7",
            )
        }
    }
}
