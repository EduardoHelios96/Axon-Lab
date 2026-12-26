package com.example.labs.graph

import java.util.ArrayDeque
import java.util.PriorityQueue
import kotlin.random.Random

/**
 * Pure Kotlin JVM Graph Algorithms & Network Flow engine (0 android.*, 0 org.json.*).
 * Covers Dijkstra shortest path (with negative-weight rejection), Bellman-Ford trap proof,
 * Kahn's topological sort / cycle detection, and Edmonds-Karp Max-Flow / Min-Cut.
 */
data class GraphNode(
    val id: Int,
    val label: String,
    val x: Float,
    val y: Float
)

data class GraphEdge(
    val u: Int,
    val v: Int,
    val weight: Int,
    val capacity: Int = weight.coerceAtLeast(1)
)

data class GraphModel(
    val nodes: List<GraphNode>,
    val edges: List<GraphEdge>,
    val directed: Boolean = true,
    val source: Int = 0,
    val sink: Int = nodes.lastIndex.coerceAtLeast(0)
)

data class DijkstraStep(
    val poppedNode: Int,
    val relaxedEdge: Pair<Int, Int>?,
    val distancesSnapshot: List<Int>
)

sealed class DijkstraResult {
    data class Success(
        val distances: IntArray,
        val parents: IntArray,
        val path: List<Int>,
        val trace: List<DijkstraStep>
    ) : DijkstraResult()

    data class NegativeWeightError(val edge: GraphEdge) : DijkstraResult()
}

data class BellmanFordResult(
    val distances: IntArray,
    val parents: IntArray,
    val path: List<Int>,
    val hasNegativeCycle: Boolean
)

data class KahnStep(
    val poppedNode: Int,
    val inDegreesSnapshot: List<Int>
)

sealed class KahnResult {
    data class Success(
        val order: List<Int>,
        val trace: List<KahnStep>
    ) : KahnResult()

    data class CycleDetected(
        val processed: List<Int>,
        val remaining: List<Int>,
        val trace: List<KahnStep>
    ) : KahnResult()
}

data class AugmentingStep(
    val path: List<Int>,
    val bottleneck: Int,
    val cumulativeFlow: Int
)

data class MaxFlowResult(
    val maxFlow: Int,
    val flowMatrix: Array<IntArray>,
    val capacityMatrix: Array<IntArray>,
    val augmentingPaths: List<AugmentingStep>,
    val minCutS: Set<Int>,
    val minCutT: Set<Int>,
    val cutEdges: List<GraphEdge>,
    val minCutCapacity: Int
) {
    val maxFlowEqualsMinCut: Boolean get() = maxFlow == minCutCapacity
}

enum class GraphChallengeKind {
    DIJKSTRA_PATH,
    DAG_OR_CYCLE,
    MIN_CUT_CAPACITY
}

data class GraphExamQuestion(
    val seed: Long,
    val kind: GraphChallengeKind,
    val conceptTag: String,
    val graph: GraphModel,
    val promptEs: String,
    val promptEn: String,
    val optionsEs: List<String>,
    val optionsEn: List<String>,
    val correctOptionIndex: Int,
    val derivationEs: String,
    val derivationEn: String
) {
    fun prompt(isSpanish: Boolean): String = if (isSpanish) promptEs else promptEn
    fun options(isSpanish: Boolean): List<String> = if (isSpanish) optionsEs else optionsEn
    fun derivation(isSpanish: Boolean): String = if (isSpanish) derivationEs else derivationEn
}

object GraphEngine {

    const val INF: Int = Int.MAX_VALUE / 4

