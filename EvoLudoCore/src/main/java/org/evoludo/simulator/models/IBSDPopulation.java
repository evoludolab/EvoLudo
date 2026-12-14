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

import java.util.Arrays;
import java.util.List;

import org.evoludo.math.ArrayMath;
import org.evoludo.math.Combinatorics;
import org.evoludo.math.RNGDistribution;
import org.evoludo.simulator.ColorMap;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.geometries.GeometryType;
import org.evoludo.simulator.geometries.HierarchicalGeometry;
import org.evoludo.simulator.models.IBS.ScoringType;
import org.evoludo.simulator.models.IBSD.Init;
import org.evoludo.simulator.models.Model.HasIBS;
import org.evoludo.simulator.modules.Discrete;
import org.evoludo.simulator.modules.Features.Payoffs;
import org.evoludo.util.Formatter;
import org.evoludo.util.Plist;

/**
 * The core class for individual based simulations with discrete traits. Manages
 * the traits of the population, while delegating the management of the
 * population and individual fitness as well as simulation steps to super.
 *
 * @author Christoph Hauert
 * 
 * @see IBSPopulation
 */
public class IBSDPopulation extends IBSPopulation<Discrete, IBSDPopulation> {

	/**
	 * For pairwise interaction modules {@code module==pairmodule} holds and
	 * {@code null} otherwise. Convenience field to reduce the number of
	 * (unnecessary) casts.
	 * 
	 * @see HasIBS.DPairs
	 */
	protected HasIBS.DPairs pairmodule;

	/**
	 * For group interaction modules {@code module==groupmodule} holds and
	 * {@code null} otherwise. Convenience field to reduce the number of
	 * (unnecessary) casts.
	 * 
	 * @see HasIBS.DGroups
	 */
	protected HasIBS.DGroups groupmodule;

	/**
	 * The flag to indicate whether optimizations of Moran processes are requested.
	 * <code>true</code> if optimizations for Moran process requested.
	 * 
	 * <h4>Note:</h4>
	 * <ol>
	 * <li>Optimizations are requested with the command line option
	 * <code>--optimize</code> (or <code>-1</code>), see
	 * {@link IBSD#cloOptimize}.
	 * <li>Optimizations destroy the time line of events. Do not use if e.g.
	 * fixation times are of interest (but fine for fixation probabilities).
	 * <li>Currently restricted to discrete traits and structured populations,
	 * where Moran type processes can be optimized by skipping events involving
	 * individuals of the same type (see
	 * {@link IBSDPopulation#maybeMutateMoran(int, int)}).
	 * </ol>
	 */
	protected boolean optimizeMoran = false;

	/**
	 * Creates a population of individuals with discrete traits for IBS simulations.
	 * 
	 * @param engine the pacemaker for running the model
	 * @param module the module that defines the game
	 */
	public IBSDPopulation(EvoLudo engine, Discrete module) {
		super(engine, module);
		mutation = module.getMutation();
		if (module instanceof HasIBS.DPairs)
			pairmodule = (HasIBS.DPairs) module;
		if (module instanceof HasIBS.DGroups)
			groupmodule = (HasIBS.DGroups) module;
		init = new Init((IBS) engine.getModel());
	}

	@Override
	public void setOpponentPop(IBSPopulation<?, ?> opponent) {
		if (!(opponent instanceof IBSDPopulation)) {
			throw new IllegalArgumentException("opponent must be IBSDPopulation");
		}
		super.setOpponentPop(opponent);
	}

	/**
	 * The array of individual traits.
	 */
	int[] traits;

	/**
	 * The array for temporarily storing traits during updates.
	 */
	protected int[] traitsNext;

	/**
	 * The array with the total scores for each trait.
	 */
	protected double[] accuTypeScores;

	/**
	 * The array with the total number of individuals of each trait.
	 */
	protected int[] traitsCount;

	/**
	 * The array with the initial number of individuals of each trait.
	 */
	protected int[] initCount;

	@Override
	public int getPopulationSize() {
		if (vacantIdx < 0)
			return nPopulation;
		return nPopulation - traitsCount[vacantIdx];
	}

	/**
	 * The array to keep track of all links along which a change in the population
	 * composition may occur. This is used for optimized Moran updating.
	 * 
	 * @see #optimizeMoran
	 */
	private Link[] activeLinks;

