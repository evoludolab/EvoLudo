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

import org.evoludo.math.RNGDistribution;

/**
 * Layout of arbitrary, possibly disconnected, graphs based on hop distances.
 * Each connected component is embedded by {@link PivotMDS} and refined by
 * {@link StressSGD}. Links have similar lengths in all components. The
 * components are packed around the largest one without overlaps.
 * <p>
 * Graphs are given by the neighbours of each node irrespective of the direction
 * of links, see {@link #merge(int[][], int[][])}.
 */
public final class StressLayout {

	/**
	 * Maximum number of pivots in each component, see {@link PivotMDS}.
	 */
	private static final int MAX_PIVOTS = 50;

	/**
	 * The golden angle in radians, which results in evenly covered spirals.
	 */
	private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

	/**
	 * Irrational multiplier that spreads the heights of spots evenly in 3D.
	 */
	private static final double HEIGHT_RATIO = 0.7548776662466927;

	/**
	 * Gap around components, in hop units. This is also the radius of isolated
	 * nodes.
	 */
	private static final double MARGIN = 0.5;

	/**
	 * Spacing of the spots for isolated nodes relative to their radius. Wide
	 * enough to keep neighbouring spots of the spiral apart.
	 */
	private static final double ISOLATED_SPACING = 1.25;

	/**
	 * Suppress instantiation of utility class.
	 */
	private StressLayout() {
	}

	/**
	 * Get the neighbours of each node irrespective of the direction of links.
	 *
	 * @param out the outgoing links of each node
	 * @param in  the incoming links of each node
	 * @return the neighbours of each node
	 */
	public static int[][] merge(int[][] out, int[][] in) {
		int[][] links = new int[out.length][];
		for (int i = 0; i < out.length; i++) {
			links[i] = Arrays.copyOf(out[i], out[i].length + in[i].length);
			System.arraycopy(in[i], 0, links[i], out[i].length, in[i].length);
		}
		return links;
	}

	/**
	 * Label the connected components of a graph.
	 *
	 * @param links the neighbours of each node
	 * @return the index of the component of each node, numbered consecutively in
	 *         the order of their first nodes
	 */
	public static int[] components(int[][] links) {
		int n = links.length;
		int[] component = new int[n];
		int[] dist = new int[n];
		Arrays.fill(dist, -1);
		int[] queue = new int[n];
		int nComponents = 0;
		for (int s = 0; s < n; s++) {
			if (dist[s] >= 0)
				continue;
			int size = PivotMDS.bfs(links, s, dist, queue);
			for (int t = 0; t < size; t++)
				component[queue[t]] = nComponents;
			nComponents++;
		}
		return component;
	}

	/**
	 * Count the nodes in each component.
	 *
	 * @param component the index of the component of each node
	 * @return the number of nodes in each component
	 *
	 * @see #components(int[][])
	 */
	public static int[] componentSizes(int[] component) {
		int nComponents = 0;
		for (int c : component)
			nComponents = Math.max(nComponents, c + 1);
		int[] sizes = new int[nComponents];
		for (int c : component)
			sizes[c]++;
		return sizes;
	}

	/**
	 * Lay out a graph in {@code dim} dimensions. The layout is centered at the
	 * origin and measured in hop units, see
	 * {@link StressSGD#refine(int[][], int[], int[][], double[], int, RNGDistribution)}.
	 *
	 * @param links the neighbours of each node
	 * @param dim   the number of dimensions, {@code 2} or {@code 3}
	 * @param rng   the random number generator
	 * @return the coordinates with {@code dim} consecutive entries per node
	 */
	public static double[] layout(int[][] links, int dim, RNGDistribution rng) {
		int nNodes = links.length;
		int[] component = components(links);
		int[] sizes = componentSizes(component);
		int nComponents = sizes.length;
		int[][] members = new int[nComponents][];
		for (int c = 0; c < nComponents; c++)
			members[c] = new int[sizes[c]];
		// index of each node within its component
		int[] local = new int[nNodes];
		int[] count = new int[nComponents];
		for (int i = 0; i < nNodes; i++) {
			int c = component[i];
			local[i] = count[c]++;
			members[c][local[i]] = i;
		}
		double[][] parts = new double[nComponents][];
		double[] radii = new double[nComponents];
		Integer[] order = new Integer[nComponents];
		for (int c = 0; c < nComponents; c++) {
			order[c] = c;
			parts[c] = layoutComponent(localLinks(links, members[c], local), dim, rng);
			radii[c] = center(parts[c], dim) + MARGIN;
		}
		// largest components first
		Arrays.sort(order, (a, b) -> Double.compare(radii[b], radii[a]));
		double[] sorted = new double[nComponents];
		for (int c = 0; c < nComponents; c++)
			sorted[c] = radii[order[c]];
		double[] centers = pack(sorted, dim);
		double[] coords = new double[dim * nNodes];
		for (int c = 0; c < nComponents; c++) {
			int[] nodes = members[order[c]];
			double[] part = parts[order[c]];
			for (int t = 0; t < nodes.length; t++)
				for (int d = 0; d < dim; d++)
					coords[dim * nodes[t] + d] = centers[dim * c + d] + part[dim * t + d];
		}
		center(coords, dim);
		return coords;
	}

