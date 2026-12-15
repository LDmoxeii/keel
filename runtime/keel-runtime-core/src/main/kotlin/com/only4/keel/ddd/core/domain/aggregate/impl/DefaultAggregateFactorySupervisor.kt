package com.only4.keel.ddd.core.domain.aggregate.impl

import com.only4.keel.ddd.core.application.AggregatePersistenceIntentRecorder
import com.only4.keel.ddd.core.application.invocation.InvocationKind
import com.only4.keel.ddd.core.application.invocation.InvocationScopeAccessor
import com.only4.keel.ddd.core.domain.aggregate.AggregateFactory
import com.only4.keel.ddd.core.domain.aggregate.AggregateFactorySupervisor
import com.only4.keel.ddd.core.domain.aggregate.AggregateLifecycleInvoker
import com.only4.keel.ddd.core.domain.aggregate.AggregatePayload
import com.only4.keel.ddd.core.domain.identity.IdentityAdmissionCoordinator
import com.only4.keel.ddd.core.domain.identity.IdentityAdmissionKind
import com.only4.keel.ddd.core.share.DomainException
import com.only4.keel.ddd.core.share.misc.resolveGenericTypeClass

/**
 * 默认聚合工厂管理器
 *
 * @author LD_moxeii
 * @date 2025/07/23
 */
class DefaultAggregateFactorySupervisor(
    private val factories: List<AggregateFactory<*, *>>,
    private val persistenceIntents: AggregatePersistenceIntentRecorder,
    private val invocationScopeAccessor: InvocationScopeAccessor,
    private val lifecycleInvoker: AggregateLifecycleInvoker = ReflectiveAggregateLifecycleInvoker(),
    private val identityAdmissionCoordinator: IdentityAdmissionCoordinator =
        IdentityAdmissionCoordinator.NO_OP,
) : AggregateFactorySupervisor {

    private val factoryMap: Map<Class<*>, AggregateFactory<*, *>> by lazy {
        factories.associateBy { factory ->
            resolveGenericTypeClass(factory, 0, AggregateFactory::class.java)
        }
    }

    fun init() {
        factoryMap
    }

    override fun <ENTITY_PAYLOAD : AggregatePayload<ENTITY>, ENTITY : Any> create(entityPayload: ENTITY_PAYLOAD): ENTITY {
        check(invocationScopeAccessor.current() == InvocationKind.COMMAND) {
            "Aggregate Factory requires COMMAND invocation scope; current=${invocationScopeAccessor.current() ?: "NONE"}"
        }
        val factory = factoryMap[entityPayload::class.java]
            ?: throw DomainException("No factory found for payload: ${entityPayload::class.java.name}")

        @Suppress("UNCHECKED_CAST")
        val instance = (factory as AggregateFactory<ENTITY_PAYLOAD, ENTITY>).create(entityPayload)

        identityAdmissionCoordinator.admit(instance, IdentityAdmissionKind.AGGREGATE_ROOT)
        if (persistenceIntents.registerNew(instance)) {
            lifecycleInvoker.onCreate(instance)
        }
        return instance
    }
}
