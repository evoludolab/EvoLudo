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
 * Cubic lattice geometry (3D) with optional fixed boundaries.
 */
public class CubicGeometry extends AbstractLattice {

	/**
	 * Create a cubic-lattice geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public CubicGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.CUBE);
	}

	@Override
	public boolean parse(String arg) {
		String numeric = stripBoundary(arg);
		connectivity = CLOParser.parseInteger(numeric);
		// interspecies geometries add a self-loop (see initSixNeighbors()) on top of
		// the six lattice neighbours
		double six = isInterspecies() ? 7 : 6;
		if (connectivity != 1 && connectivity != six) {
			connectivity = Math.max(six, connectivity);
		}
		return true;
	}

	/**
	 * Generates a cubic (3D) regular lattice. Supports von-Neumann style
	 * connectivity \(k=6\) as well as larger interaction ranges and optional
	 * fixed boundaries. The outgoing links of each node are assigned in one go and
	 * the incoming links derived from them, see
	 * {@link AbstractGeometry#deriveInlinks()}.
	 */
	@Override
	public void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a cubic geometry");
		isRegular = true;
		clear();

		int l = (int) Math.floor(Math.pow(size, 1.0 / 3.0) + 0.5);
		int lz = l;
		if (size == 25000) {
			l = 50;
			lz = 10;
		}

		int conn = (int) Math.rint(connectivity);
		// interspecies geometries add a self-loop (see initSixNeighbors()) on top of
		// the six lattice neighbours
		int six = isInterspecies() ? 7 : 6;
		if (conn == 1)
			initSelf();
		else if (conn == six)
			initSixNeighbors(l, lz);
		else
			initRange(l, lz);
		deriveInlinks();
		isValid = true;
	}

	/**
	 * Connect each node exclusively to itself (used when connectivity is 1).
	 */
	private void initSelf() {
		for (int n = 0; n < size; n++)
			out[n] = new int[] { n };
	}

	/**
	 * Populate the lattice with von-Neumann (6-neighbour) connectivity. Neighbours
	 * are listed north, east, south, west, up and down, preceded by the focal node
	 * itself for inter-species interactions. With fixed boundaries, links that
	 * would wrap around the faces of the lattice are omitted.
	 *
	 * @param l  side length of the lattice
	 * @param lz number of layers along the z-direction
	 */
	private void initSixNeighbors(int l, int lz) {
		boolean interspecies = isInterspecies();
		int l2 = l * l;
		int[] links = new int[7];
		for (int k = 0; k < lz; k++) {
			int z = k * l2;
			int up = ((k + 1) % lz) * l2;
			int down = ((k - 1 + lz) % lz) * l2;
			boolean hasUp = !fixedBoundary || k < lz - 1;
			boolean hasDown = !fixedBoundary || k > 0;
			for (int i = 0; i < l; i++) {
				int x = i * l;
				int north = ((i - 1 + l) % l) * l;
				int south = ((i + 1) % l) * l;
				boolean hasNorth = !fixedBoundary || i > 0;
				boolean hasSouth = !fixedBoundary || i < l - 1;
				for (int j = 0; j < l; j++) {
					int aPlayer = z + x + j;
					int count = 0;
					if (interspecies)
						links[count++] = aPlayer;
					if (hasNorth)
						links[count++] = z + north + j;
					if (!fixedBoundary || j < l - 1)
						links[count++] = z + x + (j + 1) % l;
					if (hasSouth)
						links[count++] = z + south + j;
					if (!fixedBoundary || j > 0)
						links[count++] = z + x + (j - 1 + l) % l;
					if (hasUp)
						links[count++] = up + x + j;
					if (hasDown)
						links[count++] = down + x + j;
					setOutlinksAt(aPlayer, links, count);
				}
			}
		}
		isRegular = !fixedBoundary;
	}

	/**
	 * Populate the lattice with a larger interaction range than the von-Neumann
	 * stencil: each node is linked to all nodes in the surrounding cube. With fixed
	 * boundaries, links that would wrap around the faces of the lattice are
	 * omitted.
	 *
	 * @param l  side length of the lattice
	 * @param lz number of layers along the z-direction
	 */
	private void initRange(int l, int lz) {
		boolean interspecies = isInterspecies();
		int l2 = l * l;
		int range = Math.min(l / 2, Math.max(1, (int) (Math.pow(connectivity + 1.5, 1.0 / 3.0) / 2.0)));
		int width = 2 * range + 1;
		int[] links = new int[width * width * width];
		for (int k = 0; k < lz; k++) {
			for (int i = 0; i < l; i++) {
				for (int j = 0; j < l; j++) {
					int aPlayer = k * l2 + i * l + j;
					int count = 0;
					for (int kr = k - range; kr <= k + range; kr++) {
						if (fixedBoundary && (kr < 0 || kr >= lz))
							continue;
						int zr = ((kr + lz) % lz) * l2;
						for (int ir = i - range; ir <= i + range; ir++) {
							if (fixedBoundary && (ir < 0 || ir >= l))
								continue;
							int yr = zr + ((ir + l) % l) * l;
							for (int jr = j - range; jr <= j + range; jr++) {
								if (fixedBoundary && (jr < 0 || jr >= l))
									continue;
								int bPlayer = yr + (jr + l) % l;
								if (aPlayer == bPlayer && !interspecies)
									continue;
								links[count++] = bPlayer;
							}
						}
					}
					setOutlinksAt(aPlayer, links, count);
				}
			}
		}
		isRegular = !fixedBoundary;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Requires cubic lattices with side lengths of at least {@code 2}. The size
	 * {@code 25000} is reserved for {@code 50x50x10} lattices.
	 */
	@Override
	protected int feasibleSize(int request) {
		if (request == 25000)
			return request;
		int side = Math.max((int) Math.floor(Math.pow(request, 1.0 / 3.0) + 0.5), 2);
		return side * side * side;
	}

	@Override
	public String getSizeRequirement() {
		return "integer cube size";
	}

	@Override
	protected boolean checkSettings() {
		boolean doReset = false;
		int range;
		if (size != 25000) {
			int side = Math.max((int) Math.floor(Math.pow(size, 1.0 / 3.0) + 0.5), 2);
			range = Math.min(side / 2,
					Math.max(1, (int) (Math.pow(connectivity + 1.5, 1.0 / 3.0) / 2.0)));
		} else {
			range = Math.min(4, Math.max(1, (int) (Math.pow(connectivity + 1.5, 1.0 / 3.0) / 2.0)));
		}
		int count = (2 * range + 1) * (2 * range + 1) * (2 * range + 1) - 1;
		// interspecies geometries add a self-loop on top of the spatial neighbours
		boolean interspecies = isInterspecies();
		if (interspecies)
			count++;
		double k = interspecies ? 7 : 6;
		boolean invalid = (Math.abs(count - connectivity) > RNGDistribution.EPS
				&& Math.abs(k - connectivity) > RNGDistribution.EPS
				&& Math.abs(1.0 - connectivity) > RNGDistribution.EPS)
				|| (Math.abs(1.0 - connectivity) < RNGDistribution.EPS && !interspecies);
		if (invalid) {
			connectivity = count;
			if (connectivity >= size)
				connectivity = k;
			warn("has invalid connectivity - using " + (int) connectivity + "!");
			doReset = true;
		}
		return doReset;
	}
}
