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

import org.evoludo.math.RNGDistribution;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.util.CLOParser;

/**
 * Honeycomb/hexagonal lattice geometry with optional fixed boundaries.
 */
public class HexagonalGeometry extends AbstractLattice {

	/**
	 * Create a hexagonal (honeycomb) geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public HexagonalGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.HEXAGONAL);
	}

	@Override
	public boolean parse(String arg) {
		String numeric = stripBoundary(arg);
		// interspecies geometries add a self-loop (see init()) on top of the six
		// lattice neighbours
		double k = isInterspecies() ? 7 : 6;
		if (numeric.isEmpty()) {
			// degree not specified - silently default to k, see #init()
			connectivity = k;
			return true;
		}
		connectivity = CLOParser.parseInteger(numeric);
		if (connectivity != 1 && connectivity != k) {
			warn("invalid connectivity " + connectivity + " - using default k=" + (int) k + ".");
			connectivity = k;
		}
		return true;
	}

	/**
	 * Generates a hexagonal (honeycomb) regular lattice with degree \(6\) (or
	 * optional self-links when connectivity is set to {@code 1}). Fixed boundaries
	 * truncate neighbours; periodic boundaries wrap the lattice. The outgoing links
	 * of each node are assigned in one go and the incoming links derived from
	 * them, see {@link AbstractGeometry#deriveInlinks()}.
	 */
	@Override
	public void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a honeycomb geometry");
		// fixed boundaries reduce the number of neighbours along the edges
		isRegular = !fixedBoundary || (int) Math.rint(connectivity) == 1;
		boolean interspecies = isInterspecies();
		clear();

		int side = (int) Math.floor(Math.sqrt(size) + 0.5);
		if ((int) Math.rint(connectivity) == 1) {
			initK1();
			deriveInlinks();
			isValid = true;
			return;
		}
		int[] links = new int[7];
		for (int i = 0; i < side; i += 2) {
			int x = i * side;
			int u = ((i - 1 + side) % side) * side;
			boolean uNowrap = (i > 0);
			int d = ((i + 1) % side) * side;
			fillEvenIRows(side, interspecies, x, u, uNowrap, d, links);
			x = ((i + 1) % side) * side;
			u = i * side;
			d = ((i + 2) % side) * side;
			boolean dNowrap = (i < side - 2);
			fillOddIRows(side, interspecies, x, u, d, dNowrap, links);
		}
		deriveInlinks();
		isValid = true;
	}

	/**
	 * Initialize the lattice with self-links only (connectivity 1).
	 */
	private void initK1() {
		int side = (int) Math.floor(Math.sqrt(size) + 0.5);
		for (int i = 0; i < side; i++) {
			int x = i * side;
			for (int j = 0; j < side; j++) {
				int aPlayer = x + j;
				out[aPlayer] = new int[] { aPlayer };
			}
		}
	}

	/**
	 * Populate even-index rows for the hexagonal lattice, respecting boundary
	 * conditions.
	 *
	 * @param side         side length of the lattice
	 * @param interspecies {@code true} if interspecific interactions allow
	 *                     self-links
	 * @param x            offset for the current row
	 * @param u            index offset for the row above
	 * @param uNowrap      {@code true} if wrapping upward is allowed
	 * @param d            index offset for the row below
	 * @param links        buffer for collecting the neighbours of each node
	 */
	private void fillEvenIRows(int side, boolean interspecies, int x, int u, boolean uNowrap, int d, int[] links) {
		for (int j = 0; j < side; j++) {
			int aPlayer = x + j;
			int count = 0;
			if (interspecies)
				links[count++] = aPlayer;
			if (!fixedBoundary || uNowrap)
				links[count++] = u + j;
			int r = (j + 1) % side;
			if (!fixedBoundary || r > 0)
				links[count++] = x + r;
			links[count++] = d + j;
			int l = (j - 1 + side) % side;
			if (!fixedBoundary || l < side - 1) {
				links[count++] = d + l;
				links[count++] = x + l;
			}
			if (!fixedBoundary || (uNowrap && l < side - 1))
				links[count++] = u + l;
			setOutlinksAt(aPlayer, links, count);
		}
	}

	/**
	 * Populate odd-index rows for the hexagonal lattice, respecting boundary
	 * conditions.
	 *
	 * @param side         side length of the lattice
	 * @param interspecies {@code true} if interspecific interactions allow
	 *                     self-links
	 * @param x            offset for the current row
	 * @param u            index offset for the row above
	 * @param d            index offset for the row below
	 * @param dNowrap      {@code true} if wrapping downward is allowed
	 * @param links        buffer for collecting the neighbours of each node
	 */
	private void fillOddIRows(int side, boolean interspecies, int x, int u, int d, boolean dNowrap, int[] links) {
		for (int j = 0; j < side; j++) {
			int aPlayer = x + j;
			int count = 0;
			if (interspecies)
				links[count++] = aPlayer;
			links[count++] = u + j;
			int r = (j + 1) % side;
			if (!fixedBoundary || r > 0) {
				links[count++] = u + r;
				links[count++] = x + r;
			}
			if (!fixedBoundary || (dNowrap && r > 0))
				links[count++] = d + r;
			if (!fixedBoundary || dNowrap)
				links[count++] = d + j;
			int l = (j - 1 + side) % side;
			if (!fixedBoundary || l < side - 1)
				links[count++] = x + l;
			setOutlinksAt(aPlayer, links, count);
		}
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Requires square lattices with even side lengths.
	 */
	@Override
	protected int feasibleSize(int request) {
		return squareSize(request, true);
	}

	@Override
	public String getSizeRequirement() {
		return "even integer square size";
	}

	@Override
	protected boolean checkSettings() {
		boolean doReset = false;
		// interspecies geometries add a self-loop (see init()) on top of the six
		// lattice neighbours
		double k = isInterspecies() ? 7 : 6;
		if ((Math.abs(connectivity - k) > RNGDistribution.EPS && Math.abs(1.0 - connectivity) > RNGDistribution.EPS)
				|| (Math.abs(1.0 - connectivity) < RNGDistribution.EPS && !isInterspecies())) {
			connectivity = k;
			warn("requires connectivity " + (int) k + "!");
		}
		return doReset;
	}
}
