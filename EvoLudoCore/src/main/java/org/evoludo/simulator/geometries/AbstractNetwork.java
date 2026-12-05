//
// EvoLudo Project
//
// Copyright 2010-2026 Christoph Hauert
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//	http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// For publications in any form, you are kindly requested to attribute the
// author and project as follows:
//
//	Hauert, Christoph (<year>) EvoLudo Project, https://www.evoludo.org
//			(doi: 10.5281/zenodo.14591549 [, <version>])
//
//	<year>:    year of release (or download), and
//	<version>: optional version number (as reported in output header
//			or GUI console) to simplify replication of reported results.
//
// The formatting may be adjusted to comply with publisher requirements.
//

package org.evoludo.simulator.geometries;

import java.util.Arrays;

import org.evoludo.simulator.EvoLudo;

/**
 * Base class for random networks, whose connectivity is the requested one,
 * limited by the size of the network.
 * <p>
 * Networks are built from scratch in {@link #build()}. While building, adding
 * or removing links takes constant (amortized) time, see
 * {@link #resetLinks(int[])}, instead of copying neighbourhoods into arrays
 * that are longer or shorter by one, which makes building dense networks or
 * networks with hubs expensive. Once built, the neighbourhoods are trimmed to
 * their exact lengths, i.e. the network is the same as if it had been built
 * link by link with {@link AbstractGeometry#addLinkAt(int, int)}.
 * <p>
 * Networks with a given degree sequence are constructed by
 * {@link #initGeometryDegreeDistr(int[], boolean)}.
 */
public abstract class AbstractNetwork extends AbstractGeometry {

	/**
	 * Number of attempts before giving up on constructing the desired graph.
	 */
	static final int MAX_TRIALS = 10;

	/**
	 * Number of attempts to link pairs of nodes in dense graphs before giving up,
	 * see {@link #initGeometryDegreeDistr(int[], boolean)}.
	 */
	static final int DENSE_PATIENCE = 100;

	/**
	 * The out-degrees of all nodes while the network is being built, or
	 * {@code null} otherwise. While building, the arrays in {@link #out} have
	 * spare capacity and the first {@code kout[i]} entries of {@code out[i]} are
	 * the neighbours of node {@code i}.
	 */
	private int[] kout = null;

	/**
	 * The adjacency matrix with one bit per pair of nodes, row by row, while dense
	 * networks are being built, or {@code null} otherwise.
	 */
	private int[] matrix = null;

	/**
	 * The number of {@code int}s per row of {@link #matrix}.
	 */
	private int rowLength;

	/**
	 * Create a network-backed geometry for the provided engine.
	 *
	 * @param engine the EvoLudo pacemaker
	 */
	protected AbstractNetwork(EvoLudo engine) {
		super(engine);
	}

