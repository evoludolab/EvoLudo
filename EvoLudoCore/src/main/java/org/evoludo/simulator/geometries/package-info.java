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
 * Population structures that determine who interacts with whom and who
 * competes with whom for reproduction.
 * <p>
 * Each structure is a graph described by an {@link AbstractGeometry}; the
 * graphs for interactions and for competition may differ.
 * {@link GeometryType} enumerates the available structures, which range from
 * well-mixed populations and lattices to named graphs, random and scale-free
 * networks, amplifiers and suppressors of selection, and hierarchical
 * meta-populations. Specifications, e.g. through {@code --geometry}, and the
 * probabilities to rewire or add links after construction are handled by
 * {@link GeometrySettings}.
 */
package org.evoludo.simulator.geometries;
