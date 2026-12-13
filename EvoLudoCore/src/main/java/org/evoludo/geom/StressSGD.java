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

package org.evoludo.geom;

import org.evoludo.math.RNGDistribution;

/**
 * Sparse stress layout of graphs by stochastic gradient descent, see Zheng,
 * Pawar &amp; Goodman (2019) Graph drawing by stochastic gradient descent, IEEE
 * TVCG 25:2738-2748, and, for the sparse approximation of the stress, Ortmann,
 * Klimenta &amp; Brandes (2016) A sparse stress model, Graph Drawing 2016,
 * LNCS 9801, 18-32.
 * <p>
 * The layout minimizes the stress
 * <code>sum w<sub>ij</sub> (|x<sub>i</sub>-x<sub>j</sub>| - d<sub>ij</sub>)<sup>2</sup></code>
 * where <code>d<sub>ij</sub></code> denotes the hop distance between nodes
 * {@code i} and {@code j}. Instead of all pairs, only two kinds of terms are
 * included:
 * <ol>
 * <li>links, which pull both nodes towards distance {@code 1}, and</li>
 * <li>pivots, which pull every node towards its hop distance from each pivot.
 * The pivot stands in for the nodes closest to it, hence the weight of the term
 * scales with the size of its region. Only the node moves, not the pivot.</li>
 * </ol>
 * With {@code k} pivots, {@code n} nodes and {@code m} links each epoch takes
 * {@code O(k n + m)} steps. The step size decreases exponentially over a fixed
 * number of epochs, which renders the effort predictable.
 */
public final class StressSGD {

	/**
	 * Number of epochs.
	 */
	private static final int EPOCHS = 30;

	/**
	 * Ratio of the final step size relative to the step size that would move a
	 * node of the strongest term all the way to its target.
	 */
	private static final double EPSILON = 0.1;

	/**
	 * Amplitude of the jitter, in hop units, added to the initial coordinates.
	 * Nodes at identical positions experience identical updates and would never
	 * separate.
	 */
	private static final double JITTER = 0.1;

	/**
	 * Suppress instantiation of utility class.
	 */
	private StressSGD() {
	}

	/**
	 * Refine the coordinates {@code coords} by minimizing the sparse stress of a
	 * connected graph. The coordinates are rescaled to hop units, i.e. linked nodes
	 * are pulled towards a distance of {@code 1} but end up farther apart if the
	 * graph does not fit into {@code dim} dimensions.
	 *
	 * @param links  the neighbours of each node irrespective of the direction of
	 *               links
	 * @param pivots the pivots
	 * @param dist   the hop distances from each pivot to all nodes, see
	 *               {@link PivotMDS#selectPivots(int[][], int[])}
	 * @param coords the initial coordinates, {@code dim} consecutive entries per
	 *               node, which are replaced by the final coordinates
	 * @param dim    the number of dimensions
	 * @param rng    the random number generator for the jitter and the order of the
	 *               updates
	 */
	public static void refine(int[][] links, int[] pivots, int[][] dist, double[] coords, int dim,
			RNGDistribution rng) {
		normalize(links, coords, dim, rng);
		int n = links.length;
		int[] region = regionSizes(dist);
		int capacity = pivots.length * n;
		for (int[] neighs : links)
			capacity += neighs.length;
		// terms: nodes i, j, target distance and weight
		int[] ti = new int[capacity];
		int[] tj = new int[capacity];
		double[] td = new double[capacity];
		double[] tw = new double[capacity];
		int nTerms = 0;
		for (int i = 0; i < n; i++) {
			for (int j : links[i]) {
				// add each link once
				if (j <= i)
					continue;
				ti[nTerms] = i;
				tj[nTerms] = j;
				td[nTerms] = 1.0;
				tw[nTerms++] = 1.0;
			}
		}
		int nLinks = nTerms;
		for (int p = 0; p < pivots.length; p++) {
			for (int i = 0; i < n; i++) {
				double d = dist[p][i];
				// linked nodes are covered by the link terms
				if (d <= 1.0)
					continue;
				ti[nTerms] = i;
				tj[nTerms] = pivots[p];
				td[nTerms] = d;
				tw[nTerms++] = region[p] / (d * d);
			}
		}
		descend(coords, dim, ti, tj, td, tw, nLinks, nTerms, rng);
	}