    fun generateSeededGraph(seed: Long, directed: Boolean = true, forceCycle: Boolean = false): GraphModel {
        val rng = Random(seed)
        val nodeCount = 5 + rng.nextInt(3) // 5..7 nodes
        val layout = when (nodeCount) {
            5 -> listOf(
                0.10f to 0.50f, 0.36f to 0.22f, 0.36f to 0.78f,
                0.66f to 0.50f, 0.90f to 0.50f
            )
            6 -> listOf(
                0.10f to 0.50f, 0.35f to 0.20f, 0.35f to 0.80f,
                0.65f to 0.20f, 0.65f to 0.80f, 0.90f to 0.50f
            )
            else -> listOf(
                0.08f to 0.50f, 0.30f to 0.20f, 0.30f to 0.80f,
                0.52f to 0.50f, 0.72f to 0.20f, 0.72f to 0.80f, 0.92f to 0.50f
            )
        }
        val labels = listOf("S", "A", "B", "C", "D", "E", "T")
        val nodes = (0 until nodeCount).map { i ->
            val lbl = if (i == nodeCount - 1) "T" else labels[i]
            GraphNode(i, lbl, layout[i].first, layout[i].second)
        }
        val edges = mutableListOf<GraphEdge>()
        val edgeSet = mutableSetOf<Pair<Int, Int>>()

        fun addEdge(u: Int, v: Int, w: Int, cap: Int) {
            if (u == v || !edgeSet.add(u to v)) return
            edges.add(GraphEdge(u, v, weight = w, capacity = cap))
        }

        // Guarantee connected forward DAG backbone from source (0) to sink (nodeCount - 1)
        for (i in 0 until nodeCount - 1) {
            val w = 2 + rng.nextInt(8)
            val cap = 3 + rng.nextInt(10)
            addEdge(i, i + 1, w, cap)
        }
        // Additional forward chords for multiple paths & rich min-cut
        for (u in 0 until nodeCount - 2) {
            val jumpMax = minOf(nodeCount - 1, u + 3)
            for (v in u + 2..jumpMax) {
                if (rng.nextInt(100) < 62) {
                    val w = 2 + rng.nextInt(9)
                    val cap = 2 + rng.nextInt(9)
                    addEdge(u, v, w, cap)
                }
            }
        }

        if (forceCycle && nodeCount >= 4) {
            addEdge(nodeCount - 2, 1, 2 + rng.nextInt(4), 3)
        }

        return GraphModel(nodes = nodes, edges = edges, directed = directed, source = 0, sink = nodeCount - 1)
    }

    fun dijkstra(graph: GraphModel, source: Int = graph.source, target: Int = graph.sink): DijkstraResult {
        for (e in graph.edges) {
            if (e.weight < 0) return DijkstraResult.NegativeWeightError(e)
        }
        val n = graph.nodes.size
        val adj = Array(n) { mutableListOf<Pair<Int, Int>>() }
        for (e in graph.edges) {
            adj[e.u].add(e.v to e.weight)
            if (!graph.directed) {
                adj[e.v].add(e.u to e.weight)
            }
        }

        val dist = IntArray(n) { INF }
        val parent = IntArray(n) { -1 }
        val visited = BooleanArray(n)
        dist[source] = 0

        data class NodeDist(val node: Int, val dist: Int)
        val pq = PriorityQueue<NodeDist>(compareBy<NodeDist> { it.dist }.thenBy { it.node })
        pq.add(NodeDist(source, 0))

        val trace = mutableListOf<DijkstraStep>()

        while (pq.isNotEmpty()) {
            val curr = pq.poll()!!
            if (visited[curr.node]) continue
            visited[curr.node] = true
            var relaxedAny = false
            for ((next, w) in adj[curr.node]) {
                val cand = dist[curr.node] + w
                if (cand < dist[next]) {
                    dist[next] = cand
                    parent[next] = curr.node
                    pq.add(NodeDist(next, cand))
                    relaxedAny = true
                    trace.add(DijkstraStep(curr.node, curr.node to next, dist.toList()))
                }
            }
            if (!relaxedAny) {
                trace.add(DijkstraStep(curr.node, null, dist.toList()))
            }
        }

        return DijkstraResult.Success(
            distances = dist,
            parents = parent,
            path = reconstructPath(parent, source, target, dist[target]),
            trace = trace
        )
    }

