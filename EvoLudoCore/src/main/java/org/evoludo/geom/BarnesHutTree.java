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

import org.evoludo.math.ArrayMath;

/**
 * Spatial tree for Barnes-Hut approximations of pairwise interactions between
 * {@code n} points in 2D (quadtree) or 3D (octree). Each cell of the tree
 * covers a cube and stores the number of points it contains together with
 * their center of mass and second moments. Interactions with distant cells can
 * then be approximated by a multipole expansion about their center of mass,
 * which reduces the costs of computing all interactions from
 * {@code O(n<sup>2</sup>)} to {@code O(n log n)}.
 * <p>
 * Points may move after the tree has been built, see
 * {@link #shift(int, double, double, double)}. This updates the center of mass
 * and the second moments of all cells containing the point, such that
 * approximations always reflect the current positions. However, the assignment
 * of points to cells is only updated by rebuilding the tree. The approximations
 * use a conservative bound on point movement until the next rebuild.
 * <p>
 * The cells are stored in arrays in depth-first pre-order, such that the
 * descendants of cell {@code c} occupy the indices {@code c+1} through
 * {@code getSkip()[c]-1}. This permits stackless traversals: if a cell is
 * accepted (or is a leaf) proceed with {@code getSkip()[c]}, otherwise descend
 * by proceeding with {@code c+1}. The points of cell {@code c} are
 * {@code getOrder()[k]} for {@code getStart()[c] <= k < getEnd()[c]}. The root
 * cell, {@code c=0}, contains all points.
 * <p>
 * The point and cell arrays are retained and reused between successive calls to
 * {@link #build(double[], int)}.
 */
public class BarnesHutTree {

	/**
	 * Maximum number of points in a leaf cell.
	 */
	public static final int LEAF_SIZE = 8;

	/**
	 * Maximum depth of the tree. Limits the recursion for (nearly) coincident
	 * points, which end up in the same leaf cell regardless of {@link #LEAF_SIZE}.
	 */
	public static final int MAX_DEPTH = 32;

	/**
	 * The dimension of the space, {@code 2} or {@code 3}.
	 */
	private final int dim;

	/**
	 * The number of children of each cell, {@code 2<sup>dim</sup>}.
	 */
	private final int nChildren;

	/**
	 * The number of entries of the second moments per cell, {@code 3} in 2D and
	 * {@code 6} in 3D.
	 */
	private final int nMom2;

	/**
	 * The coordinates of the points, {@code dim} consecutive entries per point.
	 * The array is provided by the caller and updated by
	 * {@link #shift(int, double, double, double)}.
	 */
	private double[] pos;

	/**
	 * Coordinates at the most recent tree build.
	 */
	private double[] originalPos = new double[0];

	/**
	 * The indices of the points ordered by cells.
	 */
	private int[] order = new int[0];

	/**
	 * The rank of each point in {@link #order}, i.e. {@code order[rank[i]]==i}.
	 */
	private int[] rank = new int[0];

	/**
	 * The leaf cell containing each point.
	 */
	private int[] leafOf = new int[0];

	/**
	 * Scratch array for sorting the points of a cell by child cells.
	 */
	private int[] scratch = new int[0];

	/**
	 * The number of cells in the tree.
	 */
	private int nCells;

	/**
	 * The index of the first point of each cell in {@link #order}.
	 */
	private int[] start = new int[0];

	/**
	 * The index after the last point of each cell in {@link #order}.
	 */
	private int[] end = new int[0];

	/**
	 * The index of the next cell that is not a descendant of each cell.
	 */
	private int[] skip = new int[0];

	/**
	 * The parent of each cell, {@code -1} for the root cell.
	 */
	private int[] parent = new int[0];

	/**
	 * The edge length of each cell.
	 */
	private double[] size = new double[0];

	/**
	 * Maximum displacement since the build of any point belonging to each cell.
	 */
	private double[] drift = new double[0];

	/**
	 * The center of mass of the points in each cell, {@code dim} consecutive
	 * entries per cell.
	 */
	private double[] com = new double[0];

