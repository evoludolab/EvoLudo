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
import org.evoludo.util.CLOParser;
import org.evoludo.util.Formatter;

/**
 * Scale-free network with a power-law degree distribution. The probability of
 * degree \(k\) is \(p(k)\propto k^e\) for degrees \(k_\text{min}\leq k\leq
 * N-1\), where \(e\leq 0\) denotes the exponent, \(k_\text{min}\) the minimum
 * degree and \(N\) the number of nodes.
 *
 * <h3>Requirements/notes:</h3>
 * <ol>
 * <li>The degree sequence is deterministic: node {@code i} has the degree at
 * the quantile \((i+1/2)/N\) of the degree distribution, see
 * {@link #degreeSequence(int)}. Hence, the degrees follow the power law as
 * closely as the size of the network permits and only the links are drawn at
 * random.</li>
 * <li>Nodes are sorted by degree, i.e. nodes with lower indices have higher
 * degrees.</li>
 * <li>The average degree follows from the exponent and the minimum degree.</li>
 * <li>For exponents \(-2&lt;e&lt;0\) the power law typically has too many hubs
 * for a graph without double links. In that case the maximum degree is reduced
 * to the largest value that admits a graph, see
 * {@link #computeDegrees(boolean)}.</li>
 * <li>The maximum degree is the natural cut-off \(N-1\), which preserves the
 * tail of the power law, but results in degree correlations for exponents
 * \(e&gt;-3\): in a random graph, nodes with degrees \(k_i\) and \(k_j\) are
 * linked \(k_i k_j/(N\langle k\rangle)\) times on average. For hubs with
 * degrees above the structural cut-off \(\sqrt{N\langle k\rangle}\) this
 * exceeds one. Without double links, hubs are linked to each other less often
 * than expected by chance and instead over-connected to nodes with few links,
 * i.e. the network is disassortative. For \(e&lt;-3\) the largest degrees
 * typically remain below the structural cut-off. Uncorrelated networks require
 * the maximum degree to be limited by the structural cut-off, which truncates
 * the tail of the power law.</li>
 * <li>The network is always connected. If the power law has too few links,
 * degrees of nodes with a single link are increased, see
 * {@link #ensureConnectable(int[])}.</li>
 * </ol>
 *
 * @see <a href="https://doi.org/10.1140/epjb/e2004-00038-8">Boguñá, M.,
 *      Pastor-Satorras, R. &amp; Vespignani, A. (2004) Cut-offs and finite size
 *      effects in scale-free networks, Eur. Phys. J. B 38, 205–209</a>
 * @see <a href="https://doi.org/10.1103/PhysRevE.71.027103">Catanzaro, M.,
 *      Boguñá, M. &amp; Pastor-Satorras, R. (2005) Generation of uncorrelated
 *      random scale-free networks, Phys. Rev. E 71, 027103</a>
 */
public class ScalefreeGeometry extends AbstractNetwork {

	/**
	 * The default exponent of the power law.
	 */
	private static final double DEFAULT_EXPONENT = -2.0;

	/**
	 * The exponent of the power-law degree distribution, {@code sfExponent <= 0}.
	 */
	private double sfExponent = DEFAULT_EXPONENT;

	/**
	 * The minimum degree, {@code kMin >= 1}.
	 */
	private int kMin = 1;

	/**
	 * The degree sequence, sorted in descending order, or {@code null} if it needs
	 * to be computed, see {@link #degreeSequence(int)}.
	 */
	private int[] degrees;

