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
 * Square lattice with arbitrary neighbourhood sizes. Provides shared helpers
 * for square-based variants.
 */
public class SquareGeometry extends AbstractLattice {

	/**
	 * Create a square lattice geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public SquareGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.SQUARE);
	}

	@Override
	public boolean parse(String arg) {
		String numeric = stripBoundary(arg);
		if (numeric.isEmpty())
			// default 3x3 (Moore-equivalent) neighbourhood; interspecies geometries add
			// a self-loop on top of the eight spatial neighbours, see #init()
			connectivity = isInterspecies() ? 9 : 8;
		else
			connectivity = Integer.parseInt(numeric);
		return true;
	}

	/**
	 * Emit a warning if the user attempts to specify connectivity for a fixed
	 * stencil.
	 *
	 * @param numeric connectivity string passed on the CLI
	 */
	protected void warnIfConnectivityProvided(String numeric) {
		if (!numeric.isEmpty())
			warn("does not accept connectivity - ignored.");
	}

	/**
	 * Generates square regular lattices with arbitrary neighbourhood sizes.
	 * Variant-specific initializers for standard stencils are available to
	 * subclasses.
	 *
	 * <h4>Requirements/notes:</h4>
	 * <ol>
	 * <li>Population size must be a perfect square \(N=n^2\).
	 * <li>Admissible connectivities are \((2m+1)^2-1\) for Moore-type stencils
	 * (defaults to \(m=1\), i.e. connectivity \(8\)).
	 * <li>Inter-species interactions add the focal node as a neighbour - the
	 * effective connectivity is one higher than the spatial neighbourhood alone
	 * (see {@link #checkSettings()}) - and allow connectivity \(1\) (self only).
	 * <li>Boundaries are periodic by default but can be fixed.</li>
	 * </ol>
	 */
	@Override
	public void init() {
		int side = prepareSquareLattice();
		if ((int) Math.rint(connectivity) == 1)
			SquareGeometry.initSquareSelf(this, side, side, 0);
		else
			SquareGeometry.initSquare(this, side, side, 0, fixedBoundary);
		deriveInlinks();
		isValid = true;
	}

	/**
	 * Common setup for square geometries.
	 *
	 * @return the computed side length of the lattice
	 */
	protected int prepareSquareLattice() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a square geometry");
		isRegular = true;
		clear();
		return (int) Math.floor(Math.sqrt(size) + 0.5);
	}

	/**
	 * Initialize a square lattice that only connects nodes to themselves (used
	 * when connectivity equals one). Sets the outgoing links only, see
	 * {@link AbstractGeometry#deriveInlinks()}.
	 *
	 * @param geometry geometry receiving the links
	 * @param side     side length of the (sub) lattice
	 * @param fullside global side length
	 * @param offset   index offset into the population
	 */
	public static void initSquareSelf(AbstractGeometry geometry, int side, int fullside, int offset) {
		for (int i = 0; i < side; i++) {
			int x = offset + i * fullside;
			for (int j = 0; j < side; j++) {
				int aPlayer = x + j;
				geometry.out[aPlayer] = new int[] { aPlayer };
			}
		}
	}

	/**
	 * Initialize one hierarchical square deme using population and deme sizes.
	 *
	 * @param geometry      geometry receiving the links
	 * @param popSize       total population size
	 * @param demeSize      number of individuals in the deme
	 * @param startIndex    index offset into the population
	 * @param fixedBoundary {@code true} for fixed boundary conditions
	 */
	public static void initHierarchicalSquare(AbstractGeometry geometry, int popSize, int demeSize, int startIndex,
			boolean fixedBoundary) {
		int side = (int) Math.sqrt(demeSize);
		int fullside = (int) Math.sqrt(popSize);
		SquareGeometry.initSquare(geometry, side, fullside, startIndex, fixedBoundary);
	}

	/**
	 * Initialize a square lattice with arbitrary (odd) neighbourhood sizes. Sets
	 * the outgoing links only, see {@link AbstractGeometry#deriveInlinks()}. With
	 * fixed boundaries, links that would wrap around the edges of the lattice are
	 * omitted.
	 *
	 * @param geometry      geometry receiving the links
	 * @param side          side length of the (sub) lattice
	 * @param fullside      global side length
	 * @param offset        index offset into the population
	 * @param fixedBoundary {@code true} for fixed boundary conditions
	 */
	public static void initSquare(AbstractGeometry geometry, int side, int fullside, int offset,
			boolean fixedBoundary) {
		boolean interspecies = geometry.isInterspecies();
		int range = Math.min(side / 2, Math.max(1, (int) (Math.sqrt(geometry.connectivity + 1.5) / 2.0)));
		int width = 2 * range + 1;
		int[] links = new int[width * width];
		for (int i = 0; i < side; i++) {
			int x = i * fullside;
			for (int j = 0; j < side; j++) {
				int aPlayer = offset + x + j;
				int count = 0;
				for (int u = i - range; u <= i + range; u++) {
					if (fixedBoundary && (u < 0 || u >= side))
						continue;
					int y = offset + ((u + side) % side) * fullside;
					for (int v = j - range; v <= j + range; v++) {
						if (fixedBoundary && (v < 0 || v >= side))
							continue;
						int bPlayer = y + (v + side) % side;
						if (aPlayer == bPlayer && !interspecies)
							continue;
						links[count++] = bPlayer;
					}
				}
				geometry.setOutlinksAt(aPlayer, links, count);
			}
		}
		if (fixedBoundary)
			geometry.isRegular = false;
	}

	@Override
	protected int feasibleSize(int request) {
		return squareSize(request, false);
	}

	@Override
	public String getSizeRequirement() {
		return "integer square size";
	}

	@Override
	protected boolean checkSettings() {
		boolean doReset = false;
		int side = (int) Math.floor(Math.sqrt(size) + 0.5);
		int range = Math.min(side / 2, Math.max(1, (int) (Math.sqrt(connectivity + 1.5) / 2.0)));
		int count = (2 * range + 1) * (2 * range + 1) - 1;
		// interspecies geometries add a self-loop on top of the spatial neighbours
		boolean interspecies = isInterspecies();
		if (interspecies)
			count++;
		boolean invalid = (Math.abs(count - connectivity) > RNGDistribution.EPS && Math.abs(1.0 - connectivity) > RNGDistribution.EPS)
				|| (Math.abs(1.0 - connectivity) < RNGDistribution.EPS && !interspecies);
		if (invalid) {
			connectivity = count;
			if (connectivity >= size)
				connectivity = interspecies ? 9 : 8;
			warn("has invalid connectivity - using " + (int) connectivity + "!");
			doReset = true;
		}
		return doReset;
	}
}
