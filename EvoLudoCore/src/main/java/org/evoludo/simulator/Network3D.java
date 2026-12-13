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

import java.util.ArrayList;
import java.util.Arrays;

import org.evoludo.geom.Node3D;
import org.evoludo.geom.Vector3D;
import org.evoludo.simulator.geometries.AbstractGeometry;
import org.evoludo.simulator.geometries.GeometryFeatures;
import org.evoludo.simulator.geometries.GeometryType;

/**
 * Graphical representation of generic population geometries in 3D. A network
 * corresponds to a (possibly ephemeral) collection and configuration of nodes.
 *
 * @author Christoph Hauert
 */
public abstract class Network3D extends Network<Node3D> {

	/**
	 * Fraction of the nominal nearest-neighbour spacing used as radial shell
	 * thickness. Values below one create more shells than a strict packing
	 * estimate, which makes the seed look more organic while still filling the
	 * volume.
	 */
	private static final double SHELL_THICKNESS_SCALE = 0.75;

	/**
	 * Create a new network in 3D for the given engine and geometry.
	 * 
	 * @param engine   the pacemaker for running the model
	 * @param geometry the structure of the population
	 */
	protected Network3D(EvoLudo engine, AbstractGeometry geometry) {
		// network is shared between different graphs - cannot set listener here!
		super(engine, geometry);
	}

	@Override
	public void initNodes(double pnorm, double nnorm, double unitradius) {
		if (nodes == null || nodes.length != nNodes) {
			nodes = new Node3D[nNodes];
			for (int k = 0; k < nNodes; k++)
				nodes[k] = new Node3D();
		}

		GeometryFeatures gFeats = geometry.getFeatures();
		double avgTot = gFeats.avgTot;
		unitradius *= 30.0;
		// Initialize the 3D seed as concentric phyllotactic shells. Each shell uses a
		// spherical Fibonacci pattern, while the shell populations are matched to the
		// shell volumes to fill the ball approximately uniformly.
		ArrayList<double[]> seedPositions = createFibonacciShells(nNodes);
		for (int k = 0; k < nNodes; k++) {
			double[] seed = seedPositions.get(k);
			nodes[k].set(seed[0], seed[1], seed[2], scaledNodeRadius(k, avgTot, pnorm, nnorm, unitradius));
		}
	}

	/**
	 * Create a deterministic ball composed of concentric phyllotactic shells.
	 * Node zero is kept at the origin, while the remaining nodes are distributed
	 * over spherical shells with populations proportional to shell volume.
	 * 
	 * @param nNodes the number of nodes to distribute
	 * @return the shell positions sorted from the center to the boundary
	 */
	private static ArrayList<double[]> createFibonacciShells(int nNodes) {
		ArrayList<double[]> shells = new ArrayList<>(nNodes);
		if (nNodes <= 0)
			return shells;
		shells.add(new double[] { 0.0, 0.0, 0.0 });
		if (nNodes == 1)
			return shells;
		final double maxR = 0.85 * UNIVERSE_RADIUS;
		final double targetSpacing = maxR
				* Math.cbrt(4.0 * Math.PI * Math.sqrt(2.0) / (3.0 * nNodes));
		double shellWidth = Math.max(maxR / (nNodes - 1),
				targetSpacing * SHELL_THICKNESS_SCALE);
		int nShells = Math.max(1, (int) Math.ceil(maxR / shellWidth));
		shellWidth = maxR / nShells;
		int[] nPoints = nodesPerShell(maxR, nShells, nNodes - 1);
		for (int s = 0; s < nShells; s++) {
			int pShell = nPoints[s];
			if (pShell <= 0)
				continue;
			double iR = s * shellWidth;
			double oR = Math.min(maxR, iR + shellWidth);
			double sR = volumeMeanRadius(iR, oR);
			double sPhase = s * GOLDEN_ANGLE;
			for (int p = 0; p < pShell; p++) {
				double z = 1.0 - 2.0 * (p + 0.5) / pShell;
				double planar = Math.sqrt(Math.max(0.0, 1.0 - z * z));
				double angle = sPhase + p * GOLDEN_ANGLE;
				shells.add(new double[] { sR * planar * Math.cos(angle), sR * planar * Math.sin(angle),
						sR * z });
			}
		}
		return shells;
	}

