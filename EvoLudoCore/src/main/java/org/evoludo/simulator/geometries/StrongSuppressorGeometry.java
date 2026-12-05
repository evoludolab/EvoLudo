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
 * Geometry implementation for the strong suppressor graphs of Giakkoupis
 * (2016).
 * 
 * @see <a href="https://doi.org/10.48550/arXiv.1611.01585">Giakkoupis (2016)
 *      Amplifiers and Suppressors of Selection...</a>
 */
public class StrongSuppressorGeometry extends AbstractGeometry {

	/**
	 * Create a strong suppressor geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public StrongSuppressorGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.STRONG_SUPPRESSOR);
	}

	/**
	 * Generates a strong undirected suppressor of selection. Population size obeys
	 * \(N=n^2(1+n(1+n))=n^2+n^3+n^4\) for integer \(n\) with three node types
	 * \(U=n^3\), \(V=n^4\) and \(W=n^2\). Each node in \(V\) connects to one node
	 * in \(U\) and to all nodes in \(W\).
	 * <p>
	 * The neighbourhoods are assigned directly, see
	 * {@link #setOutlinksAt(int, int[], int)}. Adding the links one by one would
	 * copy the neighbourhoods of the nodes in \(W\), with \(n^4\) neighbours
	 * each, for every link. Neighbours are listed in ascending order, except that
	 * nodes in \(V\) list their neighbour in \(U\) first.
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 *
	 * @see <a href="https://doi.org/10.48550/arXiv.1611.01585">Giakkoupis (2016)
	 *      Amplifiers and Suppressors of Selection...</a>
	 */
	@Override
	public void init() {
		isRegular = false;
		clear();

		int unit = (int) Math.floor(Math.pow(size, 0.25));
		int v0 = 0;
		int vn = (int) Math.pow(unit, 4);
		int w0 = vn;
		int wn = vn + unit * unit;
		int u0 = wn;
		int un = u0 + vn / unit;
		int[] buffer = new int[Math.max(vn, wn - w0 + 1)];
		// each node in V links to one node in U and to all nodes in W
		for (int w = w0; w < wn; w++)
			buffer[w - w0 + 1] = w;
		for (int v = v0; v < vn; v++) {
			buffer[0] = u0 + (v - v0) / unit;
			setOutlinksAt(v, buffer, wn - w0 + 1);
		}
		// each node in W links to all nodes in V
		for (int v = v0; v < vn; v++)
			buffer[v - v0] = v;
		for (int w = w0; w < wn; w++)
			setOutlinksAt(w, buffer, vn - v0);
		// each node in U links to unit consecutive nodes in V
		for (int u = u0; u < un; u++) {
			for (int i = 0; i < unit; i++)
				buffer[i] = v0 + (u - u0) * unit + i;
			setOutlinksAt(u, buffer, unit);
		}
		reconstructInlinks();
		addSelfLinks();
		isValid = true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The size \(N=n^2(1+n(1+n))\) is determined by the unit \(n\).
	 */
	@Override
	protected int feasibleSize(int request) {
		int unit = (int) Math.floor(Math.pow(request, 0.25));
		return unit * unit * (1 + unit * (1 + unit));
	}

	@Override
	public String getSizeRequirement() {
		return "complete units of strong suppressor";
	}
}
