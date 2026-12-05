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
 * Models generate the dynamics of modules, either as individual based
 * simulations or as ordinary, stochastic or partial differential equations.
 * <p>
 * Every model extends {@link Model}. {@link IBS} simulates finite populations
 * of individuals, structured by the geometries of
 * {@link org.evoludo.simulator.geometries}. {@link ODE} integrates the
 * deterministic dynamics of infinite populations, {@link SDE} adds the noise
 * of large but finite populations, and {@link PDE} extends the dynamics to
 * reaction-diffusion systems in space.
 * <p>
 * Modules declare which {@link ModelType}s they support. In each model,
 * {@link Mode} selects whether the model follows the dynamics over time or
 * collects statistics over many samples. Listeners are notified of changes to
 * the state, the execution and the lifecycle of models.
 */
package org.evoludo.simulator.models;