	/**
	 * Lay out a connected component.
	 *
	 * @param links the neighbours of each node
	 * @param dim   the number of dimensions
	 * @param rng   the random number generator
	 * @return the coordinates of the nodes
	 */
	private static double[] layoutComponent(int[][] links, int dim, RNGDistribution rng) {
		int m = links.length;
		if (m > dim) {
			int[] pivots = new int[Math.min(MAX_PIVOTS, m)];
			int[][] dist = PivotMDS.selectPivots(links, pivots);
			double[] coords = PivotMDS.embed(dist, dim);
			StressSGD.refine(links, pivots, dist, coords, dim, rng);
			return coords;
		}
		// too small for an embedding: regular polygon with sides of length 1
		double[] coords = new double[dim * m];
		if (m < 2)
			return coords;
		double r = 0.5 / Math.sin(Math.PI / m);
		for (int t = 0; t < m; t++) {
			coords[dim * t] = r * Math.cos(2.0 * Math.PI * t / m);
			coords[dim * t + 1] = r * Math.sin(2.0 * Math.PI * t / m);
		}
		return coords;
	}

	/**
	 * Extract the links of a component.
	 *
	 * @param links   the links of all nodes
	 * @param members the nodes of the component
	 * @param local   the index of each node within its component
	 * @return the links between the nodes of the component
	 */
	private static int[][] localLinks(int[][] links, int[] members, int[] local) {
		int[][] sub = new int[members.length][];
		for (int t = 0; t < members.length; t++) {
			int[] neighs = links[members[t]];
			sub[t] = new int[neighs.length];
			for (int k = 0; k < neighs.length; k++)
				sub[t][k] = local[neighs[k]];
		}
		return sub;
	}

	/**
	 * Calculate the distance between two nodes.
	 *
	 * @param coords the coordinates with {@code dim} consecutive entries per node
	 * @param dim    the number of dimensions
	 * @param i      the index of the first node
	 * @param j      the index of the second node
	 * @return the distance
	 */
	public static double distance(double[] coords, int dim, int i, int j) {
		double dist2 = 0.0;
		for (int d = 0; d < dim; d++) {
			double dx = coords[dim * i + d] - coords[dim * j + d];
			dist2 += dx * dx;
		}
		return Math.sqrt(dist2);
	}

	/**
	 * Shift the center of mass of {@code coords} to the origin.
	 *
	 * @param coords the coordinates with {@code dim} consecutive entries per node
	 * @param dim    the number of dimensions
	 * @return the distance of the outermost node from the origin
	 */
	public static double center(double[] coords, int dim) {
		int m = coords.length / dim;
		double[] mean = new double[dim];
		for (int t = 0; t < m; t++)
			for (int d = 0; d < dim; d++)
				mean[d] += coords[dim * t + d] / m;
		double max2 = 0.0;
		for (int t = 0; t < m; t++) {
			double r2 = 0.0;
			for (int d = 0; d < dim; d++) {
				double x = coords[dim * t + d] - mean[d];
				coords[dim * t + d] = x;
				r2 += x * x;
			}
			max2 = Math.max(max2, r2);
		}
		return Math.sqrt(max2);
	}

	/**
	 * Pack components around the first one such that the circles (spheres in 3D)
	 * enclosing them do not overlap. Each component is placed at the first vacant
	 * spot along a spiral, which covers the plane (space) evenly. For efficiency,
	 * the typically numerous isolated nodes are only checked against components
	 * with links, which may leave some isolated nodes close together in 3D.
	 *
	 * @param radii the radii of the components in descending order
	 * @param dim   the number of dimensions
	 * @return the centers of the components
	 */
	private static double[] pack(double[] radii, int dim) {
		double[] centers = new double[dim * radii.length];
		double[] spot = new double[dim];
		int nLinked = 0;
		while (nLinked < radii.length && radii[nLinked] > MARGIN)
			nLinked++;
		int k = 0;
		for (int c = 1; c < radii.length; c++) {
			// spots rejected before remain occupied for components of the same size
			if (radii[c] < radii[c - 1])
				k = 0;
			boolean isolated = c >= nLinked;
			double spacing = isolated ? ISOLATED_SPACING * radii[c] : radii[c];
			do {
				k++;
				double planar = spacing * (dim > 2 ? Math.cbrt(k) : Math.sqrt(k));
				if (dim > 2) {
					double z = 2.0 * (k * HEIGHT_RATIO % 1.0) - 1.0;
					spot[2] = planar * z;
					planar *= Math.sqrt(1.0 - z * z);
				}
				spot[0] = planar * Math.cos(k * GOLDEN_ANGLE);
				spot[1] = planar * Math.sin(k * GOLDEN_ANGLE);
			} while (!isVacant(spot, radii[c], radii, centers, isolated ? nLinked : c));
			System.arraycopy(spot, 0, centers, dim * c, dim);
		}
		return centers;
	}

	/**
	 * Check whether a component fits at {@code spot}, see
	 * {@link #pack(double[], int)}.
	 *
	 * @param spot    the proposed center
	 * @param radius  the radius of the component
	 * @param radii   the radii of all components
	 * @param centers the centers of the components already placed
	 * @param nPlaced the number of components to check
	 * @return {@code true} if there is no overlap with the first {@code nPlaced}
	 *         components
	 */
	private static boolean isVacant(double[] spot, double radius, double[] radii, double[] centers, int nPlaced) {
		int dim = spot.length;
		for (int b = 0; b < nPlaced; b++) {
			double dist2 = 0.0;
			for (int d = 0; d < dim; d++) {
				double dx = spot[d] - centers[dim * b + d];
				dist2 += dx * dx;
			}
			double contact = radii[b] + radius;
			if (dist2 < contact * contact)
				return false;
		}
		return true;
	}
}