	/**
	 * The second moments of the points in each cell about the origin, i.e. the
	 * sum of {@code x x<sup>T</sup>} over all points {@code x} in the cell. Only
	 * the upper triangle of the symmetric matrix is stored, row by row, with
	 * {@link #nMom2} consecutive entries per cell: {@code xx, xy, yy} in 2D and
	 * {@code xx, xy, xz, yy, yz, zz} in 3D.
	 */
	private double[] mom2 = new double[0];

	/**
	 * Flags indicating leaf cells.
	 */
	private boolean[] leaf = new boolean[0];

	/**
	 * Create a new tree for points in {@code dim} dimensions.
	 *
	 * @param dim the dimension of the space, {@code 2} or {@code 3}
	 */
	public BarnesHutTree(int dim) {
		if (dim != 2 && dim != 3)
			throw new IllegalArgumentException("dimension must be 2 or 3");
		this.dim = dim;
		nChildren = 1 << dim;
		nMom2 = dim * (dim + 1) / 2;
	}

	/**
	 * Build the tree for the first {@code n} points with coordinates {@code pos}.
	 * The tree keeps a reference to {@code pos}, which is updated by
	 * {@link #shift(int, double, double, double)}.
	 *
	 * @param pos the coordinates of the points, {@code dim} consecutive entries
	 *            per point
	 * @param n   the number of points
	 */
	public void build(double[] pos, int n) {
		this.pos = pos;
		if (originalPos.length < n * dim)
			originalPos = new double[n * dim];
		System.arraycopy(pos, 0, originalPos, 0, n * dim);
		if (order.length < n) {
			order = new int[n];
			rank = new int[n];
			leafOf = new int[n];
			scratch = new int[n];
		}
		nCells = 0;
		if (n == 0)
			return;
		// the root cell is centered at the origin and its size is a power of two,
		// such that the cell boundaries remain the same as long as the points stay
		// within the root cell. This keeps approximations consistent between
		// successive builds for slowly moving points.
		double[] center = new double[dim];
		double maxAbs = 0.0;
		for (int k = 0; k < n * dim; k++) {
			if (!Double.isFinite(pos[k]))
				throw new IllegalArgumentException("non-finite point in Barnes-Hut tree");
			maxAbs = Math.max(maxAbs, Math.abs(pos[k]));
		}
		double half = 1.0;
		while (half <= maxAbs)
			half *= 2.0;
		while (half > 1e-300 && 0.5 * half > maxAbs)
			half *= 0.5;
		for (int i = 0; i < n; i++)
			order[i] = i;
		buildCell(-1, 0, n, center, half, 0);
		for (int k = 0; k < n; k++)
			rank[order[k]] = k;
	}

	/**
	 * Recursively build the cell covering the cube with the given {@code center}
	 * and half edge length {@code half} for the points {@code order[lo]} through
	 * {@code order[hi-1]}.
	 *
	 * @param up     the parent cell, {@code -1} for the root cell
	 * @param lo     the index of the first point in {@link #order}
	 * @param hi     the index after the last point in {@link #order}
	 * @param center the center of the cube
	 * @param half   half the edge length of the cube
	 * @param depth  the depth of the cell in the tree
	 */
	private void buildCell(int up, int lo, int hi, double[] center, double half, int depth) {
		int c = nCells++;
		ensureCapacity(nCells);
		start[c] = lo;
		end[c] = hi;
		parent[c] = up;
		size[c] = half + half;
		drift[c] = 0.0;
		// center of mass and second moments in a single pass over the points
		int cdim = c * dim;
		int cmom = c * nMom2;
		Arrays.fill(com, cdim, cdim + dim, 0.0);
		Arrays.fill(mom2, cmom, cmom + nMom2, 0.0);
		for (int k = lo; k < hi; k++) {
			int idim = order[k] * dim;
			int q = cmom;
			for (int a = 0; a < dim; a++) {
				double pa = pos[idim + a];
				com[cdim + a] += pa;
				for (int b = a; b < dim; b++)
					mom2[q++] += pa * pos[idim + b];
			}
		}
		double im = 1.0 / (hi - lo);
		for (int d = 0; d < dim; d++)
			com[cdim + d] *= im;
		if (hi - lo <= LEAF_SIZE || depth >= MAX_DEPTH) {
			leaf[c] = true;
			skip[c] = nCells;
			for (int k = lo; k < hi; k++)
				leafOf[order[k]] = c;
			return;
		}
		leaf[c] = false;
		// sort points by child cells (counting sort)
		int[] count = new int[nChildren + 1];
		for (int k = lo; k < hi; k++)
			count[childIndex(order[k], center) + 1]++;
		for (int o = 0; o < nChildren; o++)
			count[o + 1] += count[o];
		int[] next = new int[nChildren];
		System.arraycopy(count, 0, next, 0, nChildren);
		for (int k = lo; k < hi; k++) {
			int i = order[k];
			scratch[lo + next[childIndex(i, center)]++] = i;
		}
		System.arraycopy(scratch, lo, order, lo, hi - lo);
		double quarter = 0.5 * half;
		double[] child = new double[dim];
		for (int o = 0; o < nChildren; o++) {
			if (count[o + 1] == count[o])
				continue;
			for (int d = 0; d < dim; d++)
				child[d] = center[d] + (((o >> d) & 1) == 1 ? quarter : -quarter);
			buildCell(c, lo + count[o], lo + count[o + 1], child, quarter, depth + 1);
		}
		skip[c] = nCells;
	}

