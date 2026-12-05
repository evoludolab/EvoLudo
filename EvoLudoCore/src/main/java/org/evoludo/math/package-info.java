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
 * Numerical utilities shared by models, simulations and graphics: random
 * numbers, arithmetic, statistics and weighted sampling.
 * <p>
 * All classes compile with GWT and hence run in the browser as well as in the
 * JRE. Most are collections of static methods operating on primitive types and
 * arrays.
 * <h2>Random numbers</h2>
 * Simulations draw their random numbers from {@link RNGDistribution}, built on
 * the {@link MersenneTwister} generator. It samples from the common discrete
 * and continuous distributions as well as the waiting times of the Gillespie
 * algorithm.
 * <h2>Arithmetic</h2>
 * {@link ArrayMath} provides element-wise operations, norms, distances and
 * extrema of arrays, {@link Combinatorics} binomial coefficients and
 * hypergeometric probabilities. {@link Functions} adds functions whose results
 * must be identical in the JRE and in the browser, such as the fifth root.
 * <h2>Statistics</h2>
 * Means, variances, higher moments and correlations of samples and of
 * probability distributions, see {@link Distributions}.
 * <h2>Weighted sampling</h2>
 * {@link FenwickTree} draws elements with probability proportional to integer
 * weights, which may change between draws, in time \(O(\log n)\).
 */
package org.evoludo.math;