	/**
	 * Generates the network: starts from empty neighbourhoods, see
	 * {@link #resetLinks(int[])}, lets {@link #build()} add the links, trims the
	 * neighbourhoods and derives the incoming links.
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 */
	@Override
	public final void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing " + getType());
		resetLinks(null);
		try {
			build();
		} finally {
			trimLinks();
		}
		addSelfLinks();
		isValid = true;
	}

	/**
	 * Build the network by adding links between its nodes, which have no links
	 * yet. Also sets whether the network is regular. The neighbourhoods have
	 * spare capacity, i.e. {@link #outDegree(int)} is the number of neighbours
	 * rather than {@code out[i].length}, and incoming links are not maintained.
	 * Only {@link #addLinkAt(int, int)}, {@link #addEdgeAt(int, int)},
	 * {@link #removeLinkAt(int, int)}, {@link #removeEdgeAt(int, int)},
	 * {@link #isNeighborOf(int, int)} and {@link #outDegree(int)} may be used to
	 * modify or query the links. Links to the same site for inter-species
	 * interactions are added afterwards.
	 */
	protected abstract void build();

	/**
	 * Discard all links and start building again, e.g. to retry a random
	 * construction or to reserve capacity once the degrees are known.
	 *
	 * <h4>Requirements/notes:</h4>
	 * <ol>
	 * <li>Neighbourhoods start with room for {@code capacity[i]} links, e.g. the
	 * target degree, and double their capacity whenever they are full.</li>
	 * <li>Dense networks additionally keep an adjacency matrix with one bit per
	 * pair of nodes, provided it takes no more memory than the neighbourhoods,
	 * which makes {@link #isNeighborOf(int, int)} take constant time instead of
	 * time proportional to the degree.</li>
	 * </ol>
	 *
	 * @param capacity the initial capacity of the neighbourhood of every node or
	 *                 {@code null} to start from empty neighbourhoods
	 */
	protected void resetLinks(int[] capacity) {
		clear();
		kout = new int[size];
		long nLinks = 0;
		if (capacity != null) {
			for (int n = 0; n < size; n++) {
				if (capacity[n] <= 0)
					continue;
				out[n] = new int[capacity[n]];
				nLinks += capacity[n];
			}
		}
		rowLength = (size + 31) >>> 5;
		long cells = (long) size * rowLength;
		matrix = cells <= nLinks && cells <= Integer.MAX_VALUE ? new int[(int) cells] : null;
	}

	/**
	 * Conclude building: trim the outgoing links of every node to their exact
	 * number and derive the incoming links in canonical order, see
	 * {@link #reconstructInlinks()}, i.e. the same incoming links that
	 * {@link #addLinkAt(int, int)} produces outside of building.
	 */
	private void trimLinks() {
		for (int n = 0; n < size; n++) {
			int k = kout[n];
			if (k != out[n].length)
				out[n] = k == 0 ? EMPTY_LINKS : Arrays.copyOf(out[n], k);
		}
		kout = null;
		matrix = null;
		reconstructInlinks();
	}

	/**
	 * Get the number of outgoing links of {@code node}, which equals
	 * {@code out[node].length} except while the network is being built, see
	 * {@link #build()}.
	 *
	 * @param node the index of the node
	 * @return the out-degree of {@code node}
	 */
	protected int outDegree(int node) {
		return kout == null ? out[node].length : kout[node];
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * While building, see {@link #build()}, the link is appended in constant
	 * (amortized) time and incoming links are derived once building concludes.
	 */
	@Override
	public void addLinkAt(int from, int to) {
		if (kout == null) {
			super.addLinkAt(from, to);
			return;
		}
		int[] mem = out[from];
		int k = kout[from];
		if (k == mem.length) {
			mem = Arrays.copyOf(mem, Math.max(4, 2 * k));
			out[from] = mem;
		}
		mem[k] = to;
		kout[from] = k + 1;
		if (matrix != null)
			matrix[from * rowLength + (to >>> 5)] |= 1 << (to & 31);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * While building, see {@link #build()}, the following links move up by one,
	 * which preserves their order.
	 */
	@Override
	public void removeLinkAt(int from, int to) {
		if (kout == null) {
			super.removeLinkAt(from, to);
			return;
		}
		int[] mem = out[from];
		int i = indexOf(mem, kout[from], to);
		if (i < 0)
			return;
		int k = --kout[from];
		System.arraycopy(mem, i + 1, mem, i, k - i);
		if (matrix != null)
			matrix[from * rowLength + (to >>> 5)] &= ~(1 << (to & 31));
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Takes constant time while dense networks are being built, see
	 * {@link #resetLinks(int[])}.
	 */
	@Override
	public boolean isNeighborOf(int focal, int check) {
		if (kout == null)
			return super.isNeighborOf(focal, check);
		if (matrix != null)
			return (matrix[focal * rowLength + (check >>> 5)] & (1 << (check & 31))) != 0;
		return indexOf(out[focal], kout[focal], check) >= 0;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The argument is the (integer) connectivity, which defaults to {@code 2}.
	 */
	@Override
	public boolean parse(String arg) {
		connectivity = (int) parseConnectivity(arg);
		return true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The connectivity is the requested one, limited by the size of the graph.
	 * For inter-species interactions it includes the link to the individual at
	 * the same site.
	 */
	@Override
	protected boolean checkSettings() {
		if (size > 0 && connectivity > size - 1.0) {
			connectivity = size - 1.0;
			warn("invalid connectivity - reduced to " + (size - 1));
		}
		// inter-species interactions include the individual at the same site
		if (isInterspecies())
			connectivity += 1.0;
		return false;
	}

	/**
	 * Utility method to link the nodes, which have no links yet, such that they
	 * realise the requested degree sequence. Must be called while building, see
	 * {@link #build()}.
	 *
	 * <h4>Requirements/notes:</h4>
	 * <ol>
	 * <li>The {@code degree} array is expected to be sorted in descending order.
	 * <li>For connected graphs a connected core is built first, which links nodes
	 * that have not been linked yet to random nodes that have. All nodes require
	 * a degree of at least one.
	 * <li>Otherwise, all nodes are paired at random right away. Nodes with degree
	 * zero are not permitted either, which is the caller's responsibility.
	 * <li>During construction, already connected pairs are rewired via
	 * {@link #rewireNeighbourEdge(int, int, int[], int)} to avoid multiple edges.
	 * <li>If a single node remains unmatched, the method breaks existing links
	 * and reconnects both endpoints to that final node, until it lacks at most
	 * one link. Hence, the requested degree sequence is realised exactly for an
	 * even sum of degrees, while for an odd sum the last node remains one link
	 * short.
	 * <li>The construction gives up after {@link #MAX_TRIALS} consecutive
	 * failures to link a pair of nodes, or if it fails to link the last node.
	 * Dense graphs, where the largest degree is at least a quarter of the number
	 * of nodes, are much more likely to draw pairs that are already linked and
	 * get {@link #DENSE_PATIENCE} attempts for either. Graphs with
	 * \(k&gt;(N-1)/2\) are better built as complements, see
	 * {@link RandomRegularGeometry#build()}.
	 * </ol>
	 *
	 * @param degree    the degree (outgoing link count) requested for every node
	 * @param connected {@code true} to build a connected graph
	 * @return {@code true} if a matching graph was constructed successfully
	 */
	protected boolean initGeometryDegreeDistr(int[] degree, boolean connected) {
		int[] core = initializeCore();
		int[] full = new int[size];

		int todo = size;
		if (connected) {
			todo = buildConnectedCore(core, full, degree);
			core = Arrays.copyOf(core, todo); // keep only active slice
		}

		// degrees are sorted in descending order
		boolean dense = 4 * degree[0] >= size;
		todo = connectCorePairs(core, full, degree, todo, dense ? DENSE_PATIENCE : MAX_TRIALS);
		if (todo < 0)
			return false;
		if (todo > 1)
			throw new IllegalStateException("unreachable code reached in initGeometryDegreeDistr");
		if (todo == 1) {
			// the last node may lack more than two links; for an odd sum of
			// degrees it remains one link short
			int last = core[0];
			int attempts = dense ? DENSE_PATIENCE : 1;
			while (degree[last] - outDegree(last) > 1) {
				int failed = 0;
				while (!handleSingleUnmatched(last, full)) {
					if (++failed >= attempts)
						return false;
				}
			}
		}
		return true;
	}

	/**
	 * Initialize the core array with all node indices.
	 *
	 * @return the initialized core array
	 */
	private int[] initializeCore() {
		int[] core = new int[size];
		for (int n = 0; n < size; n++)
			core[n] = n;
		return core;
	}

	/**
	 * Build a connected core of the network first, excluding leaves.
	 *
	 * @param core   the array of node indices to draw from
	 * @param full   the array to store completed nodes in
	 * @param degree the desired degree sequence
	 * @return the number of remaining nodes in {@code core} after building the
	 *         connected core
	 */
	private int buildConnectedCore(int[] core, int[] full, int[] degree) {
		// build a connected core first (excluding leaves)
		int leafIdx = -1;
		for (int i = size - 1; i >= 0; i--) {
			if (degree[i] > 1) {
				leafIdx = i + 1;
				break;
			}
		}
		int todo = leafIdx;
		int[] active = new int[size];
		int idxa = rng.random0n(todo);
		active[0] = core[idxa];
		core[idxa] = core[--todo];
		int nActive = 1;
		int done = 0;
		while (todo > 0) {
			idxa = rng.random0n(nActive);
			int nodea = active[idxa];
			int idxb = rng.random0n(todo);
			int nodeb = core[idxb];
			addEdgeAt(nodea, nodeb);
			if (outDegree(nodea) == degree[nodea]) {
				full[done++] = nodea;
				active[idxa] = active[--nActive];
			}
			if (outDegree(nodeb) == degree[nodeb])
				full[done++] = nodeb;
			else
				active[nActive++] = nodeb;
			core[idxb] = core[--todo];
		}
		if (leafIdx < size)
			System.arraycopy(core, leafIdx, active, nActive, size - leafIdx);
		System.arraycopy(active, 0, core, 0, nActive);
		return nActive;
	}

	/**
	 * Connect pairs of nodes from the core until no unmatched nodes remain or no
	 * further progress can be made.
	 *
	 * @param core     the array of node indices to draw from
	 * @param full     the array to store completed nodes in
	 * @param degree   the desired degree sequence
	 * @param remain   the initial number of nodes in {@code core}
	 * @param patience the number of consecutive failures to link a pair of
	 *                 nodes before giving up
	 * @return the number of remaining nodes in {@code core} after attempting to
	 *         connect all pairs, or -1 if no progress could be made
	 */
	private int connectCorePairs(int[] core, int[] full, int[] degree, int remain, int patience) {
		int todo = remain;
		int escape = 0;
		while (todo > 1) {
			int idxa = rng.random0n(todo);
			int nodea = core[idxa];
			int idxb = rng.random0n(todo - 1);
			if (idxb >= idxa)
				idxb++;
			int nodeb = core[idxb];
			boolean success = tryConnectOrRewire(nodea, nodeb, full, size - todo, todo);
			if (!success) {
				if (++escape > patience)
					return -1;
				continue;
			}
			escape = 0;
			todo = updateProgressAfterConnect(core, full, degree, todo, idxa, idxb);
		}
		return todo;
	}

	/**
	 * Attempt to connect two nodes, rewiring existing edges if necessary.
	 *
	 * @param nodea  the first node to connect
	 * @param nodeb  the second node to connect
	 * @param full   the pool of nodes whose desired degrees are already satisfied
	 * @param nFull  the number of valid entries in {@code full}
	 * @param remain the number of remaining nodes to connect
	 * @return {@code true} if the connection (or rewiring) succeeded
	 */
	private boolean tryConnectOrRewire(int nodea, int nodeb, int[] full, int nFull, int remain) {
		if (isNeighborOf(nodea, nodeb)) {
			// avoid rewiring when nothing is in the connected set yet
			return remain != size && rewireNeighbourEdge(nodea, nodeb, full, nFull);
		}
		addEdgeAt(nodea, nodeb);
		return true;
	}

	/**
	 * Update the progress after successfully connecting two nodes.
	 *
	 * @param core   the array of node indices to draw from
	 * @param full   the array to store completed nodes in
	 * @param degree the desired degree sequence
	 * @param remain the current number of nodes in {@code core}
	 * @param idxa   the index of the first connected node in {@code core}
	 * @param idxb   the index of the second connected node in {@code core}
	 * @return the updated number of nodes remaining in {@code core}
	 */
	private int updateProgressAfterConnect(int[] core, int[] full, int[] degree, int remain, int idxa, int idxb) {
		int nodea = core[idxa];
		int nodeb = core[idxb];
		if (outDegree(nodea) == degree[nodea]) {
			full[size - remain] = nodea;
			core[idxa] = core[--remain];
			if (idxb == remain)
				idxb = idxa;
		}
		if (outDegree(nodeb) == degree[nodeb]) {
			full[size - remain] = nodeb;
			core[idxb] = core[--remain];
		}
		return remain;
	}

	/**
	 * Handle the case where a single node remains unmatched by breaking an existing
	 * edge and reconnecting both endpoints to that final node.
	 * 
	 * @param nodea the single unmatched node
	 * @param full  the pool of nodes whose desired degrees are already satisfied
	 * @return {@code true} if reconnection succeeded
	 */
	private boolean handleSingleUnmatched(int nodea, int[] full) {
		int idxc = rng.random0n(size - 1);
		int nodec = full[idxc];
		int noded = out[nodec][rng.random0n(outDegree(nodec))];
		if (noded != nodea && !isNeighborOf(nodea, nodec) && !isNeighborOf(nodea, noded)) {
			removeEdgeAt(nodec, noded);
			addEdgeAt(nodea, nodec);
			addEdgeAt(nodea, noded);
			return true;
		}
		return false;
	}

	/**
	 * Attempt to rewire existing edges so that nodes {@code nodeA} and
	 * {@code nodeB} can gain additional neighbours without introducing duplicate
	 * links.
	 *
	 * @param nodeA the first node that still needs neighbours
	 * @param nodeB the second node that still needs neighbours
	 * @param done  the pool of nodes whose desired degrees are already satisfied
	 * @param nDone the number of valid entries in {@code done}
	 * @return {@code true} if rewiring succeeded
	 */
	private boolean rewireNeighbourEdge(int nodeA, int nodeB, int[] done, int nDone) {
		if (nDone <= 0)
			return false;
		int nodeC = done[rng.random0n(nDone)];
		int nodeD = out[nodeC][rng.random0n(outDegree(nodeC))];
		if (nodeD != nodeB && !isNeighborOf(nodeA, nodeC) && !isNeighborOf(nodeB, nodeD)) {
			removeEdgeAt(nodeC, nodeD);
			addEdgeAt(nodeA, nodeC);
			addEdgeAt(nodeB, nodeD);
			return true;
		}
		if (nodeD != nodeA && !isNeighborOf(nodeA, nodeD) && !isNeighborOf(nodeB, nodeC)) {
			removeEdgeAt(nodeC, nodeD);
			addEdgeAt(nodeA, nodeD);
			addEdgeAt(nodeB, nodeC);
			return true;
		}
		return false;
	}
}
