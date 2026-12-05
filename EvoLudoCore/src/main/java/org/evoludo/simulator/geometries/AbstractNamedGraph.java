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
 * Base class for named regular graphs with a fixed number of nodes, such as the
 * Frucht or the Heawood graph. Subclasses only add the edges of the graph, see
 * {@link #addEdges()}.
 */
public abstract class AbstractNamedGraph extends AbstractGeometry {

	/**
	 * The number of nodes of the graph.
	 */
	private final int nNodes;

	/**
	 * The degree of all nodes of the graph (excluding links to the same site for
	 * inter-species interactions).
	 */
	private final int degree;

	/**
	 * Create a named graph of type {@code type} with {@code nNodes} nodes of
	 * degree {@code degree}, tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 * @param type   the type of the graph
	 * @param nNodes the number of nodes
	 * @param degree the degree of all nodes
	 */
	protected AbstractNamedGraph(EvoLudo engine, GeometryType type, int nNodes, int degree) {
		super(engine);
		setType(type);
		this.nNodes = nNodes;
		this.degree = degree;
	}

	/**
	 * Generates the graph, see {@link #addEdges()}.
	 * <p>
	 * For inter-species interactions every node is also linked to itself, i.e. to
	 * the individual at the same site in the other species, see
	 * {@link AbstractGeometry#addSelfLinks()}.
	 */
	@Override
	public final void init() {
		if (size != nNodes)
			throw new IllegalStateException(getType() + " requires size " + nNodes);
		isRegular = true;
		clear();
		addEdges();
		addSelfLinks();
		isValid = true;
	}

	/**
	 * Add the edges of the graph to its {@code nNodes} nodes, which have no
	 * links yet.
	 */
	protected abstract void addEdges();

	/**
	 * {@inheritDoc}
	 * <p>
	 * The graph has a fixed number of nodes.
	 */
	@Override
	protected int feasibleSize(int request) {
		return nNodes;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The connectivity is the degree of the graph. For inter-species interactions
	 * it includes the link to the individual at the same site.
	 */
	@Override
	protected boolean checkSettings() {
		// inter-species interactions include the individual at the same site
		connectivity = isInterspecies() ? degree + 1.0 : degree;
		return false;
	}
}
