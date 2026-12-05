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
 * Random directed graph geometry that wires a spanning tree first to ensure
 * connectivity before adding remaining links uniformly at random. Apart from
 * the direction of links, it is generated in the same way as
 * {@link RandomGeometry}, but with twice as many links for the same
 * connectivity.
 */
public class RandomDirectedGeometry extends RandomGeometry {

	/**
	 * Create a directed random-graph geometry controlled by the provided engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public RandomDirectedGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.RANDOM_GRAPH_DIRECTED);
		isUndirected = false;
	}
}
