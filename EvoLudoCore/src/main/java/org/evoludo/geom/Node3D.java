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

package org.evoludo.geom;

/**
 * Class representing a (network) node in 3D space with position and radius.
 * 
 * @author Christoph Hauert
 */
public class Node3D extends Point3D implements Node<Point3D> {

	/**
	 * The radius {@code r} of 3D node.
	 */
	double r;

	/**
	 * Create a new 3D node at {@code (0,0,0)} with radius {@code r=0}.
	 */
	public Node3D() {
		this(0.0, 0.0, 0.0, 0.0);
	}

	/**
	 * Create a copy of 3D node {@code n}.
	 * 
	 * @param n the node to copy
	 */
	public Node3D(Node3D n) {
		this(n.x, n.y, n.z, n.r);
	}

	/**
	 * Create a new 3D node at {@code (x,y,z)} with radius {@code r}.
	 * 
	 * @param x the {@code x}-coordinate
	 * @param y the {@code y}-coordinate
	 * @param z the {@code z}-coordinate
	 * @param r the radius
	 */
	public Node3D(double x, double y, double z, double r) {
		super(x, y, z);
		this.r = r;
	}

	/**
	 * Set the {@code x}-, {@code y}- and {@code z}-coordinates and the radius
	 * {@code r} of the 3D node.
	 * 
	 * @param x the {@code x}-coordinate
	 * @param y the {@code y}-coordinate
	 * @param z the {@code z}-coordinate
	 * @param r the radius
	 * @return this node
	 */
	public Node3D set(double x, double y, double z, double r) {
		set(x, y, z);
		this.r = r;
		return this;
	}

	/**
	 * Set the coordinates and radius to those of node {@code n}.
	 * 
	 * @param n the node to copy
	 * @return this node
	 */
	public Node3D set(Node3D n) {
		return set(n.x, n.y, n.z, n.r);
	}

	/**
	 * Get the radius {@code r} of this 3D node.
	 * 
	 * @return the radius
	 */
	@Override
	public double getR() {
		return r;
	}

	/**
	 * Set the radius {@code r} of the 3D node.
	 * 
	 * @param r the new radius
	 * @return this node
	 */
	@Override
	public Node3D setR(double r) {
		this.r = r;
		return this;
	}

	@Override
	public Node3D scaleR(double scale) {
		r *= scale;
		return this;
	}

	/**
	 * Check it point {@code hit} lies inside of node.
	 * 
	 * @param hit the point to check
	 * @return {@code true} if inside
	 */
	public boolean isHit(Point3D hit) {
		double dx = hit.x - x;
		if (dx > r)
			return false;
		double dy = hit.y - y;
		if (dy > r)
			return false;
		double dz = hit.z - z;
		if (dz > r)
			return false;
		return (dx * dx + dy * dy + dz * dz < r * r);
	}

	/**
	 * Calculate a measure of the gap between the surfaces of this 3D node
	 * {@code n} and node {@code m} that avoids square roots:
	 * {@code d<sup>2</sup> - (r<sub>n</sub> + r<sub>m</sub>)<sup>2</sup>}, where
	 * {@code d} denotes the distance between their centers. The returned value
	 * has the same sign as {@link #gap(Node3D)}, i.e. is negative if the nodes
	 * overlap, zero if they touch, and increases with the gap. However, it is
	 * <em>not</em> the square of the gap.
	 * <p>
	 * <strong>Note:</strong> the distance between the centers of the nodes is
	 * available through {@link #distance(Point3D)} and
	 * {@link #distance2(Point3D)}.
	 * 
	 * @param m the node to calculate the gap to
	 * @return the difference of the squared center distance and the squared sum
	 *         of radii
	 * 
	 * @see #gap(Node3D)
	 */
	public double gap2(Node3D m) {
		double dx = x - m.x;
		double dy = y - m.y;
		double dz = z - m.z;
		double rsum = r + m.r;
		return dx * dx + dy * dy + dz * dz - rsum * rsum;
	}

	/**
	 * Calculate the gap between the surfaces of this 3D node {@code n} and node
	 * {@code m}, i.e. the distance between their centers less the sum of their
	 * radii. The returned value is negative if the nodes overlap.
	 * 
	 * @param m the node to calculate the gap to
	 * @return the gap to node {@code m}
	 * 
	 * @see #gap2(Node3D)
	 */
	public double gap(Node3D m) {
		double dx = x - m.x;
		double dy = y - m.y;
		double dz = z - m.z;
		return Math.sqrt(dx * dx + dy * dy + dz * dz) - (r + m.r);
	}

	@Override
	public String toString() {
		return "(" + x + ", " + y + ", " + z + "; " + r + ")";
	}
}
