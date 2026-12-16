package com.only4.keel.ddd.runtime.query

import com.only4.keel.ddd.application.JpaQueryExecution
import com.only4.keel.ddd.application.JpaUnitOfWork
import com.only4.keel.ddd.core.application.async.AsyncOverloadStrategy
import com.only4.keel.ddd.core.application.async.BoundedApplicationAsyncExecutor
import com.only4.keel.ddd.core.application.command.Command
import com.only4.keel.ddd.core.application.command.CommandHandler
import com.only4.keel.ddd.core.application.command.impl.DefaultCommandSupervisor
import com.only4.keel.ddd.core.application.context.DefaultExecutionContextManager
import com.only4.keel.ddd.core.application.context.ExecutionContextPropagation
import com.only4.keel.ddd.core.application.context.ExecutionContextSnapshot
import com.only4.keel.ddd.core.application.invocation.DefaultInvocationScopeManager
import com.only4.keel.ddd.core.application.invocation.InvocationKind
import com.only4.keel.ddd.core.application.invocation.InvocationNotAllowedException
import com.only4.keel.ddd.core.application.invocation.InvocationPolicy
import com.only4.keel.ddd.core.application.query.Query
import com.only4.keel.ddd.core.application.query.QueryHandler
import com.only4.keel.ddd.core.application.query.impl.DefaultQuerySupervisor
import com.only4.keel.ddd.core.domain.aggregate.AggregateFactory
import com.only4.keel.ddd.core.domain.aggregate.AggregatePayload
import com.only4.keel.ddd.core.domain.aggregate.AggregateRootCatalog
import com.only4.keel.ddd.core.domain.aggregate.impl.DefaultAggregateFactorySupervisor
import com.only4.keel.ddd.core.domain.event.ReliableDomainEventProvider
import com.only4.keel.ddd.core.domain.event.annotation.DomainEvent
import com.only4.keel.ddd.core.domain.event.impl.Cap4kEventHandlerDescriptorResolver
import com.only4.keel.ddd.core.domain.event.impl.Cap4kEventHandlerRegistry
import com.only4.keel.ddd.core.domain.event.impl.Cap4kEventListenerFactory
import com.only4.keel.ddd.core.domain.event.impl.DefaultDomainEventInterceptorManager
import com.only4.keel.ddd.core.domain.event.impl.DefaultDomainEventSupervisor
import com.only4.keel.ddd.core.domain.event.impl.DefaultEventHandlerDispatcher
import com.only4.keel.ddd.core.domain.event.impl.DefaultReliableEventDeliveryContextManager
import com.only4.keel.ddd.core.domain.event.impl.EventListenerInvocationException
import com.only4.keel.ddd.domain.repo.AbstractJpaRepository
import com.only4.keel.ddd.domain.repo.JpaPredicate
import com.only4.keel.ddd.domain.repo.impl.DefaultRepositorySupervisor
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.Id
import org.hibernate.FlushMode
import org.hibernate.engine.spi.SessionImplementor
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.event.EventListener
import org.springframework.transaction.TransactionException
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

@Entity
open class Payment(@field:Id open val id: Long) {
    open var reserved = 0
        protected set

    fun reserve(amount: Int) {
        reserved += amount
    }
}

open class Payments(em: EntityManager) : AbstractJpaRepository<Payment, Long>(Payment::class.java, em)
data class NewPayment(val id: Long) : AggregatePayload<Payment>
class PaymentFactory : AggregateFactory<NewPayment, Payment> {
    override fun create(entityPayload: NewPayment) = Payment(entityPayload.id)
}

@Entity
open class Registration(@field:Id open val id: Long)

@DomainEvent data class Requested(val id: Long)
@DomainEvent(persist = true) data class Reserved(val id: Long)
@DomainEvent data class Completed(val id: Long)

class Reactions(private val em: EntityManager) {
    lateinit var request: (Long) -> Unit
    var fail = false

    @EventListener
    fun on(event: Requested) = request(event.id)

    @EventListener
    fun on(event: Completed) {
        check(em.find(Registration::class.java, event.id) != null) { "missing registration" }
        check(!fail) { "completion failed: ${event.id}" }
    }
}

