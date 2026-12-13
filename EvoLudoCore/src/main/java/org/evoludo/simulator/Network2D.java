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

package org.evoludo.simulator;

import org.evoludo.geom.Node2D;
import org.evoludo.geom.Path2D;
import org.evoludo.geom.Point2D;
import org.evoludo.geom.Vector2D;
import org.evoludo.simulator.geometries.AbstractGeometry;
import org.evoludo.simulator.geometries.GeometryFeatures;
import org.evoludo.simulator.geometries.GeometryType;

/**
 * Graphical representation of generic population geometries in 2D. A network
 * corresponds to a (possibly ephemeral) collection and configuration of nodes.
 *
 * @author Christoph Hauert
 */
public abstract class Network2D extends Network<Node2D> {

	/**
	 * Radial growth exponent of the deterministic well-mixed phyllotactic seed.
	 * The value {@code 0.5} reproduces Vogel's area-uniform law, while larger
	 * values move the layout towards an Archimedean-looking spiral with a denser
	 * center. Convenient values to compare are {@code 0.5}, {@code 0.7},
	 * {@code 0.8}, and {@code 1.0}.
	 */
	private static final double FIBONACCI_RADIAL_EXPONENT = 0.6;

	/**
	 * The links in this network.
	 */
	protected Path2D links = new Path2D();

	/**
	 * Create a new network in 2D for the given engine and geometry.
	 * 
	 * @param engine   the pacemaker for running the model
	 * @param geometry the structure of the population
	 */
	protected Network2D(EvoLudo engine, AbstractGeometry geometry) {
		// network is shared between different graphs - cannot set listener here!
		super(engine, geometry);
	}

	/**
	 * The version of the links, incremented whenever the links are reset, see
	 * {@link #resetLinks()}.
	 */
	private int linksVersion = 0;

	/**
	 * Get the links in this network for the GUI to draw.
	 * 
	 * @return the links in this network
	 */
	public Path2D getLinks() {
		return links;
	}

	/**
	 * Get the version of the links. The version changes whenever the links are
	 * reset, e.g. to be redrawn after nodes moved. This allows the GUI to cache
	 * drawings of the links as long as the version remains the same.
	 * 
	 * @return the version of the links
	 */
	public int getLinksVersion() {
		return linksVersion;
	}

	/**
	 * Remove all links and increment the version of the links, see
	 * {@link #getLinksVersion()}. All changes to the links must start with a call
	 * to this method.
	 */
	protected void resetLinks() {
		links.reset();
		linksVersion++;
	}

	@Override
	public void initNodes(double pnorm, double nnorm, double unitradius) {
		if (nodes == null || nodes.length != nNodes) {
			nodes = new Node2D[nNodes];
			for (int k = 0; k < nNodes; k++)
				nodes[k] = new Node2D();
		}
		GeometryFeatures gFeats = geometry.getFeatures();
		if (geometry.isType(GeometryType.WELLMIXED)) {
			double layoutRadius = UNIVERSE_RADIUS - unitradius;
			double targetSpacing = layoutRadius * Math.sqrt(2.0 * Math.PI / (Math.sqrt(3.0) * nNodes));
			nodes[0].set(0.0, 0.0, unitradius);
			if (nNodes == 1) {
				return;
			}
			double spiralBaseRadius = Math.min(layoutRadius, Math.max(targetSpacing, 2.0 * unitradius));
			int outerCount = nNodes - 1;
			double radialPower = 1.0 / FIBONACCI_RADIAL_EXPONENT;
			double baseRadiusPower = Math.pow(spiralBaseRadius, radialPower);
			double layoutRadiusPower = Math.pow(layoutRadius, radialPower);
			for (int k = 1; k < nNodes; k++) {
				Node2D node = nodes[k];
				double fraction = (k - 0.5) / outerCount;
				double spiralRadius = Math.pow(baseRadiusPower
						+ (layoutRadiusPower - baseRadiusPower) * fraction, FIBONACCI_RADIAL_EXPONENT);
				double angle = k * GOLDEN_ANGLE;
				node.set(spiralRadius * Math.sin(angle), spiralRadius * Math.cos(angle), unitradius);
			}
			return;
		}
		nodes[0].set(0.0, 0.0, scaledNodeRadius(0, gFeats.avgTot, pnorm, nnorm, unitradius));
		// seed nodes on a disk that roughly matches the extent of relaxed layouts,
		// which avoids an expansion phase that appears as zooming in animated layouts
		final double maxSeedRadius = 0.9 * UNIVERSE_RADIUS;
		for (int k = 1; k < nNodes; k++) {
			Node2D node = nodes[k];
			// Use a deterministic Vogel spiral to seed nodes close to a uniform disk
			// while keeping low indices near the center.
			double spiralRadius = maxSeedRadius * Math.sqrt((k - 0.5) / (nNodes - 0.5));
			double angle = k * GOLDEN_ANGLE;
			node.set(spiralRadius * Math.sin(angle), spiralRadius * Math.cos(angle),
					scaledNodeRadius(k, gFeats.avgTot, pnorm, nnorm, unitradius));
		}
	}