	/**
	 * {@inheritDoc}
	 * <p>
	 * Allocates memory for optimized Moran process.
	 * 
	 * <h4>Discussions/extensions</h4>
	 * {@code groupScores} unused in IBSDPopulation. Merge with {@code traitScore}?
	 * 
	 * @see #optimizeMoran
	 * @see #updatePlayerMoranBirthDeath()
	 */
	@Override
	public synchronized void reset() {
		super.reset();
		if (optimizeMoran && populationUpdate.isMoran()) {
			double avgOut = competition.getFeatures().avgOut;
			int nLinks = (int) (avgOut * nPopulation + 0.5);
			if (activeLinks == null || activeLinks.length != nLinks) {
				activeLinks = new Link[nLinks];
				for (int n = 0; n < nLinks; n++)
					activeLinks[n] = new Link();
			}
		} else {
			// conserve memory
			activeLinks = null;
		}
		// groupScores have the same maximum length
		int maxGroup = groupScores.length;
		if (tmpTraits == null || tmpTraits.length != maxGroup)
			tmpTraits = new int[maxGroup];
		if (tmpGroup == null || tmpGroup.length != maxGroup)
			tmpGroup = new int[maxGroup];
		maxRate = -1.0;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Optimized Moran process: a significant speed boost is achieved when
	 * restricting events along links that potentially result in an actual change of
	 * the population composition, i.e. by focussing on those links that connect
	 * individuals of different traits. This destroys the time scale.
	 * 
	 * @see #optimizeMoran
	 */
	@Override
	public void updatePlayerMoranBirthDeath() {
		if (!optimizeMoran) {
			super.updatePlayerMoranBirthDeath();
			return;
		}
		// for two traits, we need to consider only the nodes of the rarer type but
		// both in- as well as out-links
		if (nTraits == 2)
			optimizeMoran2Traits();
		else
			optimizeMoranNTraits();
	}

	/**
	 * Optimized Moran process for two traits: a significant speed boost is achieved
	 * when restricting events along links that potentially result in an actual
	 * change
	 * of the population composition, i.e. by focussing on those links that connect
	 * individuals of different traits. This destroys the time scale.
	 */
	public void optimizeMoran2Traits() {
		int rareType = (traitsCount[1] < traitsCount[0] ? 1 : 0);
		// create list of active links
		// birth-death: keep track of all nodes that have different downstream neighbors
		int nact = 0;
		double totscore = 0.0;
		for (int n = 0; n < nPopulation; n++) {
			int type = getTraitAt(n);
			if (type != rareType)
				continue;
			// check out-neighbors
			int[] neighs = competition.out[n];
			int no = competition.out[n].length;
			for (int i = 0; i < no; i++) {
				int aneigh = neighs[i];
				if (getTraitAt(aneigh) == type)
					continue;
				activeLinks[nact].source = n;
				activeLinks[nact].destination = aneigh;
				double ascore = getFitnessAt(n) / no;
				activeLinks[nact].fitness = ascore;
				totscore += ascore;
				nact++;
			}
			// check in-neighbors
			neighs = competition.in[n];
			int ni = competition.in[n].length;
			for (int i = 0; i < ni; i++) {
				int aneigh = neighs[i];
				if (getTraitAt(aneigh) == type)
					continue;
				activeLinks[nact].source = aneigh;
				activeLinks[nact].destination = n;
				double ascore = getFitnessAt(aneigh) / competition.out[aneigh].length;
				activeLinks[nact].fitness = ascore;
				totscore += ascore;
				nact++;
			}
		}
		pickLinkMoran(totscore, nact);
	}

	/**
	 * Optimized Moran process for more than two traits: a significant speed boost
	 * is
	 * achieved when restricting events along links that potentially result in an
	 * actual change of the population composition, i.e. by focussing on those links
	 * that connect individuals of different traits. This destroys the time scale.
	 */
	public void optimizeMoranNTraits() {
		int nact = 0;
		double totscore = 0.0;
		for (int n = 0; n < nPopulation; n++) {
			int type = getTraitAt(n);
			int[] neighs = competition.out[n];
			int nn = competition.out[n].length;
			for (int i = 0; i < nn; i++) {
				int aneigh = neighs[i];
				if (getTraitAt(aneigh) == type)
					continue;
				activeLinks[nact].source = n;
				activeLinks[nact].destination = aneigh;
				double ascore = getFitnessAt(n) / nn;
				activeLinks[nact].fitness = ascore;
				totscore += ascore;
				nact++;
			}
		}
		pickLinkMoran(totscore, nact);
	}

	/**
	 * Select a reproduction event along one of the active links according to the
	 * accumulated scores.
	 * 
	 * @param totscore sum of fitness values over all active links
	 * @param nact     number of active links stored in {@link #activeLinks}
	 */
	private void pickLinkMoran(double totscore, int nact) {
		if (nact == 0)
			return; // nothing to do!

		double hit = random01() * totscore;
		for (int i = 0; i < nact; i++) {
			hit -= activeLinks[i].fitness;
			if (hit <= 0.0) {
				debugModel = activeLinks[i].destination;
				debugFocal = activeLinks[i].source;
				maybeMutateMoran(debugFocal, debugModel);
				break;
			}
		}
	}

	@Override
	public void updatePlayerMoranImitate() {
		updatePlayerMoranDeathBirth(true);
	}

	@Override
	public void updatePlayerMoranDeathBirth() {
		updatePlayerMoranDeathBirth(false);
	}

	/**
	 * The optimized Moran process for death-Birth and imitation updatating. A
	 * significant speed boost is achieved when restricting events along links that
	 * potentially result in an actual change of the population composition, i.e. by
	 * focussing on those links that connect individuals of different traits. This
	 * destroys the time scale.
	 * 
	 * @param withSelf the flag to indicate whether to include to focal individual
	 * 
	 * @see #optimizeMoran
	 * @see IBSPopulation#updatePlayerMoranDeathBirth()
	 * @see IBSPopulation#updatePlayerMoranImitate()
	 */
	protected void updatePlayerMoranDeathBirth(boolean withSelf) {
		if (!optimizeMoran) {
			super.updatePlayerMoranDeathBirth();
			return;
		}
		// create list of active links
		// death-birth: keep track of all nodes that have at least one different
		// upstream neighbor
		int nact = 0;
		double totscore = 0.0;
		for (int n = 0; n < nPopulation; n++) {
			int type = getTraitAt(n);
			int[] neighs = competition.in[n];
			int nn = competition.in[n].length;
			double nodescore = withSelf ? getFitnessAt(n) : 0.0;
			int count = 0;
			for (int i = 0; i < nn; i++) {
				int aneigh = neighs[i];
				double ascore = getFitnessAt(aneigh);
				nodescore += ascore;
				if (getTraitAt(aneigh) == type)
					continue;
				activeLinks[nact + count].source = aneigh;
				activeLinks[nact + count].destination = n;
				activeLinks[nact + count].fitness = ascore;
				count++;
			}
			for (int i = 0; i < count; i++) {
				activeLinks[nact + i].fitness /= nodescore;
				totscore += activeLinks[nact + i].fitness;
			}
			nact += count;
		}
		if (nact == 0)
			return; // nothing to do!

		double hit = random01() * totscore;
		for (int i = 0; i < nact; i++) {
			hit -= activeLinks[i].fitness;
			if (hit <= 0.0) {
				debugModel = activeLinks[i].source;
				debugFocal = activeLinks[i].destination;
				maybeMutateMoran(debugModel, debugFocal);
				break;
			}
		}
	}

	/**
	 * A minimalstic helper class (or data structure) to represent a single
	 * <em>directed</em> link in the network structure. <em>Undirected</em> links
	 * are represented by two directed ones. This is used for Moran optimizations.
	 * 
	 * @see IBSDPopulation#optimizeMoran
	 */
	static class Link {

		/**
		 * Empty default constructor for a Link. A class to keep track of the source,
		 * destination and fitness of the individual at tail end for optimizations
		 * focussing on domain interfaces at the expense of loosing the time scale.
		 */
		Link() {
			// fields are initialized to their default values (0, 0, 0.0)
		}

		/**
		 * The index of the individual at the tail end of the link.
		 */
		int source;

		/**
		 * The index of the individual at the head of the link.
		 */
		int destination;

		/**
		 * The fitness of the individual at the tail end (for fitness based picking of
		 * individuals).
		 */
		double fitness;
	}

	@Override
	protected double getBirthRateAt(int idx) {
		return module.getBirthRate(getTraitAt(idx));
	}

	@Override
	protected double getDeathRateAt(int idx) {
		return module.getDeathRate(getTraitAt(idx));
	}

	@Override
	protected double getExchangeRateAt(int idx) {
		return exchangeRates[getTraitAt(idx)];
	}

	@Override
	protected void setNextVacantAt(int idx) {
		traitsNext[idx] = vacantIdx + nTraits; // more efficient than setNextTraitAt(idx, VACANT)
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * With a single trait (plus vacant sites) mutations are impossible and the
	 * offspring is simply a clone of its parent.
	 */
	@Override
	protected void reproduceAt(int parent, int dest) {
		if (nTraits > 2) {
			// two (or more) trait consider mutation
			maybeMutateMoran(parent, dest);
			return;
		}
		// single trait (plus vacant): no mutation
		updateFromModelAt(dest, parent);
		if (module instanceof Payoffs)
			updateScoreAt(dest, true);
		else
			commitTraitAt(dest);
	}

	@Override
	public void updateFromModelAt(int index, int modelPlayer) {
		super.updateFromModelAt(index, modelPlayer); // deal with tags
		int newtrait = getTraitAt(modelPlayer);
		int oldtrait = getTraitAt(index);
		if (oldtrait != newtrait)
			newtrait += nTraits;
		traitsNext[index] = newtrait;
	}

	@Override
	public int mutateAt(int focal) {
		setNextTraitAt(focal, mutation.mutate(getTraitAt(focal)));
		updateScoreAt(focal, true);
		return 1;
	}

	@Override
	protected boolean maybeMutateAt(int focal, boolean switched) {
		int trait = (switched ? traitsNext[focal] : traits[focal]) % nTraits;
		boolean mutate = mutation.doMutate();
		if (mutate) {
			setNextTraitAt(focal, mutation.mutate(trait));
			return true;
		}
		return switched;
	}

	@Override
	protected void maybeMutateMoran(int source, int dest) {
		updateFromModelAt(dest, source);
		if (mutation.doMutate())
			traitsNext[dest] = mutation.mutate(traitsNext[dest] % nTraits) + nTraits;
		updateScoreAt(dest, true);
	}

	@Override
	protected void debugMarkChange() {
		super.debugMarkChange(); // for logging of update
		if (debugFocal >= 0)
			traits[debugFocal] = getTraitAt(debugFocal) + nTraits;
		if (debugModel >= 0)
			traits[debugModel] = getTraitAt(debugModel) + nTraits;
		if (debugNModels > 0) {
			for (int n = 0; n < debugNModels; n++) {
				int idx = debugModels[n];
				traits[idx] = getTraitAt(idx) + nTraits;
			}
		}
	}

	@Override
	public boolean haveSameTrait(int a, int b) {
		return (getTraitAt(a) == getTraitAt(b));
	}

	@Override
	public boolean isSameTrait(int a) {
		return (getTraitAt(a) == (traitsNext[a] % nTraits));
	}

	@Override
	protected void swapTraits(int a, int b) {
		traitsNext[a] = traits[b];
		traitsNext[b] = traits[a];
	}

	@Override
	public void updateScoreAt(int index, double newscore, int incr) {
		int type = getTraitAt(index);
		// since site at index has not changed, nothing needs to be done if it is vacant
		if (type == vacantIdx)
			return;
		accuTypeScores[type] -= getScoreAt(index);
		super.updateScoreAt(index, newscore, incr);
		accuTypeScores[type] += getScoreAt(index);
	}

	@Override
	public void setScoreAt(int index, double newscore, int inter) {
		super.setScoreAt(index, newscore, inter);
		int type = getTraitAt(index);
		if (type == vacantIdx)
			return;
		accuTypeScores[type] += getScoreAt(index);
	}

	@Override
	public double getScoreAt(int idx) {
		if (hasLookupTable) {
			double score = typeScores[getTraitAt(idx)];
			if (playerScoreAveraged)
				return score;
			return score * interactions[idx];
		}
		return scores[idx];
	}

	@Override
	public double getFitnessAt(int idx) {
		if (hasLookupTable) {
			double fit = typeFitness[getTraitAt(idx)];
			if (playerScoreAveraged)
				return fit;
			return fit * interactions[idx];
		}
		return fitness[idx];
	}

	/**
	 * Gets the trait of the individual with index {@code idx}. The trait is
	 * an index in {@code [0,nTraits)}.
	 *
	 * @param idx the index of the individual
	 * @return the trait of the individual
	 *
	 * @see org.evoludo.simulator.modules.Module#nTraits Module.nTraits
	 */
	public int getTraitAt(int idx) {
		return traits[idx] % nTraits;
	}

	@Override
	protected double getMigrationAt(int idx) {
		return getMigrationProb(getTraitAt(idx));
	}

	/**
	 * Sets the trait of the individual with index {@code idx} to {@code trait}. The
	 * trait is an index in {@code [0,nTraits)}.
	 *
	 * @param idx   the index of the individual
	 * @param trait the new trait
	 * 
	 * @see org.evoludo.simulator.modules.Module#nTraits Module.nTraits
	 */
	public void setTraitAt(int idx, int trait) {
		traits[idx] = trait;
	}

	/**
	 * Sets the next trait of the individual with index {@code idx} to
	 * {@code trait}. The trait is an index in {@code [0,nTraits)}.
	 * 
	 * @param idx   the index of the individual
	 * @param trait the new trait
	 * @return {@code true} if the trait changed
	 * 
	 * @see #commitTraitAt(int)
	 */
	public boolean setNextTraitAt(int idx, int trait) {
		int next = trait % nTraits;
		if (!module.getActiveTraits()[next])
			return false;
		traitsNext[idx] = nTraits + next;
		return getTraitAt(idx) != next;
	}

	@Override
	public void resetScoreAt(int index) {
		accuTypeScores[getTraitAt(index)] -= getScoreAt(index);
		super.resetScoreAt(index);
		accuTypeScores[traitsNext[index] % nTraits] += getScoreAt(index);
	}

	@Override
	public void resetScores() {
		// constant selection admits for shortcuts (updateScores() takes care of this)
		if (module.isStatic())
			return;

		super.resetScores();
		Arrays.fill(accuTypeScores, 0.0);
		if (vacantIdx >= 0)
			accuTypeScores[vacantIdx] = Double.NaN;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * <strong>Note:</strong> Overridden to set scores in well-mixed populations
	 * more efficiently.
	 */
	@Override
	public void updateScores() {
		// constant selection admits for some shortcuts
		if (module.isStatic()) {
			sumFitness = 0.0;
			for (int n = 0; n < nTraits; n++) {
				if (n == vacantIdx) {
					accuTypeScores[n] = Double.NaN;
					continue;
				}
				double count = traitsCount[n];
				accuTypeScores[n] = count * typeScores[n];
				sumFitness += count * typeFitness[n];
			}
			return;
		}
		// lookup tables in well-mixed populations help to speed up payoff calculations.
		// similarly, payoffs can be calculated more efficiently in deme structured
		// populations as long as demes are well-mixed (although lookup tables are
		// possible but not (yet) implemented.
		if (hasLookupTable || //
				(adjustScores && interaction.isType(GeometryType.HIERARCHY) //
						&& ((HierarchicalGeometry) interaction).isSubtype(GeometryType.WELLMIXED))) {
			updateMixedScores();
			return;
		}
		// original procedure
		super.updateScores();
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * <strong>Note:</strong> Takes composition of entire population into account
	 * for {@code GeometryType#MEANFIELD} but only the reference neighborhood in
	 * structured populations.
	 */
	@Override
	public boolean updatePlayerBestResponse(int me, int[] group, int size) {
		// neutral case: there is no best-response -> nothing happens
		if (isNeutral)
			return false;

		// mytype and active refer to focal species, while interaction partners
		// to opponent species
		int mytype = getTraitAt(me);
		if (module.isStatic())
			return staticBR(me);

		// frequency dependent selection: determine active trait with highest payoff
		if (competition.isType(GeometryType.WELLMIXED))
			wellMixedBR(me);
		else
			structuredBR(group, size);

		double max = tmpTraitScore[mytype];
		int newtype = mytype;
		boolean[] active = module.getActiveTraits();
		for (int n = 0; n < nTraits; n++) {
			if (!active[n])
				continue;
			// note: if my payoff and highest payoff are tied, keep mytype
			if (tmpTraitScore[n] > max) {
				max = tmpTraitScore[n];
				newtype = n;
			}
		}
		if (newtype != mytype) {
			traitsNext[me] = newtype + nTraits;
			return true;
		}
		return false;
	}

	/**
	 * Best response update for static (i.e. constant selection) scenarios.
	 * 
	 * @param me the index of the focal individual
	 * @return {@code true} if the trait changed
	 */
	private boolean staticBR(int me) {
		// constant selection: simply choose active trait with highest payoff
		int mytype = getTraitAt(me);
		double max = typeScores[mytype];
		int newtype = mytype;
		boolean[] active = module.getActiveTraits();
		for (int n = 0; n < nTraits; n++) {
			if (!active[n] || n == vacantIdx)
				continue;
			// note: if my payoff and highest payoff are tied, keep type
			if (typeScores[n] > max) {
				max = typeScores[n];
				newtype = n;
			}
		}
		if (newtype != mytype) {
			traitsNext[me] = newtype + nTraits;
			return true;
		}
		return false;
	}

	/**
	 * Best response update for well-mixed populations.
	 * 
	 * @param me the index of the focal individual
	 */
	private void wellMixedBR(int me) {
		System.arraycopy(opponent.traitsCount, 0, tmpCount, 0, nTraits);
		if (!interaction.isInterspecies()) {
			// intra-species: remove focal individual
			// inter-species: focal individual not part of opponent population
			int mytype = getTraitAt(me);
			tmpCount[mytype]--;
		}
		boolean[] active = module.getActiveTraits();
		for (int n = 0; n < nTraits; n++) {
			if (!active[n] || n == vacantIdx) {
				tmpTraitScore[n] = -Double.MAX_VALUE;
				continue;
			}
			// add candidate trait to the mix
			tmpCount[n]++;
			if (module.isPairwise())
				pairmodule.mixedScores(tmpCount, tmpScore);
			else
				groupmodule.mixedScores(tmpCount, module.getNGroup(), tmpScore);
			tmpTraitScore[n] = tmpScore[n];
			tmpCount[n]--;
		}
	}

	/**
	 * Best response update for structured populations.
	 *
	 * @param group the group of individuals involved in the interaction
	 * @param size  the size of the group
	 */
	private void structuredBR(int[] group, int size) {
		size = stripVacancies(group, size, tmpTraits, tmpGroup);
		countTraits(tmpCount, tmpTraits, 0, size);
		boolean[] active = module.getActiveTraits();
		for (int n = 0; n < nTraits; n++) {
			if (!active[n] || n == vacantIdx) {
				tmpTraitScore[n] = -Double.MAX_VALUE;
				continue;
			}
			// add candidate trait to the mix
			tmpCount[n]++;
			if (module.isPairwise())
				pairmodule.mixedScores(tmpCount, tmpScore);
			else
				groupmodule.mixedScores(tmpCount, module.getNGroup(), tmpScore);
			tmpTraitScore[n] = tmpScore[n];
			tmpCount[n]--;
		}
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Here we introduce the convention of a cyclic preference where traits with
	 * lower indices are always preferred. For example, with {@code N} traits, trait
	 * {@code 0} is preferred over {@code 1} preferred over {@code 2}... preferred
	 * over {@code N-1} preferred over {@code N} preferred over {@code 0}, etc. This
	 * convention is arbitrary but makes sense for systems with cyclic dominance of
	 * traits and such systems are most likely to produce evolutionary kaleidoscopes
	 * and only for those is this deterministic updating of crucial importance. For
	 * anything else, these are irrelevant quibbles.
	 */
	@Override
	public boolean preferredPlayerBest(int me, int best, int sample) {
		int mytype = getTraitAt(me);
		int sampletype = getTraitAt(sample);
		if (mytype == sampletype)
			return true;
		int besttype = getTraitAt(best);
		int distsample = Math.floorMod(mytype - sampletype, nTraits);
		int distbest = Math.floorMod(mytype - besttype, nTraits);
		return (distsample < distbest);
	}

	// REVIEW: applicability of notes below is unclear as of 10-01-20
	// this was an attempt to track down relevant changes in recent version of the
	// virtuallabs in order to reproduce the results obtained in the Complexity
	// article.
	// apparently it is a combination of the following changes which all result in
	// considerable quantitative changes:
	// 1) scores are reset whenever a player imitates the trait of another player
	// previously the score was reset only when an actual trait change occurred.
	// 2) to get closer to the imitation/replication approach, individuals no longer
	// always switch if at least one better model is at hand. they rather switch
	// with some probability and keep their trait otherwise. this behavior can be
	// tuned using the parameter 'switchpref'.
	// 110620: the parameter 'switchpref' is declared obsolete
	// 3) in the Complexity article only the focal player was allowed to reassess
	// its trait. in the current terminology this represents a mixture of
	// asynchronous updates referring to replication (emphasis on spatial
	// arrangement) and imitation (emphasis on games/interactions).
	//
	// conclusions
	// the above change 1) leads to a significant boost of cooperation in public
	// goods interactions whereas 2) decreases it (but not as dramatically). the
	// last point 3) essentially leads to a change in the time scale.
	//
	// indicate a trait change only when an actual change occurred and not
	// upon imitation of a neighbor.

	/**
	 * Temporary storage for traits of individuals in group interactions.
	 */
	private int[] tmpTraits;

	/**
	 * Temporary storage for indices of individuals in group interactions.
	 */
	private int[] tmpGroup;

	/**
	 * Temporary storage for the number of each trait in group interactions.
	 */
	private int[] tmpCount;

	/**
	 * Temporary storage for the scores of each trait in group interactions.
	 */
	private double[] tmpTraitScore;

	/**
	 * Temporary storage for the scores of each trait prior to the group
	 * interactions.
	 */
	private double[] tmpScore;

	/**
	 * Eliminate vacant sites from the assembled group.
	 * <p>
	 * <strong>Important:</strong> {@code group.group} is untouchable! It may be a
	 * reference to {@code AbstractGeometry.out[group.focal]} and hence any changes
	 * would actually alter the geometry!
	 *
	 * @param group   the group which potentially includes references to vacant
	 *                sites
	 * @param gTraits the array of traits in the group
	 * @param gIdxs   the array of indices of the individuals in the group
	 */
	protected void stripGroupVacancies(IBSGroup group, int[] gTraits, int[] gIdxs) {
		group.nSampled = stripVacancies(group.group, group.nSampled, gTraits, gIdxs);
		if (vacantIdx < 0)
			return;
		group.group = gIdxs;
	}

	/**
	 * Process traits while excluding vacant sites.
	 * 
	 * @param groupidx  the array of indices of the individuals in the group
	 * @param groupsize the size of the group
	 * @param gTraits   the array to store/return the traits
	 * @param gIdxs     the array to store/return the pruned indexes
	 * @return the size of the interaction group after pruning
	 */
	protected int stripVacancies(int[] groupidx, int groupsize, int[] gTraits, int[] gIdxs) {
		// minor efficiency gain without VACANT
		if (vacantIdx < 0) {
			for (int i = 0; i < groupsize; i++)
				gTraits[i] = opponent.getTraitAt(groupidx[i]);
			return groupsize;
		}
		// remove vacant sites
		int gSize = 0;
		for (int i = 0; i < groupsize; i++) {
			int gi = groupidx[i];
			int type = opponent.getTraitAt(gi);
			if (type == vacantIdx)
				continue;
			gTraits[gSize] = type;
			gIdxs[gSize++] = gi;
		}
		return gSize;
	}

	@Override
	public void playPairGameAt(IBSGroup group) {
		int me = group.focal;
		int myType = getTraitAt(me);
		if (myType == vacantIdx)
			return;
		stripGroupVacancies(group, tmpTraits, tmpGroup);
		double myScore;
		countTraits(tmpCount, tmpTraits, 0, group.nSampled);
		// for ephemeral scores calculate score of focal only
		boolean ephemeralScores = playerScoring.equals(ScoringType.EPHEMERAL);
		if (group.nSampled <= 0) {
			// isolated individual (note the bookkeeping can be optimized)
			myScore = pairmodule.pairScores(myType, tmpCount, tmpTraitScore);
			if (ephemeralScores) {
				// no need to update scores of everyone else
				resetScoreAt(me);
				updateScoreAt(me, myScore, 0);
				return;
			}
			updateScoreAt(me, myScore, 0);
			return;
		}

		myScore = pairmodule.pairScores(myType, tmpCount, tmpTraitScore);
		if (ephemeralScores) {
			// no need to update scores of everyone else
			resetScoreAt(me);
			setScoreAt(me, myScore / group.nSampled, group.nSampled);
			return;
		}
		updateScoreAt(me, myScore, group.nSampled);
		for (int i = 0; i < group.nSampled; i++)
			opponent.updateScoreAt(group.group[i], tmpTraitScore[tmpTraits[i]]);
	}

	@Override
	public void adjustScoreAt(int index, double before, double after) {
		int type = getTraitAt(index);
		accuTypeScores[type] += after - before;
		scores[index] = after;
		updateEffScoreRange(index, before, after);
		updateFitnessAt(index);
	}

	@Override
	public void adjustScoreAt(int index, double adjust) {
		int type = getTraitAt(index);
		accuTypeScores[type] += adjust;
		double before = scores[index];
		double after = before + adjust;
		scores[index] = after;
		updateEffScoreRange(index, before, after);
		updateFitnessAt(index);
	}

	@Override
	public void adjustPairGameScoresAt(int me) {
		int oldType = getTraitAt(me);
		int newType = traitsNext[me] % nTraits;
		commitTraitAt(me);
		int[] neigh;
		int nNeigh;
		int u2;
		if (interaction.isUndirected()) {
			neigh = interaction.out[me];
			nNeigh = interaction.out[me].length;
			u2 = 2;
		} else {
			// directed graph: interact only with upstream (in-)neighbours by default,
			// for consistency with competition, where only upstream neighbours
			// compete
			// TODO: add CLO option to control whether interactions on directed
			// graphs are restricted to upstream neighbours, downstream neighbours,
			// or both
			neigh = interaction.in[me];
			nNeigh = interaction.in[me].length;
			u2 = 1;
		}
		Arrays.fill(tmpCount, 0);
		for (int n = 0; n < nNeigh; n++)
			tmpCount[opponent.getTraitAt(neigh[n])]++;
		int nInter = nNeigh - (vacantIdx < 0 ? 0 : tmpCount[vacantIdx]);
		// my type has changed otherwise we wouldn't get here
		// note: pairScores(vacantIdx, ...) is meaningless (a vacant site contributes
		// nothing to any interaction) and its trait score outputs are deliberately
		// NaN - so it must never be called with a vacant type, nor may its outputs
		// be used as an actual (zero) contribution below.
		if (newType == vacantIdx) {
			// focal individual became vacant; oldType was occupied, so its
			// contribution to each neighbour's score is well defined
			pairmodule.pairScores(oldType, tmpCount, tmpScore);
			adjustVacantScoreAt(me, oldType, neigh, nNeigh, u2);
			return;
		}
		if (oldType == vacantIdx) {
			// focal individual became occupied; it contributed nothing to any
			// neighbour's score before, so only the new contribution matters
			double newScore = u2 * pairmodule.pairScores(newType, tmpCount, tmpTraitScore);
			updateScoreAt(me, newScore, u2 * nInter);
			adjustOccupiedScoreAt(neigh, nNeigh, u2);
			return;
		}
		// old/newScore are the total accumulated scores
		double oldScore = u2 * pairmodule.pairScores(oldType, tmpCount, tmpScore);
		double newScore = u2 * pairmodule.pairScores(newType, tmpCount, tmpTraitScore);
		// interaction count remains the same but old/newScore are accumulated
		if (playerScoreAveraged && nInter > 0) {
			double iInter = 1.0 / (u2 * nInter);
			newScore *= iInter;
			oldScore *= iInter;
		}
		// adjust score of focal player
		adjustScoreAt(me, oldScore, newScore);
		accuTypeScores[oldType] -= oldScore;
		accuTypeScores[newType] += oldScore;
		// adjust opponents' scores
		adjustNeighborScores(neigh, nNeigh, u2);
	}

	/**
	 * Adjust the score of a focal individual that became vacant.
	 *
	 * @param me      the index of the focal individual
	 * @param oldType the trait type of the focal individual before becoming vacant
	 * @param neigh   the indices of the interaction partners
	 * @param nNeigh  the number of interaction partners
	 * @param u2      a scaling factor (2 for undirected, 1 for directed graphs)
	 */
	void adjustVacantScoreAt(int me, int oldType, int[] neigh, int nNeigh, int u2) {
		double myScore = scores[me];
		accuTypeScores[oldType] -= myScore;
		scores[me] = 0.0;
		interactions[me] = 0;
		updateEffScoreRange(me, myScore, 0.0);
		sumFitness -= fitness[me];
		fitness[me] = 0.0;
		// neighbors lost one interaction partner - adjust opponent's score
		for (int n = 0; n < nNeigh; n++) {
			int you = neigh[n];
			int type = opponent.getTraitAt(you);
			if (type == vacantIdx)
				continue;
			opponent.removeScoreAt(you, u2 * tmpScore[type], u2);
		}
	}

	/**
	 * Adjust the score of the neighbours of a focal individual that became
	 * occupied.
	 *
	 * @param neigh  the indices of the interaction partners
	 * @param nNeigh the number of interaction partners
	 * @param u2     a scaling factor (2 for undirected, 1 for directed graphs)
	 */
	void adjustOccupiedScoreAt(int[] neigh, int nNeigh, int u2) {
		// neighbors gained one interaction partner - adjust opponent's score
		for (int n = 0; n < nNeigh; n++) {
			int you = neigh[n];
			int type = opponent.getTraitAt(you);
			if (type == vacantIdx)
				continue;
			opponent.updateScoreAt(you, u2 * tmpTraitScore[type], u2);
		}
	}

	/**
	 * Adjust the scores of neighboring individuals after a focal individual changed
	 * its trait.
	 * 
	 * @param neighbors  the indices of neighboring individuals
	 * @param nNeighbors the number of neighboring individuals
	 * @param u2         a scaling factor (2 for undirected, 1 for directed graphs)
	 */
	void adjustNeighborScores(int[] neighbors, int nNeighbors, int u2) {
		for (int n = 0; n < nNeighbors; n++) {
			int you = neighbors[n];
			int type = opponent.getTraitAt(you);
			if (type == vacantIdx)
				continue;
			double newScore = tmpTraitScore[type];
			double oldScore = tmpScore[type];
			if (playerScoreAveraged) {
				double iInter = 1.0 / interactions[you];
				newScore *= iInter;
				oldScore *= iInter;
			}
			opponent.adjustScoreAt(you, u2 * (newScore - oldScore));
		}
	}

	@Override
	public void playGroupGameAt(IBSGroup group) {
		int me = group.focal;
		int myType = getTraitAt(me);
		if (myType == vacantIdx)
			return;
		int nGroup = module.getNGroup();
		if (!group.isSampling(IBSGroup.SAMPLING_ALL) && group.nSampled > nGroup - 1) {
			// random sampling: independently sampled groups, see IBSGroup#nMembers
			playGroupsAt(me, myType, group, nGroup, group.nSampled / (nGroup - 1));
			return;
		}
		stripGroupVacancies(group, tmpTraits, tmpGroup);
		countTraits(tmpCount, tmpTraits, 0, group.nSampled);
		if (group.nSampled <= 0) {
			// isolated individual (surrounded by vacant sites) - reset score
			playNoGameAt(me, myType);
			return;
		}

		if (group.isSampling(IBSGroup.SAMPLING_ALL) && nGroup < group.nSampled + 1) {
			// interact with all neighbors - interact repeatedly if nGroup<nSampled+1
			playGroupSequentiallyAt(me, myType, group, nGroup);
			return;
		}
		// interact with full group (random graphs, all neighbors or sampled
		// neighbors)
		playGroupOnceAt(me, myType, group);
	}

	/**
	 * No game is played because the focal individual is isolated or all neighbors
	 * are vacant.
	 * 
	 * @param me     the index of the focal individual
	 * @param myType the trait type of the focal individual
	 */
	void playNoGameAt(int me, int myType) {
		// isolated individual (note the bookkeeping above is overkill and can be
		// optimized)
		tmpCount[myType]++;
		groupmodule.groupScores(tmpCount, tmpTraitScore);
		if (playerScoring.equals(ScoringType.EPHEMERAL)) {
			resetScoreAt(me);
			setScoreAt(me, tmpTraitScore[myType], 0);
			return;
		}
		updateScoreAt(me, tmpTraitScore[myType], 0);
	}

	/**
	 * Focal individual plays game sequentially with parts of the group.
	 * 
	 * @param me     the index of the focal individual
	 * @param myType the trait type of the focal individual
	 * @param group  the group involved in the game
	 * @param nGroup the size of the group
	 */
	void playGroupSequentiallyAt(int me, int myType, IBSGroup group, int nGroup) {
		// interact with part of group sequentially
		double myScore = 0.0;
		Arrays.fill(smallScores, 0, group.nSampled, 0.0);
		// for ephemeral scores calculate score of focal only
		boolean ephemeralScores = playerScoring.equals(ScoringType.EPHEMERAL);
		for (int n = 0; n < group.nSampled; n++) {
			Arrays.fill(tmpCount, 0);
			for (int i = 0; i < nGroup - 1; i++)
				tmpCount[tmpTraits[(n + i) % group.nSampled]]++;
			tmpCount[myType]++;
			groupmodule.groupScores(tmpCount, tmpTraitScore);
			myScore += tmpTraitScore[myType];
			if (ephemeralScores)
				continue;
			for (int i = 0; i < nGroup - 1; i++) {
				int idx = (n + i) % group.nSampled;
				smallScores[idx] += tmpTraitScore[tmpTraits[idx]];
			}
		}
		if (ephemeralScores) {
			resetScoreAt(me);
			setScoreAt(me, myScore / group.nSampled, group.nSampled);
			return;
		}
		updateScoreAt(me, myScore, group.nSampled);
		for (int i = 0; i < group.nSampled; i++)
			opponent.updateScoreAt(group.group[i], smallScores[i], nGroup - 1);
	}

	/**
	 * Focal individual plays games in {@code nGroups} independently sampled groups.
	 * The members of the groups are stored consecutively in {@code group}, with
	 * {@code nGroup-1} members each. Vacant sites are skipped within each group.
	 * 
	 * @param me      the index of the focal individual
	 * @param myType  the trait type of the focal individual
	 * @param group   the sampled members of all groups
	 * @param nGroup  the size of the groups (including the focal individual)
	 * @param nGroups the number of groups
	 */
	void playGroupsAt(int me, int myType, IBSGroup group, int nGroup, int nGroups) {
		double myScore = 0.0;
		int nPlayed = 0;
		// for ephemeral scores calculate score of focal only
		boolean ephemeralScores = playerScoring.equals(ScoringType.EPHEMERAL);
		int nOthers = nGroup - 1;
		for (int g = 0; g < nGroups; g++) {
			Arrays.fill(tmpCount, 0);
			int nMembers = 0;
			for (int i = g * nOthers; i < (g + 1) * nOthers; i++) {
				int member = group.group[i];
				int type = opponent.getTraitAt(member);
				if (type == vacantIdx)
					continue;
				tmpTraits[nMembers] = type;
				tmpGroup[nMembers++] = member;
				tmpCount[type]++;
			}
			if (nMembers == 0)
				continue;
			tmpCount[myType]++;
			groupmodule.groupScores(tmpCount, tmpTraitScore);
			myScore += tmpTraitScore[myType];
			nPlayed++;
			if (ephemeralScores)
				continue;
			for (int i = 0; i < nMembers; i++)
				opponent.updateScoreAt(tmpGroup[i], tmpTraitScore[tmpTraits[i]]);
		}
		if (nPlayed == 0) {
			// surrounded by vacant sites
			Arrays.fill(tmpCount, 0);
			playNoGameAt(me, myType);
			return;
		}
		if (ephemeralScores) {
			resetScoreAt(me);
			setScoreAt(me, myScore / nPlayed, nPlayed);
			return;
		}
		updateScoreAt(me, myScore, nPlayed);
	}

	/**
	 * Focal individual plays game once with the entire group.
	 * 
	 * @param me     the index of the focal individual
	 * @param myType the trait type of the focal individual
	 * @param group  the group involved in the game
	 */
	void playGroupOnceAt(int me, int myType, IBSGroup group) {
		tmpCount[myType]++;
		groupmodule.groupScores(tmpCount, tmpTraitScore);
		// for ephemeral scores calculate score of focal only
		if (playerScoring.equals(ScoringType.EPHEMERAL)) {
			resetScoreAt(me);
			setScoreAt(me, tmpTraitScore[myType], 1);
			return;
		}
		updateScoreAt(me, tmpTraitScore[myType]);
		for (int i = 0; i < group.nSampled; i++)
			opponent.updateScoreAt(group.group[i], tmpTraitScore[tmpTraits[i]]);
	}

	@Override
	public void yalpGroupGameAt(IBSGroup group) {
		int me = group.focal;
		// use the current (committed) trait, not traitsNext[me]: this removes
		// the group's *existing* contribution, and for sites other than the
		// one whose trait is about to change (i.e. every 'you' in
		// adjustGameScoresAt's neighbour loop) traitsNext[me] is not
		// guaranteed to mirror traits[me] - e.g. sites that have been vacant
		// since initialization and never individually committed since
		int oldtype = getTraitAt(me);
		if (oldtype == vacantIdx || group.nSampled <= 0) {
			// isolated individual or vacant site - reset score
			resetScoreAt(me);
			return;
		}
		stripGroupVacancies(group, tmpTraits, tmpGroup);
		if (group.nSampled <= 0) {
			// isolated individual (surrounded by vacant sites) - reset score
			resetScoreAt(me);
			return;
		}

		int nGroup = module.getNGroup();
		if (nGroup < group.nSampled + 1) { // interact with part of group sequentially
			double myScore = 0.0;
			Arrays.fill(smallScores, 0, group.nSampled, 0.0);
			for (int n = 0; n < group.nSampled; n++) {
				Arrays.fill(tmpCount, 0);
				for (int i = 0; i < nGroup - 1; i++)
					tmpCount[tmpTraits[(n + i) % group.nSampled]]++;
				tmpCount[oldtype]++;
				groupmodule.groupScores(tmpCount, tmpTraitScore);
				myScore += tmpTraitScore[oldtype];
				for (int i = 0; i < nGroup - 1; i++) {
					int idx = (n + i) % group.nSampled;
					smallScores[idx] += tmpTraitScore[tmpTraits[idx]];
				}
			}
			removeScoreAt(me, myScore, group.nSampled);
			for (int i = 0; i < group.nSampled; i++)
				opponent.removeScoreAt(group.group[i], smallScores[i], nGroup - 1);
			return;
		}
		// interact with full group (random graphs)
		countTraits(tmpCount, tmpTraits, 0, group.nSampled);
		tmpCount[oldtype]++;
		groupmodule.groupScores(tmpCount, tmpTraitScore);
		removeScoreAt(me, tmpTraitScore[oldtype]);
		for (int i = 0; i < group.nSampled; i++)
			opponent.removeScoreAt(group.group[i], tmpTraitScore[tmpTraits[i]]);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Overridden to allow for adjusting scores in well-mixed populations.
	 */
	@Override
	public void adjustGameScoresAt(int me) {
		// check whether an actual trait change has occurred
		// NOTE: isSameTrait() only works before committing trait!
		if (isSameTrait(me)) {
			commitTraitAt(me);
			return;
		}
		// check if original procedure works
		if (module.isStatic() || //
				(!interaction.isType(GeometryType.WELLMIXED)
						&& (!interaction.isType(GeometryType.HIERARCHY) ||
								!((HierarchicalGeometry) interaction).isSubtype(GeometryType.WELLMIXED)))) {
			super.adjustGameScoresAt(me);
			return;
		}
		// NOTE: only well-mixed populations or hierarchical populations with well-mixed
		// units end up here
		// adjusting game scores also requires that interactions are with all (other)
		// members of the population
		commitTraitAt(me);
		adjustOpponentScoresAt(me);
		// update opponent population in response to change of strategy of 'me'
		updateMixedScores();
	}

	/**
	 * Adjust scores in the opponent population when a trait change happens in an
	 * inter-species well-mixed setting.
	 * 
	 * @param me focal individual whose trait changed
	 */
	void adjustOpponentScoresAt(int me) {
		if (!interaction.isInterspecies())
			return; // no adjustment needed for intra-species interactions

		if (opponent.interaction.isType(GeometryType.WELLMIXED)) {
			// competition is well-mixed as well - adjust lookup table
			opponent.updateMixedScores();
		} else {
			// XXX combinations of structured and unstructured populations require more
			// attention
			int newtrait = getTraitAt(me);
			if (newtrait == vacantIdx) {
				resetScoreAt(me);
			} else {
				// update score of 'me' based on opponent population
				// store scores for each type in traitScores (including 0.0 for VACANT)
				int nGroup = module.getNGroup();
				if (module.isPairwise())
					pairmodule.mixedScores(opponent.traitsCount, tmpTraitScore);
				else
					groupmodule.mixedScores(opponent.traitsCount, nGroup, tmpTraitScore);
				setScoreAt(me, tmpTraitScore[newtrait], nGroup * opponent.getPopulationSize());
			}
		}
	}

	/**
	 * Calculate scores in well-mixed populations as well as hierarchical structures
	 * with well-mixed units.
	 */
	protected void updateMixedScores() {
		// note that in well-mixed populations the distinction between accumulated and
		// averaged payoffs is impossible (unless interactions are not with all other
		// members) the following is strictly based on averaged payoffs as it is
		// difficult to determine the number of interactions in the case of accumulated
		// payoffs
		switch (interaction.getType()) {
			case WELLMIXED:
				updateMixedMeanfield();
				break;

			case HIERARCHY:
				updateMixedHierarchy();
				break;

			default:
				throw new UnsupportedOperationException("Invalid interaction geometry: " + interaction.getType());
		}
	}

	/**
	 * Calculate scores in well-mixed populations.
	 */
	void updateMixedMeanfield() {
		// store scores for each type in typeScores
		if (module.isPairwise())
			pairmodule.mixedScores(opponent.traitsCount, typeScores);
		else
			groupmodule.mixedScores(opponent.traitsCount, module.getNGroup(), typeScores);
		double mxScore = -Double.MAX_VALUE;
		int mxTrait = -Integer.MAX_VALUE;
		sumFitness = 0.0;
		for (int n = 0; n < nTraits; n++) {
			if (n == vacantIdx) {
				typeScores[n] = 0.0;
				accuTypeScores[n] = Double.NaN;
			}
			int count = traitsCount[n];
			if (count == 0) {
				typeScores[n] = 0.0;
				accuTypeScores[n] = 0.0;
				typeFitness[n] = map2fit.map(0.0);
				continue;
			}
			double score = typeScores[n];
			if (score > mxScore) {
				mxScore = score;
				mxTrait = n;
			}
			accuTypeScores[n] = count * score;
			double fit = map2fit.map(score);
			typeFitness[n] = fit;
			sumFitness += count * fit;
		}
		int idx = -1;
		if (maxEffScoreIdx >= 0) {
			while (getTraitAt(++idx) != mxTrait) {
				// loop until found
			}
			maxEffScoreIdx = idx;
		}
	}

	/**
	 * Calculate scores in hierarchical structures with well-mixed units.
	 */
	void updateMixedHierarchy() {
		// XXX needs more attention for inter-species interactions
		HierarchicalGeometry hgeom = (HierarchicalGeometry) interaction;
		int[] hierarchy = hgeom.getHierarchyLevels();
		int unitSize = hierarchy[hierarchy.length - 1];
		// setScoreAt() below assumes resetScores() had been called before. Not
		// necessary because we set all scores but sumFitness needs to be reset.
		sumFitness = 0.0;
		for (int unitStart = 0; unitStart < nPopulation; unitStart += unitSize) {
			// count traits in unit
			countTraits(tmpCount, traits, unitStart, unitSize);
			// calculate scores in unit (return in traitScores)
			if (module.isPairwise())
				pairmodule.mixedScores(tmpCount, tmpTraitScore);
			else
				groupmodule.mixedScores(tmpCount, module.getNGroup(), tmpTraitScore);
			int uInter = nMixedInter;
			if (vacantIdx >= 0)
				uInter -= tmpCount[vacantIdx];
			for (int n = unitStart; n < unitStart + unitSize; n++) {
				int type = getTraitAt(n);
				setScoreAt(n, tmpTraitScore[type], type == vacantIdx ? 0 : uInter);
			}
		}
		setMaxEffScoreIdx();
	}

	/**
	 * Count the number of each trait in the array <code>traits</code> starting at
	 * <code>offset</code> for <code>len</code> individuals. The result is stored in
	 * <code>counts</code>.
	 * <p>
	 * <strong>Note:</strong> <code>offset</code> is convenient for hierarchical
	 * structures and prevents copying parts of the <code>traits</code> array.
	 *
	 * @param counts   the array to return the number of individuals with each trait
	 * @param myTraits the array with the traits of the individuals
	 * @param offset   the offset into the array {@code traits} to start counting
	 * @param len      the number of individuals to count
	 */
	public void countTraits(int[] counts, int[] myTraits, int offset, int len) {
		Arrays.fill(counts, 0);
		for (int n = offset; n < offset + len; n++)
			counts[myTraits[n] % nTraits]++;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Clear the colors of recently changed trait.
	 */
	@Override
	public void clearTraits() {
		for (int n = 0; n < nPopulation; n++)
			traits[n] %= nTraits;
	}

	@Override
	public void prepareTraits() {
		System.arraycopy(traits, 0, traitsNext, 0, nPopulation);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * For discrete modules, update the trait count of each type and check if
	 * population reached a homogeneous state.
	 */
	@Override
	public void commitTraits() {
		int[] swap = traits;
		traits = traitsNext;
		traitsNext = swap;
		updateTraitCount();
		// bulk change to the whole population bypasses the single-site
		// bookkeeping in commitTraitAt(int); invalidate the compact occupancy
		// index (see IBSPopulation#occupiedSites) rather than trying to patch it
		// up here - it is cheap to rebuild lazily, on demand, since this bulk
		// path is already O(nPopulation)
		invalidateOccupancyIndex();
	}

	/**
	 * Update the count of each trait.
	 * 
	 * @see #traitsCount
	 */
	public void updateTraitCount() {
		Arrays.fill(traitsCount, 0);
		for (int n = 0; n < nPopulation; n++)
			traitsCount[getTraitAt(n)]++;
	}

	/**
	 * Gets the count of each trait.
	 *
	 * @return the array with the numbers of each trait
	 */
	public int[] getTraitsCount() {
		return traitsCount;
	}

	/**
	 * Count the individuals with trait {@code type} among the contacts of the
	 * focal individual {@code me}. Contacts are upstream (in-)neighbours, i.e.
	 * those that can transmit their trait to {@code me}. The number of contacts
	 * is set through {@link IBS#cloContacts} and stored in the reference group
	 * {@link #compGroup}, which is otherwise unused in contact processes.
	 *
	 * <h4>Notes:</h4>
	 * <ol>
	 * <li>In well-mixed populations no sampling is needed: for all contacts the
	 * count derives directly from the trait counts (mass action) and for
	 * {@code k} contacts the count is a hypergeometric random number based on
	 * the trait counts.
	 * <li>In structured populations the contacts are sampled through
	 * {@link IBSGroup#pickAt(int, boolean)} just as for references, i.e. all
	 * upstream neighbours or {@code k} random upstream neighbours (without
	 * replacement).
	 * </ol>
	 *
	 * @param me   the index of the focal individual
	 * @param type the trait to count among the contacts
	 * @return the number of contacts with trait {@code type}
	 */
	public int countContactsAt(int me, int type) {
		if (competition.isType(GeometryType.WELLMIXED)) {
			int nOthers = nPopulation - 1;
			int nType = traitsCount[type];
			if (getTraitAt(me) == type)
				nType--;
			int nContacts = compGroup.getNSamples();
			if (nContacts == IBSGroup.SAMPLING_ALL || nContacts >= nOthers)
				// mass action: in contact with everyone
				return nType;
			return RNGDistribution.Hypergeometric.next(rng.getRNG(), nOthers, nType, nContacts);
		}
		// structured populations: sample contacts among upstream neighbours
		int[] contacts = compGroup.pickAt(me, false);
		int nContacts = compGroup.getNSampled();
		int nType = 0;
		for (int i = 0; i < nContacts; i++)
			if (getTraitAt(contacts[i]) == type)
				nType++;
		return nType;
	}

	@Override
	public void checkState() {
		super.checkState();
		if (vacantIdx < 0)
			return;
		int nPop = 0;
		for (int n = 0; n < nPopulation; n++) {
			if (getTraitAt(n) == vacantIdx)
				continue;
			nPop++;
		}
		if (getPopulationSize() != nPop)
			logAccountingIssue("sum of trait types is ", nPop, getPopulationSize(), "");
	}

	@Override
	protected void checkFitness() {
		super.checkFitness();
		double checkScores = 0.0;
		double[] checkAccuTypeScores = new double[nTraits];
		int[] checkTraitCount = new int[nTraits];
		// scores array may not exist
		for (int n = 0; n < nPopulation; n++) {
			int traitn = getTraitAt(n);
			checkTraitCount[traitn]++;
			double scoren = getScoreAt(n);
			checkScores += scoren;
			checkAccuTypeScores[traitn] += scoren;
		}
		double accScores = 0.0;
		for (int n = 0; n < nTraits; n++) {
			if (checkTraitCount[n] != traitsCount[n])
				logAccountingIssue("trait count of " + module.getTraitName(n) + " is ", checkTraitCount[n],
						traitsCount[n], "");
			if (Math.abs(checkAccuTypeScores[n] - accuTypeScores[n]) > Model.EPS_SMALL)
				logAccountingIssue("accumulated scores of trait " + module.getTraitName(n) + " are ",
						checkAccuTypeScores[n], accuTypeScores[n], "");
			if (n == vacantIdx)
				continue;
			accScores += accuTypeScores[n];
		}
		if (Math.abs(checkScores - accScores) > Model.EPS_SMALL)
			logAccountingIssue("sum of trait scores is ", checkScores, accScores,
					" (" + Formatter.format(accuTypeScores, 8) + ")");
	}

	@Override
	public boolean isMonomorphic() {
		// extinct
		int popSize = getPopulationSize();
		if (popSize == 0)
			return true;
		// monomorphic
		for (int n = 0; n < nTraits; n++) {
			if (n == vacantIdx)
				continue;
			if (traitsCount[n] == popSize)
				return true;
		}
		return false;
	}

	@Override
	public boolean checkConvergence() {
		if (getPopulationSize() == 0)
			// extinction trumps everything
			return true;
		// mutations aren't confined to birth events (see IBS#pickEvent), so a
		// jammed population can still change if mutations or optimizeHomo are active.
		if (mutation.getProbability() > 0.0 || optimizeHomo)
			return false;
		if (isJammed()) {
			String name = module.getName();
			engine.logWarning(
					"Population" + (name != null && !name.isEmpty() ? " of " + name : "")
							+ " at maximum (no death, no competition).");
			return true;
		}
		// death rate > 0 and/or vacant sites
		if (!super.checkConvergence())
			return false;
		// monomorphic stop requested or no ecological events possible
		return module.getMonoStop() || vacantIdx < 0;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Genuinely absorbing only without mutations, and only if jammed or
	 * monomorphic without vacant sites; a monomorphic population with vacant
	 * sites keeps evolving, so a {@code --monostop} halt there is resumable.
	 */
	@Override
	public boolean isAbsorbed() {
		if (getPopulationSize() == 0)
			return true;
		if (mutation.getProbability() > 0.0 || optimizeHomo)
			return false;
		if (isJammed())
			return true;
		if (!super.checkConvergence())
			return false;
		return vacantIdx < 0;
	}

	/**
	 * Check if the population occupies a fully occupied lattice with no death
	 * or competition among present types - a dead end regardless of composition.
	 * <p>
	 * <strong>Note:</strong> relies on the framework's (kin) competition rate,
	 * which some modules only synchronize to a conservative proxy; such modules
	 * should override with a precise, per-type version, e.g.
	 * {@code EcoRSP.IBSPop#isJammed()}, {@code EcoTraits.IBSPop#isJammed()}.
	 *
	 * @return {@code true} if no further ecological events are possible
	 */
	protected boolean isJammed() {
		if (!(vacantIdx >= 0 && traitsCount[vacantIdx] == 0 && module.getMaxDeathRate() <= 0.0))
			return false;
		double[] compRates = module.getCompetitionRates();
		for (int n = 0; n < compRates.length; n++) {
			IBSPopulation<?, ?> pop = module.getSpecies(n).getIBSPopulation();
			if (compRates[n] > 0.0 && pop.getPopulationSize() > 0)
				return false;
		}
		return true;
	}

	@Override
	public boolean isVacantAt(int index) {
		if (vacantIdx < 0)
			return false;
		return getTraitAt(index) == vacantIdx;
	}

	@Override
	public boolean becomesVacantAt(int index) {
		if (vacantIdx < 0)
			return false;
		return traitsNext[index] % nTraits == vacantIdx;
	}

	@Override
	public void commitTraitAt(int me) {
		int newtrait = traitsNext[me];
		int newtype = newtrait % nTraits;
		int oldtype = getTraitAt(me);
		traits[me] = newtrait; // the type may be the same but nevertheless it could have changed
		debugSame = (oldtype == newtype);
		if (debugSame)
			return;
		traitsCount[oldtype]--;
		traitsCount[newtype]++;
		// keep the compact occupancy index (see IBSPopulation#occupiedSites) in
		// sync with this single-site change, in O(1)
		if (vacantIdx >= 0) {
			if (oldtype == vacantIdx)
				trackSiteOccupied(me);
			else if (newtype == vacantIdx)
				trackSiteVacated(me);
		}
	}

	/**
	 * Gets the score of individuals in a population that is monomorphic in trait
	 * {@code type}.
	 * 
	 * @param type the trait type
	 * @return the monomorphic score
	 */
	public double getMonoScore(int type) {
		// for accumulated payoffs this makes only sense with adjustScores, without
		// VACANT and for regular interaction geometries otherwise individuals may
		// have different scores even in homogeneous populations
		if (!playerScoreAveraged && (vacantIdx >= 0 || !interaction.isRegular()))
			return Double.NaN;
		// averaged scores or regular interaction geometries without vacant sites
		double mono = module.getMonoPayoff(type % nTraits);
		if (playerScoreAveraged)
			return mono;
		// max/min doesn't matter; graph must be regular for accumulated scores
		return processScore(mono, interaction.getFeatures().maxOut);
	}

	@Override
	public void getFitnessHistogramData(double[][] bins) {
		int nBins = bins[0].length;
		int maxBin = nBins - 1;
		double map;
		double min = minScore;
		if (isNeutral) {
			map = nBins * 0.5;
			min -= 1.0;
		} else
			map = nBins / (maxScore - min);
		int idx = 0;

		// clear bins
		for (int n = 0; n < bins.length; n++)
			Arrays.fill(bins[n], 0.0);
		int bin;
		for (int n = 0; n < nPopulation; n++) {
			int pane = getTraitAt(n);
			if (pane == vacantIdx)
				continue;
			// this should never hold as VACANT should be the last 'trait'
			if (vacantIdx >= 0 && pane > vacantIdx)
				pane--;
			bin = (int) ((getScoreAt(n) - min) * map);
			// XXX accumulated payoffs are a problem - should rescale x-axis; at least
			// handle gracefully
			bin = Math.max(0, Math.min(maxBin, bin));
			bins[pane][bin]++;
		}
		double norm = 1.0 / nPopulation;
		for (int n = 0; n < nTraits; n++) {
			if (n == vacantIdx)
				continue;
			ArrayMath.multiply(bins[idx++], norm);
		}
	}

	/**
	 * Set the initial trait frequencies in the population. Switches the
	 * initialization type to {@link Init.Type#FREQUENCY}.
	 * 
	 * @param init the initial traits
	 * @return {@code true} if the initialization was successful
	 */
	public boolean setInitialTraits(double[] init) {
		if (init == null || init.length != nTraits)
			return false;
		// switch initialization type to frequencies
		// IBSD calls routine only if frequency is valid key
		this.init.type = Init.Type.FREQUENCY;
		this.init.args = init;
		return true;
	}

	/**
	 * Returns the initial trait(s) of this population in the array {@code init}.
	 * Used by GUI to visualize the initial state of this IBS model.
	 * 
	 * @param inittraits the array for returning the initial trait values
	 * 
	 * @see org.evoludo.simulator.models.DModel#getInitialTraits(int, double[])
	 */
	public void getInitialTraits(double[] inittraits) {
		double iPop = 1.0 / nPopulation;
		for (int n = 0; n < nTraits; n++)
			inittraits[n] = initCount[n] * iPop;
	}

	@Override
	public double[] getMeanTraits(double[] mean) {
		double iPop = 1.0 / nPopulation;
		for (int n = 0; n < nTraits; n++)
			mean[n] = traitsCount[n] * iPop;
		return mean;
	}

	@Override
	public synchronized <T> void getTraitData(T[] colors, ColorMap<T> colorMap) {
		colorMap.translate(traits, colors);
	}

	@Override
	public double[] getMeanFitness(double[] mean) {
		double sum = 0.0;
		for (int n = 0; n < nTraits; n++) {
			if (n == vacantIdx)
				continue;
			sum += accuTypeScores[n];
			// this returns NaN if no traits of type n present
			// -> unfortunately rounding errors, i.e. non-zero accuTypeScores, may result in
			// infinity
			// i.e. meanscores[n] = accuTypeScores[n]/traitCount[n]; fails
			int count = traitsCount[n];
			mean[n] = count == 0 ? Double.NaN : accuTypeScores[n] / count;
		}
		mean[nTraits] = sum / getPopulationSize();
		return mean;
	}

	/**
	 * Gets the traits of all individuals as indices. Those with indices in
	 * {@code [0, nTraits)} denote individuals that have not changed traits since
	 * the previous report, while those in {@code [nTraits, 2*nTraits)} have.
	 * 
	 * @return the traits
	 */
	public String getTraits() {
		return Formatter.format(traits);
	}

	@Override
	public String getTraitNameAt(int idx) {
		return module.getTraitName(traits[idx]);
	}

	@Override
	public String getStatus() {
		StringBuilder status = new StringBuilder();
		double norm = 1.0 / nPopulation;
		String[] names = module.getTraitNames();
		boolean[] active = module.getActiveTraits();
		for (int i = 0; i < nTraits; i++) {
			if (!active[i])
				continue;
			if (status.length() > 0)
				status.append(", ");
			status.append(names[i]).append(": ")
					.append(Formatter.formatPercentFix(traitsCount[i] * norm, 1));
		}
		return status.toString();
	}

	@Override
	public boolean check() {
		boolean doReset = super.check();

		// start allocating memory
		if (traits == null || traits.length != nPopulation) {
			traits = new int[nPopulation];
			traitsNext = new int[nPopulation];
		}
		if (accuTypeScores == null || accuTypeScores.length != nTraits) {
			accuTypeScores = new double[nTraits];
			traitsCount = new int[nTraits];
			initCount = new int[nTraits];
			tmpCount = new int[nTraits];
			tmpTraitScore = new double[nTraits];
			// best-response may require temporary memory - this is peanuts
			tmpScore = new double[nTraits];
			// traitsCount is now allocated but all-zero; it does not reflect an
			// actual configuration until init() runs
			initialized = false;
		}
		maxRate = -1.0;

		// check that current state doesn't contain inactive traits
		boolean[] active = module.getActiveTraits();
		for (int n = 0; n < nTraits; n++) {
			if (!active[n] && traitsCount[n] > 0) {
				doReset = true;
				break;
			}
		}

		return doReset;
	}

	@Override
	boolean checkInteractions(int nGroup) {
		boolean doReset = super.checkInteractions(nGroup);
		if (interaction.isType(GeometryType.WELLMIXED) && !playerScoreAveraged && nGroup > 2) {
			// check if interaction count exceeds integer range
			try {
				int nPop = opponent.getModule().getNPopulation();
				Combinatorics.combinations(nPop - 1, nGroup - 1);
			} catch (ArithmeticException ae) {
				engine.logWarning(
						"accumulated payoffs in mean-field geometry with group interactions exceed max interaction count.\n"
								+
								"    switching to averaged payoffs.");
				setPlayerScoreAveraged(true);
			}
		}
		return doReset;
	}

	@Override
	boolean checkOptimizations() {
		boolean doReset = super.checkOptimizations();
		if (!optimizeMoran)
			return doReset;
		// optimized Moran type processes are incompatible with mutations!
		if (!populationUpdate.isMoran()) {
			optimizeMoran = false;
			engine.logWarning("optimizations require Moran-type updates - disabled.");
			doReset = true;
		} else if (mutation.getProbability() > 0.0) {
			optimizeMoran = false;
			engine.logWarning("optimized Moran-type updates are incompatible with mutations - disabled.");
			doReset = true;
		} else // no need to report both warnings
				// optimized Moran type processes are incompatible with well mixed populations!
		if (interaction.isType(GeometryType.WELLMIXED) ||
				(interaction.isType(GeometryType.HIERARCHY) &&
						((HierarchicalGeometry) interaction).isSubtype(GeometryType.WELLMIXED))) {
			optimizeMoran = false;
			engine.logWarning("optimized Moran-type updates are incompatible with mean-field geometry - disabled.");
			doReset = true;
		}
		return doReset;
	}

	@Override
	protected boolean doAdjustScores() {
		switch (playerScoring) {
			case EPHEMERAL:
				// for ephemeral scoring, scores are never adjusted
			case RESET_ON_CHANGE:
				// if scores are reset only on an actual trait change, scores
				// can never be adjusted
				return false;
			case RESET_ALWAYS:
			default:
				// if resetting scores after every update, scores can be adjusted
				// when interacting all neighbours
				return interGroup.isSampling(IBSGroup.SAMPLING_ALL);
		}
	}

	@Override
	public void init() {
		super.init();
		// the initXxx() methods below (as well as any subclass override that runs
		// further direct trait changes after this super.init()) all set traits
		// directly, bypassing the single-site bookkeeping in commitTraitAt(int);
		// invalidate the compact occupancy index (see IBSPopulation#occupiedSites)
		// rather than trying to patch it up here - it is rebuilt lazily, on
		// demand, and this whole method is already O(nPopulation)
		invalidateOccupancyIndex();
		switch (init.type) {
			case STRIPES:
				initStripes();
				break;

			default:
			case UNIFORM:
				initUniform();
				break;

			case FREQUENCY:
				initFrequency();
				break;

			case MONO:
				initMono();
				break;

			case TEMPERATURE:
			case MUTANT:
				// temperature and uniform initializations differ only on non-regular graphs
				int mutantType = (int) init.args[0] % nTraits;
				int len = init.args.length;
				int residentType;
				if (len > 1)
					residentType = (int) init.args[1] % nTraits;
				else
					residentType = (mutantType + 1) % nTraits;
				boolean[] active = module.getActiveTraits();
				if (!active[mutantType] || !active[residentType]) {
					engine.logWarning("resident/mutant traits disabled - using uniform.");
					initUniform();
					break;
				}
				if (init.type == Init.Type.TEMPERATURE && !interaction.isRegular())
					initTemperature(mutantType, residentType);
				else
					initMutant(mutantType, residentType);
				break;

			case KALEIDOSCOPE:
				initKaleidoscope();
				break;

			case NUMBER:
				initNumber();
				break;
		}
		if (ArrayMath.norm(traitsCount) != nPopulation)
			// fatal does not return control
			engine.fatal("accounting problem (sum of traits " + ArrayMath.norm(traitsCount) + "!=" + nPopulation
					+ ").");
		System.arraycopy(traitsCount, 0, initCount, 0, nTraits);
		maxRate = -1.0;
		initialized = true;
	}

	/**
	 * Initial configuration with uniform trait frequencies of all
	 * <em>active</em> traits.
	 * 
	 * @see IBSD.Init.Type#UNIFORM
	 */
	protected void initUniform() {
		Arrays.fill(traitsCount, 0);
		int nActive = module.getNActive();
		int[] nact = new int[nActive];
		int idx = 0;
		boolean[] active = module.getActiveTraits();
		for (int n = 0; n < nTraits; n++) {
			if (!active[n])
				continue;
			nact[idx++] = n;
		}
		for (int n = 0; n < nPopulation; n++) {
			int aTrait = nact[random0n(nActive)];
			setTraitAt(n, aTrait);
			traitsCount[aTrait]++;
		}
	}

	/**
	 * Randomly place the specified number of each trait. Invalid counts or a
	 * count for a disabled trait trigger uniform initialization instead.
	 *
	 * @see IBSD.Init.Type#NUMBER
	 */
	protected void initNumber() {
		boolean[] active = module.getActiveTraits();
		double total = 0.0;
		if (init.args.length != nTraits) {
			engine.logWarning("number initialization requires one count per trait - using uniform.");
			initUniform();
			return;
		}
		for (int trait = 0; trait < nTraits; trait++) {
			double count = init.args[trait];
			if (!Double.isFinite(count) || count < 0.0 || count > nPopulation
					|| count != Math.floor(count) || (!active[trait] && count > 0.0)) {
				engine.logWarning("invalid or disabled trait count in number initialization - using uniform.");
				initUniform();
				return;
			}
			total += count;
		}
		if (total != nPopulation) {
			engine.logWarning("trait counts do not sum to population size - using uniform.");
			initUniform();
			return;
		}

		Arrays.fill(traitsCount, 0);
		int[] sites = new int[nPopulation];
		for (int n = 0; n < nPopulation; n++)
			sites[n] = n;
		int placed = 0;
		for (int trait = 0; trait < nTraits; trait++) {
			int count = (int) init.args[trait];
			for (int n = 0; n < count; n++) {
				int selected = placed + random0n(nPopulation - placed);
				int site = sites[selected];
				sites[selected] = sites[placed];
				sites[placed++] = site;
				setTraitAt(site, trait);
			}
			traitsCount[trait] = count;
		}
	}

	/**
	 * Initial configuration with trait frequencies as specified in arguments.
	 * 
	 * @see IBSD.Init.Type#FREQUENCY
	 */
	protected void initFrequency() {
		Arrays.fill(traitsCount, 0);
		// different traits active
		boolean[] active = module.getActiveTraits();
		double[] cumFreqs = new double[nTraits];
		cumFreqs[0] = (active[0] ? init.args[0] : 0.0);
		int nInit = init.args.length;
		for (int i = 1; i < nTraits; i++)
			cumFreqs[i] = cumFreqs[i - 1] + (i < nInit && active[i] ? init.args[i] : 0.0);
		double norm = cumFreqs[nTraits - 1];
		if (norm < Model.EPS) {
			engine.logWarning("zero total frequency - using uniform.");
			initUniform();
			return;
		}
		double inorm = 1.0 / norm;
		ArrayMath.multiply(cumFreqs, inorm);

		for (int n = 0; n < nPopulation; n++) {
			int aTrait = -1;
			double aRand = random01();
			for (int i = 0; i < nTraits; i++) {
				if (aRand < cumFreqs[i]) {
					aTrait = i;
					break;
				}
			}
			setTraitAt(n, aTrait);
			traitsCount[aTrait]++;
		}
	}

	/**
	 * Monomorphic initial configuration with specified trait (and frequency in
	 * modules that allow empty sites).
	 * 
	 * @see IBSD.Init.Type#MONO
	 */
	protected void initMono() {
		// initArgs contains the index of the monomorphic trait
		int monoType = (int) init.args[0];
		double monoFreq = 1.0;
		if (vacantIdx >= 0) {
			// if present the second argument indicates the frequency of vacant sites
			// if not use estimate for carrying capacity
			monoFreq = (init.args.length > 1 ? Math.max(0.0, 1.0 - init.args[1])
					: 1.0 - getVacantEstimate(monoType));
		}
		initMono(monoType, monoFreq);
	}

	/**
	 * Estimates the frequency of vacant sites for a monomorphic resident
	 * population from the mean-field equilibrium of the corresponding ODE
	 * system, see {@link ODE#getVacantAtEQ(Discrete, int)}.
	 * <p>
	 * <strong>Note:</strong> this mean-field estimate ignores both the
	 * structure of the population and the characteristic distribution of
	 * residents therein. This method is {@code protected} precisely so that
	 * subclasses can refine the estimate for specific dynamics or structures -
	 * see e.g. {@code EcoMoran.IBSPop#getVacantEstimate(int)} for a
	 * correction tailored to regular graphs.
	 * <p>
	 * <strong>Note:</strong> for multi-species modules the estimate also only
	 * accounts for the resident's own (kin) competition/synergy rate,
	 * {@link org.evoludo.simulator.modules.Module#getCompetitionRate()
	 * Module.getCompetitionRate()}, and ignores cross-species competition or
	 * synergy with any other, currently co-resident species - unlike
	 * {@link ODE#computeEffRates(double[], double[], double[])}, which accounts
	 * for cross-species terms in the full ODE dynamics. This is only logged as
	 * a warning for now; the estimate is not corrected.
	 *
	 * @param type the resident type
	 * @return the estimated frequency of vacant sites
	 */
	protected double getVacantEstimate(int type) {
		double z = ODE.getVacantAtEQ(module, type % nTraits);
		if (Double.isNaN(z)) {
			// no net growth - carrying capacity estimate undefined; default to fully
			// occupied and let the user specify an explicit vacant frequency (see
			// IBSD.Init.Type#MONO/MUTANT/TEMPERATURE)
			engine.logWarning("no net growth - assume fully occupied.");
			return 0.0;
		}
		if (isMultispecies) {
			// carrying capacity estimate ignores cross-species terms (see ODE's
			// computeEffRates) - warn if another co-resident species could actually
			// contribute one
			double[] compRates = module.getCompetitionRates();
			int self = module.getId();
			for (int n = 0; n < compRates.length; n++) {
				if (n == self || compRates[n] == 0.0)
					continue;
				if (module.getSpecies(n).getIBSPopulation().getPopulationSize() > 0) {
					engine.logWarning("carrying capacity estimate ignores cross-species "
							+ "competition/synergy with co-resident species - may be inaccurate.");
					break;
				}
			}
		}
		return z;
	}

	/**
	 * Initialize monomorphic population with trait {@code monoType}.
	 * 
	 * @param monoType the monomorphic trait
	 */
	public void initMono(int monoType) {
		initMono(monoType, 1.0);
	}

	/**
	 * Initialize monomorphic population with trait {@code monoType}. If the module
	 * admits
	 * vacant sites the frequency of individuals with the monomorphic trait is set
	 * to {@code monoFreq}.
	 * 
	 * @param monoType the monomorphic trait
	 * @param monoFreq the frequency of the monomorphic trait
	 */
	public void initMono(int monoType, double monoFreq) {
		monoType = monoType % nTraits;
		if (!module.getActiveTraits()[monoType] || (monoType == vacantIdx && monoFreq < 1.0 - Model.EPS)) {
			engine.logWarning("mono trait " + module.getTraitName(monoType)
					+ (monoType == vacantIdx ? " cannot be vacant" : " is disabled") + " - using uniform.");
			initUniform();
			return;
		}
		Arrays.fill(traitsCount, 0);
		if (monoFreq > 1.0 - Model.EPS) {
			Arrays.fill(traits, monoType);
			traitsCount[monoType] = nPopulation;
			return;
		}

		// monomorphic population with VACANT sites
		int nMono = 0;
		for (int n = 0; n < nPopulation; n++) {
			if (random01() < monoFreq) {
				setTraitAt(n, monoType);
				nMono++;
				continue;
			}
			setTraitAt(n, vacantIdx);
		}
		traitsCount[monoType] = nMono;
		traitsCount[vacantIdx] = nPopulation - nMono;
		// check if population exists
		if (nMono == 0)
			return;
		// relax the monomorphic configuration (ignore monoStop)
		// the actual monomorphic frequency may differ from the requested frequency
		// this is meaningful even for well-mixed populations
		boolean mono = module.getMonoStop();
		module.setMonoStop(false);
		Model model = engine.getModel();
		// update required to calculate scores/fitness
		model.update();
		model.relax();
		module.setMonoStop(mono);
	}

	/**
	 * Monomorphic initial configuration with a single mutant placed in a location
	 * chosen uniformly at random (uniform initialization, cosmic rays).
	 * 
	 * @param mutantType   the mutant trait
	 * @param residentType the resident trait
	 * 
	 * @see IBSD.Init.Type#MUTANT
	 */
	protected void initMutant(int mutantType, int residentType) {
		int loc = -1;
		if (vacantIdx >= 0) {
			double monoFreq = (init.args.length > 2 ? Math.max(0.0, 1.0 - init.args[2])
					: 1.0 - getVacantEstimate(residentType));
			initMono(residentType, monoFreq);
			// check if resident population went extinct or only a single survivor
			if (traitsCount[vacantIdx] < nPopulation - 1) {
				// change trait of random resident to a mutant
				int idx = random0n(getPopulationSize());
				while (idx >= 0) {
					if (isVacantAt(++loc))
						continue;
					idx--;
				}
			}
		} else {
			initMono(residentType);
			// change trait of random resident to a mutant
			loc = random0n(nPopulation);
		}
		FixationData fix = engine.getModel().getFixationData();
		if (fix != null) {
			fix.mutantNode = loc;
			fix.mutantTrait = mutantType;
			fix.residentTrait = residentType;
			fix.initPopSize = -1;
		}
		if (loc < 0)
			return;
		setTraitAt(loc, mutantType);
		traitsCount[residentType]--;
		traitsCount[mutantType]++;
		if (fix != null)
			fix.initPopSize = getPopulationSize();
	}

	/**
	 * Monomorphic initial configuration with a single mutant placed in a random
	 * location chosen with probability proportional to the number of incoming links
	 * (temperature initialization, errors in reproduction). Same as
	 * {@link #initMutant(int, int)} for regular geometries.
	 * 
	 * @param mutantType   the mutant trait
	 * @param residentType the resident trait
	 * 
	 * @see IBSD.Init.Type#TEMPERATURE
	 */
	protected void initTemperature(int mutantType, int residentType) {
		int loc = -1;
		if (vacantIdx >= 0) {
			double monoFreq = (init.args.length > 2 ? Math.max(0.0, 1.0 - init.args[2])
					: 1.0 - getVacantEstimate(residentType));
			initMono(residentType, monoFreq);
			int size = nPopulation - traitsCount[vacantIdx];
			if (size > 1) {
				// pick parent uniformly at random (everyone has the same fitness)
				int idx = random0n(size);
				while (idx >= 0) {
					if (isVacantAt(++loc))
						continue;
					idx--;
				}
			}
		} else {
			initMono(residentType);
			// pick parent uniformly at random (everyone has the same fitness)
			loc = random0n(nPopulation);
		}
		// check if parent valid
		if (loc >= 0) {
			// now pick neighbouring node uniformly at random to place mutant
			// note: regular structures (including well-mixed) do not get here
			int nneighs = competition.out[loc].length;
			if (nneighs == 0)
				// nowhere to place offspring...
				loc = -1;
			else
				loc = competition.out[loc][random0n(nneighs)];
		}
		FixationData fix = engine.getModel().getFixationData();
		if (fix != null) {
			fix.mutantNode = loc;
			fix.mutantTrait = mutantType;
			fix.residentTrait = residentType;
			fix.initPopSize = -1;
		}
		if (loc < 0)
			return;
		if (isVacantAt(loc))
			traitsCount[vacantIdx]--;
		else
			traitsCount[residentType]--;
		traitsCount[mutantType]++;
		setTraitAt(loc, mutantType);
		if (fix != null)
			fix.initPopSize = getPopulationSize();
	}

	/**
	 * Initial configuration that generates evolutionary kaleidoscopes for
	 * deterministic update rules. Whether this is possible and and what kind of
	 * initial configurations are required depends on the module. Hence this method
	 * must be overriden in subclasses that admit kaleidoscopes.
	 * <p>
	 * <strong>Note:</strong> requires the explicit adding of the key
	 * {@link IBSD.Init.Type#KALEIDOSCOPE} for IBS models. For example, add
	 * 
	 * <pre>
	 * if (model instanceof IBSD) {
	 * 	CLOption clo = ((IBSDPopulation) getIBSPopulation()).getInit().clo;
	 * 	clo.addKey(Init.Type.KALEIDOSCOPE);
	 * }
	 * </pre>
	 * 
	 * to
	 * {@code org.evoludo.simulator.modules.Module#adjustCLO(org.evoludo.util.CLOParser)}.
	 * 
	 * @see IBSD.Init.Type#KALEIDOSCOPE
	 */
	protected void initKaleidoscope() {
		engine.logWarning("init 'kaleidoscope': not implemented - using 'uniform'.");
		initUniform();
	}

	/**
	 * Initial configuration with monomorphic stripes of each type to investigate
	 * invasion properties of one trait into another with at least one instance
	 * of all possible pairings.
	 * 
	 * @see IBSD.Init.Type#STRIPES
	 */
	protected void initStripes() {
		// only makes sense for 2D lattices at this point. if not, defaults to uniform
		// random initialization (the only other inittype that doesn't require --init).
		GeometryType type = interaction.getType();
		if (!interaction.isSingle()
				|| !(type == GeometryType.SQUARE
						|| type == GeometryType.SQUARE_NEUMANN
						|| type == GeometryType.SQUARE_MOORE
						|| type == GeometryType.LINEAR)) {
			engine.logWarning("init 'stripes': 2D lattice structures required - using 'uniform'.");
			initUniform();
			return;
		}
		Arrays.fill(traitsCount, 0);
		int nActive = module.getNActive();
		int[] nact = new int[nActive];
		int idx = 0;
		boolean[] active = module.getActiveTraits();
		for (int n = 0; n < nTraits; n++) {
			if (!active[n])
				continue;
			nact[idx++] = n;
		}
		// note: shift first strip by half a width to avoid having a boundary at the
		// edge. also prevents losing one trait interface with fixed boundary
		// conditions. procedure tested for 2, 3, 4, 5 traits
		int nStripes = nActive + 2 * sum(2, nActive - 2);
		int size = (interaction.isType(GeometryType.LINEAR) ? nPopulation
				: (int) Math.sqrt(nPopulation));
		int width = size / nStripes;
		// make first strip wider
		int width2 = (size - (nStripes - 1) * width) / 2;
		fillStripe(0, width2, nact[0]);
		int offset = (nStripes - 1) * width + width2;
		fillStripe(offset, size - offset, nact[0]);
		offset = width2;
		// first all individual traits
		for (int n = 1; n < nActive; n++) {
			fillStripe(offset, width, nact[n]);
			offset += width;
		}
		// second all trait pairs
		int nPasses = Math.max(nActive - 2, 1);
		int incr = 2;
		while (incr <= nPasses) {
			int trait1 = 0;
			int trait2 = incr;
			while (trait2 < nActive) {
				fillStripe(offset, width, nact[trait1++]);
				offset += width;
				fillStripe(offset, width, nact[trait2++]);
				offset += width;
			}
			incr++;
		}
		Arrays.fill(traitsCount, 0);
		for (int n = 0; n < nPopulation; n++)
			traitsCount[getTraitAt(n)]++;
	}

	/**
	 * Helper method to initialize lattice structures with homogeneous stripes of
	 * each trait.
	 * 
	 * @param offset the offset to the start of the stripe
	 * @param width  the width of the stripe
	 * @param trait  the trait of the stripe
	 * 
	 * @see #initStripes()
	 */
	private void fillStripe(int offset, int width, int trait) {
		int size = (int) Math.sqrt(nPopulation);
		for (int i = 0; i < size; i++) {
			Arrays.fill(traits, offset, offset + width, trait);
			offset += size;
		}
	}

	/**
	 * Helper method to determine the number of stripes required so that each
	 * trait shares at least one interface with every other trait:
	 * {@code nStripes = nTraits + 2 * sum(2, nTraits - 2)}. Procedure tested for
	 * {@code 2, 3, 4, 5} traits.
	 * 
	 * @param start the starting trait
	 * @param end   the end trait
	 * @return the number of traits
	 */
	private int sum(int start, int end) {
		if (end < start)
			return 0;
		int sum = 0;
		for (int n = start; n <= end; n++)
			sum += n;
		return sum;
	}

	/**
	 * Type of initial configuration.
	 * 
	 * @see IBSD.Init#clo
	 */
	protected Init init;

	/**
	 * Sets the type of the initial configuration and any accompanying arguments. If
	 * either {@code type} or {@code args} are {@code null} the respective current
	 * setting is preserved.
	 * 
	 * @param init the type and arguments of the initial configuration
	 */
	public void setInit(Init init) {
		this.init = init;
	}

	/**
	 * Gets the type of the initial configuration and its arguments.
	 *
	 * @return the type and arguments of the initial configuration
	 */
	public Init getInit() {
		return init;
	}

	@Override
	public boolean mouseHitNode(int hit, boolean alt) {
		if (hit < 0 || hit >= nPopulation)
			return false; // invalid argument
		int next = getTraitAt(hit);
		boolean[] active = module.getActiveTraits();
		for (int steps = 0; steps < nTraits; steps++) {
			next = Math.floorMod(next + (alt ? -1 : 1), nTraits);
			if (active[next])
				break;
		}
		traitsNext[hit] = next;

		/* this is a trait change - need to adjust scores */
		if (adjustScores) {
			adjustGameScoresAt(hit); // this also commits trait
		} else {
			commitTraitAt(hit);
			// when in doubt, recalculate everything for everyone
			engine.getModel().update();
		}
		engine.fireModelChanged();
		return true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * <strong>Important:</strong> traits must already be restored, including those
	 * of all other species, because lookup tables for scores are not encoded but
	 * recalculated based on the composition of the (opponent) population.
	 */
	@Override
	public boolean restoreFitness(Plist plist) {
		if (!super.restoreFitness(plist))
			return false;
		// must be consistent with encodeFitness(StringBuilder)
		if (!(module instanceof Payoffs))
			return true;
		if (hasLookupTable) {
			// super could not determine sumFitness; the lookup tables still refer to
			// the configuration prior to restoring the traits
			updateScores();
		} else {
			Arrays.fill(accuTypeScores, 0.0);
			for (int n = 0; n < nPopulation; n++) {
				int type = getTraitAt(n);
				if (type == vacantIdx)
					continue;
				accuTypeScores[type] += getScoreAt(n);
			}
		}
		if (vacantIdx >= 0)
			accuTypeScores[vacantIdx] = Double.NaN;
		// the encoded total fitness takes precedence over the recalculated one
		restoreSumFitness(plist);
		return true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * If the occupancy index is valid, only the occupied sites and their traits
	 * are encoded in the order of the index, see {@link #getOccupancyOrder()}.
	 * Otherwise the traits of all sites are encoded.
	 */
	@Override
	public void encodeTraits(StringBuilder plist) {
		plist.append("<key>Traits</key>\n<dict>\n");
		String[] names = module.getTraitNames();
		for (int n = 0; n < nTraits; n++)
			plist.append(Plist.encodeKey(Integer.toString(n), names[n]));
		plist.append("</dict>\n");
		int[] order = getOccupancyOrder();
		if (order == null) {
			plist.append(Plist.encodeKey(CONFIGURATION_KEY, traits));
			return;
		}
		int[] occupants = new int[order.length];
		for (int n = 0; n < order.length; n++)
			occupants[n] = traits[order[n]];
		plist.append("<key>" + OCCUPANTS_KEY + "</key>\n<dict>\n");
		plist.append(Plist.encodeKey(OCCUPANTS_SITES_KEY, order));
		plist.append(Plist.encodeKey(OCCUPANTS_TRAITS_KEY, occupants));
		plist.append("</dict>\n");
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Restores either the traits of all sites or, if only the occupied sites are
	 * encoded, sets all other sites vacant and restores the occupancy index in the
	 * encoded order, see {@link #encodeTraits(StringBuilder)}.
	 */
	@Override
	public boolean restoreTraits(Plist plist) {
		@SuppressWarnings("unchecked")
		List<Integer> config = (List<Integer>) plist.get(CONFIGURATION_KEY);
		if (config != null) {
			if (config.size() != nPopulation)
				return false;
			for (int n = 0; n < nPopulation; n++)
				setTraitAt(n, config.get(n));
			countTraits();
			invalidateOccupancyIndex();
			return true;
		}
		Plist occupants = (Plist) plist.get(OCCUPANTS_KEY);
		if (occupants == null || vacantIdx < 0)
			return false;
		@SuppressWarnings("unchecked")
		List<Integer> sites = (List<Integer>) occupants.get(OCCUPANTS_SITES_KEY);
		@SuppressWarnings("unchecked")
		List<Integer> occupantTraits = (List<Integer>) occupants.get(OCCUPANTS_TRAITS_KEY);
		if (sites == null || occupantTraits == null || sites.size() != occupantTraits.size()
				|| sites.size() > nPopulation)
			return false;
		Arrays.fill(traits, vacantIdx);
		int[] order = new int[sites.size()];
		for (int n = 0; n < order.length; n++) {
			int site = sites.get(n);
			order[n] = site;
			setTraitAt(site, occupantTraits.get(n));
		}
		countTraits();
		restoreOccupancyIndex(order);
		return true;
	}

	/**
	 * Count the number of individuals of each trait, {@link #traitsCount}, from
	 * scratch.
	 */
	private void countTraits() {
		Arrays.fill(traitsCount, 0);
		for (int n = 0; n < nPopulation; n++)
			traitsCount[traits[n] % nTraits]++;
	}
}
