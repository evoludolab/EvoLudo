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

package org.evoludo.graphics;

import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.Network2D;
import org.evoludo.simulator.geometries.AbstractGeometry;

import com.google.gwt.core.client.Scheduler;

/**
 * Graphical representation of generic population geometries in 2D. A network
 * corresponds to a (possibly ephemeral) collection and configuration of nodes.
 * This implementation includes optimizations for GWT when scheduling
 * computationally intensive tasks.
 *
 * @author Christoph Hauert
 */
public class Network2DGWT extends Network2D {

	/**
	 * Create a new network in 2D for the given engine and geometry with a layouting
	 * process optimzed for GWT.
	 * 
	 * @param engine   the pacemaker for running the model
	 * @param geometry the structure of the population
	 */
	public Network2DGWT(EvoLudo engine, AbstractGeometry geometry) {
		super(engine, geometry);
	}

	@Override
	public void reset() {
		cancelLayout();
		resetLinks();
		super.reset();
	}

	/**
	 * Identifies the current layout so callbacks from an earlier layout cannot
	 * continue a newly started one.
	 */
	private int layoutGeneration;

	/**
	 * {@inheritDoc}
	 * <p>
	 * The layout proceeds in slices of at most {@link #MAX_SLICE_MSEC}
	 * milliseconds scheduled on the browser's event loop, which keeps the GUI
	 * responsive.
	 */
	@Override
	public void doLayout(LayoutListener ll) {
		// requests while a layout is running must not invalidate it
		if (!startLayout(ll))
			return;
		int generation = ++layoutGeneration;
		Scheduler.get().scheduleIncremental(() -> generation == layoutGeneration && layoutSlice(MAX_SLICE_MSEC));
	}

	@Override
	public boolean equals(Object obj) {
		return super.equals(obj);
	}

	@Override
	public int hashCode() {
		return super.hashCode();
	}

}
