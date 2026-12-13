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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.evoludo.math.RNGDistribution;
import org.junit.jupiter.api.Test;

/**
 * Tests for laying out graphs based on hop distances with {@link StressLayout},
 * which relies on {@link PivotMDS} and {@link StressSGD}.
 */
class StressLayoutTest {

	/**
	 * Number of pivots used in tests.
	 */
	private static final int PIVOTS = 20;

	/**
	 * Side length of the square grid used in tests.
	 */
	private static final int SIDE = 12;

	/**
	 * Hop distances and the order of discovery of a breadth-first search, which
	 * ignores other components.
	 */
	@Test
	void bfsMeasuresHopDistances() {
		// path 0-1-2-3 and an isolated node 4
		int[][] links = adjacency(new int[][] { { 0, 1 }, { 2, 1 }, { 2, 3 } }, 5);
		int[] dist = { -1, -1, -1, -1, -1 };
		int[] queue = new int[5];
		assertEquals(4, PivotMDS.bfs(links, 0, dist, queue));
		assertArrayEquals(new int[] { 0, 1, 2, 3, -1 }, dist);
		assertEquals(3, queue[3]);
	}

	/**
	 * The first pivot is the hub and each further one is as far as possible from
	 * all others.
	 */
	@Test
	void pivotsAreSpreadOut() {
		// path 0-...-9 with shortcuts 2-4-6, which turn node 4 into the hub
		int[][] links = path(10);
		links[2] = new int[] { 1, 3, 4 };
		links[4] = new int[] { 3, 5, 2, 6 };
		links[6] = new int[] { 5, 7, 4 };
		int[] pivots = new int[3];
		int[][] dist = PivotMDS.selectPivots(links, pivots);
		assertArrayEquals(new int[] { 4, 9, 0 }, pivots);
		assertArrayEquals(new int[] { 3, 2, 1, 1, 0, 1, 1, 2, 3, 4 }, dist[0]);
	}

	/**
	 * Disconnected graphs have no hop distances between all nodes and are rejected.
	 */
	@Test
	void disconnectedGraphsAreRejected() {
		int[][] links = adjacency(new int[][] { { 0, 1 }, { 2, 3 } }, 4);
		int[] pivots = new int[2];
		assertThrows(IllegalArgumentException.class, () -> PivotMDS.selectPivots(links, pivots));
	}

	/**
	 * Hop distances along a path are exact in one dimension, hence the embedding is
	 * a straight line of equally spaced nodes.
	 */
	@Test
	void pathIsEmbeddedAsLine() {
		int n = 50;
		for (int dim : new int[] { 2, 3 }) {
			double[] coords = embed(path(n), dim, PIVOTS);
			double step = StressLayout.distance(coords, dim, 0, 1);
			assertTrue(step > 0.0);
			for (int i = 1; i < n; i++)
				assertEquals(step * i, StressLayout.distance(coords, dim, 0, i), 1e-6 * step * n);
		}
	}

	/**
	 * The embedding is centered at the origin and preserves the structure of a
	 * grid.
	 */
	@Test
	void gridKeepsItsStructure() {
		int[][] out = adjacency(grid(), SIDE * SIDE);
		for (int dim : new int[] { 2, 3 }) {
			double[] coords = embed(out, dim, PIVOTS);
			double[] sum = new double[dim];
			for (int i = 0; i < coords.length; i++)
				sum[i % dim] += coords[i];
			assertArrayEquals(new double[dim], sum, 1e-8 * StressLayout.distance(coords, dim, 0, out.length - 1) * out.length);
			assertTrue(correlation(out, coords, dim) > 0.9);
		}
	}

	/**
	 * The refinement retains the structure of a grid.
	 */
	@Test
	void refinedGridKeepsItsStructure() {
		int[][] out = adjacency(grid(), SIDE * SIDE);
		double[] coords = refine(out, embed(out, 2, PIVOTS), 2, PIVOTS);
		assertTrue(correlation(out, coords, 2) > 0.9);
		// hop distances on a grid exceed straight distances by 4/pi on average, which
		// stretches links
		assertEquals(4.0 / Math.PI, meanLinkLength(out, coords, 2), 0.1);
	}

