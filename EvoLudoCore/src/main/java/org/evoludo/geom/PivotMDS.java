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

import java.util.Arrays;

/**
 * Pivot multidimensional scaling (Pivot MDS) of graphs, see Brandes &amp; Pich
 * (2007) Eigensolver methods for progressive multidimensional scaling of large
 * data, Graph Drawing 2006, LNCS 4372, 42-53.
 * <p>
 * The graph-theoretical (hop) distances between all nodes and a small set of
 * pivot nodes are embedded in {@code dim} dimensions. With {@code k} pivots,
 * {@code n} nodes and {@code m} links the effort is {@code O(k (n + m))} for
 * the breadth-first searches plus <code>O(k<sup>2</sup> n)</code> for the
 * eigenvectors. The resulting placement reflects the global structure of the
 * graph well but nodes with similar distances to all pivots end up close
 * together or even on top of each other. Hence the placement serves as seed for
 * a subsequent refinement, see {@link StressSGD}.
 * <p>
 * Graphs must be connected and are given by the neighbours of each node
 * irrespective of the direction of links.
 */
public final class PivotMDS {

	/**
	 * Number of iterations of the power method for each eigenvector.
	 */
	private static final int POWER_ITERATIONS = 100;

	/**
	 * Suppress instantiation of utility class.
	 */
	private PivotMDS() {
	}

	/**
	 * Select pivots and measure the hop distances from each pivot to all nodes. The
	 * first pivot is the node with the highest degree, each further pivot is the
	 * node farthest from all previous pivots (max-min strategy).
	 *
	 * @param links  the neighbours of each node
	 * @param pivots the array for storing the pivots, at most one per node
	 * @return the distances, one row per pivot with one entry for each node
	 * @throws IllegalArgumentException if the graph is not connected
	 */
	public static int[][] selectPivots(int[][] links, int[] pivots) {
		int n = links.length;
		int[][] dist = new int[pivots.length][n];
		int[] queue = new int[n];
		int[] minDist = new int[n];
		Arrays.fill(minDist, Integer.MAX_VALUE);
		int pivot = 0;
		for (int i = 1; i < n; i++)
			if (links[i].length > links[pivot].length)
				pivot = i;
		for (int p = 0; p < pivots.length; p++) {
			pivots[p] = pivot;
			minDist[pivot] = 0;
			Arrays.fill(dist[p], -1);
			if (bfs(links, pivot, dist[p], queue) < n)
				throw new IllegalArgumentException("graph must be connected");
			for (int i = 0; i < n; i++) {
				minDist[i] = Math.min(minDist[i], dist[p][i]);
				if (minDist[i] > minDist[pivot])
					pivot = i;
			}
		}
		return dist;
	}

	/**
	 * Breadth-first search from {@code source}, which skips all nodes with
	 * non-negative distances. The reached nodes are stored in {@code queue} in the
	 * order of their discovery.
	 *
	 * @param links  the neighbours of each node
	 * @param source the starting node
	 * @param dist   the distances of all nodes, negative if not yet visited
	 * @param queue  the array for the reached nodes
	 * @return the number of reached nodes
	 */
	static int bfs(int[][] links, int source, int[] dist, int[] queue) {
		dist[source] = 0;
		queue[0] = source;
		int tail = 1;
		for (int head = 0; head < tail; head++) {
			int node = queue[head];
			for (int neigh : links[node]) {
				if (dist[neigh] >= 0)
					continue;
				dist[neigh] = dist[node] + 1;
				queue[tail++] = neigh;
			}
		}
		return tail;
	}

	/**
	 * Embed a graph in {@code dim} dimensions based on the hop distances from its
	 * pivots. The coordinates are centered at the origin. The scale is arbitrary
	 * but the same for all dimensions.
	 *
	 * @param dist the distances from each pivot to all nodes, see
	 *             {@link #selectPivots(int[][], int[])}
	 * @param dim  the number of dimensions, less than the number of pivots
	 * @return the coordinates with {@code dim} consecutive entries per node
	 */
	public static double[] embed(int[][] dist, int dim) {
		double[][] c = centeredProducts(dist);
		double[][] b = gram(c);
		int n = c[0].length;
		double[] coords = new double[dim * n];
		double[][] evecs = new double[dim][];
		double[] x = new double[n];
		for (int d = 0; d < dim; d++) {
			double[] v = powerIteration(b, evecs, d);
			evecs[d] = v;
			Arrays.fill(x, 0.0);
			for (int p = 0; p < c.length; p++)
				for (int i = 0; i < n; i++)
					x[i] += c[p][i] * v[p];
			// the squared length of Cv is the eigenvalue mu. hence Cv scales with
			// sqrt(mu) times the square root of the variance along the axis; dividing by
			// mu^(1/4) restores the relative extent of the axes.
			double mu = dot(x, x);
			double scale = mu > 0.0 ? 1.0 / Math.sqrt(Math.sqrt(mu)) : 0.0;
			for (int i = 0; i < n; i++)
				coords[dim * i + d] = scale * x[i];
		}
		return coords;
	}

