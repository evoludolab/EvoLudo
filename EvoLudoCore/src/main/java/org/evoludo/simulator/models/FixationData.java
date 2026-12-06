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

package org.evoludo.simulator.models;

import org.evoludo.util.Formatter;

/**
 * EXPERIMENTAL: should mature into data structure useful for statistics
 */
public class FixationData {

	/**
	 * Default constructor for FixationData. A container for fields relevant to
	 * fixation data.
	 */
	public FixationData() {
		// empty default constructor
	}

	/**
	 * The index of the node (location) where the initial mutant arose. Negative
	 * values indicate an invalid (failed) sample, see
	 * {@link Model#initStatisticsFailed()}.
	 */
	public int mutantNode = -1;

	/**
	 * The mutant trait.
	 */
	public int mutantTrait = -1;

	/**
	 * The resident trait.
	 */
	public int residentTrait = -1;

	/**
	 * The trait that reached fixation.
	 */
	public int typeFixed = -1;

	/**
	 * The number of updates until fixation was reached.
	 */
	public double updatesFixed = -1.0;

	/**
	 * The time until fixation in realtime units.
	 */
	public double timeFixed = -1.0;

	/**
	 * The flag indicating whether the fixation data (probabilities) has been read.
	 */
	public boolean probRead = true;

	/**
	 * The flag indicating whether the fixation times have been read.
	 */
	public boolean timeRead = true;

	/**
	 * Number of occupied sites immediately after the initial mutant is placed,
	 * or {@code -1} if no valid mutant was placed.
	 */
	public int initPopSize = -1;

	/**
	 * Reset the fixation data to get ready for the next sample.
	 */
	public void reset() {
		mutantNode = -1;
		mutantTrait = -1;
		residentTrait = -1;
		initPopSize = -1;
		probRead = true;
		timeRead = true;
	}

	@Override
	public String toString() {
		return "{ mutantNode → " + mutantNode + //
				", mutantTrait → " + mutantTrait + //
				", residentTrait → " + residentTrait + //
				", initPopSize → " + initPopSize + //
				", typeFixed → " + typeFixed + //
				", updatesFixed → " + Formatter.format(updatesFixed, 6) + //
				", timeFixed → " + Formatter.format(timeFixed, 6) + //
				", probRead → " + probRead + //
				", timeRead → " + timeRead + " }";
	}
}