	/**
	 * The refinement reproduces the hop distances of a path.
	 */
	@Test
	void refinedPathHasUnitLinks() {
		int n = 50;
		int[][] out = path(n);
		for (int dim : new int[] { 2, 3 }) {
			double[] coords = embed(out, dim, PIVOTS);
			refine(out, coords, dim, PIVOTS);
			assertEquals(1.0, meanLinkLength(out, coords, dim), 0.05);
			assertEquals(n - 1.0, StressLayout.distance(coords, dim, 0, n - 1), 0.05 * n);
		}
	}

	/**
	 * The refinement lowers the stress of a random graph, where Pivot MDS places
	 * many nodes close together. More pivots approximate the stress better.
	 */
	@Test
	void refinementLowersStress() {
		int[][] out = randomGraph(300, 600);
		for (int dim : new int[] { 2, 3 }) {
			double[] coords = embed(out, dim, 50);
			double[] full = coords.clone();
			double seed = stress(out, coords, dim);
			refine(out, coords, dim, 50);
			double sparse = stress(out, coords, dim);
			assertTrue(sparse < 0.97 * seed, "stress " + seed + " -> " + sparse);
			refine(out, full, dim, out.length);
			double exact = stress(out, full, dim);
			assertTrue(exact < 0.9 * sparse, "stress " + sparse + " -> " + exact);
		}
	}

	/**
	 * The leaves of a star are equivalent and some end up on top of each other in
	 * the embedding. The refinement separates them.
	 */
	@Test
	void refinementSeparatesCoincidentNodes() {
		int n = 100;
		int[][] links = new int[n - 1][];
		for (int i = 1; i < n; i++)
			links[i - 1] = new int[] { 0, i };
		int[][] out = adjacency(links, n);
		double[] coords = embed(out, 2, PIVOTS);
		assertEquals(0.0, closest(coords, 2), 1e-6 * meanLinkLength(out, coords, 2));
		refine(out, coords, 2, PIVOTS);
		assertTrue(closest(coords, 2) > 1e-6);
	}

	/**
	 * Components are found irrespective of the direction of links.
	 */
	@Test
	void componentsIgnoreDirections() {
		int[][] links = { { 4, 0 }, { 2, 4 }, { 1, 5 }, { 3, 3 } };
		int[] expected = { 0, 1, 0, 2, 0, 1 };
		assertArrayEquals(expected, StressLayout.components(StressLayout.merge(tails(links, 6), heads(links, 6))));
		assertArrayEquals(expected, StressLayout.components(adjacency(links, 6)));
		assertArrayEquals(new int[] { 3, 2, 1 }, StressLayout.componentSizes(expected));
	}

	/**
	 * Components of all sizes, including pairs, triangles and isolated nodes, are
	 * laid out separately and do not overlap.
	 */
	@Test
	void componentsDoNotOverlap() {
		List<int[]> links = new ArrayList<>();
		// two grids, two triangles and three pairs among isolated nodes
		int size = SIDE * SIDE;
		for (int[] link : grid()) {
			links.add(link);
			links.add(new int[] { link[0] + size, link[1] + size });
		}
		for (int t = 2 * size; t < 2 * size + 6; t += 3) {
			links.add(new int[] { t, t + 1 });
			links.add(new int[] { t + 1, t + 2 });
			links.add(new int[] { t + 2, t });
		}
		for (int p = 2 * size + 6; p < 2 * size + 12; p += 2)
			links.add(new int[] { p, p + 1 });
		int n = 3 * size;
		int[][] out = adjacency(links.toArray(new int[0][]), n);
		int[] component = StressLayout.components(out);
		for (int dim : new int[] { 2, 3 }) {
			double[] coords = StressLayout.layout(out, dim, rng());
			double[] sum = new double[dim];
			for (int i = 0; i < coords.length; i++) {
				assertTrue(Double.isFinite(coords[i]));
				sum[i % dim] += coords[i];
			}
			assertArrayEquals(new double[dim], sum, 1e-6);
			for (int i = 0; i < n; i++) {
				for (int j = 0; j < i; j++) {
					// isolated nodes may end up close together in 3D
					if (component[i] == component[j] || (dim == 3 && out[i].length + out[j].length == 0))
						continue;
					assertTrue(StressLayout.distance(coords, dim, i, j) > 0.99, dim + "D nodes " + i + ", " + j);
				}
			}
			assertEquals(1.0, StressLayout.distance(coords, dim, 2 * size, 2 * size + 1), 0.2);
			assertEquals(1.0, StressLayout.distance(coords, dim, 2 * size + 6, 2 * size + 7), 1e-8);
		}
	}

