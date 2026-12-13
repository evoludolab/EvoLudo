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

import java.util.ArrayList;

import org.evoludo.geom.Node3D;
import org.evoludo.simulator.ColorMap3D;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.Network3D;
import org.evoludo.simulator.geometries.AbstractGeometry;

import com.google.gwt.core.client.Scheduler;

import thothbot.parallax.core.shared.cameras.Camera;
import thothbot.parallax.core.shared.math.Color;
import thothbot.parallax.core.shared.math.Vector3;

/**
 * Graphical representation of generic population geometries in 3D. A network
 * corresponds to a (possibly ephemeral) collection and configuration of nodes.
 * This implementation includes optimizations for GWT when scheduling
 * computationally intensive tasks.
 *
 * @author Christoph Hauert
 */
public class Network3DGWT extends Network3D {

	/**
	 * The {@link Camera} controlling the view of the network. Needed to exchange
	 * the visual perspective of different views. For example the 3D view of
	 * strategies and of payoffs should use the same perspective.
	 */
	Camera worldView;

	/**
	 * The point the {@link #worldView} is looking at, which differs from the origin
	 * if the view is shifted.
	 */
	private Vector3 worldTarget = new Vector3();

	/**
	 * The links in the network.
	 */
	thothbot.parallax.core.shared.core.Geometry links;

	/**
	 * Create a new network in 3D for the given engine and geometry with a layouting
	 * process optimzed for GWT.
	 * 
	 * @param engine   the pacemaker for running the model
	 * @param geometry the structure of the population
	 */
	public Network3DGWT(EvoLudo engine, AbstractGeometry geometry) {
		super(engine, geometry);
	}

	@Override
	public void reset() {
		worldView = null;
		worldTarget = new Vector3();
		links = null;
		super.reset();
	}

	/**
	 * Get the visual perspective of this network. This can be manipulated by the
	 * GUI but must be synchronized between different views (e.g. strategies versus
	 * payoffs) to avoid confusing the user.
	 * 
	 * @return the perspective of the network
	 */
	public Camera getWorldView() {
		return worldView;
	}

	/**
	 * Get the point the visual perspective of this network is looking at.
	 *
	 * @return the target of the perspective
	 *
	 * @see #getWorldView()
	 */
	public Vector3 getWorldTarget() {
		return worldTarget;
	}

	/**
	 * Set the visual perspective of this network. This can be manipulated by the
	 * GUI but must be synchronized between different views (e.g. strategies versus
	 * payoffs) to avoid confusing the user.
	 * 
	 * @param worldView   the new visual perspective
	 * @param worldTarget the point the perspective is looking at
	 */
	public void setWorldView(Camera worldView, Vector3 worldTarget) {
		this.worldView = worldView;
		this.worldTarget = worldTarget;
	}

	/**
	 * Get the links of this 3D network representation.
	 * 
	 * @return the links of this network
	 */
	public thothbot.parallax.core.shared.core.Geometry getLinks() {
		return links;
	}

	@Override
	public void linkNodes() {
		if (nLinks <= 0 || fLinks <= 0.0) {
			links = null;
			return;
		}
		if (nLinks > MAX_LINK_COUNT) {
			engine.logWarning("Too many links to draw - skipping!");
			links = null;
			return;
		}
		Vector3[] positions = new Vector3[nNodes];
		for (int i = 0; i < nNodes; i++) {
			Node3D node = nodes[i];
			positions[i] = new Vector3(node.getX(), node.getY(), node.getZ());
		}
		boolean isDirected = !geometry.isUndirected();
		int[] edgeSources = new int[nLinks];
		int[] edgeTargets = new int[nLinks];
		if (!isDirected) {
			int edgeCount = collectEdges(edgeSources, edgeTargets);
			int toDraw = fLinks >= 1.0 ? edgeCount : (int) (fLinks * edgeCount);
			int[] sampled = toDraw < edgeCount ? sampleIndices(edgeCount, toDraw) : null;
			ArrayList<Vector3> lines = new ArrayList<>(toDraw + toDraw);
			for (int i = 0; i < toDraw; i++) {
				int edgeidx = sampled == null ? i : sampled[i];
				int a = edgeSources[edgeidx];
				int b = edgeTargets[edgeidx];
				addEdge(lines, positions, a, b);
			}
			links = new thothbot.parallax.core.shared.core.Geometry();
			links.setVertices(lines);
			return;
		}
		boolean[] edgeIsUndirected = new boolean[nLinks];
		int edgeCount = collectLinks(edgeSources, edgeTargets, edgeIsUndirected);
		int toDraw = fLinks >= 1.0 ? edgeCount : (int) (fLinks * edgeCount);
		int[] sampled = toDraw < edgeCount ? sampleIndices(edgeCount, toDraw) : null;
		ArrayList<Vector3> lines = new ArrayList<>(toDraw + toDraw);
		ArrayList<Color> colors = new ArrayList<>(toDraw + toDraw);
		for (int i = 0; i < toDraw; i++) {
			int edgeidx = sampled == null ? i : sampled[i];
			int a = edgeSources[edgeidx];
			int b = edgeTargets[edgeidx];
			if (edgeIsUndirected[edgeidx])
				addEdge(lines, colors, positions, a, b);
			else
				addArc(lines, colors, positions, a, b);
		}
		links = new thothbot.parallax.core.shared.core.Geometry();
		links.setVertices(lines);
		links.setColors(colors);
	}

	/**
	 * Add an undirected edge to the line geometry.
	 * 
	 * @param lines     the list receiving the edge endpoints
	 * @param positions the cached node positions
	 * @param source    the source node index
	 * @param target    the target node index
	 */
	private void addEdge(ArrayList<Vector3> lines, Vector3[] positions, int source, int target) {
		lines.add(positions[source]);
		lines.add(positions[target]);
	}

	/**
	 * Add an undirected edge with matching endpoint colors to the line geometry.
	 * 
	 * @param lines     the list receiving the edge endpoints
	 * @param colors    the list receiving the edge colors
	 * @param positions the cached node positions
	 * @param source    the source node index
	 * @param target    the target node index
	 */
	private void addEdge(ArrayList<Vector3> lines, ArrayList<Color> colors, Vector3[] positions, int source, int target) {
		addEdge(lines, positions, source, target);
		colors.add(ColorMap3D.UNDIRECTED);
		colors.add(ColorMap3D.UNDIRECTED);
	}

	/**
	 * Add a directed arc with gradient endpoint colors to the line geometry.
	 * 
	 * @param lines     the list receiving the arc endpoints
	 * @param colors    the list receiving the arc colors
	 * @param positions the cached node positions
	 * @param source    the source node index
	 * @param target    the target node index
	 */
	private void addArc(ArrayList<Vector3> lines, ArrayList<Color> colors, Vector3[] positions, int source, int target) {
		addEdge(lines, positions, source, target);
		colors.add(ColorMap3D.DIRECTED_SRC);
		colors.add(ColorMap3D.DIRECTED_DST);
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
		if (!super.equals(obj))
			return false;
		if (getClass() != obj.getClass())
			return false;
		Network3DGWT other = (Network3DGWT) obj;
		return links.equals(other.links);
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = super.hashCode();
		result = prime * result + ((links == null) ? 0 : links.hashCode());
		return result;
	}
}