    /**
     * Exact Bellman-Ford supporting negative edges (used for the Negative-Edge Dijkstra Trap proof).
     */
    fun bellmanFord(graph: GraphModel, source: Int = graph.source, target: Int = graph.sink): BellmanFordResult {
        val n = graph.nodes.size
        val dist = IntArray(n) { INF }
        val parent = IntArray(n) { -1 }
        dist[source] = 0

        repeat(n - 1) {
            var changed = false
            for (e in graph.edges) {
                if (dist[e.u] < INF && dist[e.u] + e.weight < dist[e.v]) {
                    dist[e.v] = dist[e.u] + e.weight
                    parent[e.v] = e.u
                    changed = true
                }
                if (!graph.directed && dist[e.v] < INF && dist[e.v] + e.weight < dist[e.u]) {
                    dist[e.u] = dist[e.v] + e.weight
                    parent[e.u] = e.v
                    changed = true
                }
            }
            if (!changed) return@repeat
        }

        var negCycle = false
        for (e in graph.edges) {
            if (dist[e.u] < INF && dist[e.u] + e.weight < dist[e.v]) {
                negCycle = true
                break
            }
        }

        return BellmanFordResult(
            distances = dist,
            parents = parent,
            path = reconstructPath(parent, source, target, dist[target]),
            hasNegativeCycle = negCycle
        )
    }

    /**
     * Canonical 4-node Negative-Edge Dijkstra Trap (Paradox).
     * True shortest path S->B->A->T = 5 + (-4) + 1 = 2, whereas greedy Dijkstra locks in S->A->T = 3 + 1 = 4.
     */
    fun negativeEdgeTrapGraph(): GraphModel = GraphModel(
        nodes = listOf(
            GraphNode(0, "S", 0.10f, 0.50f),
            GraphNode(1, "A", 0.50f, 0.20f),
            GraphNode(2, "B", 0.50f, 0.80f),
            GraphNode(3, "T", 0.90f, 0.50f)
        ),
        edges = listOf(
            GraphEdge(0, 1, weight = 3, capacity = 3),
            GraphEdge(0, 2, weight = 5, capacity = 5),
            GraphEdge(2, 1, weight = -4, capacity = 4),
            GraphEdge(1, 3, weight = 1, capacity = 1)
        ),
        directed = true,
        source = 0,
        sink = 3
    )

    /**
     * Greedy Dijkstra without negative-edge guard (strictly for illustrating the paradox trap).
     */
    fun unsafeGreedyDijkstraCostForTrap(graph: GraphModel, source: Int = 0, target: Int = 3): Int {
        val n = graph.nodes.size
        val dist = IntArray(n) { INF }
        val visited = BooleanArray(n)
        dist[source] = 0
        repeat(n) {
            var u = -1
            for (i in 0 until n) {
                if (!visited[i] && (u == -1 || dist[i] < dist[u])) u = i
            }
            if (u == -1 || dist[u] == INF) return@repeat
            visited[u] = true
            for (e in graph.edges) {
                if (e.u == u && !visited[e.v] && dist[u] + e.weight < dist[e.v]) {
                    dist[e.v] = dist[u] + e.weight
                }
            }
        }
        return dist[target]
    }

    /**
     * Kahn's algorithm topological sort with cycle detection and in-degree trace snapshots.
     */
    fun topologicalSortKahn(graph: GraphModel): KahnResult {
        val n = graph.nodes.size
        val inDegree = IntArray(n)
        val adj = Array(n) { mutableListOf<Int>() }
        for (e in graph.edges) {
            adj[e.u].add(e.v)
            inDegree[e.v]++
        }

        val pq = PriorityQueue<Int>()
        for (i in 0 until n) {
            if (inDegree[i] == 0) pq.add(i)
        }

        val order = mutableListOf<Int>()
        val trace = mutableListOf<KahnStep>()

        while (pq.isNotEmpty()) {
            val u = pq.poll()!!
            order.add(u)
            for (v in adj[u]) {
                inDegree[v]--
                if (inDegree[v] == 0) pq.add(v)
            }
            trace.add(KahnStep(u, inDegree.toList()))
        }

        return if (order.size == n) {
            KahnResult.Success(order, trace)
        } else {
            val processedSet = order.toSet()
            val remaining = (0 until n).filter { it !in processedSet }
            KahnResult.CycleDetected(order, remaining, trace)
        }
    }

