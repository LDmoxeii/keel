package com.only4.keel.ddd.core.domain.repo.impl.lifecycle

open class TestEntityWithMemberAndBehaviorHooks {
    var memberCreateCallCount = 0
    var behaviorCallCount = 0

    fun onDeleted(): Unit = error("member failed")

    fun onCreate() {
        memberCreateCallCount++
    }
}