	/**
	 * The same seed yields the same layout.
	 */
	@Test
	void layoutIsReproducible() {
		int[][] out = randomGraph(100, 200);
		double[][] coords = new double[2][];
		for (int i = 0; i < 2; i++)
			coords[i] = StressLayout.layout(out, 2, rng());
		assertArrayEquals(coords[0], coords[1]);
	}

	/**
	 * Create a seeded random number generator.
	 *
	 * @return the random number generator
	 */
	private static RNGDistribution rng() {
		RNGDistribution rng = new RNGDistribution.Uniform();
		rng.setSeed(1234);
		return rng;
	}

	/**
	 * Embed a connected graph.
	 *
	 * @param out     the neighbours of each node
	 * @param dim     the number of dimensions
	 * @param nPivots the number of pivots
	 * @return the coordinates
	 */
	private static double[] embed(int[][] out, int dim, int nPivots) {
		return PivotMDS.embed(PivotMDS.selectPivots(out, new int[nPivots]), dim);
	}

	/**
	 * Refine the coordinates of a connected graph.
	 *
	 * @param out     the neighbours of each node
	 * @param coords  the coordinates, which are replaced
	 * @param dim     the number of dimensions
	 * @param nPivots the number of pivots
	 * @return the refined coordinates
	 */
	private static double[] refine(int[][] out, double[] coords, int dim, int nPivots) {
		int[] pivots = new int[nPivots];
		int[][] dist = PivotMDS.selectPivots(out, pivots);
		StressSGD.refine(out, pivots, dist, coords, dim, rng());
		return coords;
	}

	/**
	 * Create the undirected adjacency lists of a path.
	 *
	 * @param n the number of nodes
	 * @return the neighbours of each node
	 */
	private static int[][] path(int n) {
		int[][] links = new int[n - 1][];
		for (int i = 0; i < n - 1; i++)
			links[i] = new int[] { i, i + 1 };
		return adjacency(links, n);
	}

	/**
	 * Create the links of a square grid, see {@link #SIDE}.
	 *
	 * @return the links
	 */
	private static int[][] grid() {
		List<int[]> links = new ArrayList<>();
		for (int i = 0; i < SIDE * SIDE; i++) {
			if (i % SIDE < SIDE - 1)
				links.add(new int[] { i, i + 1 });
			if (i + SIDE < SIDE * SIDE)
				links.add(new int[] { i, i + SIDE });
		}
		return links.toArray(new int[0][]);
	}

	/**
	 * Create the undirected adjacency lists of a connected random graph, i.e. a
	 * random tree with additional random links.
	 *
	 * @param n      the number of nodes
	 * @param nLinks the number of links
	 * @return the neighbours of each node
	 */
	private static int[][] randomGraph(int n, int nLinks) {
		RNGDistribution rng = rng();
		int[][] links = new int[nLinks][];
		for (int l = 0; l < nLinks; l++) {
			int i = l < n - 1 ? l + 1 : 1 + rng.random0n(n - 1);
			links[l] = new int[] { i, rng.random0n(i) };
		}
		return adjacency(links, n);
	}

	/**
	 * Get the outgoing links of each node.
	 *
	 * @param links the directed links
	 * @param n     the number of nodes
	 * @return the target nodes of each node
	 */
	private static int[][] tails(int[][] links, int n) {
		return collect(links, n, true, false);
	}

	/**
	 * Get the incoming links of each node.
	 *
	 * @param links the directed links
	 * @param n     the number of nodes
	 * @return the source nodes of each node
	 */
	private static int[][] heads(int[][] links, int n) {
		return collect(links, n, false, true);
	}

	/**
	 * Get the neighbours of each node irrespective of the direction of links.
	 *
	 * @param links the links
	 * @param n     the number of nodes
	 * @return the neighbours of each node
	 */
	private static int[][] adjacency(int[][] links, int n) {
		return collect(links, n, true, true);
	}

