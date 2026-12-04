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

import java.util.Objects;

/**
 * The settings of a geometry: its specification, e.g. through
 * {@code --geometry}, and the probabilities for rewiring and adding links,
 * e.g. through {@code --rewire} and {@code --addwire}. Settings are requested,
 * e.g. through command line options, but may be adjusted for the feasibility
 * of the geometry, see {@link AbstractGeometry#check()}. Geometries keep the
 * requested settings apart from the settings in effect, such that adjustments
 * are reverted as soon as they are no longer needed, e.g. after the size of
 * the geometry changed.
 * <p>
 * Settings are immutable. Hence, geometries and their copies can share them
 * and changes are always made by replacing the settings as a whole.
 *
 * @see AbstractGeometry#setRewire(double, boolean)
 * @see AbstractGeometry#setAddwire(double)
 */
public final class GeometrySettings {

	/**
	 * The settings without specification, rewiring or adding links.
	 */
	public static final GeometrySettings NONE = new GeometrySettings("", 0.0, false, 0.0);

	/**
	 * The specification of the geometry without its key, e.g. the connectivity,
	 * in canonical form, see {@link #canonical(String)}. Never {@code null} but
	 * empty if the geometry has no specification.
	 *
	 * @see AbstractGeometry#parse(String)
	 */
	public final String specs;

	/**
	 * The probability for rewiring links.
	 *
	 * @see AbstractGeometry#rewire()
	 */
	public final double rewire;

	/**
	 * {@code true} if rewiring preserves the degrees of all nodes. Otherwise links
	 * are rewired following Watts and Strogatz (1998), which changes degrees.
	 *
	 * @see AbstractGeometry#rewire()
	 */
	public final boolean fixed;

	/**
	 * The probability for adding links.
	 *
	 * @see AbstractGeometry#rewire()
	 */
	public final double addwire;

	/**
	 * Create new settings. Probabilities are restricted to {@code [0, 1]}.
	 *
	 * @param specs   the specification of the geometry in canonical form, never
	 *                {@code null}
	 * @param rewire  the probability for rewiring links
	 * @param fixed   {@code true} if rewiring preserves the degrees of all nodes
	 * @param addwire the probability for adding links
	 */
	private GeometrySettings(String specs, double rewire, boolean fixed, double addwire) {
		this.specs = specs;
		this.rewire = clamp(rewire);
		this.fixed = fixed;
		this.addwire = clamp(addwire);
	}

	/**
	 * Utility method to restrict the probability {@code p} to {@code [0, 1]}.
	 *
	 * @param p the probability
	 * @return the probability restricted to {@code [0, 1]}
	 */
	private static double clamp(double p) {
		return Math.max(Math.min(p, 1.0), 0.0);
	}

	/**
	 * Get a copy of these settings with the probability for rewiring links
	 * {@code rewire}, which preserves the degrees of all nodes if {@code fixed}.
	 *
	 * @param rewire the probability for rewiring links
	 * @param fixed  {@code true} if rewiring preserves the degrees of all nodes
	 * @return the new settings
	 */
	public GeometrySettings withRewire(double rewire, boolean fixed) {
		return new GeometrySettings(specs, rewire, fixed, addwire);
	}

	/**
	 * Get a copy of these settings with the probability for adding links
	 * {@code addwire}.
	 *
	 * @param addwire the probability for adding links
	 * @return the new settings
	 */
	public GeometrySettings withAddwire(double addwire) {
		return new GeometrySettings(specs, rewire, fixed, addwire);
	}

	/**
	 * Get a copy of these settings with the specification {@code specs} in its
	 * canonical form, see {@link #canonical(String)}.
	 *
	 * @param specs the specification of the geometry, or {@code null} for none
	 * @return the new settings
	 */
	public GeometrySettings withSpecs(String specs) {
		return new GeometrySettings(canonical(specs), rewire, fixed, addwire);
	}

	/**
	 * Get the canonical form of the geometry descriptor {@code spec}, i.e. without
	 * any whitespace. For example, {@code "N 4 f"} becomes {@code "N4f"}.
	 *
	 * @param spec the geometry descriptor, with or without its key
	 * @return the canonical descriptor, empty if {@code spec} is {@code null}
	 */
	public static String canonical(String spec) {
		return spec == null ? "" : spec.replaceAll("\\s+", "");
	}

	@Override
	public int hashCode() {
		int result = Objects.hashCode(specs);
		result = 31 * result + Double.hashCode(rewire);
		result = 31 * result + Boolean.hashCode(fixed);
		return 31 * result + Double.hashCode(addwire);
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (!(obj instanceof GeometrySettings))
			return false;
		GeometrySettings other = (GeometrySettings) obj;
		return Objects.equals(specs, other.specs)
				&& Double.doubleToLongBits(rewire) == Double.doubleToLongBits(other.rewire) && fixed == other.fixed
				&& Double.doubleToLongBits(addwire) == Double.doubleToLongBits(other.addwire);
	}
}
