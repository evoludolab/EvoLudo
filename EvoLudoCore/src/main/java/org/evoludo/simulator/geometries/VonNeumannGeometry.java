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
 * Square lattice with von Neumann neighbourhood (four nearest neighbours).
 */
public class VonNeumannGeometry extends SquareGeometry {

	/**
	 * Create a von Neumann square lattice geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public VonNeumannGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.SQUARE_NEUMANN);
	}

	@Override
	public boolean parse(String arg) {
		String numeric = stripBoundary(arg);
		warnIfConnectivityProvided(numeric);
		// interspecies geometries add a self-loop (see initVonNeumann()) on top of
		// the four lattice neighbours
		connectivity = isInterspecies() ? 5 : 4;
		return true;
	}

	@Override
	public void init() {
		int side = prepareSquareLattice();
		initVonNeumann(this, side, side, 0, fixedBoundary);
		deriveInlinks();
		isValid = true;
	}

	/**
	 * Initialize one hierarchical von Neumann square deme using population and
	 * deme sizes.
	 *
	 * @param geometry      geometry receiving the links
	 * @param popSize       total population size
	 * @param demeSize      number of individuals in the deme
	 * @param startIndex    index offset into the population
	 * @param fixedBoundary {@code true} for fixed boundary conditions
	 */
	public static void initHierarchicalVonNeumann(AbstractGeometry geometry, int popSize, int demeSize,
			int startIndex, boolean fixedBoundary) {
		int side = (int) Math.sqrt(demeSize);
		int fullside = (int) Math.sqrt(popSize);
		initVonNeumann(geometry, side, fullside, startIndex, fixedBoundary);
	}

	/**
	 * Initialize a von Neumann square lattice. Neighbours are listed north, east,
	 * south and west, preceded by the focal node itself for inter-species
	 * interactions. Sets the outgoing links only, see
	 * {@link AbstractGeometry#deriveInlinks()}. With fixed boundaries, links that
	 * would wrap around the edges of the lattice are omitted.
	 *
	 * @param geometry      geometry receiving the links
	 * @param side          side length of the (sub) lattice
	 * @param fullside      global side length
	 * @param offset        index offset into the population
	 * @param fixedBoundary {@code true} for fixed boundary conditions
	 */
	public static void initVonNeumann(AbstractGeometry geometry, int side, int fullside, int offset,
			boolean fixedBoundary) {
		boolean interspecies = geometry.isInterspecies();
		int[] links = new int[5];
		for (int i = 0; i < side; i++) {
			int x = offset + i * fullside;
			int u = offset + ((i - 1 + side) % side) * fullside;
			int d = offset + ((i + 1) % side) * fullside;
			boolean north = !fixedBoundary || i > 0;
			boolean south = !fixedBoundary || i < side - 1;
			for (int j = 0; j < side; j++) {
				int aPlayer = x + j;
				int count = 0;
				if (interspecies)
					links[count++] = aPlayer;
				if (north)
					links[count++] = u + j;
				if (!fixedBoundary || j < side - 1)
					links[count++] = x + (j + 1) % side;
				if (south)
					links[count++] = d + j;
				if (!fixedBoundary || j > 0)
					links[count++] = x + (j - 1 + side) % side;
				geometry.setOutlinksAt(aPlayer, links, count);
			}
		}
		if (fixedBoundary)
			geometry.isRegular = false;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Requires square lattices.
	 */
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
		// interspecies geometries add a self-loop (see initVonNeumann()) on top of
		// the four lattice neighbours
		connectivity = isInterspecies() ? 5 : 4;
		return false;
	}
}