	/**
	 * Helper variable to store the net attraction force acting on the node
	 * that is currently relaxed.
	 */
	private final Vector2D attraction = new Vector2D();

	/**
	 * Helper variable to store the net repulsion force acting on the node
	 * that is currently relaxed.
	 */
	private final Vector2D repulsion = new Vector2D();

	/**
	 * Temporary storage for the directional vector connecting two nodes.
	 */
	private final Vector2D vec = new Vector2D();

	/**
	 * Opening angle used for the 2D Barnes-Hut approximation.
	 */
	private static final double BARNES_HUT_THETA = 0.45;

	/**
	 * Normalized RMS movement allowed for convergence in 2D.
	 */
	private static final double MOVEMENT_TOLERANCE = 0.0015;

	/**
	 * Normalized RMS residual force allowed for convergence in 2D, paired with
	 * {@link #MOVEMENT_TOLERANCE}.
	 */
	private static final double FORCE_TOLERANCE = 0.006;

	/**
	 * The baseline size of the 2D universe.
	 */
	public static final double UNIVERSE_RADIUS = 10.0;

	/**
	 * The inverse size of the baseline 2D universe. Convenience constant.
	 */
	private static final double IR = 1.0 / UNIVERSE_RADIUS;

	/**
	 * The inverse squared size of the baseline 2D universe,
	 * {@code 1/R<sup>2</sup>}. Convenience constant.
	 */
	private static final double IR2 = IR * IR;

	@Override
	protected double getMovementTolerance() {
		return MOVEMENT_TOLERANCE;
	}

	@Override
	protected double getForceTolerance() {
		return FORCE_TOLERANCE;
	}

	@Override
	protected int getDimension() {
		return 2;
	}

	@Override
	protected double getUniverseRadius() {
		return UNIVERSE_RADIUS;
	}

	@Override
	protected void copyCoordinates(Node2D node, double[] dest, int offset) {
		dest[offset] = node.getX();
		dest[offset + 1] = node.getY();
	}

	@Override
	protected void pasteCoordinates(Node2D node, double[] src, int offset) {
		node.set(src[offset], src[offset + 1], node.getR());
	}

	@Override
	public void relax(int nodeidx) {
		relax(nodeidx, 0.25);
	}

	@Override
	public void relax(int nodeidx, double dt) {
		repulsion(nodeidx);
		attraction(nodeidx);
		repulsion.scale(1.0 / geometry.getSize());
		repulsion.add(attraction);
		double force = repulsion.length();
		dt *= adaptStep(nodeidx, repulsion.getX(), repulsion.getY(), 0.0);
		double delta = force > 1.0 ? dt / force : dt;
		repulsion.scale(delta);
		recordMotion(nodeidx, force, repulsion.length());
		nodes[nodeidx].shift(repulsion);
		trackShift(nodeidx, repulsion.getX(), repulsion.getY(), 0.0);
	}

	@Override
	protected void repulsion(int nodeidx) {
		repulsion.set(0.0, 0.0);
		if (useBarnesHut) {
			treeRepulsion(nodeidx);
			return;
		}
		for (int i = 0; i < nNodes; i++) {
			if (i == nodeidx)
				continue;
			pairRepulsion(nodeidx, i, !componentLinear || component[i] != component[nodeidx]);
		}
	}

