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
import org.evoludo.util.Formatter;

/**
 * Scale-free network following the Barabási &amp; Albert preferential
 * attachment process.
 */
public class BarabasiAlbertGeometry extends AbstractNetwork {

	/**
	 * Create a Barabási-Albert geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public BarabasiAlbertGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.SCALEFREE_BA);
	}

	@Override
	public boolean parse(String arg) {
		connectivity = parseConnectivity(arg);
		if (arg.isEmpty())
			warn("requires connectivity argument - using " + Formatter.format(connectivity, 3) + ".");
		return true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The connectivity is the requested one, limited by the size of the graph.
	 */
	@Override
	protected boolean checkSettings() {
		if (size > 1 && connectivity > size - 1.0) {
			connectivity = size - 1.0;
			warn("invalid connectivity - reduced to " + (size - 1));
		}
		// inter-species interactions include the individual at the same site
		if (isInterspecies())
			connectivity += 1.0;
		return false;
	}

	/**
	 * Generates a connected undirected scale-free network following the
	 * Barabási–Albert preferential attachment model.
	 * <p>
	 * New nodes attach to existing ones with probability proportional to their
	 * degree. A {@link FenwickTree} over the degrees draws them in time
	 * \(O(\log N)\), which generates the network in time \(O(N\log N)\) instead
	 * of \(O(N^2)\) for scanning all nodes. The draws are the same as for the
	 * scan, such that the networks are unchanged.
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 */
	@Override
	public void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a Barabasi-Albert geometry");
		if (size == 1) {
			addSelfLinks();
			isValid = true;
			return;
		}
		isRegular = false;
		clear();

		// the link to the same site (inter-species interactions) is added last
		double k = isInterspecies() ? connectivity - 1 : connectivity;
		// Each new node contributes m links. To realize odd target connectivities,
		// sample m between floor(k/2) and ceil(k/2).
		double k2 = Math.max(1.0, k * 0.5);
		int m = (int) k2;
		double pExtra = k2 - m;

		// Start from a seed clique with m+1 nodes (common BA convention).
		int nCore = Math.max(m + 1, 2);
		for (int i = 1; i < nCore; i++)
			for (int j = 0; j < i; j++)
				addEdgeAt(i, j);

		// nodes are drawn proportional to their degree; the weights of nodes not yet
		// added and of neighbours of the new node are zero
		FenwickTree weights = new FenwickTree(size);
		for (int i = 0; i < nCore; i++)
			weights.add(i, nCore - 1);
		int nLinks = nCore * (nCore - 1);
		for (int n = nCore; n < size; n++) {
			int myLinks = m;
			if (pExtra > 0.0 && rng.random01() < pExtra)
				myLinks++;
			for (int i = 0; i < myLinks; i++) {
				int[] myNeigh = out[n];
				int nl = 0;
				for (int j = 0; j < i; j++)
					nl += out[myNeigh[j]].length;
				int choices = Math.max(1, nLinks - nl);
				int randnode = weights.find(rng.random0n(choices));
				if (randnode < 0)
					throw new IllegalStateException("Failed to attach node in Barabasi-Albert geometry");
				// exclude new neighbour from further draws for node n
				weights.add(randnode, -out[randnode].length);
				addEdgeAt(n, randnode);
				nLinks++;
			}
			// restore the weights of the neighbours, now with the link to n, and add n
			for (int neigh : out[n])
				weights.add(neigh, out[neigh].length);
			weights.add(n, out[n].length);
			nLinks += myLinks;
		}
		addSelfLinks();
		isValid = true;
	}
}
