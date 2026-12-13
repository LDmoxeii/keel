package com.only4.keel.development

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PropagationClosureTest {
    @Test
    fun allThreeNodeGraphsAndSeedSetsMatchIndependentReachability() {
        val nodes = listOf("a", "b", "c")
        val pairs = nodes.flatMap { a -> nodes.map { b -> a to b } }
        // 穷举全部 512 种有向图，覆盖自环、环路、互不连通的节点和多条路径汇合的情况。
        for (graph in 0 until (1 shl pairs.size)) {
            val arcs = pairs.filterIndexed { i, _ -> graph and (1 shl i) != 0 }
            val edges = arcs.map { (a, b) -> CapabilityContractDependency(a, b, CapabilityContractRelation.PROPAGATES_TO) }
            // 三个节点中，起点集合以外的可达节点都能通过一条或两条边到达。
            for (mask in 0..7) {
                val seeds = nodes.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
                val expected = (nodes - seeds.toSet()).filter { target ->
                    seeds.any { start ->
                        (start to target) in arcs || nodes.any { middle ->
                            (start to middle) in arcs && (middle to target) in arcs
                        }
                    }
                }
                val actual = CapabilityContractGraph.transitiveTargets(seeds, edges)
                assertEquals(expected, actual, "graph=$graph seeds=$seeds")
                assertEquals(emptyList<String>(), CapabilityContractGraph.transitiveTargets(seeds + actual, edges))
            }
        }
    }
}