    /**
     * Edmonds-Karp Max-Flow (BFS shortest augmenting paths) + exact residual Min-Cut (S, T).
     */
    fun edmondsKarp(graph: GraphModel, source: Int = graph.source, sink: Int = graph.sink): MaxFlowResult {
        val n = graph.nodes.size
        val cap = Array(n) { IntArray(n) }
        val flow = Array(n) { IntArray(n) }
        for (e in graph.edges) {
            val c = e.capacity.coerceAtLeast(0)
            cap[e.u][e.v] += c
            if (!graph.directed) {
                cap[e.v][e.u] += c
            }
        }

        var maxFlow = 0
        val paths = mutableListOf<AugmentingStep>()

        while (true) {
            val parent = IntArray(n) { -1 }
            parent[source] = source
            val queue = ArrayDeque<Int>()
            queue.add(source)

            while (queue.isNotEmpty() && parent[sink] == -1) {
                val u = queue.removeFirst()
                for (v in 0 until n) {
                    if (parent[v] == -1 && cap[u][v] - flow[u][v] > 0) {
                        parent[v] = u
                        queue.addLast(v)
                    }
                }
            }

            if (parent[sink] == -1) break

            var bottleneck = Int.MAX_VALUE
            var cur = sink
            val pathList = mutableListOf<Int>()
            while (cur != source) {
                pathList.add(cur)
                val p = parent[cur]
                bottleneck = minOf(bottleneck, cap[p][cur] - flow[p][cur])
                cur = p
            }
            pathList.add(source)
            pathList.reverse()

            cur = sink
            while (cur != source) {
                val p = parent[cur]
                flow[p][cur] += bottleneck
                flow[cur][p] -= bottleneck
                cur = p
            }

            maxFlow += bottleneck
            paths.add(AugmentingStep(pathList, bottleneck, maxFlow))
        }

        // Min-Cut: S = nodes reachable from source in final residual graph (cap - flow > 0)
        val visited = BooleanArray(n)
        val bfs = ArrayDeque<Int>()
        visited[source] = true
        bfs.add(source)
        while (bfs.isNotEmpty()) {
            val u = bfs.removeFirst()
            for (v in 0 until n) {
                if (!visited[v] && cap[u][v] - flow[u][v] > 0) {
                    visited[v] = true
                    bfs.addLast(v)
                }
            }
        }

        val sSet = (0 until n).filter { visited[it] }.toSet()
        val tSet = (0 until n).filter { !visited[it] }.toSet()
        val cutEdges = graph.edges.filter { it.u in sSet && it.v in tSet }
        var cutCap = 0
        for (u in sSet) {
            for (v in tSet) {
                cutCap += cap[u][v]
            }
        }

        check(maxFlow == cutCap) { "Max-Flow ($maxFlow) must equal Min-Cut capacity ($cutCap)" }

        return MaxFlowResult(
            maxFlow = maxFlow,
            flowMatrix = flow,
            capacityMatrix = cap,
            augmentingPaths = paths,
            minCutS = sSet,
            minCutT = tSet,
            cutEdges = cutEdges,
            minCutCapacity = cutCap
        )
    }

    private fun reconstructPath(parents: IntArray, source: Int, target: Int, distTarget: Int): List<Int> {
        if (distTarget >= INF) return emptyList()
        val out = mutableListOf<Int>()
        var cur = target
        var guard = 0
        while (cur != -1 && guard <= parents.size) {
            out.add(cur)
            if (cur == source) break
            cur = parents[cur]
            guard++
        }
        return if (out.lastOrNull() == source) out.reversed() else emptyList()
    }

