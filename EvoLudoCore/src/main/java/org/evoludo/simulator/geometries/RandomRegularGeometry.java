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
 * Random regular graph geometry that repeatedly samples degree distributions
 * until a connected realization is found.
 */
public class RandomRegularGeometry extends AbstractNetwork {

	/**
	 * Create a random regular geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public RandomRegularGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.RANDOM_REGULAR_GRAPH);
	}


	/**
	 * Generates a connected undirected random regular graph with degree equal to
	 * the requested connectivity, retrying construction if necessary, see
	 * {@link #initGeometryDegreeDistr(int[], boolean)}.
	 * <p>
	 * Dense graphs, with degrees \(k&gt;(N-1)/2\), are the complements of random
	 * regular graphs with degree \(N-1-k\): for dense graphs, random pairs of
	 * nodes are too often linked already, which makes the construction fail.
	 * The complement is connected because any two nodes have at least
	 * \(2k-(N-2)&gt;0\) common neighbours if they are not linked. Hence, the
	 * sparse graph need not be connected. In particular, complete graphs,
	 * \(k=N-1\), are the complements of empty graphs.
	 */
	@Override
	protected void build() {
		isRegular = true;
		// the link to the same site (inter-species interactions) is added last
		int k = (int) (isInterspecies() ? connectivity - 1 : connectivity);
		boolean dense = 2 * k > size - 1;
		final int[] degrees = new int[size];
		Arrays.fill(degrees, dense ? size - 1 - k : k);
		// nodes without links need no wiring
		if (degrees[0] > 0) {
			int trials = 0;
			// start from a clean slate each time the random construction is retried
			resetLinks(degrees);
			while (!initGeometryDegreeDistr(degrees, !dense)) {
				if (++trials >= MAX_TRIALS)
					throw new IllegalStateException("Failed to construct random regular graph");
				resetLinks(degrees);
			}
		}
		if (dense)
			linkComplement(k);
	}

	/**
	 * Replace the links of every node by links to all nodes that it is
	 * <em>not</em> linked to, i.e. turn the graph into its complement. Neighbours
	 * are listed in ascending order. Takes time \(O(N^2)\), proportional to the
	 * number of links of dense graphs.
	 *
	 * @param degree the degree of the complement
	 */
	private void linkComplement(int degree) {
		int[][] sparse = new int[size][];
		for (int n = 0; n < size; n++)
			sparse[n] = Arrays.copyOf(out[n], outDegree(n));
		int[] capacity = new int[size];
		Arrays.fill(capacity, degree);
		resetLinks(capacity);
		// mark[m] == n if m is linked to n in the sparse graph
		int[] mark = new int[size];
		Arrays.fill(mark, -1);
		for (int n = 0; n < size; n++) {
			for (int m : sparse[n])
				mark[m] = n;
			for (int m = 0; m < size; m++)
				if (m != n && mark[m] != n)
					addLinkAt(n, m);
		}
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Requires an even number of link ends, i.e. sizes are increased by one for
	 * odd degrees.
	 */
	@Override
	protected int feasibleSize(int request) {
		int nConn = Math.min((int) parseConnectivity(requested.specs), request - 1);
		return (request * nConn) % 2 == 1 ? request + 1 : request;
	}

	@Override
	public String getSizeRequirement() {
		return "even link count";
	}
}
