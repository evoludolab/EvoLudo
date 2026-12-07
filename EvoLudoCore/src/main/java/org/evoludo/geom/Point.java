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
 * Interface representing a point in 2D or 3D space determined by Cartesian
 * coordinates.
 * 
 * <h2>Work in progress...</h2>
 * Rudimentary implementation, taylored to the current needs. Could be made more
 * useful/powerful.
 * 
 * @param <P> the type of points, of the same dimension, that this point can be
 *            compared with
 * 
 * @author Christoph Hauert
 */
public interface Point<P extends Point<P>> {

	/**
	 * Randomly shake the position of this point by an amount scaled by
	 * {@code quake}.
	 * 
	 * @param quake the amount to shake the point
	 * @return this point to enable chains of manipulations
	 */
	public P shake(double quake);

	/**
	 * Calculate the distance between this point and point {@code q}.
	 * 
	 * @param q the point to calculate the distance to
	 * @return the distance between the two points
	 */
	public double distance(P q);

	/**
	 * Calculate the squared distance between this point and point {@code q}.
	 * Avoids the square root of {@link #distance(Point)}.
	 * 
	 * @param q the point to calculate the distance to
	 * @return the squared distance between the two points
	 */
	public double distance2(P q);
}