@DataJpaTest(properties = ["spring.jpa.open-in-view=false"])
@Import(QueryIsolationJpaTest.Config::class, Payments::class, Reactions::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class QueryIsolationJpaTest {
    @SpringBootApplication
    @EntityScan(basePackageClasses = [Payment::class])
    class App

    class Config {
        @Bean fun scopes() = DefaultInvocationScopeManager()
        @Bean fun contexts() = DefaultExecutionContextManager()
        @Bean fun registry() = Cap4kEventHandlerRegistry()
        @Bean fun listeners(registry: Cap4kEventHandlerRegistry, scopes: DefaultInvocationScopeManager) =
            Cap4kEventListenerFactory(Cap4kEventHandlerDescriptorResolver(), registry, scopes)

        @Bean
        fun events(registry: Cap4kEventHandlerRegistry, ctx: DefaultExecutionContextManager, em: EntityManager) =
            DefaultDomainEventSupervisor(
                DefaultDomainEventInterceptorManager(emptyList()), DefaultEventHandlerDispatcher(registry),
                reliableDomainEventProvider = object : ReliableDomainEventProvider {
                    override fun publish(eventPayload: Any, schedule: LocalDateTime, executionContext: ExecutionContextSnapshot) {
                        em.persist(Registration((eventPayload as Reserved).id))
                    }
                },
                executionContextAccessor = ctx,
                reliableEventDeliveryContextScopeManager = DefaultReliableEventDeliveryContextManager(ctx, ctx),
            )

        @Bean fun uow(events: DefaultDomainEventSupervisor) = JpaUnitOfWork(events)
        @Bean fun reads() = JpaQueryExecution()
    }

    @Autowired lateinit var em: EntityManager
    @Autowired lateinit var events: DefaultDomainEventSupervisor
    @Autowired lateinit var uow: JpaUnitOfWork
    @Autowired lateinit var reads: JpaQueryExecution
    @Autowired lateinit var scopes: DefaultInvocationScopeManager
    @Autowired lateinit var contexts: DefaultExecutionContextManager
    @Autowired lateinit var reactions: Reactions
    @Autowired lateinit var payments: Payments

    private val id = sequence.incrementAndGet()
    private val executor = BoundedApplicationAsyncExecutor(1, 1, AsyncOverloadStrategy.CALLER_RUNS, "query-test")
    private lateinit var repo: DefaultRepositorySupervisor
    private lateinit var commands: DefaultCommandSupervisor
    private lateinit var queries: DefaultQuerySupervisor
    private lateinit var outer: SessionImplementor
    private val caller = Thread.currentThread()
    private var worker = false
    private lateinit var written: Payment
    private var preloaded: Payment? = null
    private var observed: Payment? = null
    private var result: Int? = null

    enum class Path { NONE, PRELOAD, FIRST, WORKER, SATURATED }
    data class Start(val preload: Boolean, val direct: Boolean = false) : Command<Unit>
    data class Reserve(val id: Long) : Command<Int>
    data class Read(val mutate: Boolean = false, val nested: Boolean = false, val emit: Boolean = false) : Query<Int>

    private fun load() = checkNotNull(repo.findOne(JpaPredicate.byId(Payment::class.java, id)))
    private fun session() = em.unwrap(SessionImplementor::class.java)

    @BeforeEach
    fun prepare() {
        uow.execute { uow.registerNew(Payment(id)) }
        repo = DefaultRepositorySupervisor(listOf(payments), uow, scopes, AggregateRootCatalog { it == Payment::class.java })
        val factory = DefaultAggregateFactorySupervisor(listOf(PaymentFactory()), uow, scopes)
        val policy = InvocationPolicy(scopes)
        val read = object : QueryHandler<Read, Int> {
            override fun handle(query: Read): Int {
                assertEquals(InvocationKind.QUERY, scopes.current())
                assertTrue(reads.active)
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive())
                worker = Thread.currentThread() !== caller
                val joined = ::outer.isInitialized && !worker
                assertEquals(joined, uow.active)
                assertEquals(!joined, TransactionSynchronizationManager.isCurrentTransactionReadOnly())
                if (joined) assertSame(outer, session())
                // The outer insert has been flushed for the event frontier, but is not committed.
                assertEquals(joined, em.find(Payment::class.java, -id) != null)
                assertEquals(FlushMode.MANUAL, session().hibernateFlushMode)
                val payment = load()
                assertFalse(session().isReadOnly(payment))
                if (query.nested) {
                    val value = queries.ask(query.copy(nested = false))
                    assertSame(payment, observed)
                    return value
                }
                observed = payment
                if (query.mutate) payment.reserve(1)
                if (query.emit) events.attach(Reserved(payment.id), payment)
                return payment.reserved
            }
        }
        queries = DefaultQuerySupervisor(
            listOf(read), emptyList(), null, policy, scopes, contexts,
            ExecutionContextPropagation(contexts, contexts), executor, { reads },
        ).apply { init() }
        val start = object : CommandHandler<Start, Unit> {
            override fun handle(command: Start) {
                outer = session()
                if (command.preload) preloaded = load()
                val other = factory.create(NewPayment(-id))
                events.attach(Requested(id), other)
                if (command.direct) queries.ask(Read())
            }
        }
        val reserve = object : CommandHandler<Reserve, Int> {
            override fun handle(command: Reserve): Int {
                written = load()
                assertFalse(session().isDefaultReadOnly)
                assertFalse(session().isReadOnly(written))
                written.reserve(70)
                events.attach(Reserved(command.id), written)
                events.attach(Completed(command.id), written)
                return written.reserved
            }
        }
        commands = DefaultCommandSupervisor(listOf(start, reserve), emptyList(), null, { uow }, policy, scopes)
            .apply { init() }
        reactions.fail = false
    }

    @AfterEach
    fun cleanup() {
        executor.close()
        assertFalse(reads.active)
        assertFalse(uow.active)
        assertNull(scopes.current())
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive())
    }

    private fun assertCommitted(amount: Int, other: Boolean, registered: Boolean) {
        uow.execute {
            if (::outer.isInitialized) assertNotSame(outer, session())
            assertEquals(amount, em.find(Payment::class.java, id).reserved)
            assertEquals(other, em.find(Payment::class.java, -id) != null)
            assertEquals(registered, em.find(Registration::class.java, id) != null)
        }
    }

    private fun <T> saturated(block: () -> T): T {
        val gate = CountDownLatch(1)
        val started = CountDownLatch(1)
        executor.submit { started.countDown(); gate.await(30, TimeUnit.SECONDS) }
        return try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            executor.submit { Unit }
            block()
        } finally {
            gate.countDown()
        }
    }

    @ParameterizedTest
    @EnumSource(Path::class)
    fun `event query cannot change the result of a subsequent command`(path: Path) {
        reactions.request = {
            assertEquals(InvocationKind.DOMAIN_EVENT_HANDLER, scopes.current())
            assertSame(outer, session())
            val value = when (path) {
                Path.NONE -> null
                Path.PRELOAD, Path.FIRST -> queries.ask(Read())
                Path.WORKER -> queries.askAsync(Read()).toCompletableFuture().get(5, TimeUnit.SECONDS)
                Path.SATURATED -> saturated { queries.askAsync(Read()).toCompletableFuture().get(5, TimeUnit.SECONDS) }
            }
            if (path != Path.NONE) assertEquals(0, value)
            assertEquals(path == Path.WORKER, worker)
            assertFalse(reads.active)
            assertEquals(InvocationKind.DOMAIN_EVENT_HANDLER, scopes.current())
            result = commands.send(Reserve(it))
            if (path == Path.PRELOAD) assertSame(preloaded, written)
            if (path == Path.WORKER) assertNotSame(observed, written)
            else if (path != Path.NONE) assertSame(observed, written)
        }
        commands.send(Start(path == Path.PRELOAD))
        assertEquals(70, result)
        assertCommitted(70, other = true, registered = true)
    }

    @Test
    fun `query restores an existing read only default without poisoning the first load`() {
        reactions.request = {
            outer.isDefaultReadOnly = true
            try {
                assertEquals(0, queries.ask(Read()))
                assertTrue(outer.isDefaultReadOnly)
                assertFalse(outer.isReadOnly(observed))
            } finally {
                outer.isDefaultReadOnly = false
            }
            result = commands.send(Reserve(it))
            assertSame(observed, written)
        }
        commands.send(Start(false))
        assertEquals(70, result)
        assertCommitted(70, other = true, registered = true)
    }

    @Test
    fun `query sees prior unflushed command change and must not reject it`() {
        reactions.request = {
            assertEquals(70, commands.send(Reserve(it)))
            assertEquals(70, queries.ask(Read(nested = true)))
            assertFalse(session().isReadOnly(written))
        }
        commands.send(Start(false))
        assertCommitted(70, other = true, registered = true)
    }

    @Test
    fun `query cannot change the same field already changed by a command`() {
        reactions.request = {
            result = commands.send(Reserve(it))
            queries.ask(Read(mutate = true, nested = true))
        }
        val error = assertThrows(EventListenerInvocationException::class.java) { commands.send(Start(false)) }
        assertTrue(error.cause?.message.orEmpty().contains("Payment"), error.cause?.message)
        assertEquals(70, result)
        assertCommitted(0, other = false, registered = false)
    }

    @Test
    fun `independent single root command commits and query navigation is read only`() {
        assertEquals(70, commands.send(Reserve(id)))
        assertEquals(70, queries.ask(Read(nested = true)))
        assertCommitted(70, other = false, registered = true)
    }

    @Test
    fun `read only violation fails independent and nested queries`() {
        for (nested in listOf(false, true)) {
            val error = assertThrows(IllegalStateException::class.java) { queries.ask(Read(mutate = true, nested)) }
            assertTrue(error.message.orEmpty().contains("Payment"), error.message)
            assertFalse(reads.active)
            assertNull(scopes.current())
            assertCommitted(0, other = false, registered = false)
        }
    }

    @ParameterizedTest
    @EnumSource(Path::class, names = ["NONE"], mode = EnumSource.Mode.EXCLUDE)
    fun `query mutation propagates through listener and rolls back outer write`(path: Path) {
        reactions.request = {
            val read = Read(mutate = true)
            when (path) {
                Path.WORKER -> queries.askAsync(read)
                Path.SATURATED -> saturated { queries.askAsync(read) }
                else -> queries.ask(read)
            }
        }
        val error = assertThrows(EventListenerInvocationException::class.java) { commands.send(Start(path == Path.PRELOAD)) }
        assertTrue(error.cause is IllegalStateException)
        assertTrue(error.cause?.message.orEmpty().contains("Payment"), error.cause?.message)
        assertCommitted(0, other = false, registered = false)
    }

    @Test
    fun `query cannot attach a reliable event to the outer command`() {
        reactions.request = { queries.ask(Read(emit = true)) }
        val error = assertThrows(EventListenerInvocationException::class.java) { commands.send(Start(false)) }
        assertTrue(error.cause?.message.orEmpty().contains("Query"), error.cause?.message)
        assertCommitted(0, other = false, registered = false)
    }

    @Test
    fun `a caught query violation cannot leak into a subsequent legal command`() {
        reactions.request = {
            assertThrows(IllegalStateException::class.java) { queries.ask(Read(mutate = true)) }
            result = commands.send(Reserve(it))
        }
        assertThrows(TransactionException::class.java) { commands.send(Start(true)) }
        assertTrue(::written.isInitialized)
        assertCommitted(0, other = false, registered = false)
    }

    @Test
    fun `command to query is still forbidden`() {
        assertThrows(InvocationNotAllowedException::class.java) { commands.send(Start(false, direct = true)) }
        assertCommitted(0, other = false, registered = false)
    }

    @Test
    fun `later frontier failure rolls back both writes and reliable registration`() {
        reactions.fail = true
        reactions.request = {
            queries.ask(Read())
            result = commands.send(Reserve(it))
        }
        val error = assertThrows(EventListenerInvocationException::class.java) { commands.send(Start(false)) }
        assertEquals("completion failed: $id", error.cause?.message)
        assertEquals(70, result)
        assertCommitted(0, other = false, registered = false)
    }

    companion object {
        private val sequence = AtomicLong()
    }
}