	/**
	 * Apportion the non-central nodes across concentric shells in proportion to
	 * shell volume using the largest-remainder method.
	 * 
	 * @param maxR    the radius of the seed ball
	 * @param nShells the number of shells
	 * @param sNodes  the number of nodes on shells
	 * @return the number of nodes placed on each shell
	 */
	private static int[] nodesPerShell(double maxR, int nShells, int sNodes) {
		double shellWidth = maxR / Math.max(1, nShells);
		int[] nPoints = new int[nShells];
		if (sNodes <= 0)
			return nPoints;
		double[] remainders = new double[nShells];
		double[] wShells = new double[nShells];
		double totWeight = 0.0;
		for (int s = 0; s < nShells; s++) {
			double iR = s * shellWidth;
			double oR = Math.min(maxR, iR + shellWidth);
			double weight = oR * oR * oR - iR * iR * iR;
			wShells[s] = weight;
			totWeight += weight;
		}
		int assigned = 0;
		for (int s = 0; s < nShells; s++) {
			double ideal = sNodes * wShells[s] / totWeight;
			nPoints[s] = (int) Math.floor(ideal);
			remainders[s] = ideal - nPoints[s];
			assigned += nPoints[s];
		}
		for (int extra = assigned; extra < sNodes; extra++) {
			int pick = 0;
			for (int shell = 1; shell < nShells; shell++) {
				if (remainders[shell] > remainders[pick])
					pick = shell;
			}
			nPoints[pick]++;
			remainders[pick] = -1.0;
		}
		return nPoints;
	}

	/**
	 * Compute the radius that best represents the shell volume between two
	 * boundaries. This uses the radius averaged with respect to volume density.
	 * 
	 * @param iR the inner shell boundary
	 * @param oR the outer shell boundary
	 * @return the representative shell radius
	 */
	private static double volumeMeanRadius(double iR, double oR) {
		double i3 = iR * iR * iR;
		double o3 = oR * oR * oR;
		double volMoment = o3 * oR - i3 * iR;
		return volMoment <= 0.0 ? iR : 0.75 * volMoment / (o3 - i3);
	}

	/**
	 * Helper variable to store the net attraction force acting on the node
	 * that is currently relaxed.
	 */
	private final Vector3D attraction = new Vector3D();

	/**
	 * Helper variable to store the net repulsion force acting on the node
	 * that is currently relaxed.
	 */
	private final Vector3D repulsion = new Vector3D();

	/**
	 * Temporary storage for the directional vector connecting two nodes.
	 */
	private final Vector3D vec = new Vector3D();

	/**
	 * Opening angle used for the 3D Barnes-Hut approximation.
	 */
	private static final double BARNES_HUT_THETA = 0.2;

	/**
	 * Minimum size at which the more conservative 3D tree is worthwhile.
	 */
	private static final int BARNES_HUT_3D_MIN_NODES = 2048;

	/**
	 * Normalized residual force below which 3D steps are gradually reduced.
	 */
	private static final double COOLING_FORCE = 0.002;

	/**
	 * Smallest global step multiplier used while cooling a 3D layout.
	 */
	private static final double MIN_COOLING_SCALE = 0.1;

	/**
	 * Normalized RMS movement allowed for convergence in 3D.
	 */
	private static final double MOVEMENT_TOLERANCE = 0.0005;

	/**
	 * Normalized RMS residual force allowed for convergence in 3D, paired with
	 * {@link #MOVEMENT_TOLERANCE} to guard against cooling-induced stops.
	 */
	private static final double FORCE_TOLERANCE = 0.002;

	/**
	 * The baseline size of the 3D universe.
	 */
	public static final double UNIVERSE_RADIUS = 150.0;

	/**
	 * The inverse size of the baseline 3D universe. Convenience constant.
	 */
	private static final double IR = 1.0 / UNIVERSE_RADIUS;

	/**
	 * The inverse squared size of the baseline 3D universe,
	 * {@code 1/R<sup>2</sup>}. Convenience constant.
	 */
	private static final double IR2 = IR * IR;

