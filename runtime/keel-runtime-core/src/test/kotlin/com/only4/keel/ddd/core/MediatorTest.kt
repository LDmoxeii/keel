package com.only4.keel.ddd.core

import com.only4.keel.ddd.core.application.context.DefaultExecutionContextManager
import com.only4.keel.ddd.core.application.context.ExecutionContextElement
import com.only4.keel.ddd.core.application.context.ExecutionContextKey
import com.only4.keel.ddd.core.application.context.ExecutionContextSnapshot
import com.only4.keel.ddd.core.domain.id.IdentifierGenerator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import kotlin.reflect.KClass
import org.springframework.context.support.GenericApplicationContext

class MediatorTest {
    @Test
    fun `mediator exposes configured identifier capability without a mediator instance`() {
        MediatorSupport.configure(RecordingIdentifierGenerator)
        try {
            assertEquals("order-id", Mediator.identifiers.next("order-id", String::class))
            val methodNames = Mediator::class.java.methods.map { it.name }.toSet()
            assertFalse("getInstance" in methodNames)
            assertFalse("getCmd" in methodNames)
            assertFalse("getRepo" in methodNames)
        } finally {
            MediatorSupport.release(RecordingIdentifierGenerator)
        }
    }

    @Test
    fun `mediator exposes typed execution context operations`() {
        val manager = DefaultExecutionContextManager()
        val context = GenericApplicationContext().apply {
            beanFactory.registerSingleton("executionContextManager", manager)
            refresh()
        }
        val actorKey = ExecutionContextKey("actor", Actor::class.java)
        val initial = ExecutionContextSnapshot.builder().put(actorKey, Actor("alice")).build()
        MediatorSupport.configure(context)

        try {
            val outer = Mediator.executionContext.install(initial)
            try {
                assertEquals("alice", Mediator.executionContext.current()[actorKey]?.name)
                assertEquals(
                    "bob",
                    Mediator.executionContext.withDerived(
                        configure = { replace(actorKey, Actor("bob")) },
                        block = { Mediator.executionContext.current()[actorKey]?.name },
                    ),
                )
                assertEquals("alice", Mediator.executionContext.current()[actorKey]?.name)
            } finally {
                outer.close()
            }
        } finally {
            MediatorSupport.release(context)
            context.close()
        }
    }

    private data class Actor(val name: String) : ExecutionContextElement

    private object RecordingIdentifierGenerator : IdentifierGenerator {
        override fun <T : Any> next(strategy: String, type: KClass<T>): T {
            @Suppress("UNCHECKED_CAST")
            return strategy as T
        }
    }
}
