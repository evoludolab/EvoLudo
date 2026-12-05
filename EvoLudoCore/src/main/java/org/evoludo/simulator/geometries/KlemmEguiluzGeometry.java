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
import org.evoludo.math.RNGDistribution;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.util.CLOParser;

/**
 * Scale-free/small-world network following the Klemm &amp; Eguíluz growth
 * process.
 *
 * @see <a href="http://dx.doi.org/10.1103/PhysRevE.65.057102">Klemm &amp;
 *      Eguíluz (2002) Phys. Rev. E 65, 057102</a>
 */
public class KlemmEguiluzGeometry extends AbstractNetwork {

	/**
	 * Probability to redirect a link of a new node from an active node to a random
	 * node, which creates small-world shortcuts.
	 */
	private double pSmallWorld = 0.0;

	/**
	 * Create a Klemm-Eguíluz small-world geometry managed by the supplied engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public KlemmEguiluzGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.SCALEFREE_KLEMM);
	}

	@Override
	public boolean parse(String arg) {
		connectivity = (int) parseConnectivity(arg);
		double[] values = CLOParser.parseVector(arg);
		pSmallWorld = values.length >= 2 ? clampProbability(values[1]) : 0.0;
		if (values.length == 0) {
			warn("requires connectivity argument - using " + (int) connectivity + " and p=0.");
			return false;
		}
		return true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The connectivity is the requested one, limited by the size of the graph.
	 * Adding or rewiring links is not supported.
	 */
	@Override
	protected boolean checkSettings() {
		if (size > 1 && connectivity > size - 1.0) {
			connectivity = size - 1.0;
			warn("invalid connectivity - reduced to " + (size - 1));
		}
		rejectWiring("adding or rewiring links not supported - ignoring requests.");
		// inter-species interactions include the individual at the same site
		if (isInterspecies())
			connectivity += 1.0;
		return false;
	}

	/**
	 * Clamp the probability parameter into the range [0,1].
	 *
	 * @param value raw probability value
	 * @return clamped probability
	 */
	private double clampProbability(double value) {
		if (value < 0.0)
			return 0.0;
		if (value > 1.0)
			return 1.0;
		return value;
	}

	/**
	 * Generates a connected undirected scale-free/small-world network following
	 * the Klemm &amp; Eguíluz growth process. Effective connectivity approaches
	 * \(k(N-1)/N\). With probability {@code pSmallWorld} each link of a new node
	 * is redirected from an active node to a random node, chosen with a
	 * probability proportional to its degree, which adds small-world shortcuts.
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 *
	 * @see <a href="http://dx.doi.org/10.1103/PhysRevE.65.057102">Klemm &amp;
	 *      Eguíluz (2002) Phys. Rev. E 65, 057102</a>
	 */
	@Override
	public void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a Klemm-Eguiluz geometry");
		if (size == 1) {
			addSelfLinks();
			isValid = true;
			return;
		}
		isRegular = false;
		clear();

		// the link to the same site (inter-species interactions) is added last
		double k = isInterspecies() ? connectivity - 1 : connectivity;
		int nActive = Math.min((int) (k / 2.0 + 0.5), size);
		int[] active = new int[nActive];
		for (int i = 0; i < nActive; i++)
			active[i] = i;

		int nStart = Math.max(nActive, 2);
		for (int i = 1; i < nStart; i++)
			for (int j = 0; j < i; j++)
				addEdgeAt(i, j);

		// degrees of nodes 0, ..., n-1 for preferential attachment of shortcuts
		FenwickTree weights = null;
		if (pSmallWorld >= RNGDistribution.EPS) {
			weights = new FenwickTree(size);
			for (int i = 0; i < nStart; i++)
				weights.add(i, nStart - 1);
		}

		nextnode: for (int n = nStart; n < size; n++) {
			if (weights == null) {
				for (int i = 0; i < nActive; i++) {
					addEdgeAt(n, active[i]);
				}
			} else {
				// links to active nodes first; redirected links are added afterwards to
				// prevent them from duplicating links to active nodes
				int nRandom = 0;
				for (int i = 0; i < nActive; i++) {
					if (pSmallWorld > 1.0 - RNGDistribution.EPS || rng.random01() < pSmallWorld)
						nRandom++;
					else
						addWeightedEdge(n, active[i], weights);
				}
				for (int r = 0; r < nRandom; r++)
					addWeightedEdge(n, pickPreferential(n, weights), weights);
				weights.add(n, out[n].length);
			}
			double norm = 0.0;
			for (int i = 0; i < nActive; i++)
				norm += 1.0 / out[active[i]].length;
			double hitNew = 1.0 / out[n].length;
			double dice = rng.random01() * (norm + hitNew) - hitNew;
			if (dice < 0.0)
				continue nextnode;
			for (int i = 0; i < nActive; i++) {
				dice -= 1.0 / out[active[i]].length;
				if (dice < 0.0) {
					active[i] = n;
					continue nextnode;
				}
			}
			throw new IllegalStateException("Emergency in Klemm-Eguiluz network creation.");
		}
		addSelfLinks();
		isValid = true;
	}

	/**
	 * Link the new node {@code n} to node {@code to} and increase the weight of
	 * {@code to} for preferential attachment accordingly. The weight of {@code n}
	 * is added once all its links are in place.
	 *
	 * @param n       the index of the new node
	 * @param to      the index of the node to link to, less than {@code n}
	 * @param weights the degrees of nodes {@code 0, ..., n-1}
	 */
	private void addWeightedEdge(int n, int to, FenwickTree weights) {
		addEdgeAt(n, to);
		weights.add(to, 1);
	}

	/**
	 * Pick a node among the nodes {@code 0, ..., n-1} with a probability
	 * proportional to its degree (preferential attachment), excluding the current
	 * neighbours of node {@code n}, which are rejected and drawn again.
	 * <p>
	 * The {@link FenwickTree} draws nodes in time \(O(\log N)\) instead of
	 * \(O(N)\) for scanning all nodes, but picks the same nodes as the scan.
	 *
	 * @param n       the index of the new node
	 * @param weights the degrees of nodes {@code 0, ..., n-1}
	 * @return the index of the picked node
	 */
	private int pickPreferential(int n, FenwickTree weights) {
		int links = weights.total();
		int randnode;
		do {
			randnode = weights.find(rng.random0n(Math.max(1, links)));
		} while (randnode < 0 || isNeighborOf(n, randnode));
		return randnode;
	}

	@Override
	protected KlemmEguiluzGeometry cloneConfig() {
		KlemmEguiluzGeometry clone = (KlemmEguiluzGeometry) super.cloneConfig();
		clone.pSmallWorld = pSmallWorld;
		return clone;
	}

	@Override
	protected boolean equalParameters(AbstractGeometry other) {
		KlemmEguiluzGeometry klemm = (KlemmEguiluzGeometry) other;
		return Double.compare(pSmallWorld, klemm.pSmallWorld) == 0;
	}

	@Override
	protected int hashParameters() {
		return Double.hashCode(pSmallWorld);
	}
}