    fun generateExamQuestion(seed: Long, reverseConstraint: Boolean = false): GraphExamQuestion {
        val rng = Random(seed)
        val kind = GraphChallengeKind.entries[rng.nextInt(GraphChallengeKind.entries.size)]
        return when (kind) {
            GraphChallengeKind.DIJKSTRA_PATH -> {
                val g = generateSeededGraph(seed, directed = true, forceCycle = false)
                val res = dijkstra(g) as DijkstraResult.Success
                val exact = res.distances[g.sink]
                val wrong = exact + 2 + rng.nextInt(5)
                val pathStr = res.path.joinToString("→") { g.nodes[it].label }
                val opts = if (reverseConstraint) listOf(wrong, exact) else listOf(exact, wrong).sorted()
                val correctIdx = opts.indexOf(exact)
                GraphExamQuestion(
                    seed = seed,
                    kind = kind,
                    conceptTag = "dijkstra_shortest_path",
                    graph = g,
                    promptEs = "Usando Dijkstra desde S hasta T, ¿cuál es el costo mínimo exacto?",
                    promptEn = "Using Dijkstra from S to T, what is the exact minimum path cost?",
                    optionsEs = opts.map { "Costo = $it" },
                    optionsEn = opts.map { "Cost = $it" },
                    correctOptionIndex = correctIdx,
                    derivationEs = "Ruta óptima: $pathStr con costo total $exact.",
                    derivationEn = "Optimal path: $pathStr with total cost $exact."
                )
            }

            GraphChallengeKind.DAG_OR_CYCLE -> {
                val forceCycle = rng.nextBoolean()
                val g = generateSeededGraph(seed, directed = true, forceCycle = forceCycle)
                val kahn = topologicalSortKahn(g)
                val isDag = kahn is KahnResult.Success
                GraphExamQuestion(
                    seed = seed,
                    kind = kind,
                    conceptTag = "kahn_dag_cycle",
                    graph = g,
                    promptEs = "Según el algoritmo de Kahn, ¿el grafo dirigido es un DAG acíclico válido?",
                    promptEn = "By Kahn's algorithm, is this directed graph a valid acyclic DAG?",
                    optionsEs = listOf("Sí (DAG válido)", "No (contiene ciclo)"),
                    optionsEn = listOf("Yes (valid DAG)", "No (contains cycle)"),
                    correctOptionIndex = if (isDag) 0 else 1,
                    derivationEs = if (kahn is KahnResult.Success) {
                        "Orden topológico: ${kahn.order.joinToString("→") { g.nodes[it].label }}."
                    } else {
                        val cyc = kahn as KahnResult.CycleDetected
                        "Ciclo detectado: ${cyc.processed.size}/${g.nodes.size} nodos procesados."
                    },
                    derivationEn = if (kahn is KahnResult.Success) {
                        "Topological order: ${kahn.order.joinToString("→") { g.nodes[it].label }}."
                    } else {
                        val cyc = kahn as KahnResult.CycleDetected
                        "Cycle detected: ${cyc.processed.size}/${g.nodes.size} nodes processed."
                    }
                )
            }

            GraphChallengeKind.MIN_CUT_CAPACITY -> {
                val g = generateSeededGraph(seed, directed = true, forceCycle = false)
                val mf = edmondsKarp(g)
                val exact = mf.minCutCapacity
                val wrong = (exact + (if (rng.nextBoolean()) 3 else -2)).coerceAtLeast(1)
                val opts = listOf(exact, wrong).distinct().let {
                    if (it.size < 2) listOf(exact, exact + 2) else it
                }.sorted()
                val sLabels = mf.minCutS.sorted().joinToString(",") { g.nodes[it].label }
                val tLabels = mf.minCutT.sorted().joinToString(",") { g.nodes[it].label }
                GraphExamQuestion(
                    seed = seed,
                    kind = kind,
                    conceptTag = "maxflow_mincut",
                    graph = g,
                    promptEs = "Por el teorema Flujo Máx = Corte Mín (Edmonds-Karp), ¿cuál es la capacidad del corte mínimo S–T?",
                    promptEn = "By the Max-Flow Min-Cut theorem (Edmonds-Karp), what is the exact S–T min-cut capacity?",
                    optionsEs = opts.map { "Capacidad = $it" },
                    optionsEn = opts.map { "Capacity = $it" },
                    correctOptionIndex = opts.indexOf(exact),
                    derivationEs = "Flujo máx = ${mf.maxFlow} = corte mín (${mf.minCutCapacity}). Partición S={$sLabels}, T={$tLabels}.",
                    derivationEn = "Max flow = ${mf.maxFlow} = min cut (${mf.minCutCapacity}). Partition S={$sLabels}, T={$tLabels}."
                )
            }
        }
    }
}