	/**
	 * Create a scale-free geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public ScalefreeGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.SCALEFREE);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The argument has the format {@code e[,k]} with exponent {@code e <= 0}
	 * (defaults to {@code -2}) and minimum degree {@code k >= 1} (defaults to
	 * {@code 1}).
	 */
	@Override
	public boolean parse(String arg) {
		boolean success = true;
		double[] values = CLOParser.parseVector(arg);
		sfExponent = DEFAULT_EXPONENT;
		kMin = 1;
		if (values.length == 0) {
			warn("requires exponent - using " + Formatter.format(DEFAULT_EXPONENT, 2) + ".");
			success = false;
		} else {
			sfExponent = values[0];
			if (sfExponent > 0.0) {
				warn("exponent for scale-free graph is " + Formatter.format(sfExponent, 2)
						+ " but must be <= 0 - using " + Formatter.format(DEFAULT_EXPONENT, 2) + ".");
				sfExponent = DEFAULT_EXPONENT;
				success = false;
			}
		}
		if (values.length > 1) {
			kMin = (int) values[1];
			if (kMin < 1 || kMin != values[1]) {
				warn("minimum degree must be an integer >= 1 - using 1.");
				kMin = 1;
				success = false;
			}
		}
		degrees = null;
		return success;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The minimum degree is limited by the size of the graph. The connectivity is
	 * the average degree of the degree sequence, see
	 * {@link #computeDegrees(boolean)}.
	 */
	@Override
	protected boolean checkSettings() {
		if (size > 1 && kMin > size - 1) {
			warn("minimum degree " + kMin + " too high - reduced to " + (size - 1) + ".");
			kMin = size - 1;
		}
		computeDegrees(true);
		return false;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Generates a connected undirected network with the degree sequence of
	 * {@link #computeDegrees(boolean)}, see {@link #initDegreeSequence(int[])}.
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 */
	@Override
	public void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a scale-free geometry");
		isRegular = false;
		if (size == 1) {
			clear();
			addSelfLinks();
			isValid = true;
			return;
		}
		if (degrees == null || degrees.length != size)
			computeDegrees(false);
		for (int trial = 0; trial < MAX_TRIALS; trial++) {
			if (initDegreeSequence(degrees)) {
				addSelfLinks();
				isValid = true;
				return;
			}
		}
		throw new IllegalStateException("failed to generate scale-free graph with exponent "
				+ Formatter.format(sfExponent, 2) + " and minimum degree " + kMin + ".");
	}

	/**
	 * Compute the degree sequence of the network and set the connectivity to its
	 * average degree. The degrees follow the power law up to the maximum degree
	 * \(N-1\), see {@link #degreeSequence(int)}. If that sequence cannot be
	 * realized by a graph, which is typically the case for exponents
	 * \(-2&lt;e&lt;0\), the largest maximum degree is used for which a graph
	 * exists, see {@link #isGraphic(int[])}. In addition, the sequence is adjusted
	 * to permit a connected graph, see {@link #ensureConnectable(int[])}.
	 *
	 * @param verbose {@code true} to log warnings about adjustments
	 *
	 * @see <a href="https://doi.org/10.1103/PhysRevLett.107.178701">Del Genio,
	 *      C. I., Gross, T. &amp; Bassler, K. E. (2011) All scale-free networks
	 *      are sparse, Phys. Rev. Lett. 107, 178701</a>
	 */
	private void computeDegrees(boolean verbose) {
		int kMax = size - 1;
		int[] seq = connectableSequence(kMax);
		if (!isGraphic(seq)) {
			// binary search for largest maximum degree that admits a graph; the
			// minimum degree always does (regular graph)
			int lo = Math.min(kMin, kMax);
			int hi = kMax;
			while (hi - lo > 1) {
				int mid = (lo + hi) / 2;
				if (isGraphic(connectableSequence(mid)))
					lo = mid;
				else
					hi = mid;
			}
			kMax = lo;
			seq = connectableSequence(kMax);
			if (verbose)
				warn("power law with exponent " + Formatter.format(sfExponent, 2)
						+ " has too many hubs for a graph - maximum degree reduced to " + kMax + ".");
		}
		if (verbose) {
			int raised = ensureConnectable(degreeSequence(kMax));
			if (raised > 0)
				warn("too few links for a connected graph - degree of " + raised
						+ " nodes increased from 1 to 2.");
		}
		degrees = seq;
		long sum = 0;
		for (int k : seq)
			sum += k;
		connectivity = size > 0 ? (double) sum / size : 0.0;
		// inter-species interactions include the individual at the same site
		if (isInterspecies())
			connectivity += 1.0;
	}

	/**
	 * Get the degree sequence with maximum degree {@code kMax}, adjusted to permit
	 * a connected graph.
	 *
	 * @param kMax the maximum degree
	 * @return the degree sequence sorted in descending order
	 *
	 * @see #degreeSequence(int)
	 * @see #ensureConnectable(int[])
	 */
	private int[] connectableSequence(int kMax) {
		int[] seq = degreeSequence(kMax);
		ensureConnectable(seq);
		return seq;
	}

	/**
	 * Compute the degree sequence of the power-law degree distribution
	 * \(p(k)\propto k^e\) for \(k_\text{min}\leq k\leq k_\text{max}\). Node
	 * {@code i} is assigned the largest degree \(k\) such that the probability of
	 * a degree of at least \(k\) is at least \((i+1/2)/N\). This yields a sequence
	 * sorted in descending order, which follows the distribution as closely as
	 * possible with \(N\) nodes.
	 *
	 * @param kMax the maximum degree, at most \(N-1\)
	 * @return the degree sequence sorted in descending order
	 */
	int[] degreeSequence(int kMax) {
		int[] seq = new int[size];
		if (kMax < 1)
			return seq;
		int lo = Math.min(kMin, kMax);
		double total = 0.0;
		for (int k = lo; k <= kMax; k++)
			total += Math.pow(k, sfExponent);
		int k = kMax;
		double tail = Math.pow(k, sfExponent);
		for (int i = 0; i < size; i++) {
			double quantile = (i + 0.5) / size * total;
			while (tail < quantile && k > lo)
				tail += Math.pow(--k, sfExponent);
			seq[i] = k;
		}
		return seq;
	}

	/**
	 * Adjust the degree sequence {@code seq} to permit a connected graph. A
	 * connected graph requires at least \(N-1\) links, i.e. the sum of degrees
	 * must be at least \(2(N-1)\). If not, the degrees of nodes with a single link
	 * are increased to two, starting with the one with the lowest index. In
	 * addition, the sum of degrees must be even, which is achieved by increasing
	 * the degree of the node with the lowest index among those with the minimum
	 * degree. Both adjustments preserve the descending order of {@code seq}.
	 *
	 * @param seq the degree sequence sorted in descending order
	 * @return the number of nodes whose degree was increased from one to two
	 */
	int ensureConnectable(int[] seq) {
		int n = seq.length;
		if (n < 2)
			return 0;
		long sum = 0;
		for (int k : seq)
			sum += k;
		int raised = 0;
		long missing = 2L * (n - 1) - sum;
		if (missing > 0) {
			int first = n;
			while (first > 0 && seq[first - 1] == 1)
				first--;
			for (int i = first; i < n && missing > 0; i++, missing--) {
				seq[i] = 2;
				raised++;
			}
			sum += raised;
		}
		if (sum % 2 == 1) {
			int min = seq[n - 1];
			int first = n - 1;
			while (first > 0 && seq[first - 1] == min)
				first--;
			seq[first]++;
		}
		return raised;
	}

	/**
	 * Check whether the degree sequence {@code seq} can be realized by a graph
	 * without self-connections and double links using the Erdős–Gallai theorem:
	 * a sequence \(d_1\geq d_2\geq\dots\geq d_N\) with even sum is graphic if and
	 * only if \(\sum_{i=1}^k d_i\leq k(k-1)+\sum_{i=k+1}^N\min(d_i,k)\) for all
	 * \(1\leq k\leq N\).
	 *
	 * @param seq the degree sequence sorted in descending order with even sum
	 * @return {@code true} if {@code seq} is graphic
	 *
	 * @see <a href=
	 *      "https://en.wikipedia.org/wiki/Erd%C5%91s%E2%80%93Gallai_theorem">
	 *      Wikipedia: Erdős–Gallai theorem</a>
	 * @see <a href="https://real.mtak.hu/201132/">Erdős, P. &amp; Gallai, T.
	 *      (1960) Gráfok előírt fokszámú pontokkal (Graphs with prescribed
	 *      degrees of vertices), Matematikai Lapok 11, 264–274</a> (no DOI)
	 */
	static boolean isGraphic(int[] seq) {
		int n = seq.length;
		long[] prefix = new long[n + 1];
		for (int i = 0; i < n; i++)
			prefix[i + 1] = prefix[i] + seq[i];
		// number of nodes with degree at least k
		int atLeast = n;
		for (int k = 1; k <= n; k++) {
			while (atLeast > 0 && seq[atLeast - 1] < k)
				atLeast--;
			// nodes i >= k with degree >= k contribute k, all others their degree
			int split = Math.max(k, atLeast);
			long rhs = (long) k * (k - 1) + (long) (split - k) * k + prefix[n] - prefix[split];
			if (prefix[k] > rhs)
				return false;
		}
		return true;
	}

	/**
	 * Generate a connected undirected graph with degree sequence {@code seq}.
	 * <ol>
	 * <li>Construct a graph with the Havel–Hakimi algorithm, which succeeds for
	 * any graphic degree sequence, see {@link #havelHakimi(int[])}.</li>
	 * <li>Randomize the graph with swaps of links that preserve the degrees of
	 * all nodes, see {@link #randomize()}.</li>
	 * <li>Merge the components of the graph, again with swaps of links that
	 * preserve the degrees of all nodes, see {@link #connect()}.</li>
	 * </ol>
	 *
	 * @param seq the graphic degree sequence with a sum of at least \(2(N-1)\)
	 * @return {@code true} if the graph was generated successfully
	 */
	private boolean initDegreeSequence(int[] seq) {
		clear();
		if (!havelHakimi(seq))
			return false;
		randomize();
		return connect();
	}

	/**
	 * Construct a graph with degree sequence {@code seq} using the Havel–Hakimi
	 * algorithm: the node with the most missing links is linked to the nodes with
	 * the next most missing links, which is repeated until no links are missing.
	 * The nodes are kept sorted by the number of missing links, which requires
	 * only local rearrangements after each step.
	 *
	 * @param seq the degree sequence sorted in descending order
	 * @return {@code true} if successful, i.e. if {@code seq} is graphic
	 *
	 * @see <a href="https://en.wikipedia.org/wiki/Havel%E2%80%93Hakimi_algorithm">
	 *      Wikipedia: Havel–Hakimi algorithm</a>
	 * @see <a href="https://doi.org/10.21136/CPM.1955.108220">Havel, V. (1955)
	 *      A remark on the existence of finite graphs, Časopis pro pěstování
	 *      matematiky 80, 477–480</a>
	 * @see <a href="https://doi.org/10.1137/0110037">Hakimi, S. L. (1962) On
	 *      realizability of a set of integers as degrees of the vertices of a
	 *      linear graph. I, J. Soc. Ind. Appl. Math. 10, 496–506</a>
	 */
	private boolean havelHakimi(int[] seq) {
		int n = seq.length;
		// nodes sorted by number of missing links (descending)
		int[] node = new int[n];
		// number of missing links of node[i]
		int[] missing = new int[n];
		for (int i = 0; i < n; i++) {
			node[i] = i;
			missing[i] = seq[i];
		}
		int[] tmp = new int[n];
		for (int head = 0; head < n; head++) {
			int d = missing[head];
			if (d == 0)
				return true;
			int last = head + d;
			if (last >= n || missing[last] == 0)
				return false;
			int a = node[head];
			for (int j = head + 1; j <= last; j++) {
				addEdgeAt(a, node[j]);
				missing[j]--;
			}
			missing[head] = 0;
			// the nodes in [head+1, last] that had v missing links now have v-1 and
			// must move behind the nodes after 'last' that still have v
			int v = missing[last] + 1;
			int end = last + 1;
			while (end < n && missing[end] == v)
				end++;
			if (end == last + 1)
				continue;
			int start = last;
			while (start > head + 1 && missing[start - 1] == v - 1)
				start--;
			int nDec = last + 1 - start;
			int nKeep = end - last - 1;
			System.arraycopy(node, start, tmp, 0, nDec);
			System.arraycopy(node, last + 1, node, start, nKeep);
			System.arraycopy(tmp, 0, node, start + nKeep, nDec);
			Arrays.fill(missing, start, start + nKeep, v);
			Arrays.fill(missing, start + nKeep, end, v - 1);
		}
		return true;
	}

	/**
	 * Randomize the graph with swaps of links that preserve the degrees of all
	 * nodes (Maslov and Sneppen, 2002): two links {@code a-b} and {@code c-d},
	 * drawn uniformly at random, are replaced by {@code a-d} and {@code c-b},
	 * unless this results in self-connections or double links. The number of
	 * attempted swaps is ten times the number of links. Swaps may disconnect the
	 * graph, see {@link #connect()}.
	 *
	 * @see <a href="https://en.wikipedia.org/wiki/Degree-preserving_randomization">
	 *      Wikipedia: Degree-preserving randomization</a>
	 * @see <a href="https://doi.org/10.1126/science.1065103">Maslov, S. &amp;
	 *      Sneppen, K. (2002) Specificity and stability in topology of protein
	 *      networks, Science 296, 910–913</a>
	 */
	private void randomize() {
		int nStubs = 0;
		for (int i = 0; i < size; i++)
			nStubs += out[i].length;
		// each node appears once for every link, i.e. drawing a random entry and a
		// random neighbour of that node yields a link uniformly at random
		int[] stubs = new int[nStubs];
		int s = 0;
		for (int i = 0; i < size; i++)
			for (int j = 0; j < out[i].length; j++)
				stubs[s++] = i;
		long swaps = 5L * nStubs;
		for (long n = 0; n < swaps; n++) {
			int a = stubs[rng.random0n(nStubs)];
			int b = out[a][rng.random0n(out[a].length)];
			int c = stubs[rng.random0n(nStubs)];
			int d = out[c][rng.random0n(out[c].length)];
			if (a == c || a == d || b == c || b == d || isLinked(a, d) || isLinked(c, b))
				continue;
			removeEdgeAt(a, b);
			removeEdgeAt(c, d);
			addEdgeAt(a, d);
			addEdgeAt(c, b);
		}
	}

	/**
	 * Check whether nodes {@code a} and {@code b} are linked. Scans the neighbours
	 * of the node with fewer links.
	 *
	 * @param a the first node
	 * @param b the second node
	 * @return {@code true} if {@code a} and {@code b} are linked
	 */
	private boolean isLinked(int a, int b) {
		return out[a].length <= out[b].length ? isNeighborOf(a, b) : isNeighborOf(b, a);
	}

	/**
	 * Merge the components of the graph with swaps of links that preserve the
	 * degrees of all nodes. A link {@code x1-x2} that is part of a cycle in one
	 * component and a link {@code y1-y2} in another component are replaced by
	 * {@code x1-y1} and {@code x2-y2}. The first component remains connected
	 * because {@code x1-x2} is part of a cycle, and the second component, even if
	 * split by removing {@code y1-y2}, is attached to the first. Hence, every swap
	 * reduces the number of components by one. A graph with at least \(N-1\) links
	 * that is not connected always has a component with a cycle.
	 * <p>
	 * Links that are part of cycles are identified with a breadth-first search:
	 * all links that are not part of the search tree close a cycle. Starting from
	 * a component with cycles, all other components are attached in turn. Links
	 * of the search tree are never removed, hence links that close a cycle remain
	 * part of a cycle. If {@code y1-y2} closes a cycle, the second component
	 * remains intact and {@code x1-y1} closes a new cycle. Only if no links that
	 * close cycles remain is the search repeated.
	 *
	 * @return {@code true} if the graph is connected
	 */
	private boolean connect() {
		int[] comp = new int[size];
		int[] parent = new int[size];
		int[] queue = new int[size];
		// the root of each component
		int[] root = new int[size];
		// links that close cycles: ends, component and next link of the same
		// component
		long nLinks = 0;
		for (int i = 0; i < size; i++)
			nLinks += out[i].length;
		int maxCycles = (int) (nLinks / 2);
		int[] cyc1 = new int[maxCycles];
		int[] cyc2 = new int[maxCycles];
		int[] cycNext = new int[maxCycles];
		int[] cycHead = new int[size];
		// stack of links that close cycles in the merged component
		int[] stack1 = new int[maxCycles + size];
		int[] stack2 = new int[maxCycles + size];
		while (true) {
			int nComp = 0;
			int nCyc = 0;
			Arrays.fill(comp, -1);
			for (int r = 0; r < size; r++) {
				if (comp[r] >= 0)
					continue;
				comp[r] = nComp;
				parent[r] = -1;
				root[nComp] = r;
				cycHead[nComp] = -1;
				int head = 0;
				int tail = 0;
				queue[tail++] = r;
				while (head < tail) {
					int u = queue[head++];
					for (int i = 0; i < out[u].length; i++) {
						int w = out[u][i];
						if (comp[w] < 0) {
							comp[w] = nComp;
							parent[w] = u;
							queue[tail++] = w;
						} else if (u < w && w != parent[u] && parent[w] != u) {
							cyc1[nCyc] = u;
							cyc2[nCyc] = w;
							cycNext[nCyc] = cycHead[nComp];
							cycHead[nComp] = nCyc++;
						}
					}
				}
				nComp++;
			}
			if (nComp == 1)
				return true;
			if (nCyc == 0)
				return false;
			// start with the component of the first link that closes a cycle
			int base = comp[cyc1[0]];
			int nStack = 0;
			for (int c = cycHead[base]; c >= 0; c = cycNext[c]) {
				stack1[nStack] = cyc1[c];
				stack2[nStack++] = cyc2[c];
			}
			for (int y = 0; y < nComp && nStack > 0; y++) {
				if (y == base)
					continue;
				int x1 = stack1[--nStack];
				int x2 = stack2[nStack];
				int y1;
				int y2;
				int c = cycHead[y];
				boolean intact = c >= 0;
				if (intact) {
					y1 = cyc1[c];
					y2 = cyc2[c];
					for (c = cycNext[c]; c >= 0; c = cycNext[c]) {
						stack1[nStack] = cyc1[c];
						stack2[nStack++] = cyc2[c];
					}
				} else {
					y1 = root[y];
					y2 = out[y1][0];
				}
				removeEdgeAt(x1, x2);
				removeEdgeAt(y1, y2);
				addEdgeAt(x1, y1);
				addEdgeAt(x2, y2);
				if (intact) {
					stack1[nStack] = x1;
					stack2[nStack++] = y1;
				}
			}
			// verify with another search, which also handles exhausted stacks
		}
	}

	@Override
	protected ScalefreeGeometry cloneConfig() {
		ScalefreeGeometry clone = (ScalefreeGeometry) super.cloneConfig();
		clone.sfExponent = sfExponent;
		clone.kMin = kMin;
		clone.degrees = null;
		return clone;
	}

	@Override
	protected boolean equalParameters(AbstractGeometry other) {
		ScalefreeGeometry scalefree = (ScalefreeGeometry) other;
		return Double.compare(sfExponent, scalefree.sfExponent) == 0 && kMin == scalefree.kMin;
	}

	@Override
	protected int hashParameters() {
		return 31 * Double.hashCode(sfExponent) + kMin;
	}
}
