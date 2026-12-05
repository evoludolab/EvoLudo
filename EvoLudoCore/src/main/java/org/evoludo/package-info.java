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
 * EvoLudo, a platform for the interactive exploration of evolutionary
 * dynamics in individual based simulations and differential equations.
 * <p>
 * The same code runs in the browser, compiled with GWT, and in the JRE, e.g.
 * for long simulations on the command line. Platform-neutral code resides in
 * the module {@code EvoLudoCore}, while {@code EvoLudoGWT} and
 * {@code EvoLudoJRE} add the user interfaces and graphics of each platform.
 * In the browser, {@code EvoLudoWeb} in this package is the entry point.
 * <p>
 * The engine in {@link org.evoludo.simulator} combines a module from
 * {@link org.evoludo.simulator.modules}, which defines the traits and
 * interactions of individuals, with a model from
 * {@link org.evoludo.simulator.models}, which generates the resulting
 * dynamics, and shows the results in the views of
 * {@link org.evoludo.simulator.views}.
 */
package org.evoludo;
