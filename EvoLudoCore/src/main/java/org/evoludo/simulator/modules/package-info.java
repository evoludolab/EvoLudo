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
 * Modules define the evolutionary models: the traits of individuals, their
 * interactions, and how payoffs translate into fitness.
 * <p>
 * Every module extends {@link Module}, typically through {@link Discrete} or
 * {@link Continuous} for discrete or continuous traits. A module declares the
 * types of models that can generate its dynamics, see
 * {@link org.evoludo.simulator.models.ModelType}, and requests views by
 * implementing the {@code Has*} interfaces of
 * {@link org.evoludo.simulator.views}.
 * <p>
 * The modules range from classic {@code 2×2} games and continuous social
 * dilemmas to voluntary public goods games with punishment, as well as
 * ecological and epidemiological dynamics. Shared ingredients, such as
 * mutations, player updates and maps from payoffs to fitness, are provided as
 * separate classes.
 */
package org.evoludo.simulator.modules;
