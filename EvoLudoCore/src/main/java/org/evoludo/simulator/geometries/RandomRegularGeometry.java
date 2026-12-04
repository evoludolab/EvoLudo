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

/**
 * Random regular graph geometry that repeatedly samples degree distributions
 * until a connected realization is found.
 */
public class RandomRegularGeometry extends AbstractNetwork {

	/**
	 * Create a random regular geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public RandomRegularGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.RANDOM_REGULAR_GRAPH);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The degree defaults to the smallest connected random regular graph,
	 * {@code k=2}, i.e. a cycle, if none is specified.
	 */
	@Override
	public boolean parse(String arg) {
		connectivity = (int) parseConnectivity(arg);
		return true;
	}

	/**
	 * Generates a connected undirected random regular graph with degree equal to
	 * the requested connectivity, retrying construction if necessary.
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 */
	@Override
	public void init() {
		isRegular = true;
		final int[] degrees = new int[size];
		// the link to the same site (inter-species interactions) is added last
		int k = (int) (isInterspecies() ? connectivity - 1 : connectivity);
		Arrays.fill(degrees, k);
		int trials = 0;
		boolean success;
		do {
			// start from a clean slate each time the random construction is retried
			alloc();
			success = initGeometryDegreeDistr(degrees);
		} while (!success && ++trials < AbstractNetwork.MAX_TRIALS);
		if (!success)
			throw new IllegalStateException("Failed to construct random regular graph");
		addSelfLinks();
		isValid = true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Requires an even number of link ends, i.e. sizes are increased by one for
	 * odd degrees.
	 */
	@Override
	protected int feasibleSize(int request) {
		int nConn = Math.min((int) parseConnectivity(requested.specs), request - 1);
		return (request * nConn) % 2 == 1 ? request + 1 : request;
	}

	@Override
	public String getSizeRequirement() {
		return "even link count";
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The degree is the requested one, limited by the size of the graph.
	 */
	@Override
	protected boolean checkSettings() {
		connectivity = Math.min(connectivity, size - 1.0);
		// inter-species interactions include the individual at the same site
		if (isInterspecies())
			connectivity += 1.0;
		return false;
	}
}