	/**
	 * Calculate the repulsion of node {@code nodeidx} based on the Barnes-Hut
	 * {@link #tree}. Cells that are sufficiently far away are approximated by
	 * their center of mass, while the nodes in nearby leaf cells interact
	 * individually, see {@link #pairRepulsion(int, int, boolean)}. The net repulsion is
	 * added to {@link #repulsion}.
	 * <p>
	 * The linear part of the force, which turns repulsion into attraction for
	 * distant nodes, only depends on the center of mass of all nodes (without the
	 * own component if {@link #componentLinear}) and is hence exact. Only the part
	 * decaying with {@code 1/distance} is approximated, see {@link #farField(double,
	 * double, double, double)}. The {@link #tree} tracks the current positions of
	 * all nodes, see {@link #relax(int, double)}. Otherwise, the delayed response of
	 * the far field to moving nodes causes the layout to oscillate.
	 * <p>
	 * <strong>Note:</strong> the traversal mirrors the one in
	 * {@link Network3D} but is deliberately not shared. This is the hot path of
	 * layouting and a shared traversal with dimension-specific hooks was measurably
	 * slower.
	 *
	 * @param nodeidx the index of the node
	 */
	private void treeRepulsion(int nodeidx) {
		Node2D node = nodes[nodeidx];
		double x = node.getX();
		double y = node.getY();
		int nCells = tree.getNCells();
		int[] order = tree.getOrder();
		int[] start = tree.getStart();
		int[] end = tree.getEnd();
		int[] skip = tree.getSkip();
		double[] size = tree.getSize();
		double[] drift = tree.getDrift();
		double[] com = tree.getCom();
		boolean[] leaf = tree.getLeaf();
		double[] mom2 = tree.getMom2();
		int rank = tree.getRank()[nodeidx];
		double itheta = 1.0 / BARNES_HUT_THETA;
		// linear part of the force due to all other nodes, exact and up to date
		// because the root cell contains all nodes
		repulsion.set(nNodes * (com[0] - x), nNodes * (com[1] - y));
		if (componentLinear) {
			// remove the linear part due to the own component
			int label = component[nodeidx];
			int nOwn = componentSize[label];
			int cs = 2 * label;
			repulsion.add(nOwn * x - componentSum[cs], nOwn * y - componentSum[cs + 1]);
		}
		repulsion.scale(repulsionScale);
		int c = 0;
		while (c < nCells) {
			// cells containing the node itself are never approximated
			if (rank < start[c] || rank >= end[c]) {
				double dx = x - com[2 * c];
				double dy = y - com[2 * c + 1];
				double dist2 = dx * dx + dy * dy;
				double open = Math.max(size[c] * itheta, Math.sqrt(2.0) * size[c] + treeMargin)
						+ 2.0 * drift[c];
				if (dist2 > open * open) {
					// approximate cell by its center of mass with quadrupole correction
					// second moments about center of mass
					int mass = end[c] - start[c];
					double cx = com[2 * c];
					double cy = com[2 * c + 1];
					int cm = 3 * c;
					double qxx = mom2[cm] - mass * cx * cx;
					double qxy = mom2[cm + 1] - mass * cx * cy;
					double qyy = mom2[cm + 2] - mass * cy * cy;
					double qx = qxx * dx + qxy * dy;
					double qy = qxy * dx + qyy * dy;
					farField(mass, dist2, dx * qx + dy * qy, qxx + qyy);
					repulsion.add(farForce * dx - farQuad * qx, farForce * dy - farQuad * qy);
					c = skip[c];
					continue;
				}
			}
			if (!leaf[c]) {
				c++;
				continue;
			}
			for (int k = start[c]; k < end[c]; k++) {
				int i = order[k];
				if (i != nodeidx)
					pairRepulsion(nodeidx, i, false);
			}
			c = skip[c];
		}
	}

	/**
	 * Calculate the repulsion of node {@code nodeidx} due to node {@code i}, add
	 * it to {@link #repulsion}. Overlapping nodes are additionally subject to the
	 * hard-core penalty, see {@link #HARD_CORE_STIFFNESS}.
	 *
	 * @param nodeidx the index of the node
	 * @param i       the index of the other node
	 * @param linear  {@code true} to include the linear part of the force, which
	 *                {@link #treeRepulsion(int)} accounts for separately
	 */
	private void pairRepulsion(int nodeidx, int i, boolean linear) {
		Node2D node = nodes[nodeidx];
		Node2D nodei = nodes[i];
		double dist = pairDistance(nodei, node, i, nodeidx);
		double overlapDepth = node.getR() + nodei.getR() - dist;
		// ensure positive distance to avoid divisions by zero
		double scaledDist = Math.max(MIN_SCALED_DISTANCE, dist * IR);
		// force becomes attractive if (scaled) distance exceeds 1 to prevent
		// disconnected graphs from flying apart.
		// zero is set at distance 1. assumes equal charges of 1.
		double force = repulsionScale * (1.0 / (scaledDist * scaledDist) - (linear ? 1.0 : 0.0));
		if (overlapDepth > 0.0)
			force += HARD_CORE_STIFFNESS * overlapDepth * IR2 / dist;
		vec.scale(force);
		repulsion.add(vec);
	}

