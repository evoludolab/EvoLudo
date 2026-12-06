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
		accuracy = 1e-4;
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
			double layoutRadius = R - unitradius;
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
		final double maxSeedRadius = 0.95;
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
	 * Helper variable to store intermediate results when considering the potential
	 * energy resulting from the attraction between neighbouring nodes.
	 */
	private final Vector2D attraction = new Vector2D();

	/**
	 * Helper variable to store intermediate results when considering the potential
	 * energy resulting from the repulsion between nodes.
	 */
	private final Vector2D repulsion = new Vector2D();

	/**
	 * Temporary storage for the directional vector connecting two nodes.
	 */
	private final Vector2D vec = new Vector2D();

	/**
	 * The baseline size of the 2D universe.
	 */
	public static final double R = 10.0;

	/**
	 * The inverse size of the baseline 2D universe. Convenience constant.
	 */
	protected static final double IR = 1.0 / R;

	/**
	 * The inverse squared size of the baseline 2D universe,
	 * {@code 1/R<sup>2</sup>}. Convenience constant.
	 */
	protected static final double IR2 = IR * IR;

	/**
	 * Scale factor applied to the nominal 2D accuracy. The contact-based spring
	 * energy is smaller than the former center-distance energy, so 2D layouts use
	 * a tighter effective threshold to avoid terminating too early.
	 */
	private static final double CONVERGENCE_ACCURACY_SCALE = 0.1;

	@Override
	public double relax(int nodeidx) {
		return relax(nodeidx, 0.25);
	}

	@Override
	public double relax(int nodeidx, double dt) {
		double energy = repulsion(nodeidx);
		energy += attraction(nodeidx);
		// save current position and energies
		// lastPos.set(pos);
		repulsion.scale(1.0 / geometry.getSize());
		repulsion.add(attraction);
		// double delta = Math.min(repulsion.length(), R*0.01);
		double delta = Math.min(dt / repulsion.length(), dt);
		// double delta = Math.min(R*0.05/repulsion.length(), R*0.05);
		repulsion.scale(delta);
		// check if energy is reduced by shift
		nodes[nodeidx].shift(repulsion);
		// double eTrial = potential();
		// if( eTrial<eNow || rng.random01()<Math.exp((eNow-eTrial)*dt) )
		// return eTrial;
		// // reject
		// pos.set(lastPos);
		return energy;
	}

	@Override
	protected double getConvergenceAccuracy() {
		return accuracy * CONVERGENCE_ACCURACY_SCALE;
	}

	@Override
	protected double repulsion(int nodeidx) {
		repulsion.set(0.0, 0.0);
		double npot = 0.0;
		Node2D node = nodes[nodeidx];
		for (int i = 0; i < nNodes; i++) {
			if (i == nodeidx)
				continue;
			Node2D nodei = nodes[i];
			double dist = pairDistance(nodei, node, i, nodeidx);
			double overlapDepth = node.getR() + nodei.getR() - dist;
			// ensure positive distance to avoid divisions by zero
			double scaledDist = Math.max(MIN_SCALED_DISTANCE, dist * IR);
			// force becomes attractive if (scaled) distance exceeds 1 to prevent
			// disconnected graphs from flying apart.
			// zero is set at distance 1. assumes equal charges of 1.
			// XXX what is -dist term? potential should depend on charge, i.e. on size of
			// node
			npot -= 2.0 - 1.0 / scaledDist - scaledDist;
			double force = 1.0 / (scaledDist * scaledDist) - 1.0;
			if (overlapDepth > 0.0) {
				double normalizedOverlap = overlapDepth * IR;
				npot += 0.5 * HARD_CORE_STIFFNESS * normalizedOverlap * normalizedOverlap;
				force += HARD_CORE_STIFFNESS * overlapDepth * IR2 / dist;
			}
			// ok potential -= 2.0-1.0/dist;
			// potential -= 2.0-node.radius*radius*R*R/dist;
			// alt potential -= 2.0-1.0/(dist*node.radius*radius);
			vec.scale(force);
			// double charge = radius*node.radius;
			// vec.scale(charge/(dist*dist)-charge);
			// large nodes have larger charge - does not work properly
			// vec.scale(radius/dist2-0.25);
			// small ones have larger charge
			// vec.scale(1.0/((radius+node.radius)*dist2)-0.25);
			repulsion.add(vec);
		}
		return npot;
	}

	@Override
	protected double attraction(int nodeidx) {
		attraction.set(0.0, 0.0);
		double npot = 0.0;
		Node2D node = nodes[nodeidx];
		int nOut = geometry.out[nodeidx].length;
		int[] neighs = geometry.out[nodeidx];
		for (int i = 0; i < nOut; i++) {
			Node2D nodei = nodes[neighs[i]];
			double dist = pairDistance(node, nodei, nodeidx, neighs[i]);
			double gap = dist - node.getR() - nodei.getR();
			npot += gap * gap * IR2;
			vec.scale(gap / dist);
			attraction.add(vec);
		}
		if (geometry.isUndirected()) {
			if (nOut == 0)
				return 0.0;
			attraction.scale(1.0 / nOut);
			return npot;
		}
		// note: in directed networks, undirected links are counted twice
		int nIn = geometry.in[nodeidx].length;
		neighs = geometry.in[nodeidx];
		for (int i = 0; i < nIn; i++) {
			Node2D nodei = nodes[neighs[i]];
			double dist = pairDistance(node, nodei, nodeidx, neighs[i]);
			double gap = dist - node.getR() - nodei.getR();
			npot += gap * gap * IR2;
			vec.scale(gap / dist);
			attraction.add(vec);
		}
		int nTot = nOut + nIn;
		if (nTot == 0)
			return 0.0;
		attraction.scale(1.0 / nTot);
		return npot;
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
		if (geometry.isType(GeometryType.DYNAMIC)) {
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
		double arrowsize = getUnitRadius();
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
