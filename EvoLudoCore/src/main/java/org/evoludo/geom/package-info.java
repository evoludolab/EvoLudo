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

/**
 * Lightweight geometry in two and three dimensions for laying out and drawing
 * networks, trajectories, phase planes and simplices.
 * <p>
 * The package provides points, vectors, lines, rectangles, paths and affine
 * transforms that compile with GWT and hence run in the browser as well as in
 * the JRE. Classes with an AWT counterpart are adapted from
 * {@code java.awt.geom}, which GWT does not support, and keep its semantics.
 * Unlike AWT, they implement only what EvoLudo needs: there is no
 * {@code Shape} hierarchy, and methods are added as they are required.
 * <p>
 * Note that names do not always match AWT: {@link Segment2D}, not
 * {@link Line2D}, replaces {@code java.awt.geom.Line2D.Double}, whereas
 * {@code Line2D} represents straight lines of infinite length.
 *
 * @see org.evoludo.simulator.Network2D
 * @see org.evoludo.simulator.Network3D
 */
package org.evoludo.geom;