	@Override
	protected void attraction(int nodeidx) {
		attraction.set(0.0, 0.0);
		Node2D node = nodes[nodeidx];
		int nOut = geometry.out[nodeidx].length;
		int[] neighs = geometry.out[nodeidx];
		for (int i = 0; i < nOut; i++) {
			Node2D nodei = nodes[neighs[i]];
			double dist = pairDistance(node, nodei, nodeidx, neighs[i]);
			double gap = dist - node.getR() - nodei.getR();
			vec.scale(gap / dist);
			attraction.add(vec);
		}
		if (geometry.isUndirected()) {
			if (nOut == 0)
				return;
			attraction.scale(1.0 / nOut);
			return;
		}
		// note: in directed networks, undirected links are counted twice
		int nIn = geometry.in[nodeidx].length;
		neighs = geometry.in[nodeidx];
		for (int i = 0; i < nIn; i++) {
			Node2D nodei = nodes[neighs[i]];
			double dist = pairDistance(node, nodei, nodeidx, neighs[i]);
			double gap = dist - node.getR() - nodei.getR();
			vec.scale(gap / dist);
			attraction.add(vec);
		}
		int nTot = nOut + nIn;
		if (nTot == 0)
			return;
		attraction.scale(1.0 / nTot);
	}

	/**
	 * Set {@link #vec} to the directional vector from {@code from} to {@code to}
	 * and return the corresponding center-to-center distance. Coincident nodes are
	 * separated by a deterministic fallback direction to keep layouting stable and
	 * reproducible.
	 * 
	 * @param from    the source node
	 * @param to      the target node
	 * @param fromidx the index of the source node
	 * @param toidx   the index of the target node
	 * @return the center-to-center distance
	 */
	private double pairDistance(Node2D from, Node2D to, int fromidx, int toidx) {
		vec.set(from, to);
		double dist2 = vec.length2();
		if (dist2 >= MIN_DISTANCE * MIN_DISTANCE)
			return Math.sqrt(dist2);
		int low = Math.min(fromidx, toidx);
		int high = Math.max(fromidx, toidx);
		double angle = ((low + 1.0) * 0.7548776662466927 + (high + 1.0) * 0.5698402909980532) * 2.0 * Math.PI;
		vec.set(Math.cos(angle), Math.sin(angle));
		if (fromidx > toidx)
			vec.negate();
		vec.scale(MIN_DISTANCE);
		return MIN_DISTANCE;
	}

	@Override
	public void finishLayout() {
		treeNeedsRebuild = true;
		boolean isDynamic = geometry.isType(GeometryType.DYNAMIC);
		if (isDynamic) {
			// on dynamic networks radius needs to be set as well
			// the radius of the nodes is scaled by their degree
			double unitradius = getUnitRadius();
			double pnorm = 0.0;
			double nnorm = 0.0;
			GeometryFeatures gFeats = geometry.getFeatures();
			double avgTot = gFeats.avgTot;
			if (gFeats.minTot != gFeats.maxTot) {
				pnorm = 2.0 / (gFeats.maxTot - avgTot); // maximal node size is 2+1 times the average
				nnorm = 0.5 / (avgTot - gFeats.minTot); // minimal node size is 0.5 of average
			}
			for (int k = 0; k < nNodes; k++) {
				Node2D node = nodes[k];
				node.setR(scaledNodeRadius(k, avgTot, pnorm, nnorm, unitradius));
			}
		}
		if (componentLinear)
			fitNodeRadii(isDynamic);
		// prepare graph for display:
		// (1) shift center of mass into origin
		// (2) rescale size of graph
		Point2D com = new Point2D();
		double maxRad = -Double.MAX_VALUE;
		for (Node2D node : nodes) {
			maxRad = Math.max(maxRad, node.getR());
			com.shift(node);
		}
		com.scale(-1.0 / nNodes);
		double shift = -maxRad * 0.5;
		com.shift(shift, shift);
		double maxDist2 = -Double.MAX_VALUE;
		for (Node2D node : nodes) {
			node.shift(com);
			maxDist2 = Math.max(maxDist2, node.distance2());
		}
		// scaling the radius works well - maybe we should scale the line thickness too.
		setRadius(Math.sqrt(maxDist2) + maxRad);
		linkNodes();
	}