	/**
	 * Determine the index of the child cell of a cell with the given
	 * {@code center} that contains point {@code i}. Bit {@code d} of the index is
	 * set if the {@code d}-th coordinate of the point is not below that of the
	 * center.
	 *
	 * @param i      the index of the point
	 * @param center the center of the cell
	 * @return the index of the child cell
	 */
	private int childIndex(int i, double[] center) {
		int o = 0;
		int idim = i * dim;
		for (int d = 0; d < dim; d++) {
			if (pos[idim + d] >= center[d])
				o |= 1 << d;
		}
		return o;
	}

	/**
	 * Shift point {@code i} by {@code (dx, dy, dz)} and update the centers of mass
	 * and the second moments of all cells containing the point. In 2D {@code dz}
	 * is ignored. The point remains assigned to the same cells until the tree is
	 * rebuilt.
	 *
	 * @param i  the index of the point
	 * @param dx the shift in the {@code x}-coordinate
	 * @param dy the shift in the {@code y}-coordinate
	 * @param dz the shift in the {@code z}-coordinate (3D only)
	 */
	public void shift(int i, double dx, double dy, double dz) {
		int idim = i * dim;
		double ox = pos[idim];
		double oy = pos[idim + 1];
		double nx = ox + dx;
		double ny = oy + dy;
		double driftX = nx - originalPos[idim];
		double driftY = ny - originalPos[idim + 1];
		pos[idim] = nx;
		pos[idim + 1] = ny;
		if (dim == 2) {
			double distance = Math.sqrt(driftX * driftX + driftY * driftY);
			double dxx = nx * nx - ox * ox;
			double dxy = nx * ny - ox * oy;
			double dyy = ny * ny - oy * oy;
			for (int c = leafOf[i]; c >= 0; c = parent[c]) {
				drift[c] = Math.max(drift[c], distance);
				double im = 1.0 / (end[c] - start[c]);
				com[2 * c] += dx * im;
				com[2 * c + 1] += dy * im;
				int cm = 3 * c;
				mom2[cm] += dxx;
				mom2[cm + 1] += dxy;
				mom2[cm + 2] += dyy;
			}
			return;
		}
		double oz = pos[idim + 2];
		double nz = oz + dz;
		pos[idim + 2] = nz;
		double driftZ = nz - originalPos[idim + 2];
		double distance = Math.sqrt(driftX * driftX + driftY * driftY + driftZ * driftZ);
		double dxx = nx * nx - ox * ox;
		double dxy = nx * ny - ox * oy;
		double dxz = nx * nz - ox * oz;
		double dyy = ny * ny - oy * oy;
		double dyz = ny * nz - oy * oz;
		double dzz = nz * nz - oz * oz;
		for (int c = leafOf[i]; c >= 0; c = parent[c]) {
			drift[c] = Math.max(drift[c], distance);
			double im = 1.0 / (end[c] - start[c]);
			com[3 * c] += dx * im;
			com[3 * c + 1] += dy * im;
			com[3 * c + 2] += dz * im;
			int cm = 6 * c;
			mom2[cm] += dxx;
			mom2[cm + 1] += dxy;
			mom2[cm + 2] += dxz;
			mom2[cm + 3] += dyy;
			mom2[cm + 4] += dyz;
			mom2[cm + 5] += dzz;
		}
	}

