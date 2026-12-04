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

/**
 * Triangular (hexagonal) lattice geometry supporting periodic or fixed
 * boundaries.
 */
public class TriangularGeometry extends AbstractLattice {

	/**
	 * Create a triangular (hexagonal tiling) geometry linked to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public TriangularGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.TRIANGULAR);
	}

	/**
	 * Configure the triangular geometry. Supports boundary flags and optional
	 * explicit connectivity (defaults to 3).
	 */
	@Override
	public boolean parse(String arg) {
		String numeric = stripBoundary(arg);
		if (numeric.isEmpty()) {
			// degree not specified - silently default to k, see #init(); interspecies
			// geometries add a self-loop on top of the three lattice neighbours
			connectivity = isInterspecies() ? 4 : 3;
		} else {
			connectivity = Integer.parseInt(numeric);
		}
		return true;
	}

	/**
	 * Generates a triangular regular lattice (degree \(3\))—sometimes called a
	 * hexagonal tiling when interpreted as dual to the honeycomb lattice. Supports
	 * optional self-links (connectivity {@code 1}) and fixed boundaries. The
	 * outgoing links of each node are assigned in one go and the incoming links
	 * derived from them, see {@link AbstractGeometry#deriveInlinks()}.
	 */
	@Override
	public void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a triangular geometry");
		// fixed boundaries reduce the number of neighbours along the edges
		isRegular = !fixedBoundary || (int) Math.rint(connectivity) == 1;
		boolean interspecies = isInterspecies();
		clear();

		int side = (int) Math.floor(Math.sqrt(size) + 0.5);
		if ((int) Math.rint(connectivity) == 1) {
			for (int i = 0; i < side; i++) {
				int x = i * side;
				for (int j = 0; j < side; j++) {
					int aPlayer = x + j;
					out[aPlayer] = new int[] { aPlayer };
				}
			}
		} else {
			int[] links = new int[4];
			for (int i = 0; i < side; i += 2) {
				int x = i * side;
				int u = ((i - 1 + side) % side) * side;
				boolean uNowrap = (i > 0);
				int d = ((i + 1) % side) * side;
				for (int j = 0; j < side; j += 2) {
					int aPlayer = x + j;
					int count = 0;
					if (interspecies)
						links[count++] = aPlayer;
					int r = j + 1;
					links[count++] = x + r;
					int l = (j - 1 + side) % side;
					if (!fixedBoundary || l < side - 1)
						links[count++] = x + l;
					links[count++] = d + j;
					setOutlinksAt(aPlayer, links, count);
					aPlayer = x + j + 1;
					count = 0;
					if (interspecies)
						links[count++] = aPlayer;
					r = (r + 1) % side;
					if (!fixedBoundary || r > 0)
						links[count++] = x + r;
					l = j;
					links[count++] = x + l;
					if (!fixedBoundary || uNowrap)
						links[count++] = u + j + 1;
					setOutlinksAt(aPlayer, links, count);
				}
				x = d;
				u = i * side;
				d = ((i + 2) % side) * side;
				boolean dNowrap = (i < side - 2);
				for (int j = 0; j < side; j += 2) {
					int aPlayer = x + j;
					int count = 0;
					if (interspecies)
						links[count++] = aPlayer;
					int r = j + 1;
					links[count++] = x + r;
					int l = (j - 1 + side) % side;
					if (!fixedBoundary || l < side - 1)
						links[count++] = x + l;
					links[count++] = u + j;
					setOutlinksAt(aPlayer, links, count);
					aPlayer = x + j + 1;
					count = 0;
					if (interspecies)
						links[count++] = aPlayer;
					r = (r + 1) % side;
					if (!fixedBoundary || r > 0)
						links[count++] = x + r;
					l = j;
					links[count++] = x + l;
					if (!fixedBoundary || dNowrap)
						links[count++] = d + j + 1;
					setOutlinksAt(aPlayer, links, count);
				}
			}
		}
		deriveInlinks();
		isValid = true;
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
		// interspecies geometries add a self-loop (see init()) on top of the three
		// lattice neighbours
		double k = isInterspecies() ? 4 : 3;
		if ((Math.abs(connectivity - k) > RNGDistribution.EPS && Math.abs(1.0 - connectivity) > RNGDistribution.EPS)
				|| (Math.abs(1.0 - connectivity) < RNGDistribution.EPS && !isInterspecies())) {
			connectivity = k;
			warn("requires connectivity " + (int) k + "!");
		}
		return doReset;
	}
}
