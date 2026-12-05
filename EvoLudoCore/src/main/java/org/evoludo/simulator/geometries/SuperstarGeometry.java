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
import org.evoludo.util.CLOParser;

/**
 * Directed super-star geometry with configurable petals and amplification. A
 * super-star consists of a central hub surrounded by {@code p} petals, each
 * with a reservoir of size {@code r} feeding into a linear chain of length
 * {@code k} that connects back to the hub. The structure implements a strong
 * directed evolutionary amplifier.
 * 
 * @see <a href="http://dx.doi.org/10.1038/nature03204">Lieberman, Hauert &amp;
 *      Nowak (2005) Nature 433:312-316</a>
 */
public class SuperstarGeometry extends AbstractGeometry {

	/**
	 * Number of petals in the superstar structure.
	 */
	private int petals = 1;
	/**
	 * Amplification factor (length of the linear chain plus additional nodes).
	 */
	private int amplification = 3;

	/**
	 * Create a super-star geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public SuperstarGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.SUPER_STAR);
		isUndirected = false;
	}

	@Override
	public boolean parse(String arg) {
		int[] values = CLOParser.parseIntVector(arg);
		petals = values.length > 0 ? Math.max(1, values[0]) : 1;
		amplification = values.length > 1 && values[1] > 0 ? values[1] : 3;
		return true;
	}

	/**
	 * Generates a superstar geometry, i.e. a strong directed amplifier of
	 * selection. Reservoir nodes within each petal connect to the hub via a linear
	 * chain while the hub connects back to all reservoir nodes.
	 *
	 * <h4>Requirements/notes:</h4>
	 * <ol>
	 * <li>Population size \(N=(r+k-1)p+1\) with \(r,k,p\) integer.
	 * <li>Strong amplification requires \(r\gg k,p\).
	 * <li>Node {@code 0} is the hub.
	 * </ol>
	 *
	 * @see <a href="http://dx.doi.org/10.1038/nature03204">Lieberman, Hauert
	 *      &amp; Nowak (2005) Nature 433:312-316</a>
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 */
	@Override
	public void init() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before initializing a super-star geometry");
		isRegular = false;
		clear();

		int pnodes = petals * (amplification - 2);
		// assign links of hub to reservoir nodes and of reservoir nodes to the first
		// nodes of petals directly because adding them one by one takes time
		// proportional to the square of the reservoir size
		int nReservoir = size - pnodes - 1;
		out[0] = new int[nReservoir];
		for (int p = 1; p <= petals; p++) {
			// reservoir nodes linking to first node of petal p, in ascending order
			int[] leaves = new int[(nReservoir - p + petals) / petals];
			for (int j = 0; j < leaves.length; j++) {
				int i = pnodes + p + j * petals;
				leaves[j] = i;
				out[0][i - pnodes - 1] = i;
				in[i] = new int[] { 0 };
				out[i] = new int[] { p };
			}
			in[p] = leaves;
		}
		for (int i = 1; i <= (pnodes - petals); i++)
			addLinkAt(i, i + petals);
		for (int i = 1; i <= petals; i++)
			addLinkAt(pnodes - petals + i, 0);
		addSelfLinks();
		isValid = true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The reservoir of each petal must have the same size.
	 */
	@Override
	protected int feasibleSize(int request) {
		int p = Math.max(1, petals);
		int pnodes = p * (Math.max(3, amplification) - 2);
		int reservoir = Math.max(1, (request - 1 - pnodes) / p);
		return reservoir * p + pnodes + 1;
	}

	@Override
	public String getSizeRequirement() {
		return "equal reservoirs in all " + Math.max(1, petals) + " petals";
	}

	@Override
	protected boolean checkSettings() {
		boolean doReset = false;
		if (petals <= 0) {
			petals = 1;
			warn("requires >=1 petals - using 1!");
		}
		if (amplification < 3) {
			amplification = 3;
			warn("requires amplification >=3 - using 3!");
		}
		isRegular = false;
		return doReset;
	}

	@Override
	protected SuperstarGeometry cloneConfig() {
		SuperstarGeometry clone = (SuperstarGeometry) super.cloneConfig();
		clone.petals = petals;
		clone.amplification = amplification;
		return clone;
	}

	@Override
	protected boolean equalParameters(AbstractGeometry other) {
		SuperstarGeometry superstar = (SuperstarGeometry) other;
		return petals == superstar.petals && amplification == superstar.amplification;
	}

	@Override
	protected int hashParameters() {
		int result = petals;
		result = 31 * result + amplification;
		return result;
	}
}