	/**
	 * Smallest admissible squared center-to-center distance during layout
	 * calculations.
	 */
	private static final double MIN_DISTANCE2 = MIN_DISTANCE * MIN_DISTANCE;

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
		return 3;
	}

	@Override
	protected double getUniverseRadius() {
		return UNIVERSE_RADIUS;
	}

	@Override
	protected void copyCoordinates(Node3D node, double[] dest, int offset) {
		dest[offset] = node.getX();
		dest[offset + 1] = node.getY();
		dest[offset + 2] = node.getZ();
	}

	@Override
	protected void pasteCoordinates(Node3D node, double[] src, int offset) {
		node.set(src[offset], src[offset + 1], src[offset + 2], node.getR());
	}

	@Override
	public void relax(int nodeidx) {
		relax(nodeidx, 4.0);
	}

	@Override
	public void relax(int nodeidx, double dt) {
		repulsion(nodeidx);
		attraction(nodeidx);
		repulsion.scale(1.0 / geometry.getSize());
		repulsion.add(attraction);
		double force = repulsion.length();
		dt *= adaptStep(nodeidx, repulsion.getX(), repulsion.getY(), repulsion.getZ());
		dt *= Math.min(1.0, Math.max(MIN_COOLING_SCALE, rmsForce / COOLING_FORCE));
		double delta = force > 1.0 ? dt / force : dt;
		repulsion.scale(delta);
		recordMotion(nodeidx, force, repulsion.length());
		nodes[nodeidx].shift(repulsion);
		trackShift(nodeidx, repulsion.getX(), repulsion.getY(), repulsion.getZ());
	}

	@Override
	protected int getBarnesHutThreshold() {
		return BARNES_HUT_3D_MIN_NODES;
	}

	@Override
	protected void repulsion(int nodeidx) {
		repulsion.set(0.0, 0.0, 0.0);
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
	 * {@link Network2D} but is deliberately not shared. This is the hot path of
	 * layouting and a shared traversal with dimension-specific hooks was measurably
	 * slower.
	 *
	 * @param nodeidx the index of the node
	 */
	private void treeRepulsion(int nodeidx) {
		Node3D node = nodes[nodeidx];
		double x = node.getX();
		double y = node.getY();
		double z = node.getZ();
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
		repulsion.set(nNodes * (com[0] - x), nNodes * (com[1] - y), nNodes * (com[2] - z));
		if (componentLinear) {
			// remove the linear part due to the own component
			int label = component[nodeidx];
			int nOwn = componentSize[label];
			int cs = 3 * label;
			repulsion.add(nOwn * x - componentSum[cs], nOwn * y - componentSum[cs + 1],
					nOwn * z - componentSum[cs + 2]);
		}
		repulsion.scale(repulsionScale);
		int c = 0;
		while (c < nCells) {
			// cells containing the node itself are never approximated
			if (rank < start[c] || rank >= end[c]) {
				double dx = x - com[3 * c];
				double dy = y - com[3 * c + 1];
				double dz = z - com[3 * c + 2];
				double dist2 = dx * dx + dy * dy + dz * dz;
				double open = Math.max(size[c] * itheta, Math.sqrt(3.0) * size[c] + treeMargin)
						+ 2.0 * drift[c];
				if (dist2 > open * open) {
					// approximate cell by its center of mass with quadrupole correction
					// second moments about center of mass
					int mass = end[c] - start[c];
					double cx = com[3 * c];
					double cy = com[3 * c + 1];
					double cz = com[3 * c + 2];
					int cm = 6 * c;
					double qxx = mom2[cm] - mass * cx * cx;
					double qxy = mom2[cm + 1] - mass * cx * cy;
					double qxz = mom2[cm + 2] - mass * cx * cz;
					double qyy = mom2[cm + 3] - mass * cy * cy;
					double qyz = mom2[cm + 4] - mass * cy * cz;
					double qzz = mom2[cm + 5] - mass * cz * cz;
					double qx = qxx * dx + qxy * dy + qxz * dz;
					double qy = qxy * dx + qyy * dy + qyz * dz;
					double qz = qxz * dx + qyz * dy + qzz * dz;
					farField(mass, dist2, dx * qx + dy * qy + dz * qz, qxx + qyy + qzz);
					repulsion.add(farForce * dx - farQuad * qx, farForce * dy - farQuad * qy,
							farForce * dz - farQuad * qz);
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
		Node3D node = nodes[nodeidx];
		Node3D nodei = nodes[i];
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
		attraction.set(0.0, 0.0, 0.0);
		Node3D node = nodes[nodeidx];
		int nOut = geometry.out[nodeidx].length;
		int[] neighs = geometry.out[nodeidx];
		for (int i = 0; i < nOut; i++) {
			Node3D nodei = nodes[neighs[i]];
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
			Node3D nodei = nodes[neighs[i]];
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
	private double pairDistance(Node3D from, Node3D to, int fromidx, int toidx) {
		vec.set(from, to);
		double dist2 = vec.length2();
		if (dist2 >= MIN_DISTANCE2)
			return Math.sqrt(dist2);
		int low = Math.min(fromidx, toidx);
		int high = Math.max(fromidx, toidx);
		double dx = fractional((low + 1.0) * 0.7548776662466927 + (high + 1.0) * 0.5698402909980532) - 0.5;
		double dy = fractional((low + 1.0) * 0.4389396481197804 + (high + 1.0) * 0.9132452716531554) - 0.5;
		double dz = fractional((low + 1.0) * 0.2873179542797946 + (high + 1.0) * 0.6710436067037892) - 0.5;
		double fallbackNorm2 = dx * dx + dy * dy + dz * dz;
		if (fallbackNorm2 < MIN_DISTANCE2) {
			dx = 1.0;
			dy = 0.0;
			dz = 0.0;
			fallbackNorm2 = 1.0;
		}
		double scale = MIN_DISTANCE / Math.sqrt(fallbackNorm2);
		if (fromidx > toidx)
			scale = -scale;
		vec.set(dx * scale, dy * scale, dz * scale);
		return MIN_DISTANCE;
	}

	/**
	 * Return the fractional part of {@code value}.
	 * 
	 * @param value the value to reduce to its fractional part
	 * @return the fractional part in the interval {@code [0,1)}
	 */
	private static double fractional(double value) {
		return value - Math.floor(value);
	}

	/**
	 * Prepare graph for display:
	 * <ol>
	 * <li>shift center of mass into origin
	 * <li>zoom to fit graph into the universe, unless its size is confined
	 * <li>determine the radius of the graph
	 * <li>find number of links
	 * </ol>
	 */
	@Override
	public void finishLayout() {
		treeNeedsRebuild = true;
		Vector3D com = new Vector3D();
		for (Node3D node : nodes)
			com.shift(node);
		com.scale(-1.0 / nNodes);
		boolean isDynamic = geometry.isType(GeometryType.DYNAMIC);
		if (isDynamic) {
			// need to set radius as well in dynamic networks
			GeometryFeatures gFeats = geometry.getFeatures();
			int minTot = gFeats.minTot;
			int krange = gFeats.maxTot - minTot;
			double invRange = krange > 0 ? 1.0 / krange : 1.0;
			double unitradius = Math.max(1.0, Math.sqrt(0.6 / nNodes) * UNIVERSE_RADIUS) * 1.2;
			for (int k = 0; k < nNodes; k++) {
				Node3D node = nodes[k];
				node.shift(com);
				int kin = geometry.in[k].length;
				int kout = geometry.out[k].length;
				node.setR(unitradius * (0.5 + 2.5 * (kout + kin - minTot) * invRange));
			}
		} else {
			for (Node3D node : nodes)
				node.shift(com);
		}
		if (componentLinear) {
			fitNodeRadii(isDynamic);
			fitUniverse();
		}
		double maxDist2 = 0.0;
		double maxRad = 0.0;
		for (Node3D node : nodes) {
			maxDist2 = Math.max(maxDist2, node.distance2());
			maxRad = Math.max(maxRad, node.getR());
		}
		setRadius(Math.sqrt(maxDist2) + maxRad);
		linkNodes();
	}

	/**
	 * Quantile of the distances of nodes from the center that is fitted into the
	 * universe. A few outliers must not shrink the bulk of the layout.
	 */
	private static final double FIT_QUANTILE = 0.98;

	/**
	 * Zoom the layout, centered at the origin, such that all but the outermost
	 * nodes fill the universe, see {@link #FIT_QUANTILE}. The size of layouts is
	 * arbitrary for {@link LayoutScheme#STRUCTURE}. The zoom does not affect the
	 * forces if the layout is still running.
	 *
	 * @see #zoomLayout(double)
	 */
	private void fitUniverse() {
		double[] dist2 = new double[nNodes];
		for (int i = 0; i < nNodes; i++)
			dist2[i] = nodes[i].distance2();
		Arrays.sort(dist2);
		double extent2 = dist2[(int) (FIT_QUANTILE * (nNodes - 1))];
		if (extent2 <= 0.0)
			return;
		zoomLayout(0.9 * UNIVERSE_RADIUS / Math.sqrt(extent2));
	}

	@Override
	public Node3D[] toArray() {
		return nodes;
	}

	@Override
	public Node3D get(int index) {
		return nodes[index];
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