	@Override
	public void linkNodes() {
		resetLinks();
		if (nLinks <= 0 || fLinks <= 0.0)
			return; // nothing to do
		if (nLinks > MAX_LINK_COUNT) {
			engine.logWarning("Too many links to draw - skipping!");
			return;
		}
		boolean isDirected = !geometry.isUndirected();
		int[] edgeSources = new int[nLinks];
		int[] edgeTargets = new int[nLinks];
		if (!isDirected) {
			int edgeCount = collectEdges(edgeSources, edgeTargets);
			int toDraw = fLinks >= 1.0 ? edgeCount : (int) (fLinks * edgeCount);
			int[] sampled = toDraw < edgeCount ? sampleIndices(edgeCount, toDraw) : null;
			for (int i = 0; i < toDraw; i++) {
				int edgeidx = sampled == null ? i : sampled[i];
				int a = edgeSources[edgeidx];
				int b = edgeTargets[edgeidx];
				addEdge(a, b);
			}
			return;
		}
		boolean[] edgeIsUndirected = new boolean[nLinks];
		int edgeCount = collectLinks(edgeSources, edgeTargets, edgeIsUndirected);
		int toDraw = fLinks >= 1.0 ? edgeCount : (int) (fLinks * edgeCount);
		int[] sampled = toDraw < edgeCount ? sampleIndices(edgeCount, toDraw) : null;
		Vector2D link = new Vector2D();
		Vector2D tip = new Vector2D();
		double arrowsize = nodeScale * getUnitRadius();
		for (int i = 0; i < toDraw; i++) {
			int edgeidx = sampled == null ? i : sampled[i];
			int a = edgeSources[edgeidx];
			int b = edgeTargets[edgeidx];
			if (edgeIsUndirected[edgeidx])
				addEdge(a, b);
			else
				addArc(a, b, link, tip, arrowsize);
		}
	}

	/**
	 * Add an undirected edge to the link path.
	 * 
	 * @param source the source node index
	 * @param target the target node index
	 */
	private void addEdge(int source, int target) {
		Node2D sourceNode = nodes[source];
		Node2D targetNode = nodes[target];
		links.moveTo(sourceNode);
		links.lineTo(targetNode);
	}

	/**
	 * Add a directed arc, including its arrowhead, to the link path.
	 * 
	 * @param source    the source node index
	 * @param target    the target node index
	 * @param link      helper vector aligned with the arc
	 * @param tip       helper vector storing the arrow tip position
	 * @param arrowsize the normalized arrow size
	 */
	private void addArc(int source, int target, Vector2D link, Vector2D tip, double arrowsize) {
		Node2D sourceNode = nodes[source];
		Node2D targetNode = nodes[target];
		links.moveTo(sourceNode);
		links.lineTo(targetNode);
		link.set(targetNode, sourceNode);
		// Place the arrow tip on the surface of the target disk.
		link.normalize(targetNode.getR());
		tip.add(targetNode, link);
		// note: arrows that scale with size of tail node are a bit confusing
		link.normalize(arrowsize);
		links.moveTo(tip.getX() + link.getX() - 0.3 * link.getY(), tip.getY() + link.getY() + 0.3 * link.getX());
		links.lineTo(tip);
		links.lineTo(tip.getX() + link.getX() + 0.3 * link.getY(), tip.getY() + link.getY() - 0.3 * link.getX());
	}

	@Override
	public Node2D[] toArray() {
		return nodes;
	}

	@Override
	public Node2D get(int index) {
		return nodes[index];
	}

	@Override
	public boolean equals(Object obj) {
		if (!super.equals(obj))
			return false;
		if (getClass() != obj.getClass())
			return false;
		Network2D other = (Network2D) obj;
		// Compare links
		return links.equals(other.links);
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = super.hashCode();
		result = prime * result + links.hashCode();
		return result;
	}
}