	/**
	 * Convert a list of links into adjacency lists.
	 *
	 * @param links the links
	 * @param n     the number of nodes
	 * @param out   {@code true} to include outgoing links
	 * @param in    {@code true} to include incoming links
	 * @return the adjacency lists
	 */
	private static int[][] collect(int[][] links, int n, boolean out, boolean in) {
		List<List<Integer>> lists = new ArrayList<>();
		for (int i = 0; i < n; i++)
			lists.add(new ArrayList<>());
		for (int[] link : links) {
			if (out)
				lists.get(link[0]).add(link[1]);
			if (in)
				lists.get(link[1]).add(link[0]);
		}
		int[][] adjacency = new int[n][];
		for (int i = 0; i < n; i++)
			adjacency[i] = lists.get(i).stream().mapToInt(Integer::intValue).toArray();
		return adjacency;
	}

	/**
	 * Find the smallest distance between any two nodes.
	 *
	 * @param coords the coordinates
	 * @param dim    the number of dimensions
	 * @return the smallest distance
	 */
	private static double closest(double[] coords, int dim) {
		double min = Double.POSITIVE_INFINITY;
		for (int i = 0; i < coords.length / dim; i++)
			for (int j = 0; j < i; j++)
				min = Math.min(min, StressLayout.distance(coords, dim, i, j));
		return min;
	}

	/**
	 * Calculate the mean length of the links.
	 *
	 * @param out    the neighbours of each node
	 * @param coords the coordinates
	 * @param dim    the number of dimensions
	 * @return the mean length
	 */
	private static double meanLinkLength(int[][] out, double[] coords, int dim) {
		double sum = 0.0;
		int count = 0;
		for (int i = 0; i < out.length; i++) {
			for (int j : out[i]) {
				sum += StressLayout.distance(coords, dim, i, j);
				count++;
			}
		}
		return sum / count;
	}

	/**
	 * Accumulate sums over all pairs of nodes of a connected graph.
	 *
	 * @param out    the neighbours of each node
	 * @param coords the coordinates
	 * @param dim    the number of dimensions
	 * @return the number of pairs, the sums of the hop distances {@code h}, the
	 *         distances {@code x}, {@code h*h}, {@code x*x}, {@code h*x},
	 *         {@code x/h} and {@code (x/h)*(x/h)}
	 */
	private static double[] pairSums(int[][] out, double[] coords, int dim) {
		int n = out.length;
		int[] pivots = new int[n];
		int[][] dist = PivotMDS.selectPivots(out, pivots);
		double[] sums = new double[8];
		for (int i = 0; i < n; i++) {
			for (int j = 0; j < i; j++) {
				double h = dist[i][pivots[j]];
				double x = StressLayout.distance(coords, dim, pivots[i], pivots[j]);
				double[] terms = { 1.0, h, x, h * h, x * x, h * x, x / h, x * x / (h * h) };
				for (int s = 0; s < sums.length; s++)
					sums[s] += terms[s];
			}
		}
		return sums;
	}

	/**
	 * Calculate the correlation between hop distances and distances in the layout.
	 *
	 * @param out    the neighbours of each node
	 * @param coords the coordinates
	 * @param dim    the number of dimensions
	 * @return the correlation coefficient
	 */
	private static double correlation(int[][] out, double[] coords, int dim) {
		double[] s = pairSums(out, coords, dim);
		return (s[0] * s[5] - s[1] * s[2]) / Math.sqrt((s[0] * s[3] - s[1] * s[1]) * (s[0] * s[4] - s[2] * s[2]));
	}

	/**
	 * Calculate the mean stress of the layout, i.e. the squared relative deviations
	 * of distances from hop distances, for the scale that minimizes it.
	 *
	 * @param out    the neighbours of each node
	 * @param coords the coordinates
	 * @param dim    the number of dimensions
	 * @return the mean stress per pair of nodes
	 */
	private static double stress(int[][] out, double[] coords, int dim) {
		double[] s = pairSums(out, coords, dim);
		return 1.0 - s[6] * s[6] / (s[7] * s[0]);
	}
}
