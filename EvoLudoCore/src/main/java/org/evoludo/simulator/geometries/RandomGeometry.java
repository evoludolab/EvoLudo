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

import org.evoludo.math.FenwickTree;
import org.evoludo.simulator.EvoLudo;

/**
 * Random (undirected) graph geometry that ensures the generated network is
 * connected before sprinkling additional random edges. Directed random graphs,
 * see {@link RandomDirectedGeometry}, are generated in the same way.
 */
public class RandomGeometry extends AbstractNetwork {

	/**
	 * Create an undirected random-graph geometry coordinated by the provided
	 * engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public RandomGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.RANDOM_GRAPH);
	}

	/**
	 * Generates a connected random graph. Ensures connectivity by first building a
	 * spanning tree and then sprinkling additional random links, see
	 * {@link #initRandomLinks(int)}. Undirected graphs have half as many links
	 * (edges) as directed ones for the same connectivity.
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 */
	@Override
	public void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a random graph geometry");
		isRegular = false;
		if (size == 1) {
			addSelfLinks();
			isValid = true;
			return;
		}
		clear();

		// the link to the same site (inter-species interactions) is added last
		double k = isInterspecies() ? connectivity - 1 : connectivity;
		int nLinks = (int) Math.floor(k * size + 0.5);
		initRandomLinks(isUndirected ? nLinks / 2 : nLinks);
		addSelfLinks();
		isValid = true;
	}

	/**
	 * Link the nodes at random: a random spanning tree connects all nodes first,
	 * then links between random pairs of nodes that are not yet linked are added
	 * until there are {@code nLinks} links.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>The tree grows by linking a random node of the tree to a random node
	 * not yet in the tree, which is drawn by its rank among the remaining nodes
	 * in ascending order. A {@link FenwickTree} finds the node of a given rank in
	 * time \(O(\log N)\), which keeps the generation of the tree at
	 * \(O(N\log N)\) (rather than \(O(N^2)\) for removing nodes from an
	 * ordered list).</li>
	 * <li>Undirected graphs add edges, directed graphs add links, see
	 * {@link #isUndirected()}. Directed graphs link the tree from the node
	 * already in the tree to the new node, which connects all nodes downstream of
	 * the root.</li>
	 * <li>The neighbourhoods of all nodes must be empty and {@code nLinks} must be
	 * at least {@code N-1}. Does not add links to the same site for inter-species
	 * interactions, see {@link #addSelfLinks()}.</li>
	 * </ol>
	 *
	 * @param nLinks the number of links (edges for undirected graphs)
	 */
	protected void initRandomLinks(int nLinks) {
		// nodes not yet in the tree, drawn by rank
		FenwickTree isolated = new FenwickTree(size, 1);
		int[] connected = new int[size];
		int todo = size;
		int done = 0;
		int parentIdx = isolated.find(rng.random0n(todo--));
		isolated.add(parentIdx, -1);
		connected[done++] = parentIdx;
		int todoLinks = nLinks;
		while (todo > 0) {
			// the first link starts at the root, later ones at a random node of the tree
			if (done > 1)
				parentIdx = connected[rng.random0n(done)];
			int childIdx = isolated.find(rng.random0n(todo--));
			isolated.add(childIdx, -1);
			connected[done++] = childIdx;
			addLink(parentIdx, childIdx);
			todoLinks--;
		}
		while (todoLinks > 0) {
			parentIdx = rng.random0n(size);
			int childIdx = rng.random0n(size - 1);
			if (childIdx >= parentIdx)
				childIdx++;
			if (isNeighborOf(parentIdx, childIdx))
				continue;
			addLink(parentIdx, childIdx);
			todoLinks--;
		}
	}

	/**
	 * Add an edge between {@code from} and {@code to} for undirected graphs, or a
	 * directed link from {@code from} to {@code to} otherwise.
	 *
	 * @param from the index of the source node
	 * @param to   the index of the destination node
	 */
	private void addLink(int from, int to) {
		if (isUndirected)
			addEdgeAt(from, to);
		else
			addLinkAt(from, to);
	}
}
