package com.example

import com.example.labs.graph.DijkstraResult
import com.example.labs.graph.GraphEdge
import com.example.labs.graph.GraphEngine
import com.example.labs.graph.GraphModel
import com.example.labs.graph.GraphNode
import com.example.labs.graph.KahnResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphEngineTest {

    @Test
    fun dijkstra_exactShortestPathAndNegativeWeightRejection() {
        val g = GraphModel(
            nodes = listOf(
                GraphNode(0, "S", 0f, 0.5f),
                GraphNode(1, "A", 0.5f, 0.2f),
                GraphNode(2, "B", 0.5f, 0.8f),
                GraphNode(3, "T", 1f, 0.5f)
            ),
            edges = listOf(
                GraphEdge(0, 1, weight = 4),
                GraphEdge(0, 2, weight = 1),
                GraphEdge(2, 1, weight = 2),
                GraphEdge(1, 3, weight = 1),
                GraphEdge(2, 3, weight = 5)
            ),
            directed = true,
            source = 0,
            sink = 3
        )
        val res = GraphEngine.dijkstra(g)
        assertTrue(res is DijkstraResult.Success)
        val ok = res as DijkstraResult.Success
        assertEquals(4, ok.distances[3])
        assertEquals(listOf(0, 2, 1, 3), ok.path)

        val trap = GraphEngine.negativeEdgeTrapGraph()
        val rejected = GraphEngine.dijkstra(trap)
        assertTrue(rejected is DijkstraResult.NegativeWeightError)
    }

    @Test
    fun negativeEdgeTrap_bellmanFordBeatsGreedyDijkstra() {
        val trap = GraphEngine.negativeEdgeTrapGraph()
        val bf = GraphEngine.bellmanFord(trap, source = 0, target = 3)
        val greedyCost = GraphEngine.unsafeGreedyDijkstraCostForTrap(trap, source = 0, target = 3)
        assertFalse(bf.hasNegativeCycle)
        assertEquals(2, bf.distances[3])
        assertEquals(listOf(0, 2, 1, 3), bf.path)
        assertEquals(4, greedyCost)
        assertTrue(bf.distances[3] < greedyCost)
    }

    @Test
    fun kahn_validDagAndCycleDetection() {
        val dag = GraphEngine.generateSeededGraph(seed = 101L, directed = true, forceCycle = false)
        val dagRes = GraphEngine.topologicalSortKahn(dag)
        assertTrue(dagRes is KahnResult.Success)
        val order = (dagRes as KahnResult.Success).order
        assertEquals(dag.nodes.size, order.size)
        val pos = order.withIndex().associate { it.value to it.index }
        for (e in dag.edges) {
            assertTrue("Edge ${e.u}->${e.v} violates topological order", pos[e.u]!! < pos[e.v]!!)
        }

        val cyclic = GraphEngine.generateSeededGraph(seed = 101L, directed = true, forceCycle = true)
        val cycRes = GraphEngine.topologicalSortKahn(cyclic)
        assertTrue(cycRes is KahnResult.CycleDetected)
        val cyc = cycRes as KahnResult.CycleDetected
        assertTrue(cyc.processed.size < cyclic.nodes.size)
        assertTrue(cyc.remaining.isNotEmpty())
    }

    @Test
    fun edmondsKarp_maxFlowEqualsMinCutAcrossMultipleGraphs() {
        for (seed in listOf(11L, 42L, 99L, 2026L, 7777L)) {
            val g = GraphEngine.generateSeededGraph(seed = seed, directed = true, forceCycle = false)
            val mf = GraphEngine.edmondsKarp(g)
            assertTrue("Max-Flow != Min-Cut for seed $seed", mf.maxFlowEqualsMinCut)
            assertEquals(mf.maxFlow, mf.minCutCapacity)
            assertTrue(g.source in mf.minCutS)
            assertTrue(g.sink in mf.minCutT)
        }
    }
}