	/**
	 * Double-center the squared distances and scale them by {@code -1/2}, which
	 * turns them into (approximate) inner products.
	 *
	 * @param dist the distances from each pivot to all nodes
	 * @return the centered products, one row per pivot
	 */
	private static double[][] centeredProducts(int[][] dist) {
		int k = dist.length;
		int n = dist[0].length;
		double[][] c = new double[k][n];
		double[] nodeMean = new double[n];
		for (int p = 0; p < k; p++) {
			double pivotMean = 0.0;
			for (int i = 0; i < n; i++) {
				c[p][i] = -0.5 * dist[p][i] * dist[p][i];
				pivotMean += c[p][i] / n;
			}
			for (int i = 0; i < n; i++) {
				c[p][i] -= pivotMean;
				nodeMean[i] += c[p][i] / k;
			}
		}
		for (double[] cp : c)
			for (int i = 0; i < n; i++)
				cp[i] -= nodeMean[i];
		return c;
	}

	/**
	 * Calculate the Gram matrix <code>C<sup>T</sup>C</code> of the centered
	 * products.
	 *
	 * @param c the centered products, one row per pivot
	 * @return the symmetric {@code k x k} Gram matrix
	 */
	private static double[][] gram(double[][] c) {
		int k = c.length;
		double[][] b = new double[k][k];
		for (int p = 0; p < k; p++)
			for (int q = 0; q <= p; q++)
				b[p][q] = b[q][p] = dot(c[p], c[q]);
		return b;
	}

	/**
	 * Find the eigenvector with the {@code d}-th largest eigenvalue of the
	 * symmetric matrix {@code b} using the power method. The iterates are kept
	 * orthogonal to the eigenvectors already found. The deterministic start
	 * vector renders the embedding reproducible.
	 *
	 * @param b     the symmetric matrix
	 * @param evecs the eigenvectors found so far
	 * @param d     the number of eigenvectors found so far
	 * @return the normalized eigenvector
	 */
	private static double[] powerIteration(double[][] b, double[][] evecs, int d) {
		int k = b.length;
		double[] v = new double[k];
		for (int j = 0; j < k; j++)
			v[j] = Math.sin(1.0 + j + 0.618 * (d + 1) * k);
		double[] w = new double[k];
		orthonormalize(v, evecs, d);
		for (int it = 0; it < POWER_ITERATIONS; it++) {
			for (int p = 0; p < k; p++)
				w[p] = dot(b[p], v);
			if (!orthonormalize(w, evecs, d))
				break;
			double[] tmp = v;
			v = w;
			w = tmp;
		}
		return v;
	}

	/**
	 * Remove the components of {@code v} along the first {@code d} vectors of
	 * {@code evecs} and normalize the remainder.
	 *
	 * @param v     the vector to orthonormalize
	 * @param evecs the orthonormal vectors
	 * @param d     the number of vectors in {@code evecs}
	 * @return {@code false} if nothing remains of {@code v}
	 */
	private static boolean orthonormalize(double[] v, double[][] evecs, int d) {
		for (int e = 0; e < d; e++) {
			double along = dot(v, evecs[e]);
			for (int j = 0; j < v.length; j++)
				v[j] -= along * evecs[e][j];
		}
		double norm = Math.sqrt(dot(v, v));
		if (norm <= 0.0)
			return false;
		for (int j = 0; j < v.length; j++)
			v[j] /= norm;
		return true;
	}

	/**
	 * Calculate the dot product of two vectors.
	 *
	 * @param a the first vector
	 * @param b the second vector
	 * @return the dot product
	 */
	private static double dot(double[] a, double[] b) {
		double sum = 0.0;
		for (int i = 0; i < a.length; i++)
			sum += a[i] * b[i];
		return sum;
	}
}
