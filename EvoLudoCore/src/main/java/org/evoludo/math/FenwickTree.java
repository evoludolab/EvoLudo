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

package org.evoludo.math;

/**
 * Fenwick tree (binary indexed tree) over non-negative integer weights. It
 * maintains prefix sums under updates and finds the position at which the
 * prefix sum exceeds a given value, both in time \(O(\log n)\).
 *
 * <h2>Requirements/notes:</h2>
 * <ol>
 * <li>Replaces linear scans that draw an element with probability
 * proportional to its weight, e.g. geometries that draw a node proportional to
 * its degree. {@link #find(int)} returns exactly the element that the scan
 * {@code for (i = 0; ; i++) if ((dice -= weight[i]) < 0) return i;} returns.
 * Hence, random draws are unchanged.</li>
 * <li>With weights {@code 1} for present and {@code 0} for removed elements,
 * {@link #find(int)} returns the element of a given rank. This replaces lists
 * whose elements are removed by shifting the remaining ones, while preserving
 * their order.</li>
 * <li>Sums are {@code int}s, which suffices for the number of links of any
 * geometry that fits into memory (and avoids the emulated {@code long} of
 * GWT).</li>
 * </ol>
 */
public class FenwickTree {

	/**
	 * The partial sums of the tree: {@code tree[i]} holds the sum of the weights
	 * of positions {@code i - (i & -i)} through {@code i - 1}, i.e. positions are
	 * shifted by one.
	 */
	private final int[] tree;

	/**
	 * The largest power of two not exceeding the number of positions, which
	 * starts the descent in {@link #find(int)}.
	 */
	private final int topBit;

	/**
	 * Create a Fenwick tree with {@code n} positions of weight zero.
	 *
	 * @param n the number of positions
	 */
	public FenwickTree(int n) {
		tree = new int[n + 1];
		topBit = n == 0 ? 0 : Integer.highestOneBit(n);
	}

	/**
	 * Create a Fenwick tree with {@code n} positions of weight {@code weight}
	 * each. Takes time \(O(n)\).
	 *
	 * @param n      the number of positions
	 * @param weight the weight of every position
	 */
	public FenwickTree(int n, int weight) {
		this(n);
		for (int i = 1; i <= n; i++) {
			tree[i] += weight;
			int parent = i + (i & -i);
			if (parent <= n)
				tree[parent] += tree[i];
		}
	}

	/**
	 * Add {@code delta} to the weight of position {@code pos}.
	 *
	 * @param pos   the position
	 * @param delta the change of its weight
	 */
	public void add(int pos, int delta) {
		for (int i = pos + 1; i < tree.length; i += i & -i)
			tree[i] += delta;
	}

	/**
	 * Get the sum of the weights of all positions.
	 *
	 * @return the total weight
	 */
	public int total() {
		int sum = 0;
		for (int i = tree.length - 1; i > 0; i -= i & -i)
			sum += tree[i];
		return sum;
	}

	/**
	 * Find the first position at which the prefix sum of the weights exceeds
	 * {@code dice}, i.e. the smallest {@code pos} such that the weights of
	 * positions {@code 0} through {@code pos} add up to more than {@code dice}.
	 * Positions of weight zero are never returned for {@code dice >= 0}.
	 *
	 * @param dice the value to exceed, typically drawn uniformly from
	 *             {@code [0, total())}
	 * @return the position or {@code -1} if the total weight does not exceed
	 *         {@code dice}
	 */
	public int find(int dice) {
		int pos = 0;
		int remain = dice;
		for (int bit = topBit; bit > 0; bit >>= 1) {
			int next = pos + bit;
			if (next < tree.length && tree[next] <= remain) {
				pos = next;
				remain -= tree[next];
			}
		}
		// pos is the number of leading positions whose sum does not exceed dice
		return pos < tree.length - 1 ? pos : -1;
	}
}
