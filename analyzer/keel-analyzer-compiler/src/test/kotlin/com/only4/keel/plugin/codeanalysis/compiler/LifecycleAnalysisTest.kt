package com.only4.keel.plugin.codeanalysis.compiler

import com.tschuchort.compiletesting.SourceFile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LifecycleAnalysisTest {
    @Test
    fun `only public no argument members and conventional fallback extensions receive lifecycle edges`() {
        fun source(name: String, body: String) = SourceFile.kotlin("$name.kt", body.trimIndent())
        val output = compileWithCap4kPlugin(listOf(
            source("Entity", "package jakarta.persistence; annotation class Entity"),
            source("Event", "package com.only4.keel.ddd.core.domain.event.annotation; annotation class DomainEvent"),
            source("Handler", "package com.only4.keel.ddd.core.application.command; interface CommandHandler<T>"),
            source("Factory", """
                package com.only4.keel.ddd.core.domain.aggregate
                interface AggregateFactorySupervisor { fun <T> create(payload: T): T }
            """),
            source("Repo", """
                package com.only4.keel.ddd.core.domain.repo
                class Predicate<T>
                interface RepositorySupervisor { fun <T> remove(predicate: Predicate<T>) }
            """),
            source("Entities", """
                package demo
                import jakarta.persistence.Entity
                import com.only4.keel.ddd.core.domain.repo.*
                import com.only4.keel.ddd.core.domain.aggregate.AggregateFactorySupervisor
                import com.only4.keel.ddd.core.application.command.CommandHandler
                @Entity class Member { fun onCreate() {} }
                @com.only4.keel.ddd.core.domain.event.annotation.DomainEvent class Created
                @com.only4.keel.ddd.core.domain.event.annotation.DomainEvent class Deleted
                open class Parent { open fun onCreate() { Created() } }
                @Entity class Child : Parent()
                @Entity class Sibling : Parent() {
                    override fun onCreate() {}
                    fun onDeleted() {}
                }
                @Entity class Extension
                @Entity class Both { fun onCreate() {} }
                @Entity class Missing {
                    private fun onCreate() {}
                    fun onDeleted(reason: String) {}
                }
                fun Missing.onCreate() {}
                @com.only4.keel.ddd.core.domain.event.annotation.DomainEvent class Shadowed
                class Request
                class Handler : CommandHandler<Request> {
                    fun handle(factory: AggregateFactorySupervisor, repo: RepositorySupervisor) {
                        factory.create(Member())
                        factory.create(Child())
                        repo.remove(Predicate<Child>())
                        factory.create(Sibling())
                        repo.remove(Predicate<Sibling>())
                        factory.create(Extension())
                        factory.create(Both())
                        factory.create(Missing())
                        repo.remove(Predicate<Extension>())
                        repo.remove(Predicate<Missing>())
                    }
                }
            """),
            source("ExtensionBehavior", """
                package demo
                fun Extension.onCreate() {}
                fun Extension.onDeleted() {}
            """),
            source("ParentBehavior", "package demo; fun Parent.onDeleted() { Deleted() }"),
            source("BothBehavior", "package demo; fun Both.onCreate() { Shadowed() }"),
        ))
        val rels = output.resolve("rels.json").toFile().readText()
        val targets = Regex(""""toId":"demo.([^"]+)","type":"CommandHandlerToEntityMethod"""").findAll(rels)
            .map { it.groupValues[1] }.toList()
        assertEquals(listOf("Both::onCreate", "Child::onCreate", "Child::onDeleted", "Extension::onCreate", "Extension::onDeleted", "Member::onCreate",
            "Sibling::onCreate", "Sibling::onDeleted"),
            targets.filter { "::on" in it }.sorted(), rels)
        assertFalse(rels.contains(""""fromId":"demo.Both::onCreate","toId":"demo.Shadowed""""), rels)
        assertFalse(rels.contains(""""fromId":"demo.Sibling::onCreate","toId":"demo.Created""""), rels)
        assertFalse(rels.contains(""""fromId":"demo.Sibling::onDeleted","toId":"demo.Deleted""""), rels)
        assertTrue(rels.contains(""""fromId":"demo.Child::onCreate","toId":"demo.Created","type":"EntityMethodToDomainEvent""""), rels)
        assertTrue(rels.contains(""""fromId":"demo.Child::onDeleted","toId":"demo.Deleted","type":"EntityMethodToDomainEvent""""), rels)
    }
}