	/**
	 * Scale the coordinates such that the mean length of links equals
	 * {@code 1} and add a small jitter, see {@link #JITTER}.
	 *
	 * @param links  the neighbours of each node
	 * @param coords the coordinates
	 * @param dim    the number of dimensions
	 * @param rng    the random number generator for the jitter
	 */
	private static void normalize(int[][] links, double[] coords, int dim, RNGDistribution rng) {
		double sum = 0.0;
		int count = 0;
		for (int i = 0; i < links.length; i++) {
			for (int j : links[i])
				sum += StressLayout.distance(coords, dim, i, j);
			count += links[i].length;
		}
		double scale = sum > 0.0 ? count / sum : 1.0;
		for (int k = 0; k < coords.length; k++)
			coords[k] = coords[k] * scale + JITTER * (rng.random01() - 0.5);
	}

	/**
	 * Calculate the size of the region of each pivot, i.e. the number of nodes
	 * that are closer to that pivot than to any other.
	 *
	 * @param dist the distances from each pivot to all nodes
	 * @return the size of the region of each pivot
	 */
	private static int[] regionSizes(int[][] dist) {
		int[] region = new int[dist.length];
		for (int i = 0; i < dist[0].length; i++) {
			int closest = 0;
			for (int p = 1; p < dist.length; p++)
				if (dist[p][i] < dist[closest][i])
					closest = p;
			region[closest]++;
		}
		return region;
	}

	/**
	 * Minimize the stress by stochastic gradient descent. Each epoch processes
	 * all terms in random order. The step size decreases exponentially from
	 * <code>1/w<sub>min</sub></code> to <code>EPSILON/w<sub>max</sub></code>.
	 *
	 * @param coords the coordinates
	 * @param dim    the number of dimensions
	 * @param ti     the first nodes of the terms
	 * @param tj     the second nodes of the terms
	 * @param td     the target distances of the terms
	 * @param tw     the weights of the terms
	 * @param nLinks the number of terms for links, where both nodes move, which
	 *               precede those for pivots, where only the first node moves
	 * @param nTerms the number of terms
	 * @param rng    the random number generator for the order of the updates
	 */
	private static void descend(double[] coords, int dim, int[] ti, int[] tj, double[] td, double[] tw, int nLinks,
			int nTerms, RNGDistribution rng) {
		double wMin = Double.POSITIVE_INFINITY;
		double wMax = 0.0;
		int[] order = new int[nTerms];
		for (int t = 0; t < nTerms; t++) {
			wMin = Math.min(wMin, tw[t]);
			wMax = Math.max(wMax, tw[t]);
			order[t] = t;
		}
		double decay = Math.log(wMax / (wMin * EPSILON)) / (EPOCHS - 1);
		double[] delta = new double[dim];
		for (int e = 0; e < EPOCHS; e++) {
			double eta = Math.exp(-decay * e) / wMin;
			// Fisher-Yates shuffle
			for (int t = nTerms - 1; t > 0; t--) {
				int s = rng.random0n(t + 1);
				int tmp = order[t];
				order[t] = order[s];
				order[s] = tmp;
			}
			for (int t : order) {
				int i = dim * ti[t];
				int j = dim * tj[t];
				double len2 = 0.0;
				for (int d = 0; d < dim; d++) {
					delta[d] = coords[i + d] - coords[j + d];
					len2 += delta[d] * delta[d];
				}
				if (len2 <= 0.0)
					continue;
				boolean isLink = t < nLinks;
				// both nodes move half way, a lone node all the way
				double r = Math.min(tw[t] * eta, 1.0) * (1.0 - td[t] / Math.sqrt(len2)) * (isLink ? 0.5 : 1.0);
				for (int d = 0; d < dim; d++) {
					coords[i + d] -= r * delta[d];
					if (isLink)
						coords[j + d] += r * delta[d];
				}
			}
		}
	}
}
