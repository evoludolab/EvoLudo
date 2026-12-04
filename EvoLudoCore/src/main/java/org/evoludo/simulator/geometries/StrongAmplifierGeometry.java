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

import org.evoludo.simulator.EvoLudo;

/**
 * Strong undirected amplifier graph based on Giakkoupis (2016).
 * 
 * @see <a href="https://doi.org/10.48550/arXiv.1611.01585">Giakkoupis (2016)
 *      Amplifiers and Suppressors of Selection...</a>
 */
public class StrongAmplifierGeometry extends AbstractGeometry {

	/**
	 * Create a strong amplifier geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public StrongAmplifierGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.STRONG_AMPLIFIER);
	}

	/**
	 * Generates a strong undirected amplifier of selection as described by
	 * Giakkoupis (2016). Population size satisfies
	 * \(N=n^3+(1+a)n^2\) with integer \(n\) and suitable \(a\geq 5\) and comprises
	 * three node types \(U=n^3\), \(V=n^2\) and \(W=N-U-V\). Nodes in \(U\) are
	 * leaves attached to nodes in \(V\) while nodes in \(V\) connect to \(n^2\)
	 * nodes in the regular core \(W\).
	 *
	 * @see <a href="https://doi.org/10.48550/arXiv.1611.01585">Giakkoupis (2016)
	 *      Amplifiers and Suppressors of Selection...</a>
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 */
	@Override
	public void init() {
		isRegular = false;
		clear();
		int unit13 = getUnit();
		int unit23 = unit13 * unit13;
		int unit = unit23 * unit13;
		int nU = unit;
		int nV = unit23;
		int nW = size - nU - nV;
		int w0 = 0;
		int wn = nW;
		int v0 = wn;
		int vn = v0 + nV;
		int u0 = vn;
		initRRGCore(w0, wn, unit23);
		int idxU = u0;
		for (int v = v0; v < vn; v++) {
			for (int n = 0; n < unit13; n++)
				addEdgeAt(v, idxU++);
			int l = unit23;
			while (l > 0) {
				int idx = rng.random0n(nW);
				if (isNeighborOf(v, idx))
					continue;
				addEdgeAt(v, idx);
				l--;
			}
		}
		addSelfLinks();
		isValid = true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The size is determined by the unit, see {@link #getUnit(int)}.
	 */
	@Override
	protected int feasibleSize(int request) {
		return requiredSize(getUnit(request));
	}

	@Override
	public String getSizeRequirement() {
		return "complete units of strong amplifier";
	}

	/**
	 * Determine the unit \(n\geq 5\) of the strong amplifier with the size closest
	 * to the size of this geometry.
	 *
	 * @return the unit \(n\)
	 *
	 * @see #getUnit(int)
	 */
	private int getUnit() {
		return getUnit(size);
	}

	/**
	 * Determine the unit \(n\geq 5\) of the strong amplifier with the size closest
	 * to {@code request}. In particular, the size of a strong amplifier maps back
	 * to its own unit.
	 *
	 * @param request the requested size
	 * @return the unit \(n\)
	 */
	private static int getUnit(int request) {
		int unit13 = 5;
		int lower = requiredSize(unit13);
		while (true) {
			int upper = requiredSize(unit13 + 1);
			if (upper - request >= request - lower)
				return unit13;
			lower = upper;
			unit13++;
		}
	}

	/**
	 * Calculate the size \(N=n^3+(1+a)n^2\) of the strong amplifier with unit
	 * \(n\).
	 *
	 * @param unit13 the unit \(n\)
	 * @return the size \(N\)
	 */
	private static int requiredSize(int unit13) {
		int unit23 = unit13 * unit13;
		int unit = unit23 * unit13;
		double lnunit = 3.0 * Math.log(unit13);
		double epsilon = lnunit / unit13;
		double alpha = 3.0 * lnunit / Math.log(1.0 + epsilon);
		return (int) (unit + (1 + alpha) * unit23 + 0.5);
	}

	/**
	 * Initialise the random-regular core subgraph.
	 *
	 * @param start  first node index of the core
	 * @param end    (exclusive) end index of the core
	 * @param degree desired degree per node
	 */
	private void initRRGCore(int start, int end, int degree) {
		int nTodo = end - start;
		int nLinks = nTodo * degree;
		int[] todo = new int[nTodo];
		for (int n = start; n < end; n++)
			todo[n] = n;

		// ensure connectedness for static graphs
		int[] active = new int[nTodo];
		int[] done = new int[nTodo];
		int nDone = 0;
		int idxa = rng.random0n(nTodo);
		active[0] = todo[idxa];
		nTodo--;
		if (idxa != nTodo)
			System.arraycopy(todo, idxa + 1, todo, idxa, nTodo - idxa);
		int nActive = 1;
		while (nTodo > 0) {
			idxa = rng.random0n(nActive);
			int nodea = active[idxa];
			int idxb = rng.random0n(nTodo);
			int nodeb = todo[idxb];
			addEdgeAt(nodea, nodeb);
			if (out[nodea].length == degree) {
				done[nDone++] = nodea;
				nActive--;
				if (idxa != nActive)
					System.arraycopy(active, idxa + 1, active, idxa, nActive - idxa);
			}
			// degree of nodeb not yet reached - add to active list
			if (out[nodeb].length < degree)
				active[nActive++] = nodeb;
			// remove nodeb from core of unconnected nodes
			nTodo--;
			if (idxb != nTodo)
				System.arraycopy(todo, idxb + 1, todo, idxb, nTodo - idxb);
		}
		// now we have a connected graph
		todo = active;
		nTodo = nActive;
		nLinks -= 2 * (end - start - 1);

		// ideally we should go from nTodo=2 to zero but a single node with a different
		// degree is acceptable
		while (nTodo > 1) {
			int a = rng.random0n(nLinks);
			int b = rng.random0n(nLinks - 1);
			if (b >= a)
				b++;

			// identify nodes
			idxa = 0;
			int nodea = todo[idxa];
			a -= degree - out[nodea].length;
			while (a >= 0) {
				nodea = todo[++idxa];
				a -= degree - out[nodea].length;
			}
			int idxb = 0;
			int nodeb = todo[idxb];
			b -= degree - out[nodeb].length;
			while (b >= 0) {
				nodeb = todo[++idxb];
				b -= degree - out[nodeb].length;
			}

			if (nodea == nodeb)
				continue;
			if (isNeighborOf(nodea, nodeb)) {
				if (nDone < 1)
					continue;
				if (!rewireNeighbourEdge(nodea, nodeb, done, nDone))
					// cross fingers and try again
					continue;
			} else {
				// A!=B and A-B are not connected
				addEdgeAt(nodea, nodeb);
			}
			nLinks -= 2;
			if (out[nodea].length == degree) {
				done[nDone++] = nodea;
				nTodo--;
				if (idxa != nTodo)
					System.arraycopy(todo, idxa + 1, todo, idxa, nTodo - idxa);
				if (idxb > idxa)
					idxb--;
			}
			if (out[nodeb].length == degree) {
				done[nDone++] = nodeb;
				nTodo--;
				if (idxb != nTodo)
					System.arraycopy(todo, idxb + 1, todo, idxb, nTodo - idxb);
			}
		}
	}

	/**
	 * Attempt to rewire edges so that {@code nodeA} and {@code nodeB} can connect
	 * without duplicating links.
	 *
	 * @param nodeA first node needing neighbours
	 * @param nodeB second node needing neighbours
	 * @param done  array of already satisfied nodes
	 * @param nDone number of valid entries in {@code done}
	 * @return {@code true} if rewiring succeeded
	 */
	private boolean rewireNeighbourEdge(int nodeA, int nodeB, int[] done, int nDone) {
		int nodeC = done[rng.random0n(nDone)];
		int nodeD = out[nodeC][rng.random0n(out[nodeC].length)];
		if (nodeD != nodeB && !isNeighborOf(nodeA, nodeC) && !isNeighborOf(nodeB, nodeD)) {
			removeEdgeAt(nodeC, nodeD);
			addEdgeAt(nodeA, nodeC);
			addEdgeAt(nodeB, nodeD);
			return true;
		}
		if (nodeD != nodeA && !isNeighborOf(nodeA, nodeD) && !isNeighborOf(nodeB, nodeC)) {
			removeEdgeAt(nodeC, nodeD);
			addEdgeAt(nodeA, nodeD);
			addEdgeAt(nodeB, nodeC);
			return true;
		}
		return false;
	}
}