	/**
	 * Ensure that the arrays storing the cells can hold at least {@code cap}
	 * cells.
	 *
	 * @param cap the required capacity
	 */
	private void ensureCapacity(int cap) {
		if (start.length >= cap)
			return;
		int newcap = Math.max(cap, 2 * start.length + 16);
		start = ArrayMath.copy(start, new int[newcap]);
		end = ArrayMath.copy(end, new int[newcap]);
		skip = ArrayMath.copy(skip, new int[newcap]);
		parent = ArrayMath.copy(parent, new int[newcap]);
		size = ArrayMath.copy(size, new double[newcap]);
		drift = ArrayMath.copy(drift, new double[newcap]);
		com = ArrayMath.copy(com, new double[newcap * dim]);
		mom2 = ArrayMath.copy(mom2, new double[newcap * nMom2]);
		leaf = ArrayMath.copy(leaf, new boolean[newcap]);
	}

	/**
	 * Get the number of cells in the tree.
	 *
	 * @return the number of cells
	 */
	public int getNCells() {
		return nCells;
	}

	/**
	 * Get the indices of the points ordered by cells.
	 *
	 * @return the ordered indices of the points
	 */
	public int[] getOrder() {
		return order;
	}

	/**
	 * Get the rank of each point in {@link #getOrder()}. Point {@code i} belongs
	 * to cell {@code c} if and only if
	 * {@code getStart()[c] <= getRank()[i] < getEnd()[c]}.
	 *
	 * @return the ranks of the points
	 */
	public int[] getRank() {
		return rank;
	}

	/**
	 * Get the index of the first point of each cell in {@link #getOrder()}.
	 *
	 * @return the start indices of the cells
	 */
	public int[] getStart() {
		return start;
	}

	/**
	 * Get the index after the last point of each cell in {@link #getOrder()}. The
	 * number of points in cell {@code c} is {@code getEnd()[c]-getStart()[c]}.
	 *
	 * @return the end indices of the cells
	 */
	public int[] getEnd() {
		return end;
	}

	/**
	 * Get the index of the next cell that is not a descendant of each cell.
	 *
	 * @return the skip indices of the cells
	 */
	public int[] getSkip() {
		return skip;
	}

	/**
	 * Get the edge length of each cell.
	 *
	 * @return the sizes of the cells
	 */
	public double[] getSize() {
		return size;
	}

	/**
	 * Get the maximum point displacement from the build position in each cell.
	 *
	 * @return the per-cell displacement bounds
	 */
	public double[] getDrift() {
		return drift;
	}

	/**
	 * Get the current center of mass of the points in each cell, {@code dim}
	 * consecutive entries per cell.
	 *
	 * @return the centers of mass of the cells
	 */
	public double[] getCom() {
		return com;
	}

	/**
	 * Get the current second moments of the points in each cell about the origin,
	 * i.e. the sum of {@code x x<sup>T</sup>} over all points {@code x} in the
	 * cell. Only the upper triangle of the symmetric matrix is stored, row by row:
	 * {@code xx, xy, yy} in 2D and {@code xx, xy, xz, yy, yz, zz} in 3D. The
	 * second moments about the center of mass {@code c} of a cell with {@code m}
	 * points follow as {@code mom2 - m c c<sup>T</sup>}.
	 *
	 * @return the second moments of the cells
	 */
	public double[] getMom2() {
		return mom2;
	}

	/**
	 * Get the flags indicating leaf cells.
	 *
	 * @return the leaf flags of the cells
	 */
	public boolean[] getLeaf() {
		return leaf;
	}
}
