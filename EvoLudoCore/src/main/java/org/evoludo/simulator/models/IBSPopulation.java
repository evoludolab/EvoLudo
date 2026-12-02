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

import java.awt.Color;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.evoludo.math.ArrayMath;
import org.evoludo.math.Combinatorics;
import org.evoludo.math.Functions;
import org.evoludo.math.RNGDistribution;
import org.evoludo.simulator.ColorMap;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.geometries.AbstractGeometry;
import org.evoludo.simulator.geometries.GeometryFeatures;
import org.evoludo.simulator.geometries.GeometryType;
import org.evoludo.simulator.geometries.HierarchicalGeometry;
import org.evoludo.simulator.models.IBS.MigrationType;
import org.evoludo.simulator.models.IBS.ScoringType;
import org.evoludo.simulator.modules.Features;
import org.evoludo.simulator.modules.Features.Payoffs;
import org.evoludo.simulator.modules.Map2Fitness;
import org.evoludo.simulator.modules.Module;
import org.evoludo.simulator.modules.Mutation;
import org.evoludo.simulator.modules.PlayerUpdate;
import org.evoludo.util.Formatter;
import org.evoludo.util.Plist;

/**
 * The core class for individual based simulations. Manages the population,
 * including keeping track of the payoffs and fitness of individuals.
 * <p>
 * <strong>Note:</strong> traits cannot be handled here because they are
 * represented by {@code int}s in discrete models but {@code double}s in
 * continuous models.
 * 
 * @param <M> the module type controlling the population dynamics
 * @param <P> the concrete population type used as opponent reference
 * 
 * @author Christoph Hauert
 * 
 * @see IBSDPopulation
 * @see IBSMCPopulation
 * @see IBSCPopulation
 */
public abstract class IBSPopulation<M extends Module<?>, P extends IBSPopulation<?, ?>> {

	/**
	 * The pacemaker of all models. Interface with the outside world.
	 */
	protected EvoLudo engine;

	/**
	 * The module associated with this population.
	 */
	protected M module;

	/**
	 * Convenience field for static modules to avoid casts.
	 */
	protected Features.Static staticmodule;

	/**
	 * Gets the module associated with this population.
	 * 
	 * @return the module associated with this population
	 */
	public M getModule() {
		return module;
	}

	/**
	 * The interaction partner/opponent of this population
	 * {@code opponent.getModule()==getModule().getOpponent()}. In intra-species
	 * interactions {@code opponent==this}. Convenience field.
	 */
	protected P opponent;

	/**
	 * The shared random number generator to ensure reproducibility of results.
	 * 
	 * @see EvoLudo#getRNG()
	 */
	protected RNGDistribution rng;

	/**
	 * Flag to indicate whether the model entertains multiple species, i.e.
	 * {@code nSpecies&gt;1}. Convenience field. Reduces calls to {@link Module}.
	 */
	protected boolean isMultispecies = false;

	/**
	 * The population update.
	 */
	PopulationUpdate populationUpdate;

	/**
	 * Creates a population of individuals for IBS simulations.
	 * 
	 * @param engine the pacemaker for running the model
	 * @param module the module that defines the game
	 */
	@SuppressWarnings("unchecked")
	protected IBSPopulation(EvoLudo engine, M module) {
		this.engine = engine;
		opponent = (P) this;
		this.module = module;
		// initialize helper variables
		nTraits = module.getNTraits();
		vacantIdx = module.getVacantIdx();

		// get shared random number generator
		rng = engine.getRNG();
		isMultispecies = (module.getNSpecies() > 1);

		interGroup = new IBSGroup(rng);
		compGroup = new IBSGroup(rng);
		populationUpdate = new PopulationUpdate((IBS) engine.getModel());
	}

	/**
	 * Set the interaction partner/opponent of this population.
	 * 
	 * @param opponent the interaction partner/opponent
	 */
	@SuppressWarnings("unchecked")
	public void setOpponentPop(IBSPopulation<?, ?> opponent) {
		this.opponent = (opponent == null) ? (P) this : (P) opponent;
	}

	/**
	 * Gets the status of the as a formatted string. This is typically used in the
	 * GUI to summarize the progress of the model.
	 * 
	 * @return the status of the population
	 */
	public abstract String getStatus();

	/**
	 * Prior to a synchronous update step the current state must be duplicated in
	 * preparation for processing the next step.
	 * 
	 * @see #commitTraits()
	 */
	public abstract void prepareTraits();

	/**
	 * After a synchronous update step the new state must be copied back to become
	 * the current state.
	 * 
	 * @see #prepareTraits()
	 */
	public abstract void commitTraits();

	/**
	 * The change of a trait of the player at {@code index} is stored in a
	 * temporary variable and must be committed before proceeding.
	 * 
	 * @param index the index of the player that needs to have its new trait
	 *              committed
	 */
	public abstract void commitTraitAt(int index);

	/**
	 * Check if individuals with index <code>a</code> and index <code>b</code> have
	 * the same traits.
	 *
	 * @param a the index of first individual
	 * @param b the index of second individual
	 * @return <code>true</code> if the two individuals have the same traits
	 */
	public abstract boolean haveSameTrait(int a, int b);

	/**
	 * Check if individual with index <code>a</code> has switched traits.
	 * <p>
	 * <strong>Note:</strong> this test is only meaningful before trait are
	 * committed.
	 * 
	 * @param a index of individual
	 * @return <code>true</code> if trait remained unchanged
	 * 
	 * @see #commitTraitAt(int)
	 */
	public abstract boolean isSameTrait(int a);

	/**
	 * Swap traits of individuals with index <code>a</code> and index
	 * <code>b</code>.
	 * <p>
	 * <strong>Note:</strong> the traits still need to be committed.
	 *
	 * @param a the index of first individual
	 * @param b the index of second individual
	 * 
	 * @see #commitTraitAt(int)
	 */
	protected abstract void swapTraits(int a, int b);

	/**
	 * Play a pairwise interaction with the individuals in {@code group}.
	 * 
	 * @param group the group of individuals interacting in pairs
	 */
	public abstract void playPairGameAt(IBSGroup group);

	/**
	 * Play a group interaction with the individuals in {@code group}.
	 * 
	 * @param group the group of interacting individuals
	 */
	public abstract void playGroupGameAt(IBSGroup group);

	/**
	 * Adjusts scores of focal individual with index <code>me</code> and its
	 * neighbors after <code>me</code> changed trait. Only works if
	 * <code>adjustScores==true</code>.
	 * <p>
	 * <strong>Important:</strong> new trait must not yet have been committed.
	 *
	 * @param me the index of the focal individual
	 */
	public abstract void adjustPairGameScoresAt(int me);

	/**
	 * Counterpart of {@link #playGroupGameAt(IBSGroup)}, {@link #playGameAt(int)}
	 * and/or {@link #playGameSyncAt(int)}. Removes the payoffs of group
	 * interactions.
	 *
	 * @param group the interaction group
	 */
	public abstract void yalpGroupGameAt(IBSGroup group);

	/**
	 * Adjust score of individual with index {@code index} from {@code before} to
	 * {@code after} and update all applicable helper variables, e.g.
	 * {@code sumFitness}.
	 * <p>
	 * <strong>Important:</strong> Use only to adjust scores of individuals that did
	 * <em>not</em> change trait.
	 * 
	 * @param index  the index of the individual
	 * @param before the score before adjustments
	 * @param after  the score after adjustments
	 */
	public abstract void adjustScoreAt(int index, double before, double after);

	/**
	 * Adjust score of individual with index {@code index} by {@code adjust} and
	 * update all applicable helper variables, e.g. {@code sumFitness}.
	 * 
	 * @param index  the index of the individual
	 * @param adjust the score adjustment
	 */
	public abstract void adjustScoreAt(int index, double adjust);

	/**
	 * Best-response update.
	 * 
	 * <h3>Important:</h3>
	 * <ol>
	 * <li>The array <code>group</code> is untouchable because it may refer to the
	 * population structure. Any change would also permanently change the structure.
	 * <li>The best-response update must be implemented in subclasses that override
	 * this method. By default throws an error.
	 * <li>Instead of overriding the method, subclasses may remove
	 * {@link PlayerUpdate.Type#BEST_RESPONSE} from
	 * {@link org.evoludo.simulator.modules.PlayerUpdate#clo PlayerUpdate#clo}.
	 * </ol>
	 * 
	 * @param me    the index of individual to update
	 * @param group the array with indices of reference group
	 * @param size  the size of the reference group
	 * @return <code>true</code> if trait changed (signaling score needs to be
	 *         reset)
	 */
	public boolean updatePlayerBestResponse(int me, int[] group, int size) {
		throw new UnsupportedOperationException("Best-response dynamics ill defined!");
	}

	/**
	 * For deterministic updating with multiple traits (more than two), it must
	 * be specified which trait is the preferred one.
	 * <p>
	 * <strong>Summary:</strong> does 'me' prefer 'sample' over 'best'?
	 *
	 * @param me     the index of the focal individual
	 * @param best   the index of the best performing individual
	 * @param sample the index of the sample type
	 * @return <code>true</code> if <code>sample</code> is preferred over
	 *         <code>best</code>
	 */
	public abstract boolean preferredPlayerBest(int me, int best, int sample);

	/**
	 * Check if site with index <code>index</code> is occupied by an individual or
	 * vacant.
	 * <p>
	 * <strong>Note:</strong> Assumes that trait <em>are</em> committed.
	 * 
	 * @param index the index of the individual/site to check
	 * @return <code>true</code> if site <code>index</code> is vacant
	 */
	public boolean isVacantAt(int index) {
		return false;
	}

	/**
	 * Check if site with index <code>index</code> will become vacant in this time
	 * step.
	 * <p>
	 * <strong>Note:</strong> Assumes that trait <em>are not</em> committed.
	 *
	 * @param index the index of the individual/site to check
	 * @return <code>true</code> if site <code>index</code> will become vacant
	 */
	public boolean becomesVacantAt(int index) {
		return false;
	}

	/**
	 * Check if population is monomorphic.
	 * <p>
	 * <strong>Note:</strong> In models that admit vacant sites this does not imply
	 * a homogeneous (or absorbing) state of the population. Without vacant sites
	 * monomorphic states are absorbing, at least in the absence of mutations.
	 * 
	 * @return {@code true} if population is monomorphic
	 * 
	 * @see org.evoludo.simulator.modules.Discrete#cloMonoStop Discrete.cloMonoStop
	 */
	public boolean isMonomorphic() {
		return false;
	}

	/**
	 * Check if population has converged. By default {@code true} if population is
	 * monomorphic and no (zero) mutations. However, different implementations may
	 * have different criteria for convergence.
	 * <p>
	 * <strong>Note:</strong> This tends to be less restrictive than reaching an
	 * absorbing state. Typically convergence is used as a criterion to abort
	 * simulations.
	 *
	 * @return {@code true} if converged.
	 */
	public boolean checkConvergence() {
		return isMonomorphic() && mutation.getProbability() <= 0.0 && !optimizeHomo;
	}

	/**
	 * Check if the population has reached a genuinely absorbing state that no
	 * parameter change can escape without a full reset. Unlike
	 * {@link #checkConvergence()}, this excludes halts merely requested through
	 * {@code --monostop} - those remain resumable, exactly like
	 * {@code --timestop}, see {@link IBSDPopulation#isAbsorbed()}.
	 *
	 * @return {@code true} if no further dynamics are possible
	 */
	public boolean isAbsorbed() {
		return checkConvergence();
	}

	/**
	 * Backing field for {@link #isInitialized()}. Defaults to {@code true};
	 * subclasses with vacancy-like content must manage it themselves, see there.
	 */
	protected boolean initialized = true;

	/**
	 * Check if the population's trait/state data reflects an actual, fully
	 * initialized configuration, i.e. whether {@link #init()} has completed at
	 * least once since the population's structure was last (re)allocated in
	 * {@link #check()}.
	 * <p>
	 * <strong>Note:</strong> {@link #check()} can run more than once (e.g. once
	 * explicitly and once more as part of {@link org.evoludo.simulator.EvoLudo
	 * EvoLudo}'s reset sequence) before {@link #init()} gets a chance to run in
	 * between; a freshly (re)allocated population then looks structurally
	 * consistent even though its content (e.g. trait counts) is not yet
	 * meaningful, and {@link #checkConvergence()} must not be trusted on it.
	 * Declared here, rather than in an individual subclass, because any
	 * population admitting vacant sites - {@link IBSDPopulation} as well as
	 * {@link IBSCPopulation}/{@link IBSMCPopulation} - is
	 * equally at risk. Subclasses that maintain such content are responsible
	 * for clearing {@link #initialized} where they (re)allocate it in
	 * {@link #check()}, and setting it again at the end of their {@link #init()}.
	 *
	 * @return {@code true} if the population has been initialized
	 */
	public boolean isInitialized() {
		return initialized;
	}

	/**
	 * The update type of players. Convenience field.
	 * 
	 * @see Module#getPlayerUpdate()
	 */
	PlayerUpdate playerUpdate;

	/**
	 * The index of vacant sites or {@code -1} if module does not support vacancies.
	 * Convenience field.
	 * 
	 * @see Module#getVacantIdx()
	 */
	protected int vacantIdx = -1;

	/**
	 * Compact index of the sites that are currently occupied, i.e. not vacant.
	 * Enables drawing a uniformly random occupied individual in O(1) in
	 * {@link #pickFocalSkipVacant()}/{@link #pickFocalSkipVacant(int)} instead of
	 * scanning the population. Only the first {@link #getPopulationSize()}
	 * entries are valid; the remainder is stale. Left {@code null} while
	 * {@link #vacantIdx} is negative, since it is never consulted in that case.
	 */
	private int[] occupiedSites;

	/**
	 * Inverse of {@link #occupiedSites}: for an occupied site {@code n},
	 * {@code siteToOccupied[n]} is its position in {@link #occupiedSites}. Stale
	 * for vacant sites. Needed to locate an arbitrary, previously occupied site
	 * within {@link #occupiedSites} in O(1) - both to remove it in
	 * {@link #trackSiteVacated(int)} and to exclude it in
	 * {@link #pickFocalSkipVacant(int)} - since neither operation can afford to
	 * search for it.
	 */
	private int[] siteToOccupied;

	/**
	 * {@code true} if {@link #occupiedSites}/{@link #siteToOccupied} correctly
	 * reflect the current occupancy of the population. Individual (asynchronous)
	 * changes to a single site keep the index in sync incrementally, in O(1), via
	 * {@link #trackSiteOccupied(int)}/{@link #trackSiteVacated(int)} and leave it
	 * valid. Bulk changes that bypass those two methods - initialisation and
	 * synchronous population updates - instead invalidate the index via
	 * {@link #invalidateOccupancyIndex()}; it is then rebuilt from scratch,
	 * lazily, the next time it is consulted.
	 */
	private boolean occupancyIndexValid = false;

	/**
	 * Mark the compact occupancy index ({@link #occupiedSites}) as stale. Must be
	 * called by subclasses whenever sites may have changed occupancy in bulk,
	 * bypassing {@link #trackSiteOccupied(int)}/{@link #trackSiteVacated(int)}
	 * (e.g. initialisation or synchronous updates). Cheap and harmless to call
	 * unconditionally, including while {@link #vacantIdx} is negative.
	 */
	protected final void invalidateOccupancyIndex() {
		occupancyIndexValid = false;
	}

	/**
	 * Rebuild {@link #occupiedSites}/{@link #siteToOccupied} from scratch by
	 * scanning the entire population once, using {@link #isVacantAt(int)}.
	 * Called lazily, at most once per bulk change, the next time an occupied
	 * individual is drawn while the index is stale.
	 */
	private void rebuildOccupancyIndex() {
		if (occupiedSites == null || occupiedSites.length != nPopulation) {
			occupiedSites = new int[nPopulation];
			siteToOccupied = new int[nPopulation];
		}
		int nOccupied = 0;
		for (int n = 0; n < nPopulation; n++) {
			if (isVacantAt(n))
				continue;
			siteToOccupied[n] = nOccupied;
			occupiedSites[nOccupied] = n;
			nOccupied++;
		}
		occupancyIndexValid = true;
	}

	/**
	 * The key for encoding the traits of all sites, including vacant ones. Used
	 * instead of {@link #OCCUPANTS_KEY} if the occupancy index is invalid or if
	 * there are no vacant sites.
	 */
	protected static final String CONFIGURATION_KEY = "Configuration";

	/**
	 * The key for encoding the occupied sites, in the order of the occupancy
	 * index, together with their traits.
	 *
	 * @see #getOccupancyOrder()
	 * @see #restoreOccupancyIndex(int[])
	 */
	protected static final String OCCUPANTS_KEY = "Occupants";

	/**
	 * The key for encoding the sites in {@link #OCCUPANTS_KEY}.
	 */
	protected static final String OCCUPANTS_SITES_KEY = "Sites";

	/**
	 * The key for encoding the traits in {@link #OCCUPANTS_KEY}.
	 */
	protected static final String OCCUPANTS_TRAITS_KEY = "Traits";

	/**
	 * Get the occupied sites in the order of the occupancy index
	 * ({@link #occupiedSites}). The order depends on the history of the
	 * population and determines which individual is picked for a given random
	 * number. Hence, encoding the configuration in this order allows restored
	 * states to continue exactly as the original run. If the index is stale, it
	 * gets rebuilt in site order from scratch when consulted next, which requires
	 * no particular order of the encoded configuration.
	 *
	 * @return the occupied sites in the order of the occupancy index or
	 *         {@code null} if the population has no vacant sites or the index is
	 *         stale
	 *
	 * @see #restoreOccupancyIndex(int[])
	 */
	protected int[] getOccupancyOrder() {
		if (vacantIdx < 0 || !occupancyIndexValid)
			return null;
		return Arrays.copyOf(occupiedSites, getPopulationSize());
	}

	/**
	 * Restore the occupancy index ({@link #occupiedSites}) from the occupied
	 * {@code sites} in the order of the original index. Must be called after the
	 * traits, and hence the population size, are restored.
	 *
	 * @param sites the occupied sites in the order of the occupancy index
	 *
	 * @see #getOccupancyOrder()
	 */
	protected void restoreOccupancyIndex(int[] sites) {
		if (occupiedSites == null || occupiedSites.length != nPopulation) {
			occupiedSites = new int[nPopulation];
			siteToOccupied = new int[nPopulation];
		}
		for (int n = 0; n < sites.length; n++) {
			occupiedSites[n] = sites[n];
			siteToOccupied[sites[n]] = n;
		}
		occupancyIndexValid = true;
	}

	/**
	 * Record that site <code>index</code>, previously vacant, just became
	 * occupied, keeping {@link #occupiedSites} in O(1) sync. Harmless no-op while
	 * the index is currently stale, since it will be rebuilt from scratch before
	 * it is next consulted.
	 * <p>
	 * Must be called after the population count already reflects this site's new
	 * (occupied) status, e.g. after {@code traitsCount} has been updated, since
	 * {@link #getPopulationSize()} is used to locate the new entry's slot.
	 *
	 * @param index the site that became occupied
	 */
	protected final void trackSiteOccupied(int index) {
		if (!occupancyIndexValid)
			return;
		// getPopulationSize() already includes index, so its last valid slot,
		// 0-based, is exactly getPopulationSize()-1
		int pos = getPopulationSize() - 1;
		siteToOccupied[index] = pos;
		occupiedSites[pos] = index;
	}

	/**
	 * Record that site <code>index</code>, previously occupied, just became
	 * vacant, keeping {@link #occupiedSites} in O(1) sync by moving the last
	 * occupied entry into the freed slot. Harmless no-op while the index is
	 * currently stale, since it will be rebuilt from scratch before it is next
	 * consulted.
	 * <p>
	 * Must be called after the population count already reflects this site's new
	 * (vacant) status, e.g. after {@code traitsCount} has been updated, since
	 * {@link #getPopulationSize()} is used to locate the vacated slot.
	 *
	 * @param index the site that became vacant
	 */
	protected final void trackSiteVacated(int index) {
		if (!occupancyIndexValid)
			return;
		int pos = siteToOccupied[index];
		// getPopulationSize() already excludes index, so the slot of the last
		// remaining occupied entry, 0-based, is exactly getPopulationSize()
		int last = occupiedSites[getPopulationSize()];
		occupiedSites[pos] = last;
		siteToOccupied[last] = pos;
	}

	/**
	 * The number of traits in module. Convenience field.
	 *
	 * @see Module#getNTraits()
	 */
	protected int nTraits = -1;

	/**
	 * Gets the formatted name of the trait of the individual at site {@code index}.
	 * 
	 * @param index the index of the
	 * @return the string describing the trait
	 */
	public abstract String getTraitNameAt(int index);

	/**
	 * The geometry of the interaction graph.
	 */
	protected AbstractGeometry interaction;

	/**
	 * Gets the interaction geometry.
	 * 
	 * @return the interaction geometry
	 */
	public AbstractGeometry getInteractionGeometry() {
		return interaction;
	}

	/**
	 * Reference to the interaction group.
	 */
	protected IBSGroup interGroup;

	/**
	 * Gets the interaction group.
	 * 
	 * @return the interaction group
	 */
	public IBSGroup getInterGroup() {
		return interGroup;
	}

	/**
	 * The geometry of the competition graph.
	 */
	protected AbstractGeometry competition;

	/**
	 * The requested competition geometry if it has no population size in common
	 * with the interaction geometry. In that case the interaction geometry is used
	 * for competition as well, while the requested geometry is retained such that
	 * subsequent checks and re-parsing of the options do not mistake the fallback
	 * for a change. {@code null} if no fallback is in effect.
	 *
	 * @see #checkGeometry()
	 */
	AbstractGeometry rejectedCompetition;

	/**
	 * The most recent adjustment of the population size to the geometries, or
	 * {@code null} if none. Used to avoid repeating warnings when the same options
	 * are re-applied.
	 *
	 * @see #warnSize(int)
	 */
	private String sizeAdjustment = null;

	/**
	 * Get the competition geometry as requested, i.e. ignoring a fallback to the
	 * interaction geometry because of incompatible population sizes.
	 *
	 * @return the requested competition geometry
	 *
	 * @see #rejectedCompetition
	 */
	AbstractGeometry getRequestedCompetition() {
		return rejectedCompetition != null ? rejectedCompetition : competition;
	}

	/**
	 * Set the requested competition geometry. Clears any fallback to the
	 * interaction geometry, which is reconsidered in the next
	 * {@link #checkGeometry()}.
	 *
	 * @param geometry the requested competition geometry
	 */
	void setRequestedCompetition(AbstractGeometry geometry) {
		competition = geometry;
		rejectedCompetition = null;
	}

	/**
	 * Gets the competition geometry.
	 * 
	 * @return the competition geometry
	 */
	public AbstractGeometry getCompetitionGeometry() {
		return competition;
	}

	/**
	 * Reference to the competition/reference/model group.
	 */
	protected IBSGroup compGroup;

	/**
	 * Gets the competition/reference/model group.
	 * 
	 * @return the competition/reference/model group
	 */
	public IBSGroup getCompGroup() {
		return compGroup;
	}

	/**
	 * Gets the population update.
	 * 
	 * @return the population update
	 */
	public PopulationUpdate getPopulationUpdate() {
		return populationUpdate;
	}

	/**
	 * Sets the population update.
	 * 
	 * @param populationUpdate the population update
	 */
	public void setPopulationUpdate(PopulationUpdate populationUpdate) {
		this.populationUpdate = populationUpdate;
	}

	/**
	 * Flag to indicate whether player scores are averaged (default) or accumulated.
	 * 
	 * @see IBS#cloAccumulatedScores
	 */
	protected boolean playerScoreAveraged = true;

	/**
	 * Flag to indicate whether scores are reset whenever a player adopts the
	 * trait of another (default) or only if an actual change of trait occurred.
	 * 
	 * @see IBS#cloScoringType
	 */
	protected ScoringType playerScoring = ScoringType.NONE;

	/**
	 * The type of migration.
	 */
	protected MigrationType migrationType = MigrationType.NONE;

	/**
	 * The probability of migration, indexed by trait. A single entry applies to
	 * all traits (cycled with modulo indexing, see {@link #getMigrationProb(int)}
	 * - only relevant for {@link IBS.MigrationType#DIFFUSION} on ecological
	 * (vacancy) population updates, where different traits can migrate at
	 * different rates, see {@code IBSDPopulation}.
	 */
	protected double[] pMigration = { 0.0 };

	/**
	 * Conveninece variable to store cumulative probability distributions for
	 * replicator updating.
	 * 
	 * @see #updatePlayerAt(int)
	 */
	private double[] cProbs;

	/**
	 * The array of individual fitness values.
	 * 
	 * @see #scores
	 * @see Map2Fitness
	 */
	protected double[] fitness;

	/**
	 * The absolute minimum fitness in the population. Convenience field used for
	 * fitness based picking of focal individuals or for the GUI for scaling graphs.
	 */
	protected double minFitness = Double.MAX_VALUE;

	/**
	 * The absolute maximum fitness in the population. Convenience field used for
	 * fitness based picking of focal individuals or for the GUI for scaling graphs.
	 */
	protected double maxFitness = -Double.MAX_VALUE;

	/**
	 * The total fitness of the population. Convenience field used for fitness
	 * based picking of focal individuals or for the GUI for scaling graphs.
	 */
	protected double sumFitness = -1.0;

	/**
	 * Gets the total fitness of the population.
	 * 
	 * @return the total fitness
	 */
	public double getTotalFitness() {
		return sumFitness;
	}

	/**
	 * The array of individual scores.
	 * 
	 * @see #fitness
	 * @see Map2Fitness
	 */
	protected double[] scores;

	/**
	 * The absolute minimum score in the population. Even though largely replaced by
	 * {@link #minFitness} in simulations it remains a useful and often more
	 * intuitive quantity than fitness when visualizing results in the GUI.
	 * Convenience field.
	 */
	protected double minScore = Double.MAX_VALUE;

	/**
	 * The absolute maximum score in the population. Even though largely replaced by
	 * {@link #maxFitness} in simulations it remains a useful and often more
	 * intuitive quantity than fitness when visualizing results in the GUI.
	 * Convenience field.
	 */
	protected double maxScore = -Double.MAX_VALUE;

	/**
	 * Array to hold scores of individuals during payoff calculations.
	 */
	protected double[] groupScores;

	/**
	 * Array to hold scores of individuals during payoff calculations for small
	 * groups (not all neighbours).
	 */
	protected double[] smallScores;

	/**
	 * The array of individual interaction counts.
	 */
	protected int[] interactions;

	/**
	 * The array of individual tags counts. This can be used to trace ancestry.
	 * <p>
	 * <strong>Note:</strong> {@code null} unless requested with the command line
	 * option {@code --tags}, see {@link IBS#cloTags}, to save memory as well as
	 * the memory accesses on the hot path in {@link #updateFromModelAt(int, int)}.
	 */
	protected double[] tags;

	/**
	 * Flag to indicate whether tags are tracked, see {@link IBS#cloTags}.
	 */
	protected boolean useTags = false;

	/**
	 * Request tracking of individual tags to trace ancestry.
	 *
	 * @param use {@code true} to request tracking of tags
	 *
	 * @see IBS#cloTags
	 */
	public void setUseTags(boolean use) {
		useTags = use;
	}

	/**
	 * Optimization: Number of interactions in well-mixed populations for update
	 * rules that take advantage of {@link IBSDPopulation#updateMixedScores()}.
	 * {@code nMixedInter} is calculated ahead of time in {@link #check()}.
	 */
	protected int nMixedInter = -1;

	/**
	 * Optimization: the lookup table for scores in well-mixed populations.
	 */
	protected double[] typeScores;

	/**
	 * Optimization: the lookup table for fitness in well-mixed populations.
	 */
	protected double[] typeFitness;

	/**
	 * The size of the population. Convenience field to reduce calls to module.
	 */
	protected int nPopulation = 1000;

	/**
	 * The map converting scores to fitness and vice versa. Convenience field to
	 * reduce calls to module.
	 */
	protected Map2Fitness map2fit;

	/**
	 * Optimization: Flag to indicate whether adjusting instead of recalculating
	 * scores is possible.
	 * 
	 * <h3>Notes:</h3>
	 * <ol>
	 * <li>Adjusting scores is only feasible if all individuals have a fixed number
	 * of interactions. For example, if all individuals always interact with all
	 * their neighbours, see {@link IBSGroup#SAMPLING_ALL}. The only exception
	 * are well-mixed populations, {@link GeometryType#WELLMIXED}. With continuous
	 * traits all possible encounters would need to be considered, which is
	 * computationally not feasible. In contrast, for discrete traits separate
	 * calculations to determine the scores of each trait type are possible.
	 * <li>With random interactions the scores of individuals are based on variable
	 * sets of interaction partners and their numbers of interactions may vary.
	 * </ol>
	 * 
	 * @see IBSGroup#SAMPLING_ALL
	 */
	protected boolean adjustScores;

	/**
	 * Optimization: Flag to indicate whether lookup tables can be used.
	 */
	protected boolean hasLookupTable;

	/**
	 * Flag to indicate whether dynamic is neutral, i.e. no selection acting on the
	 * different traits. The dynamic is considered neutral if
	 * <code>{@link #maxScore}-{@link #minScore}&lt;1e-8</code>.
	 */
	protected boolean isNeutral;

	/**
	 * Optimization: The index of the individual that currently holds the maximum
	 * score. This allows more efficient fitness based picking.
	 * 
	 * @see #pickFitFocalIndividual()
	 * @see #pickFitFocalIndividual(int)
	 */
	protected int maxEffScoreIdx = -1;

	/**
	 * Perform synchronous migration.
	 * 
	 * @return the number of migrants
	 */
	public int doSyncMigration() {
		// number of migratory events
		int nMigrants = 0;
		switch (migrationType) {
			case NONE:
				break;
			case BIRTH_DEATH:
				nMigrants = nextBinomial(getMaxMigrationProb(), nPopulation);
				for (int n = 0; n < nMigrants; n++)
					doBirthDeathMigration();
				break;
			case DEATH_BIRTH:
				nMigrants = nextBinomial(getMaxMigrationProb(), nPopulation);
				for (int n = 0; n < nMigrants; n++)
					doDeathBirthMigration();
				break;
			case DIFFUSION:
				nMigrants = nextBinomial(getMaxMigrationProb(), nPopulation);
				for (int n = 0; n < nMigrants; n++)
					doDiffusionMigration();
				break;
			default: // should never get here
				throw new UnsupportedOperationException("Unknown migration type (" + migrationType + ")");
		}
		return nMigrants;
	}

	/**
	 * Perform asynchronous migration.
	 *
	 * @return the number of elapsed realtime units
	 */
	public int doMigration() {
		switch (migrationType) {
			case NONE:
				break;
			case BIRTH_DEATH:
				doBirthDeathMigration();
				break;
			case DEATH_BIRTH:
				doDeathBirthMigration();
				break;
			case DIFFUSION:
				doDiffusionMigration();
				break;
			default: // should never get here
				throw new UnsupportedOperationException("Unknown migration type (" + migrationType + ")");
		}
		return 1;
	}

	/**
	 * Perform diffusion migration, which is implemented as two players swap their
	 * locations while leaving their respective neighbourhood structure untouched.
	 */
	public void doDiffusionMigration() {
		int migrant = random0n(nPopulation);
		if (rejectMigrant(migrant))
			return;
		// migrant swaps places with random neighbor
		int[] myNeighs = interaction.out[migrant];
		int aNeigh = myNeighs[random0n(interaction.kout[migrant])];
		swapSitesAt(migrant, aNeigh);
	}

	/**
	 * Gets the migration rate of the individual at {@code idx}. Only populations
	 * with discrete traits distinguish rates by individual (see
	 * {@link IBSDPopulation#getMigrationAt(int)}); the default implementation
	 * returns {@link #getMigrationProb(int) getMigrationProb(0)}, i.e. the same,
	 * single rate for everyone - correct since {@link #pMigration} is only ever
	 * set to more than one entry for discrete-trait modules (see
	 * {@code IBS#cloMigration}).
	 *
	 * @param idx the index of the individual
	 * @return the migration rate of the individual
	 */
	protected double getMigrationAt(int idx) {
		return getMigrationProb(0);
	}

	/**
	 * Thin a proposed migration event by the migration rate of {@code migrant}
	 * (see {@link #getMigrationAt(int)}), relative to the largest rate across
	 * all traits ({@link #getMaxMigrationProb()}) used to decide whether/how
	 * often a migration event is attempted at all in the first place - so that
	 * traits with a smaller rate than the maximum migrate correspondingly less
	 * often. Skipped whenever only a single, trait-independent rate is set (the
	 * common case), to avoid perturbing the random number sequence and hence
	 * the reproducibility of seeded runs that do not use this feature.
	 *
	 * @param migrant the index of the proposed migrant
	 * @return {@code true} if the proposed migration event should be rejected
	 */
	protected boolean rejectMigrant(int migrant) {
		return pMigration.length > 1
				&& random01() * getMaxMigrationProb() > getMigrationAt(migrant);
	}

	/**
	 * Swap the individuals in locations {@code a} and {@code b} - the only path
	 * for doing so; both the generic framework (diffusive migration, see
	 * {@link #doDiffusionMigration()}) and modules with custom ecological
	 * updates that swap sites (e.g. {@code EcoRSP}, {@code EcoTraits}) route
	 * through here.
	 *
	 * @param a the index of the first individual
	 * @param b the index of the second individual
	 */
	protected void swapSitesAt(int a, int b) {
		swapTraits(a, b); // trait changed; still needs to be committed
		// fitness accounting:
		// synchronous: no need to worry about fitness - this is determined afterwards
		// asynchronous:
		// - if interactions are random (payoffs are accumulated), simply take the
		// scores along
		// - if interactions are with all neighbors (payoffs are adjusted) we need to
		// recalculate the payoffs
		if (scores == null || populationUpdate.isSynchronous()) {
			// module has no payoffs - nothing further to keep in sync, see check()
			// or synchronous update - no need to worry about scores, determined afterwards
			commitTraitAt(a);
			commitTraitAt(b);
			return;
		}
		if (adjustScores) {
			if (haveSameTrait(a, b))
				return; // nothing to do
			adjustGameScoresAt(a);
			adjustGameScoresAt(b);
			return;
		}
		// NOTE: again, commitTrait is overkill because the composition of the
		// population has not changed; what about interaction counts?
		commitTraitAt(a);
		commitTraitAt(b);
		// shouldn't we re-calculate the scores of the two individuals in their new
		// location?
		swapScoresAt(a, b);
	}

	/**
	 * Perform a birth-death migration, where a focal individual (selected
	 * proportional to fitness) produces a migrant offspring, which replaces another
	 * member of the population uniformly at random.
	 * <p>
	 * <strong>Note:</strong> This is almost identical to Moran (birth-death)
	 * updating in well-mixed populations (only victim and migrant always different)
	 */
	public void doBirthDeathMigration() {
		int migrant = pickFitFocalIndividual();
		if (rejectMigrant(migrant))
			return;
		int vacant = random0n(nPopulation - 1);
		if (vacant >= migrant)
			vacant++;
		migrateMoran(migrant, vacant);
	}

	/**
	 * Perform a death-birth migration, where a member of the population (selected
	 * uniformly at random) dies and the remaining individuals compete to repopulate
	 * the vacant site. One competitor succeeds with a probability proportional
	 * proportional to fitness.
	 * <p>
	 * <strong>Note:</strong> This is almost identical to Moran (birth-death)
	 * updating in well-mixed populations
	 */
	public void doDeathBirthMigration() {
		int vacant = random0n(nPopulation);
		int migrant = pickFitFocalIndividual(vacant);
		if (rejectMigrant(migrant))
			return;
		migrateMoran(migrant, vacant);
	}

	/**
	 * Draws the index of a site in the population uniformly at random, irrespective
	 * of whether it is occupied or not.
	 *
	 * @return the index of the picked site
	 */
	public int pickFocalSite() {
		return random0n(nPopulation);
	}

	/**
	 * Draws the index of a site in the population uniformly at random, irrespective
	 * of whether it is occupied or not.
	 *
	 * @param excl the index of the excluded site
	 * @return the index of the picked site
	 */
	public int pickFocalSite(int excl) {
		if (excl < 0 || excl > nPopulation)
			return pickFocalSite();
		int rand = random0n(nPopulation - 1);
		if (rand >= excl)
			return rand + 1;
		return rand;
	}

	/**
	 * Draws the index of a individual of the population uniformly at random. Vacant
	 * sites are skipped. In the absence of vacant sites this is equivalent to
	 * {@link #pickFocalSite()}.
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 *
	 * @return the index of the picked individual
	 */
	public int pickFocalIndividual() {
		if (vacantIdx < 0)
			return pickFocalSite();
		return pickFocalSkipVacant();
	}

	/**
	 * Pick a focal individual uniformly at random but skipping vacant sites.
	 * Draws from the compact index of occupied sites in O(1); see
	 * {@link #occupiedSites}. Draws exactly one random number, from the same
	 * <code>[0, n)</code> range as the population-scanning implementation this
	 * replaced, so the sequence of outcomes over repeated calls has the same
	 * distribution - only the (arbitrary) mapping from a drawn integer to a site
	 * index differs, because sites now appear in {@link #occupiedSites} in the
	 * order they were populated rather than in site-index order.
	 *
	 * @return the index of the picked individual
	 */
	private int pickFocalSkipVacant() {
		if (!occupancyIndexValid)
			rebuildOccupancyIndex();
		int nOccupied = getPopulationSize();
		if (nOccupied <= 0)
			return pickFailed();
		return occupiedSites[random0n(nOccupied)];
	}

	/**
	 * Pick a focal individual uniformly at random but excluding the individual with
	 * index <code>excl</code>, which must itself currently be occupied. Draws
	 * from the compact index of occupied sites in O(1); see
	 * {@link #occupiedSites}. Draws exactly one random number, from the same
	 * <code>[0, n)</code> range as the population-scanning implementation this
	 * replaced; see {@link #pickFocalSkipVacant()}.
	 *
	 * @param excl the index of the excluded individual
	 * @return the index of the picked individual
	 */
	private int pickFocalSkipVacant(int excl) {
		if (!occupancyIndexValid)
			rebuildOccupancyIndex();
		int nOccupied = getPopulationSize();
		if (nOccupied <= 1)
			return pickFailed();
		int pos = siteToOccupied[excl];
		int pick = random0n(nOccupied - 1);
		if (pick >= pos)
			pick++;
		return occupiedSites[pick];
	}

	/**
	 * Handle failed pick.
	 * 
	 * @return never returns control
	 */
	private int pickFailed() {
		engine.fatal("failed to pick individual...");
		// fatal does not return control
		return -1;
	}

	/**
	 * Handle failed pick and report details about failure.
	 * 
	 * @param remainder remaining probability mass that failed to select an
	 *                  individual
	 * @return never returns control
	 */
	private int pickFailed(double remainder) {
		debugScores(remainder);
		// does not return control
		return pickFailed();
	}

	/**
	 * Last-resort recovery for a roulette-wheel draw: if accumulated rounding
	 * left <code>hit</code> just short of dipping below zero on the last
	 * candidate visited by the draw loop, award the pick to that candidate
	 * provided its fitness is non-negligible. Otherwise the residual reflects a
	 * genuine problem rather than roundoff.
	 *
	 * @param hit       the residual after subtracting every visited candidate's
	 *                  fitness from the initial draw
	 * @param candidate the last individual visited by the draw loop
	 * @return the index of the picked individual
	 */
	protected int pickLastResort(double hit, int candidate) {
		if (hit < RNGDistribution.EPS_PICK && getFitnessAt(candidate) > RNGDistribution.EPS_PICK)
			return candidate;
		return pickFailed(hit);
	}

	/**
	 * Draws the index of a individual of the population uniformly at random but
	 * excluding the individual with index <code>excl</code>. Vacant sites are
	 * skipped.
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 *
	 * @param excl the index of the excluded individual
	 * @return the index of the picked individual
	 */
	public int pickFocalIndividual(int excl) {
		if (vacantIdx < 0)
			return pickFocalSite(excl);
		if (excl < 0 || excl > nPopulation)
			return pickFocalSkipVacant();
		return pickFocalSkipVacant(excl);
	}

	/**
	 * Draws the index of a member of the population with a probability proportional
	 * to fitness.
	 * <p>
	 * <strong>Note:</strong> scores must be <code>&ge;0</code>
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 * 
	 * <h3>Discussions/extensions:</h3>
	 * <ol>
	 * <li>Should picking include vacant sites, or not, or selectable?
	 * <li>Currently vacant sites are excluded for fitness based picking but not for
	 * random picking.
	 * <li>Perform more systematic analysis regarding the threshold population size
	 * (currently {@code nPopulation &geq; 100}) for the two Gillespie methods
	 * sometimes {@code 4*nPopulation} trials are needed, which seems too much...
	 * </ol>
	 *
	 * @return the index of the picked member
	 */
	public int pickFitFocalIndividual() {
		// differences in scores too small, pick random individual
		if (isNeutral)
			return pickFocalIndividual();

		if (vacantIdx < 0)
			return pickFitFocalNoVacant();
		return pickFitFocalSkipVacant();
	}

	/**
	 * Threshold population size for using the Gillespie optimization for picking
	 * individuals proportional to fitness.
	 */
	private static final int GILLESPIE_OPTIMIZATION_THRESHOLD = 100;

	/**
	 * Draws the index of a member of the population with a probability proportional
	 * to fitness but assuming no vacant sites.
	 * <p>
	 * <strong>Note:</strong> scores must be <code>&ge;0</code>
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 * 
	 * @return the index of the picked member
	 */
	private int pickFitFocalNoVacant() {
		if (nPopulation >= GILLESPIE_OPTIMIZATION_THRESHOLD) {
			// optimization of gillespie algorithm to prevent bookkeeping (at the expense of
			// drawing more random numbers) see e.g. http://arxiv.org/pdf/1109.3627.pdf
			double mScore;
			// note: for constant selection maxEffScoreIdx is never set; using the
			// effective current maximum score makes this optimization more efficient
			if (maxEffScoreIdx < 0)
				mScore = maxFitness;
			else
				mScore = getFitnessAt(maxEffScoreIdx);
			int aRand = -1;
			do {
				aRand = random0n(nPopulation);
			} while (random01() * mScore > getFitnessAt(aRand)); // note: if < holds aRand is ok
			return aRand;
		}
		// standard, non-optimized version
		double hit = random01() * sumFitness;
		for (int n = 0; n < nPopulation; n++) {
			hit -= getFitnessAt(n);
			if (hit < 0.0)
				return n;
		}
		return pickLastResort(hit, nPopulation - 1);
	}

	/**
	 * Draws the index of a member of the population with a probability proportional
	 * to fitness but assuming vacant sites.
	 * <p>
	 * <strong>Note:</strong> scores must be <code>&ge;0</code>
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 * 
	 * @return the index of the picked member
	 */
	private int pickFitFocalSkipVacant() {
		// vacancies require some extra care
		if (nPopulation >= GILLESPIE_OPTIMIZATION_THRESHOLD) {
			// optimization of gillespie algorithm to prevent bookkeeping (at the expense of
			// drawing more random numbers) see e.g. http://arxiv.org/pdf/1109.3627.pdf
			double mScore;
			// note: for constant selection maxEffScoreIdx is never set using the effective
			// current maximum score makes this optimization more efficient
			if (maxEffScoreIdx < 0)
				mScore = maxFitness;
			else
				mScore = getFitnessAt(maxEffScoreIdx);
			int aRand = -1;
			do {
				aRand = random0n(nPopulation);
			} while (isVacantAt(aRand) || random01() * mScore > getFitnessAt(aRand)); // note: if < holds aRand is ok
			return aRand;
		}

		// standard, non-optimized version
		double hit = random01() * sumFitness;
		for (int n = 0; n < nPopulation; n++) {
			if (isVacantAt(n))
				continue;
			hit -= getFitnessAt(n);
			if (hit <= 0.0)
				return n;
		}
		return pickLastResort(hit, nPopulation - 1);
	}

	/**
	 * Draws the index of a member of the population with a probability proportional
	 * to fitness but excluding the individual with the index {@code excl}.
	 * <p>
	 * <strong>Note:</strong> scores must be <code>&ge;0</code>
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 *
	 * @param excl the index of the member that should be excluded from picking
	 * @return the index of the picked member
	 */
	public int pickFitFocalIndividual(int excl) {
		if (excl < 0 || excl > nPopulation)
			return pickFitFocalIndividual();

		// differences in scores too small, pick random individual
		if (isNeutral)
			return pickFocalIndividual(excl);

		if (vacantIdx < 0)
			return pickFitFocalNoVacant(excl);
		return pickFitFocalSkipVacant(excl);
	}

	/**
	 * Draws the index of a member of the population with a probability proportional
	 * to fitness but assuming no vacant sites.
	 * <p>
	 * <strong>Note:</strong> scores must be <code>&ge;0</code>
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 * 
	 * @param excl the index of the member that should be excluded from picking
	 * @return the index of the picked member
	 */
	private int pickFitFocalNoVacant(int excl) {
		if (nPopulation >= GILLESPIE_OPTIMIZATION_THRESHOLD)
			return pickFitFocalNoVacantGillespieOptimized(excl);
		// standard, non-optimized version
		double hit = random01() * (sumFitness - getFitnessAt(excl));
		// two loops prevent repeated checks concerning excl
		for (int n = 0; n < excl; n++) {
			hit -= getFitnessAt(n);
			if (hit < 0.0)
				return n;
		}
		for (int n = excl + 1; n < nPopulation; n++) {
			hit -= getFitnessAt(n);
			if (hit < 0.0)
				return n;
		}
		// last resort: rescue the last individual actually visited above
		return pickLastResort(hit, excl == nPopulation - 1 ? nPopulation - 2 : nPopulation - 1);
	}

	/**
	 * Draws the index of a member of the population with a probability proportional
	 * to fitness but assuming no vacant sites.
	 * <p>
	 * <strong>Note:</strong> scores must be <code>&ge;0</code>
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 * 
	 * @param excl the index of the member that should be excluded from picking
	 * @return the index of the picked member
	 */
	private int pickFitFocalNoVacantGillespieOptimized(int excl) {
		if (excl == maxEffScoreIdx) {
			// excluding the maximum score can cause issues if it is much larger than the
			// rest. need to find the second largest fitness value (note using
			// mapToFitness(maxScore)
			// may be even worse because most candidates are rejected
			double mScore = map2fit.map(second(maxEffScoreIdx));
			int aRand = -1;
			do {
				aRand = random0n(nPopulation - 1);
				if (aRand >= excl)
					aRand++;
			} while (random01() * mScore > getFitnessAt(aRand)); // note: if < holds aRand is ok
			return aRand;
		}

		double mScore;
		// note: for constant selection maxEffScoreIdx is never set
		// using the effective current maximum score makes this optimization more
		// efficient
		if (maxEffScoreIdx < 0)
			mScore = maxFitness;
		else
			mScore = getFitnessAt(maxEffScoreIdx);
		int aRand = -1;
		do {
			aRand = random0n(nPopulation - 1);
			if (aRand >= excl)
				aRand++;
		} while (random01() * mScore > getFitnessAt(aRand)); // note: if < holds aRand is ok
		return aRand;
	}

	/**
	 * Draws the index of a member of the population with a probability proportional
	 * to fitness but assuming vacant sites.
	 * <p>
	 * <strong>Note:</strong> scores must be <code>&ge;0</code>
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 * 
	 * @param excl the index of the member that should be excluded from picking
	 * @return the index of the picked member
	 */
	private int pickFitFocalSkipVacant(int excl) {
		// vacancies require some extra care
		if (nPopulation >= GILLESPIE_OPTIMIZATION_THRESHOLD)
			return pickFitFocalSkipVacantGillespieOptimized(excl);
		double hit = random01() * (sumFitness - getFitnessAt(excl));
		// two loops prevent repeated checks concerning excl
		for (int n = 0; n < excl; n++) {
			if (isVacantAt(n))
				continue;
			hit -= getFitnessAt(n);
			if (hit <= 0.0)
				return n;
		}
		for (int n = excl + 1; n < nPopulation; n++) {
			if (isVacantAt(n))
				continue;
			hit -= getFitnessAt(n);
			if (hit <= 0.0)
				return n;
		}
		// last resort: rescue the last individual actually visited above
		return pickLastResort(hit, excl == nPopulation - 1 ? nPopulation - 2 : nPopulation - 1);
	}

	/**
	 * Draws the index of a member of the population with a probability proportional
	 * to fitness but assuming vacant sites.
	 * <p>
	 * <strong>Note:</strong> scores must be <code>&ge;0</code>
	 * <p>
	 * <strong>Important:</strong> This method is highly time sensitive. Any
	 * optimization effort is worth making.
	 * 
	 * @param excl the index of the member that should be excluded from picking
	 * @return the index of the picked member
	 */
	private int pickFitFocalSkipVacantGillespieOptimized(int excl) {
		// optimization of gillespie algorithm to prevent bookkeeping (at the expense of
		// drawing more random numbers) see e.g. http://arxiv.org/pdf/1109.3627.pdf
		if (excl == maxEffScoreIdx) {
			// excluding the maximum score can cause issues if it is much larger than the
			// rest, need to find the second largest fitness value (note using
			// mapToFitness(maxScore)
			// may be even worse because most candidates are rejected
			double mScore = map2fit.map(second(maxEffScoreIdx));
			int aRand = -1;
			do {
				aRand = random0n(nPopulation - 1);
				if (aRand >= excl)
					aRand++;
			} while (isVacantAt(aRand) || random01() * mScore > getFitnessAt(aRand)); // note: if < holds aRand is ok
			return aRand;
		}

		double mScore;
		// note: for constant selection maxEffScoreIdx is never set
		// using the effective current maximum score makes this optimization more
		// efficient
		if (maxEffScoreIdx < 0)
			mScore = maxFitness;
		else
			mScore = getFitnessAt(maxEffScoreIdx);
		int aRand = -1;
		do {
			aRand = random0n(nPopulation - 1);
			if (aRand >= excl)
				aRand++;
		} while (random01() * mScore > getFitnessAt(aRand)); // note: if < holds aRand is ok
		return aRand;
	}

	/**
	 * Find the second highest score.
	 * 
	 * @param excl the index of the member that should be excluded from picking
	 * @return the second highest score
	 */
	private double second(int excl) {
		double max = getScoreAt(maxEffScoreIdx);
		double second = -Double.MAX_VALUE;
		for (int n = 0; n < excl; n++) {
			second = Math.max(second, getScoreAt(n));
			// if a second individual has maximum score, no need to look further
			if (Math.abs(second - max) < Model.EPS)
				return second;
		}
		for (int n = excl + 1; n < nPopulation; n++) {
			second = Math.max(second, getScoreAt(n));
			// if a second individual has maximum score, no need to look further
			if (Math.abs(second - max) < Model.EPS)
				return second;
		}
		return second;
	}

	/**
	 * Log report if picking failed to shed better light on what might be the root
	 * cause for the failure.
	 * 
	 * @param hit the 'left-over fitness' from picking
	 */
	protected void debugScores(double hit) {
		Logger logger = engine.getLogger();
		if (!logger.isLoggable(Level.FINE))
			return;
		logger.fine("aborted in generation: " + Formatter.format(engine.getModel().getUpdates(), 2) + "\nscore dump:");
		double sum = 0.0;
		for (int n = 0; n < nPopulation; n++) {
			double sn = getScoreAt(n);
			double fn = getFitnessAt(n);
			String in = module.isStatic() ? "-" : "" + interactions[n];
			logger.fine("score[" + n + "]=" + Formatter.format(sn, 6) + " → " + Formatter.format(fn, 6)
					+ ", interactions[" + n + "]=" + in +
					", base=" + map2fit.getBaseline() + ", selection=" + map2fit.getSelection());
			sum += fn;
		}
		logger.fine("Failed to pick parent... hit: " + hit + ", sumScores: " + Formatter.format(sumFitness, 6)
				+ " (should be " + Formatter.format(sum, 6) + ")");
	}

	/**
	 * Pick an upstream (in-)neighbour of the focal individual {@code me} with
	 * probability proportional to their fitness. The returned neighbour is
	 * guaranteed to be occupied.
	 *
	 * @param me the index of the focal individual
	 * @return the index of an upstream neighbour
	 */
	protected int pickUpstreamFitNeighborAt(int me) {
		return pickUpstreamFitNeighborAt(me, false);
	}

	/**
	 * Pick an upstream (in-)neighbour of the focal individual {@code me} with
	 * probability proportional to their fitness. The returned neighbour is
	 * guaranteed to be occupied. If the flag {@code withSelf==true} then the
	 * focal individual is included in the picking.
	 *
	 * @param me       the index of the focal individual
	 * @param withSelf the flag whether to include self
	 * @return the index of an upstream neighbour
	 */
	protected int pickUpstreamFitNeighborAt(int me, boolean withSelf) {
		if (isNeutral)
			return pickNeutralNeighbourAt(me, withSelf);

		// mean-field
		if (competition.isType(GeometryType.WELLMIXED)) {
			debugNModels = 0;
			if (withSelf)
				return pickFitFocalIndividual();
			return pickFitFocalIndividual(me);
		}

		debugModels = competition.in[me];
		debugNModels = competition.kin[me];
		double myFit = 0.0;
		double totFitness = 0.0;
		if (withSelf && !isVacantAt(me)) {
			if (debugNModels == 0)
				return me;
			myFit = getFitnessAt(me);
			totFitness = myFit;
		}
		for (int n = 0; n < debugNModels; n++) {
			int neigh = debugModels[n];
			if (!isVacantAt(neigh))
				totFitness += getFitnessAt(neigh);
		}
		// negligible fitness, pick uniformly at random; same as neutral above
		if (totFitness <= Model.EPS)
			return pickNeutralNeighbourAt(me, withSelf);

		double hit = random01() * totFitness - myFit;
		if (hit < 0.0)
			return me;
		for (int n = 0; n < debugNModels; n++) {
			int neigh = debugModels[n];
			if (isVacantAt(neigh))
				continue;
			hit -= getFitnessAt(neigh);
			if (hit < 0.0)
				return neigh;
		}
		// should not get here, does not return control
		return pickFailed(hit);
	}

	/**
	 * Helper method to do picking under neutral conditions (no or negligible
	 * fitness differences) for the {@link #pickUpstreamFitNeighborAt(int, boolean)}
	 * family, i.e. picking is restricted to <em>upstream</em> (in-)neighbours. In
	 * well-mixed populations the picking includes the focal individual if
	 * {@code withSelf==true}. Otherwise picking never includes {@code me}.
	 *
	 * @param me       the index of the focal individual
	 * @param withSelf the flag whether to include self
	 * @return the index of a neighbour
	 */
	private int pickNeutralNeighbourAt(int me, boolean withSelf) {
		if (competition.isType(GeometryType.WELLMIXED)) {
			debugNModels = 0;
			if (withSelf)
				return pickFocalIndividual();
			return pickFocalIndividual(me);
		}
		return pickUpstreamSiteAt(me);
	}

	/**
	 * Picks a downstream (out-)neighbouring site of the focal individual
	 * {@code me} uniformly at random. This is where the focal individual places
	 * its offspring in the Moran process under Birth-death updating. The original
	 * Moran process refers to well-mixed (or mean-field) populations where the
	 * offspring can replace its parent (albeit with a small probability of
	 * \(o(1/N)\), where \(N\) is the population size). In contrast in the spatial
	 * Moran process the offspring replaces a <em>neighbour</em> of the parent.
	 *
	 * <h3>Notes:</h3>
	 * <ol>
	 * <li>The parent is never picked.
	 * <li>Vacant sites are picked with the same probability as occupied ones.
	 * </ol>
	 *
	 * @param me the index of the focal individual
	 * @return the index of a downstream neighbour, or {@code -1} if none exists
	 *
	 * @see #pickUpstreamFitNeighborAt(int)
	 * @see #updatePlayerMoranBirthDeath()
	 */
	public int pickDownstreamSiteAt(int me) {
		// mean-field
		if (competition.isType(GeometryType.WELLMIXED))
			return pickFocalSite(me);

		debugModels = competition.out[me];
		debugNModels = competition.kout[me];
		switch (debugNModels) {
			case 0:
				// no downstream neighbour? no place to put offspring
				return -1;
			case 1:
				// place offspring in single downstream node
				return debugModels[0];
			default:
				return debugModels[random0n(debugNModels)];
		}
	}

	/**
	 * Picks an upstream (in-)neighbouring site of the focal individual {@code me}
	 * uniformly at random, i.e. an individual for which {@code me} is a
	 * downstream neighbour and who could therefore place its own offspring at
	 * {@code me}'s site. This is the mirror image of
	 * {@link #pickDownstreamSiteAt(int)}, which considers only
	 * <em>downstream</em> neighbours; here only <em>upstream</em>
	 * (in-)neighbours are considered. On undirected geometries the two coincide.
	 *
	 * @param me the index of the focal individual
	 * @return the index of an upstream neighbour, or {@code -1} if none exists
	 *
	 * @see #pickDownstreamSiteAt(int)
	 */
	public int pickUpstreamSiteAt(int me) {
		// mean-field
		if (competition.isType(GeometryType.WELLMIXED))
			return pickFocalSite(me);

		debugModels = competition.in[me];
		debugNModels = competition.kin[me];
		switch (debugNModels) {
			case 0:
				// no upstream neighbour? nothing threatens to invade this site
				return -1;
			case 1:
				return debugModels[0];
			default:
				return debugModels[random0n(debugNModels)];
		}
	}

	/**
	 * Update individual with index {@code me} and adopt the trait of individual
	 * with index {@code you}.
	 * <p>
	 * <strong>Note:</strong> method must be subclassed to deal with different data
	 * types of traits but should also include a call to super.
	 *
	 * @param me  the index of the focal individual
	 * @param you the index of the model individual to adopt trait from
	 * 
	 * @see IBSDPopulation#updateFromModelAt(int, int)
	 * @see IBSMCPopulation#updateFromModelAt(int, int)
	 */
	public void updateFromModelAt(int me, int you) {
		if (tags != null)
			tags[me] = tags[you];
		debugModel = you;
	}

	/**
	 * The mutation parameters.
	 */
	protected Mutation mutation;

	/**
	 * <code>true</code> if optimizations for homogeneous populations requested.
	 * <p>
	 * <strong>Note:</strong>
	 * <ul>
	 * <li>optimizations can be requested with the command line option
	 * <code>--optimize</code>, see {@link IBSD#cloOptimize}.</li>
	 * <li>currently restricted to discrete traits where homogeneous population
	 * states can be skipped by deterministically introducing new mutant after an
	 * geometrically (exponentially) distributed waiting time (see
	 * {@link IBSD}).</li>
	 * <li>requires small mutation rates.</li>
	 * <li>does not work for variable population sizes.</li>
	 * </ul>
	 */
	protected boolean optimizeHomo = false;

	/**
	 * Update the score of individual {@code me}.
	 * <p>
	 * After initialization and for synchronized population updating this method is
	 * invoked (rather than {@link #playGameAt(int)}). The synchronous flag simply
	 * indicates that all players are going to be updated. For directed graphs this
	 * implies that incoming and outgoing links do not need to be treated separately
	 * because every outgoing link corresponds to an incoming link of another node.
	 *
	 * @param me the index of the focal individual
	 */
	public void playGameSyncAt(int me) {
		if (module.isStatic()) {
			engine.fatal("playGameSyncAt(int) should not be called for constant selection!");
			// fatal does not return control
		}
		// during initialization, pretend we are doing this synchronously - just in case
		// someone's interested.
		PopulationUpdate.Type put = populationUpdate.getType();
		populationUpdate.setType(PopulationUpdate.Type.SYNC);
		if (module.isPairwise()) {
			interGroup.pickAt(me, true);
			playPairGameAt(interGroup);
		} else {
			interGroup.pickAt(me, true);
			playGroupGameAt(interGroup);
		}
		populationUpdate.setType(put);
	}

	/**
	 * Update the score of individual {@code me}. This method is called if adjusting
	 * scores is not an option. If site {@code me} is vacant do nothing.
	 *
	 * @param me the index of the focal individual
	 * 
	 * @see #adjustGameScoresAt(int)
	 * @see #adjustPairGameScoresAt(int)
	 */
	public void playGameAt(int me) {
		if (isVacantAt(me))
			return;
		if (module.isStatic()) {
			engine.fatal("playGameAt(int) should not be called for constant selection!");
			// fatal does not return control
		}
		if (adjustScores) {
			throw new IllegalStateException("playGameAt(int idx) and adjustScores are incompatible!");
		}
		// undirected graph - out- and in-neighbours coincide, one pass suffices;
		// directed graph - interact only with upstream (in-)neighbours by default,
		// for consistency with competition, where only upstream neighbours compete
		// TODO: add CLO option to control whether interactions on directed graphs
		// are restricted to upstream neighbours, downstream neighbours, or both
		boolean downstream = interaction.isUndirected();
		if (module.isPairwise()) {
			interGroup.pickAt(me, downstream);
			playPairGameAt(interGroup);
		} else {
			interGroup.pickAt(me, downstream);
			playGroupGameAt(interGroup);
		}
	}

	/**
	 * Adjust scores of focal player {@code me} and its neighbours (interaction
	 * partners).
	 * 
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>This optimized method is only applicable if
	 * {@link IBSGroup#SAMPLING_ALL}
	 * is set and not {@link GeometryType#WELLMIXED}, i.e. if the interaction
	 * group includes all neighbors but not all other members of the population.
	 * <li>For pairwise interactions more efficient approaches are possible but
	 * those require direct access to the trait and are hence delegated to
	 * subclasses.
	 * </ol>
	 * 
	 * @param me the index of the focal individual
	 * 
	 * @see #adjustPairGameScoresAt(int)
	 */
	public void adjustGameScoresAt(int me) {
		// check first whether an actual trait change has occurred
		if (isSameTrait(me)) {
			commitTraitAt(me);
			return;
		}
		// constant selection does not require involved score adjustments
		// called only under special circumstances, e.g. with optimizeHomo set
		// after committing make sure fitness is updated
		if (module.isStatic()) {
			commitTraitAt(me);
			updateScores();
			return;
		}
		if (module.isPairwise()) {
			// scores of pairwise interactions can be adjusted more efficiently
			// but this requires access to the actual traits.
			adjustPairGameScoresAt(me);
			return;
		}
		// undirected graph - out- and in-neighbours coincide, one pass suffices;
		// directed graph - interact only with upstream (in-)neighbours by default,
		// for consistency with competition, where only upstream neighbours compete
		// TODO: add CLO option to control whether interactions on directed graphs
		// are restricted to upstream neighbours, downstream neighbours, or both
		boolean downstream = interaction.isUndirected();
		int[][] side = downstream ? interaction.out : interaction.in;
		int[] sideDegree = downstream ? interaction.kout : interaction.kin;
		int[] neigh = side[me];
		int nNeigh = sideDegree[me];
		// remove old scores
		interGroup.setGroupAt(me, neigh, nNeigh);
		yalpGroupGameAt(interGroup);
		for (int i = 0; i < nNeigh; i++) {
			int you = neigh[i];
			interGroup.setGroupAt(you, side[you], sideDegree[you]);
			yalpGroupGameAt(interGroup);
		}
		commitTraitAt(me);
		// add new scores
		interGroup.setGroupAt(me, neigh, nNeigh);
		playGroupGameAt(interGroup);
		for (int i = 0; i < nNeigh; i++) {
			int you = neigh[i];
			interGroup.setGroupAt(you, side[you], sideDegree[you]);
			playGroupGameAt(interGroup);
		}
	}

	/**
	 * Update the score of the individual with index {@code index} by adding
	 * {@code newscore} from single interaction.
	 * 
	 * @param index    the index of the individual
	 * @param newscore the new score of the individual
	 */
	public void updateScoreAt(int index, double newscore) {
		updateScoreAt(index, newscore, 1);
	}

	/**
	 * Update the score of the individual with index {@code index} by adding
	 * ({@code incr &gt; 0} or removing, {@code incr &lt; 0}) {@code newscore} as
	 * the result of {@code incr} interactions.
	 * 
	 * <h3>Important:</h3>
	 * <ol>
	 * <li>Traits are already committed when adding scores
	 * (<code>incr&gt;0</code>).
	 * <li>Traits are <em>not</em> committed when removing scores
	 * (<code>incr&lt;0</code>).
	 * <li>This routine is never called for the focal site (i.e. the one that may
	 * have changed trait and hence where it matters whether traits are
	 * committed).
	 * <li>{@link #resetScoreAt(int)} deals with the focal site.
	 * </ol>
	 * 
	 * @param index    the index of the individual
	 * @param newscore score/payoff to add (<code>incr&gt;0</code>) or subtract
	 *                 (<code>incr&lt;0</code>)
	 * @param incr     number of interactions
	 */
	public void updateScoreAt(int index, double newscore, int incr) {
		double before = scores[index];
		// note: incr == 0 doesn't make sense (except possibly for isolated individuals)
		if (incr < 0)
			newscore = -newscore;
		if (playerScoreAveraged) {
			int count = interactions[index];
			scores[index] = (before * count + newscore) / Math.max(1, count + incr);
		} else {
			scores[index] += newscore;
		}
		interactions[index] += incr;
		updateEffScoreRange(index, before, scores[index]);
		updateFitnessAt(index);
	}

	/**
	 * Update the fitness of the individual with index {@code idx} by mapping its
	 * current score. Keeps track of {@code sumFitness}.
	 * <p>
	 * <strong>Note:</strong> If {@code sumFitness} decreases dramatically rounding
	 * errors become an issue. More specifically, if {@code sumFitness}, relative to
	 * the minimum possible fitness {@code minFitness}, is reduced to half or less,
	 * recalculate from scratch. Using the minimum as reference, instead of zero,
	 * admits negative fitness, e.g. for negative payoffs without a
	 * payoff-to-fitness map.
	 * 
	 * @param idx the index of the individual
	 */
	public void updateFitnessAt(int idx) {
		if (isVacantAt(idx)) {
			// vacant sites have no fitness, regardless of the payoff-to-fitness map
			sumFitness -= fitness[idx];
			fitness[idx] = 0.0;
			return;
		}
		double after = map2fit.map(scores[idx]);
		double diff = after - fitness[idx];
		fitness[idx] = after;
		sumFitness += diff;
		// whenever sumFitness decreases dramatically rounding errors become an issue
		// if update reduces sumFitness, relative to the minimum fitness, by half or
		// more, recalculate from scratch
		double minFit = (minFitness <= maxFitness ? minFitness : 0.0);
		if (-diff > sumFitness - getPopulationSize() * minFit)
			sumFitness = ArrayMath.norm(fitness);
	}

	/**
	 * Sets the score of individual with index {@code index} to {@code newscore} as
	 * the result of {@code inter} interactions. Also derives the corresponding
	 * fitness and adjusts {@code sumFitness}.
	 * <p>
	 * <strong>Note:</strong> Assumes that {@link #resetScores()} was called earlier
	 * (or at least {@link #resetScoreAt(int)} for those sites that
	 * {@code setScoreAt(int)} is used for updating their score).
	 *
	 * @param index    the index of the individual
	 * @param newscore new score to set
	 * @param inter    number of interactions
	 */
	public void setScoreAt(int index, double newscore, int inter) {
		interactions[index] = inter;
		scores[index] = (playerScoreAveraged ? newscore : newscore * inter);
		double fit = map2fit.map(scores[index]);
		fitness[index] = fit;
		sumFitness += fit;
	}

	/**
	 * Removes the score {@code nilscore} based on a single interaction from the
	 * individual with index {@code index}.
	 * 
	 * @param index    the index of the individual
	 * @param nilscore the score to remove
	 * 
	 * @see #updateScoreAt(int, double, int)
	 */
	public void removeScoreAt(int index, double nilscore) {
		updateScoreAt(index, nilscore, -1);
	}

	/**
	 * Removes the score {@code nilscore} based on {@code incr} interactions from
	 * the individual with index {@code index}.
	 *
	 * @param index    the index of the individual
	 * @param nilscore the score to remove
	 * @param incr     the number of interactions to remove
	 * 
	 * @see #updateScoreAt(int, double, int)
	 */
	public void removeScoreAt(int index, double nilscore, int incr) {
		updateScoreAt(index, nilscore, -incr);
	}

	/**
	 * Reset score of individual at index <code>index</code>.
	 * <p>
	 * <strong>Important:</strong> traits must not yet have been committed.
	 * 
	 * <h3>Discussions/extensions:</h3>
	 * Revise the entire trait updating procedure: it's inefficient to first
	 * reset scores then update traits then update score...
	 * 
	 * @param index the index of the individual
	 */
	public void resetScoreAt(int index) {
		double before = scores[index];
		scores[index] = 0.0;
		interactions[index] = 0;
		updateEffScoreRange(index, before, 0.0);
		sumFitness -= fitness[index];
		fitness[index] = 0.0;
	}

	/**
	 * Swap the scores (and fitness) of individuals with indices {@code idxa} and
	 * {@code idxb}.
	 * 
	 * @param idxa the index of the first individual
	 * @param idxb the index of the second individual
	 */
	private void swapScoresAt(int idxa, int idxb) {
		double myScore = scores[idxa];
		scores[idxa] = scores[idxb];
		scores[idxb] = myScore;
		myScore = fitness[idxa];
		fitness[idxa] = fitness[idxb];
		fitness[idxb] = myScore;
		int myInteractions = interactions[idxa];
		interactions[idxa] = interactions[idxb];
		interactions[idxb] = myInteractions;
		if (maxEffScoreIdx == idxa)
			maxEffScoreIdx = idxb;
		else if (maxEffScoreIdx == idxb)
			maxEffScoreIdx = idxa;
	}

	/**
	 * Reset scores and fitness of all individuals to zero.
	 */
	public void resetScores() {
		// well-mixed populations use lookup table for scores and fitness
		if (scores != null)
			Arrays.fill(scores, 0.0);
		if (fitness != null)
			Arrays.fill(fitness, 0.0);
		if (interactions != null)
			Arrays.fill(interactions, 0);
		sumFitness = 0.0;
		if (vacantIdx < 0 || getPopulationSize() == 0) {
			// no vacancies or no population
			maxEffScoreIdx = 0;
			return;
		}
		int start = -1;
		// find first non-vacant site
		while (isVacantAt(++start)) {
			// loop until found
		}
		maxEffScoreIdx = start;
	}

	/**
	 * Update the scores of all individuals in the population.
	 */
	public void updateScores() {
		for (int n = 0; n < nPopulation; n++) {
			// since everybody's score is updated there is no need to treat in- and
			// out-going links differently - after all, each outgoing link is an incoming
			// link for another node...
			playGameSyncAt(n);
			updateFitnessAt(n);
		}
		setMaxEffScoreIdx();
	}

	/**
	 * Gets the score of the individual with index {@code idx}.
	 *
	 * @param idx the index of the individual
	 * @return the score of the individual
	 */
	public double getScoreAt(int idx) {
		return scores[idx];
	}

	/**
	 * Gets the fitness of the individual with index {@code idx}.
	 *
	 * @param idx the index of the individual
	 * @return the fitness of the individual
	 */
	public double getFitnessAt(int idx) {
		return fitness[idx];
	}

	/**
	 * Keep track of highest score through a reference to the corresponding
	 * individual.
	 * 
	 * <h3>Discussions/extensions:</h3>
	 * <ol>
	 * <li>Keeping track of the lowest performing individual is very costly because
	 * the poor performers are much more likely to get updated. In contrast, the
	 * maximum performer is least likely to get replaced. For example, in
	 * <code>cSD</code> with a well-mixed population of <code>10'000</code> spends
	 * <code>&gt;80%</code> of CPU time hunting down the least performing
	 * individual! Besides, the minimum score is never used. The maximum score is
	 * only used for global, fitness based selection such as the Birth-death
	 * process. (room for optimization?)
	 * <li>For synchronous updates this method is not only wasteful but problematic
	 * because sites that are later updated experience different conditions.
	 * <li>For constant fitness ({@code maxEffScoreIdx &lt; 0}) tracking the maximum
	 * is not needed.
	 * <li><code>if (isVacantAt(index)) {...}</code> is only executed if
	 * {@code after == before}, i.e. the code is almost dead... suspicious or
	 * ingenious?!
	 * </ol>
	 * 
	 * @param index  the index of the individual
	 * @param before the score before the update
	 * @param after  the score after the update
	 * @return <code>true</code> if effective range of payoffs has changed (or, more
	 *         precisely, if the reference individual has changed);
	 *         <code>false</code> otherwise.
	 */
	protected boolean updateEffScoreRange(int index, double before, double after) {
		if (populationUpdate.isSynchronous() || maxEffScoreIdx < 0)
			return false;

		if (after > before) {
			// score increased
			if (index == maxEffScoreIdx)
				return false;
			if (after <= scores[maxEffScoreIdx])
				return false;
			maxEffScoreIdx = index;
			return true;
		}
		// score decreased
		if (after < before) {
			if (index == maxEffScoreIdx) {
				// maximum score decreased - find new maximum
				setMaxEffScoreIdx();
				return true;
			}
			return false;
		}
		// site became VACANT
		if (isVacantAt(index)) {
			if (index == maxEffScoreIdx) {
				setMaxEffScoreIdx();
				return true;
			}
			return false;
		}
		// score unchanged
		return false;
	}

	/**
	 * Find the index of the individual with the highest score.
	 */
	protected void setMaxEffScoreIdx() {
		if (maxEffScoreIdx < 0)
			return;
		maxEffScoreIdx = ArrayMath.maxIndex(scores);
	}

	/**
	 * Perform a single IBS step, i.e. update one individual for asynchronous
	 * updates or once the entire population for synchronous updates.
	 * 
	 * <h3>Discussions/extensions</h3>
	 * <ol>
	 * <li>Implement Wright-Fisher update.
	 * <li>How to scale realtime with multiple populations? How to define a
	 * generation if population sizes can vary?
	 * <li>{@link #updatePlayerEcology()} returns time increment in realtime units.
	 * Everyone else does fine without...
	 * </ol>
	 * <p>
	 * <strong>Note:</strong> for asynchronous updates, migration is dispatched
	 * as an independent event by {@link IBS#pickEvent(IBSPopulation)}, on equal
	 * footing with mutation and replication, rather than handled here - see
	 * {@link #doMigration()}. Ecological (vacancy) population updates are the
	 * exception: only diffusive migration is supported there, folded directly
	 * into the ecological rate draw instead (see {@link #updatePlayerEcologyAt(int)}), see
	 * {@link #checkMigration()}.
	 *
	 * @return the number of elapsed realtime units
	 */
	public int step() {
		if (optimizeHomo && isMonomorphic()) {
			return optimizeHomo();
		}
		switch (populationUpdate.getType()) {
			case SYNC:
				prepareTraits();
				if (syncFraction >= 1.0)
					return updateSyncAll();
				return updateSyncFraction();
			case ONCE:
				return updateOnce();
			case ASYNC:
				updatePlayerAsync();
				return 1;
			case MORAN_BIRTHDEATH:
				updatePlayerMoranBirthDeath();
				return 1;
			case MORAN_DEATHBIRTH:
				updatePlayerMoranDeathBirth();
				return 1;
			case MORAN_IMITATE:
				updatePlayerMoranImitate();
				return 1;
			case ECOLOGY:
				return updatePlayerEcology();
			default:
				engine.logWarning("unknown population update type (" + populationUpdate.getType().getKey() + ").");
				return -1;
		}
	}

	/**
	 * Optimize homogeneous population states by skipping to the next mutation
	 * event.
	 * 
	 * @return the number of elapsed realtime units
	 */
	private int optimizeHomo() {
		int dt = RNGDistribution.Geometric.next(rng.getRNG(), mutation.getProbability());
		clearTraits();
		resetScores();
		updateScores();
		engine.fireModelChanged();
		mutateAt(pickFocalIndividual());
		return dt + 1;
	}

	/**
	 * Update all individuals in the population synchronously.
	 * 
	 * @return the number of elapsed realtime units
	 */
	private int updateSyncAll() {
		if (vacantIdx < 0) {
			for (int n = 0; n < nPopulation; n++)
				updatePlayerAt(n);
			return nPopulation;
		}
		int nUpdates = 0;
		for (int n = 0; n < nPopulation; n++) {
			if (isVacantAt(n))
				continue;
			updatePlayerAt(n);
			nUpdates++;
		}
		return nUpdates;
	}

	/**
	 * Update a fraction of individuals in the population synchronously.
	 * 
	 * @return the number of elapsed realtime units
	 */
	private int updateSyncFraction() {
		int nRemain = nPopulation;
		int[] remain = new int[nRemain];
		for (int n = 0; n < nPopulation; n++)
			remain[n] = n;
		int nSamples = Math.max(1, (int) (syncFraction * nPopulation + 0.5));
		int nEnd = nPopulation - nSamples;
		if (vacantIdx < 0) {
			while (nRemain > nEnd) {
				int idx = random0n(nRemain);
				int focal = remain[idx];
				remain[idx] = remain[--nRemain];
				updatePlayerAsyncAt(focal);
			}
			return nSamples;
		}
		int nUpdates = 0;
		while (nRemain > nEnd) {
			int idx = random0n(nRemain);
			int focal = remain[idx];
			remain[idx] = remain[--nRemain];
			if (isVacantAt(focal))
				continue;
			updatePlayerAt(focal);
			nUpdates++;
		}
		return nUpdates;
	}

	/**
	 * Update all individuals in the population once asynchronously.
	 * 
	 * @return the number of elapsed realtime units
	 */
	private int updateOnce() {
		int nRemain = nPopulation;
		int[] remain = new int[nRemain];
		for (int n = 0; n < nRemain; n++)
			remain[n] = n;
		if (vacantIdx < 0) {
			// no vacancies
			while (nRemain > 0) {
				int idx = random0n(nRemain);
				int focal = remain[idx];
				remain[idx] = remain[--nRemain];
				updatePlayerAsyncAt(focal);
			}
			updatePlayerAsyncAt(remain[0]);
			return nPopulation;
		}
		// with vacant sites
		int nUpdates = 0;
		while (nRemain > 0) {
			int idx = random0n(nRemain);
			int focal = remain[idx];
			remain[idx] = remain[--nRemain];
			if (isVacantAt(focal))
				continue;
			updatePlayerAsyncAt(focal);
			nUpdates++;
		}
		if (!isVacantAt(remain[0])) {
			updatePlayerAsyncAt(remain[0]);
			nUpdates++;
		}
		return nUpdates;
	}

	/**
	 * Gets the update rate of this species. Only used in multi-species modules.
	 * Determines the relative rate at which this species is picked as compared to
	 * others.
	 * 
	 * @return the species update rate
	 * 
	 * @see EvoLudo#modelNext()
	 */
	public double getSpeciesUpdateRate() {
		if (populationUpdate.getType() == PopulationUpdate.Type.ECOLOGY) {
			if (maxRate < 0.0)
				updateMaxRate();
			return maxRate * getPopulationSize();
		}
		if (module instanceof Payoffs && minFitness > 0.0)
			return getTotalFitness();
		return getPopulationSize();
	}

	/**
	 * Perform a mutation event. The focal individual is picked uniformly at random.
	 * 
	 * @return the number of elapsed realtime units
	 */
	public int mutate() {
		mutateAt(pickFocalIndividual());
		return 1;
	}

	/**
	 * Mutate the trait of the focal individual with index {@code focal}. The
	 * mutated trait is committed and the scores updated.
	 * 
	 * @param focal the index of the focal individual
	 * @return the number of elapsed realtime units
	 */
	public abstract int mutateAt(int focal);

	/**
	 * Consider mutating the trait of the focal individual with index {@code focal}.
	 * The trait of the focal individual is stored in the array
	 * {@code traits} unless the focal individual switched trait. In that
	 * case the current trait is stored in the array {@code traitsNext}.
	 * <p>
	 * <strong>Important:</strong> The trait is not committed regardless of whether
	 * a mutation occurred.
	 * 
	 * @param focal    the index of the focal individual
	 * @param switched {@code true} if the focal individual switched trait
	 * @return {@code true} if the trait of the focal individual changed
	 */
	protected abstract boolean maybeMutateAt(int focal, boolean switched);

	/**
	 * Consider mutating the trait of the parent individual with index
	 * {@code source}. The mutated trait is committed and the scores updated.
	 * 
	 * @param source the index of the parent individual
	 * @param dest   the index of the location for the offspring placement
	 */
	protected abstract void maybeMutateMoran(int source, int dest);

	/**
	 * Update focal individual with index {@code focal} for debugging.
	 * 
	 * <h3>Notes:</h3>
	 * <ul>
	 * <li>Must remain in sync with population updates in IBS and step().</li>
	 * <li>For debugging only; time not advanced.</li>
	 * </ul>
	 *
	 * @param focal the index of the individual to update
	 */
	public void debugUpdatePopulationAt(int focal) {
		clearTraits();
		switch (populationUpdate.getType()) {
			case SYNC: // synchronous updating - gets here only in debugging mode
				debugFocal = focal;
				if (updatePlayerAt(focal))
					adjustGameScoresAt(focal);
				break;

			case ONCE: // asynchronous updates (every individual once)
			case ASYNC: // exclusively the current payoff matters
				updatePlayerAsyncAt(focal);
				break;

			case MORAN_BIRTHDEATH: // moran process - birth-death
				updatePlayerMoranBirthDeathAt(focal);
				break;

			case MORAN_DEATHBIRTH: // moran process - death-birth
				debugNModels = 0;
				updatePlayerMoranDeathBirthAt(focal);
				break;

			case MORAN_IMITATE: // moran process - imitate
				debugNModels = 0;
				updatePlayerMoranImitateAt(focal);
				break;

			case ECOLOGY: // ecological updating - varying population sizes
				debugNModels = 0;
				updatePlayerEcologyAt(focal);
				break;

			default:
				engine.logWarning("unknown population update type (" + populationUpdate.getType().getKey() + ").");
				return;
		}
		debugMarkChange();
		engine.fireModelChanged();
	}

	/**
	 * Helper variable to store index of focal individual (birth) that got
	 * updated during debug step.
	 */
	protected int debugFocal = -1;

	/**
	 * Helper flag to indicate an actual trait change during debug step.
	 */
	protected boolean debugSame = true;

	/**
	 * Helper variable to store index of target individual (death) that got
	 * updated during debug step.
	 */
	protected int debugModel = -1;

	/**
	 * Helper variable to store array of indices of individual that served as models
	 * during debug step.
	 */
	protected int[] debugModels = null;

	/**
	 * Helper variable to number of individual that served as models during debug
	 * step.
	 */
	protected int debugNModels = -1;

	/**
	 * Override in subclass for example to mark those individuals in the GUI that
	 * were involved in the debug step.
	 */
	protected void debugMarkChange() {
		// // <jf
		// logger.fine("update: " + getTraitNameAt(me) + " " + me + " (" +
		// getScoreAt(me) + ") adopts "
		// + getTraitNameAt(you) + " " + you + " (" + getScoreAt(you) + ")");
		// // jf>
		if (engine.getLogger().isLoggable(Level.FINE) && debugFocal >= 0) {
			StringBuilder sb = new StringBuilder();
			sb.append("focal:").append(formatInfoAt(debugFocal, -1)).append(", ");
			switch (debugNModels) {
				case -1:
				case 0:
					if (debugModel >= 0)
						sb.append("target:").append(formatInfoAt(debugModel, -1));
					break;
				case 1:
					int idx = debugModels[0];
					sb.append("model:").append(formatInfoAt(idx, debugModel));
					break;
				default:
					sb.append("models:");
					for (int n = 0; n < debugNModels - 1; n++) {
						idx = debugModels[n];
						sb.append(formatInfoAt(idx, debugModel)).append(',');
					}
					sb.append(formatInfoAt(debugModels[debugNModels - 1], debugModel));
			}
			if (!debugSame)
				sb.append(" changed");
			engine.getLogger().fine(sb.toString());
		}
	}

	/**
	 * Helper method to format information about updating the focal individual at
	 * index {@code focal} using the model individual with index {@code model}.
	 * 
	 * @param focal the index of the focal individual
	 * @param model the index of the model individual
	 * @return the formatted information
	 */
	private String formatInfoAt(int focal, int model) {
		return " " + focal + (focal == model ? "* (" : " (") + getTraitNameAt(focal) + ", " + getScoreAt(focal) + ")";
	}

	/**
	 * Perform a single, asynchronous update of the trait of a randomly selected
	 * individual.
	 */
	protected void updatePlayerAsync() {
		updatePlayerAsyncAt(pickFocalIndividual());
	}

	/**
	 * Update the trait of the focal individual with index {@code me}.
	 * 
	 * @param me the index of the focal individual
	 */
	public void updatePlayerAsyncAt(int me) {
		boolean switched = updatePlayerAt(me);
		if (module instanceof Payoffs)
			updateScoreAt(me, switched);
		else if (switched)
			commitTraitAt(me);
	}

	/**
	 * Update the scores of the focal individual with index {@code me}.
	 * <p>
	 * For non-adjustable scores the old score must be reset before committing a
	 * switched trait so discrete trait score totals remain associated with the
	 * trait that produced the score.
	 * 
	 * @param me       the index of the focal individual
	 * @param switched {@code true} if the focal switched trait
	 */
	protected void updateScoreAt(int me, boolean switched) {
		if (adjustScores) {
			// player switched trait - adjust scores, commit trait
			if (switched)
				adjustGameScoresAt(me);
			return;
		}
		// no need to update ephemeral scores
		if (playerScoring.equals(ScoringType.EPHEMERAL)) {
			if (!switched)
				return;
			// vacated sites must not retain a score
			if (becomesVacantAt(me))
				resetScoreAt(me);
			commitTraitAt(me);
			return;
		}
		if (switched || playerScoring.equals(ScoringType.RESET_ALWAYS))
			resetScoreAt(me);
		if (switched)
			commitTraitAt(me);
		// let me play single game
		playGameAt(me);
	}

	/**
	 * Perform a single, Moran (Birth-death) update for a random individual selected
	 * with a probability proportional to fitness. This is the original Moran
	 * process where the offspring can replace the parent in well-mixed populations.
	 * For structured populations this corresponds to the spatial Moran process with
	 * <em>Bd</em> updating in Ohtsuki et al. Nature 2005.
	 * 
	 * @see <a href="http://dx.doi.org/10.1038/nature04605">Ohtsuki, H., Hauert,
	 *      C., Lieberman, E. &amp; Nowak, M. (2006) A simple rule for the evolution
	 *      of cooperation on graphs, Nature 441, 502-505</a>
	 */
	public void updatePlayerMoranBirthDeath() {
		updatePlayerMoranBirthDeathAt(pickFitFocalIndividual());
	}

	/**
	 * Perform a Moran (Birth-death) update for the focal individual with index
	 * {@code parent} to produce a clonal offspring and replace one of the parent's
	 * neighbours selected uniformly at random. This is the original Moran process
	 * where the offspring can replace the parent in well-mixed populations.
	 * 
	 * @param parent the index of the parent
	 */
	protected void updatePlayerMoranBirthDeathAt(int parent) {
		debugFocal = parent;
		if (competition.isType(GeometryType.WELLMIXED)) {
			debugModel = pickFocalIndividual();
			debugNModels = 0;
		} else
			debugModel = pickDownstreamSiteAt(parent);
		if (debugModel < 0)
			return; // parent has no outgoing-neighbors (sink)
		// note: do not return prematurely if <code>debugModel==debugFocal</code>
		// because
		// this would preclude mutations and fail to reset scores.
		maybeMutateMoran(debugFocal, debugModel);
	}

	/**
	 * Perform a single Moran (death-Birth) update for a site selected uniformly at
	 * random. This corresponds to the spatial Moran process with <em>dB</em>
	 * updating in Ohtsuki et al. Nature 2005.
	 * 
	 * @see <a href="http://dx.doi.org/10.1038/nature04605">Ohtsuki, H., Hauert,
	 *      C., Lieberman, E. &amp; Nowak, M. (2006) A simple rule for the evolution
	 *      of cooperation on graphs, Nature 441, 502-505</a>
	 */
	public void updatePlayerMoranDeathBirth() {
		updatePlayerMoranDeathBirthAt(pickFocalIndividual());
	}

	/**
	 * Perform a single Moran (death-Birth) update for the focal site with index
	 * {@code vacant}. One of its (incoming) neighbours succeeds, with a probability
	 * proportional to its fitness, in producing a clonal offspring and placing it
	 * at site {@code vacant}.
	 * 
	 * @param vacant the index of the vacant site
	 */
	protected void updatePlayerMoranDeathBirthAt(int vacant) {
		debugFocal = vacant;
		debugModel = pickUpstreamFitNeighborAt(vacant);
		if (debugModel < 0)
			return; // vacant has no incoming-neighbors (source)
		maybeMutateMoran(debugModel, debugFocal);
	}

	/**
	 * Perform a single, Moran (imitate) update for a site selected uniformly at
	 * random. This corresponds to <em>imitate</em> in Ohtsuki et al.
	 * Nature 2005.
	 * 
	 * @see <a href="http://dx.doi.org/10.1038/nature04605">Ohtsuki, H., Hauert,
	 *      C., Lieberman, E. &amp; Nowak, M. (2006) A simple rule for the evolution
	 *      of cooperation on graphs, Nature 441, 502-505</a>
	 */
	public void updatePlayerMoranImitate() {
		updatePlayerMoranImitateAt(pickFocalIndividual());
	}

	/**
	 * Update the focal individual with index {@code imitator} by comparing its own
	 * payoff and those of its neighbors. The focal individual imitates the trait
	 * of a neighbour (or keeps its own) with a probability proportional to the
	 * corresponding individual's fitness (including its own).
	 *
	 * @param imitator the index of the individual that reassesses its trait
	 */
	protected void updatePlayerMoranImitateAt(int imitator) {
		debugFocal = imitator;
		debugModel = pickUpstreamFitNeighborAt(imitator, true);
		if (debugModel < 0)
			return; // vacant has no incoming-neighbors (source)
		maybeMutateMoran(debugModel, debugFocal);
	}

	/**
	 * Perform a single Moran update for the reproducing node with index
	 * {@code source} and the node that gets replaced with index {@code dest}. The
	 * three Moran variants (death-Birth, Birth-death and imitate) differ only in
	 * their selection of the individuals {@code source} and {@code dest} and then
	 * call this method, {@code migrateMoran(int, int)}.
	 * <p>
	 * <strong>Note:</strong> Moran optimizations for discrete trait require
	 * access to this method.
	 *
	 * @param source the index of the parent node
	 * @param dest   the index of the node where the offspring is placed
	 * 
	 * @see IBSDPopulation
	 */
	protected void migrateMoran(int source, int dest) {
		if (adjustScores) {
			if (haveSameTrait(source, dest))
				return;
			updateFromModelAt(dest, source);
			adjustGameScoresAt(dest);
			return;
		}
		if (!haveSameTrait(source, dest)) {
			// replace 'vacant'
			updateFromModelAt(dest, source);
			resetScoreAt(dest);
			commitTraitAt(dest);
			playGameAt(dest);
			return;
		}
		// no actual trait change occurred - reset score always (default) or only on
		// actual change?
		if (playerScoring.equals(ScoringType.RESET_ALWAYS))
			resetScoreAt(dest);
		playGameAt(dest);
	}

	/**
	 * Perform a single ecological update of an individual selected uniformly at
	 * random.
	 * 
	 * @return the number of elapsed realtime units
	 */
	public int updatePlayerEcology() {
		return updatePlayerEcologyAt(pickFocalIndividual());
	}

	/**
	 * The maximum rate at which ecological events can occur. This is used to
	 * convert rates into transition probabilities. Negative if it needs to be
	 * (re)calculated, see {@link #updateMaxRate()}.
	 */
	protected double maxRate = -1.0;

	/**
	 * The microscopic rate at which two adjacent sites exchange occupants,
	 * indexed by trait (see {@link #getExchangeRateAt(int)}), derived from the
	 * diffusion coefficient(s) set through {@code --migration D<i>&lt;D&gt;</i>}
	 * - cached alongside {@link #maxRate} since both depend only on quantities
	 * that are fixed for the duration of a run (rates, population size and
	 * geometry). Protected so that subclasses overriding
	 * {@link #updateMaxRate()} with their own (non-generic) rate structure -
	 * e.g. because they support a full competition matrix among more than two
	 * types, which {@link Module#getCompetitionRates()} cannot represent - can
	 * still fold diffusion into their own bound via
	 * {@link #updateExchangeRates()}, instead of duplicating the
	 * diffusion-coefficient machinery themselves.
	 *
	 * @see #updateExchangeRates()
	 */
	protected double[] exchangeRates;

	/**
	 * Derive the microscopic exchange rate(s) \(\epsilon\) at which two adjacent
	 * sites swap occupants from the migration probability(ies)
	 * {@link #pMigration}, one per trait, interpreted here as diffusion
	 * coefficient(s) \(D\) (only {@link IBS.MigrationType#DIFFUSION} is supported
	 * for ecological population updates, see {@link #checkMigration()}). On
	 * lattice geometries with a well defined spatial dimension \(\delta\) -
	 * disregarding boundary conditions, i.e. {@link GeometryType#LINEAR}
	 * (\(\delta=1\)), {@link GeometryType#SQUARE},
	 * {@link GeometryType#SQUARE_MOORE}, {@link GeometryType#SQUARE_NEUMANN},
	 * {@link GeometryType#SQUARE_NEUMANN_2ND}, {@link GeometryType#HEXAGONAL} and
	 * {@link GeometryType#TRIANGULAR} (\(\delta=2\)), as well as
	 * {@link GeometryType#CUBE} (\(\delta=3\)) - each migration probability is
	 * interpreted as the macroscopic diffusion coefficient \(D\) and converted
	 * according to \(\epsilon = D\,\delta\,N^{2/\delta}\), where \(N\) is the
	 * total number of sites. For all other geometries, where the spatial
	 * dimension is not defined, the migration probability is used directly as
	 * \(\epsilon\). Populates {@link #exchangeRates}, one entry per trait (see
	 * {@link #getMigrationProb(int)} for how fewer rates than traits are cycled
	 * to allow different traits to migrate at different rates).
	 */
	protected void updateExchangeRates() {
		if (exchangeRates == null || exchangeRates.length != nTraits)
			exchangeRates = new double[nTraits];
		if (getMigrationType() != MigrationType.DIFFUSION) {
			Arrays.fill(exchangeRates, 0.0);
			return;
		}
		int delta;
		switch (competition.getType()) {
			case LINEAR:
				delta = 1;
				break;
			case SQUARE:
			case SQUARE_MOORE:
			case SQUARE_NEUMANN:
			case SQUARE_NEUMANN_2ND:
			case HEXAGONAL:
			case TRIANGULAR:
				delta = 2;
				break;
			case CUBE:
				delta = 3;
				break;
			default:
				// spatial dimension not defined - use each migration probability directly
				delta = 0;
		}
		for (int t = 0; t < nTraits; t++) {
			double diffusion = getMigrationProb(t);
			if (diffusion <= 0.0) {
				exchangeRates[t] = 0.0;
				continue;
			}
			exchangeRates[t] = ((delta == 0) ? diffusion : diffusion * delta * Math.pow(nPopulation, 2.0 / delta));
		}
	}

	/**
	 * Computes the maximum ecological event rate for this species given the current
	 * set of rates. Needed both for rejection sampling of events and to weight
	 * species selection in multi-species simulations.
	 */
	protected void updateMaxRate() {
		// updates always involve focal, peer, opponent; cover all combinations
		updateExchangeRates();
		double maxExchangeRate = 0.0;
		for (double rate : exchangeRates) {
			if (rate > maxExchangeRate)
				maxExchangeRate = rate;
		}
		double rBirth = module.getMaxBirthRate();
		double rDeath = module.getMaxDeathRate();
		double[] compRates = module.getCompetitionRates();
		// determine maximum rates for birth and death events
		// note, updates always involve one focal and one peer as well as one model
		// in multi-species scenarios. hence we need to determine the maximum rates
		// of the following interactions:
		// focal, peer, other
		// X, 0, 0: birth (birth rate + fitness)
		// X, X, 0: competition (competition rate)
		// X, 0, Y: birth (birth rate + fitness + synergy with Y) or
		// death (competition with Y)
		// X, X, Y: death (competition with X and Y)
		// X, -, -: death happens in all cases with death rate
		//
		int idx = module.getId();
		double peerRate = (idx >= 0 && idx < compRates.length) ? compRates[idx] : 0.0;
		double peerComp = (peerRate > 0.0) ? peerRate : 0.0;
		double peerSynergy = (peerRate < 0.0) ? -peerRate : 0.0;
		double maxOppPos = 0.0;
		double maxOppNeg = 0.0;
		for (int n = 0; n < compRates.length; n++) {
			if (n == idx)
				continue;
			double comp = compRates[n];
			if (comp > maxOppPos)
				maxOppPos = comp;
			if (comp < 0.0 && -comp > maxOppNeg)
				maxOppNeg = -comp;
		}
		if (competition.isUndirected()) {
			// peer and the site available for placing offspring are the same site,
			// so birth (peer vacant) and same-species competition (peer occupied)
			// remain mutually exclusive; use the tighter, scenario-specific bound.
			// diffusion can apply regardless of whether the peer is vacant or
			// occupied, so it adds to both
			double maxVacant = rDeath + rBirth + maxFitness + peerSynergy + Math.max(maxOppPos, maxOppNeg);
			double maxOccupied = rDeath + peerComp + maxOppPos;
			maxRate = Math.max(maxVacant, maxOccupied) + maxExchangeRate;
		} else {
			// peer (upstream) and the site available for placing offspring
			// (downstream) are drawn independently, so birth and same-/cross-species
			// competition are no longer mutually exclusive and must be summed;
			// peerComp/peerSynergy are mutually exclusive by the sign of peerRate,
			// and the opponent term already takes the tighter of its two directions,
			// so this sum is exact, not an overestimate. maxExchangeRate is always 0.0
			// here since diffusion requires an undirected geometry, see
			// IBSPopulation#checkMigration()
			maxRate = rDeath + rBirth + maxFitness + peerSynergy + peerComp + Math.max(maxOppPos, maxOppNeg)
					+ maxExchangeRate;
		}
	}

	/**
	 * Gets the per capita birth rate of the individual at site {@code idx}, in
	 * the absence of any payoff/fitness contribution, see
	 * {@link #updatePlayerEcologyAt(int)}. By default this is the
	 * trait-independent rate of the module.
	 *
	 * @param idx the index of the (occupied) site
	 * @return the birth rate
	 */
	protected double getBirthRateAt(int idx) {
		return module.getBirthRate();
	}

	/**
	 * Gets the death rate of the individual at site {@code idx}, see
	 * {@link #updatePlayerEcologyAt(int)}. By default this is the
	 * trait-independent rate of the module.
	 *
	 * @param idx the index of the (occupied) site
	 * @return the death rate
	 */
	protected double getDeathRateAt(int idx) {
		return module.getDeathRate();
	}

	/**
	 * Gets the rate at which the individual at site {@code idx} exchanges places
	 * with a neighbour, see {@link #exchangeRates}. By default this is the rate of
	 * the first trait, which applies to every individual.
	 *
	 * @param idx the index of the (occupied) site
	 * @return the exchange rate
	 */
	protected double getExchangeRateAt(int idx) {
		return exchangeRates[0];
	}

	/**
	 * Mark site {@code idx} to become vacant, i.e. set its next trait to vacant.
	 * The change still needs to be committed. Must be implemented by populations
	 * admitting vacant sites that rely on the default
	 * {@link #updatePlayerEcologyAt(int)}.
	 *
	 * @param idx the index of the site to vacate
	 */
	protected void setNextVacantAt(int idx) {
		throw new UnsupportedOperationException("setNextVacantAt not implemented.");
	}

	/**
	 * Place the offspring of the individual at site {@code parent} onto the
	 * (vacant) site {@code dest}, including mutations (if any), and commit the
	 * change. By default, this is a Moran-type reproduction event, see
	 * {@link #maybeMutateMoran(int, int)}.
	 *
	 * @param parent the index of the parent
	 * @param dest   the index of the site that receives the offspring
	 */
	protected void reproduceAt(int parent, int dest) {
		maybeMutateMoran(parent, dest);
	}

	/**
	 * Perform a single ecological update of the individual with index {@code me}:
	 * <ol>
	 * <li>Focal individual dies with probability proportional to the death rate.
	 * <li>Otherwise, draw a random neighbour and, if unoccupied, place clonal
	 * offspring on neighboring site with probability proportional to fitness.
	 * </ol>
	 * Trait-specific rates are obtained from {@link #getBirthRateAt(int)},
	 * {@link #getDeathRateAt(int)} and {@link #getExchangeRateAt(int)}, while
	 * {@link #setNextVacantAt(int)} and {@link #reproduceAt(int, int)} implement
	 * death and birth, respectively.
	 *
	 * @param me the index of the focal site
	 * @return the number of elapsed realtime units
	 */
	protected int updatePlayerEcologyAt(int me) {
		debugFocal = me;
		debugModel = -1;
		// pickUpstreamSiteAt/pickDownstreamSiteAt below set debugModels/debugNModels
		// as a side effect, but only on some branches (e.g. never on focalDies());
		// reset here so a stale group from an earlier, unrelated event doesn't leak
		// into debugMarkChange()
		debugNModels = 0;
		if (maxRate < 0.0)
			updateMaxRate();
		double rDeath = getDeathRateAt(me);
		int nPop = getPopulationSize();
		double randomEvent = random01() * maxRate;
		if (randomEvent < rDeath)
			return focalDies(me, nPop);

		randomEvent -= rDeath;
		rDeath = 0.0;
		double[] compRates = module.getCompetitionRates();
		double rBirth = getBirthRateAt(me);
		int nSpecies = compRates.length;
		if (nSpecies > 1) {
			// multi-species scenario: pick opponent species; oppIdx < 0 means no
			// upstream neighbour in the opponent population (source node on a
			// directed geometry) and hence no cross-species effect
			int specIdx = (module.getId() + 1
					+ (nSpecies == 2 ? 0 : random0n(nSpecies - 1))) % nSpecies;
			IBSPopulation<?, ?> oppPop = module.getSpecies(specIdx).getIBSPopulation();
			int oppIdx = oppPop.pickUpstreamSiteAt(me);
			if (oppIdx >= 0 && !oppPop.isVacantAt(oppIdx)) {
				double comp = compRates[specIdx];
				if (comp > 0.0)
					rDeath += comp; // cross-species competition
				else
					rBirth -= comp; // cross-species synergy
			}
		}
		// peer interactions: an upstream neighbour threatens to invade this site
		// (analogous to death-Birth updating, where a vacant site is filled by one
		// of its incoming neighbours) and so drives competition/synergy affecting
		// this individual's own rates; no upstream neighbour (peer < 0) means
		// nothing threatens to invade and neither applies
		int peer = pickUpstreamSiteAt(me);
		boolean peerVacant = false;
		if (peer >= 0) {
			peerVacant = isVacantAt(peer);
			double rate = compRates[module.getId()];
			if (peerVacant) {
				if (rate < 0.0)
					rBirth -= rate; // peer synergy/mutualism
			} else if (rate > 0.0)
				rDeath += rate; // peer competition
		}
		// diffusion: focal and peer trade places if they differ, including peer
		// being vacant (focal hops into the empty neighbouring site); the rate is
		// that of the focal's own trait (each individual carries its own mobility
		// when it is its turn to update); requires an undirected geometry, already
		// enforced by IBSPopulation#checkMigration()
		double focalExchangeRate = getExchangeRateAt(me);
		double rDiff = (peer >= 0 && focalExchangeRate > 0.0 && !haveSameTrait(peer, me)) ? focalExchangeRate
				: 0.0;
		// offspring, in turn, is placed on a downstream neighbour (analogous to
		// Birth-death updating); on undirected geometries upstream and downstream
		// neighbours coincide, so reuse peer instead of drawing (and checking) again;
		// no downstream neighbour (dest < 0) means nowhere to place offspring
		boolean undirected = competition.isUndirected();
		int dest = undirected ? peer : pickDownstreamSiteAt(me);
		// pickUpstreamSiteAt/pickDownstreamSiteAt above set debugModels/debugNModels
		// as a side effect (for the benefit of other update rules); ecology only ever
		// highlights debugFocal/debugModel, so discard that side effect again
		debugNModels = 0;
		if (dest >= 0 && (undirected ? peerVacant : isVacantAt(dest))) {
			// destination vacant: add fitness contribution if module implements Payoffs
			if (module instanceof Payoffs) {
				// ephemeral scores are never persisted; compute freshly right before use
				if (playerScoring.equals(ScoringType.EPHEMERAL))
					playGameAt(me);
				rBirth += getFitnessAt(me);
			}
		} else
			rBirth = 0.0; // birth not possible if destination occupied or none exists
		// determine event
		if (randomEvent > rBirth + rDeath + rDiff) {
			// nothing happened, no time elapsed
			return 0;
		}
		if (randomEvent < rBirth) {
			// birth event: fill vacant neighbor site
			reproduceAt(me, dest);
			debugModel = dest;
			updateMaxRate();
			return 1;
		}
		randomEvent -= rBirth;
		if (randomEvent < rDeath)
			return focalDies(me, nPop);
		// diffusion: focal and peer trade places; use the generic swap path so
		// scores, fitnesses and interaction counts remain consistent with the move.
		swapSitesAt(me, peer);
		debugModel = peer;
		updateMaxRate();
		return 1;
	}

	/**
	 * Helper method to perform the death of the focal individual. Returns
	 * {@code -1} if the population goes extinct and {@code 1} otherwise.
	 *
	 * @param me   the index of the focal individual
	 * @param nPop the current population size
	 * @return {@code -1} if the population goes extinct and {@code 1} otherwise
	 */
	private int focalDies(int me, int nPop) {
		// vacate focal site
		setNextVacantAt(me);
		if (module instanceof Payoffs)
			updateScoreAt(me, true);
		else
			commitTraitAt(me);
		if (nPop == 1)
			return -1;
		updateMaxRate();
		return 1;
	}

	/**
	 * Perform a single update of the individual with index {@code me}. Returns
	 * {@code true} if the individual adopted the trait of the reference individual.
	 * Does not imply that the trait changed in discrete modules. Whether the
	 * individuals score is reset depends on {@link #playerScoring}
	 *
	 * @param me the index of the focal individual
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #resetScoreAt(int)
	 */
	public boolean updatePlayerAt(int me) {
		debugFocal = me;
		// note: choose random neighbor among in-neighbors (those are upstream to serve
		// as models; this is the opposite for birth-death scenarios)
		compGroup.pickAt(me, false);
		debugNModels = compGroup.nSampled;
		debugModels = compGroup.group;
		debugModel = -1;
		if (playerScoring.equals(ScoringType.EPHEMERAL)) {
			// calculate scores of all individual involved in updating
			playGameAt(me);
			for (int i = 0; i < debugNModels; i++)
				playGameAt(debugModels[i]);
		}
		return updatePlayerAt(me, debugModels, debugNModels);
	}

	/**
	 * Perform a single update of the individual with index {@code me} using the
	 * {@code rGroupSize} models in the array {@code refGroup}. Returns
	 * {@code true} if the individual changed its trait to signal that the
	 * focal individual's score will need to be reset.
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #resetScoreAt(int)
	 */
	public boolean updatePlayerAt(int me, int[] refGroup, int rGroupSize) {
		if (rGroupSize <= 0)
			return false;

		boolean switched;
		switch (playerUpdate.getType()) {
			case BEST_RESPONSE: // best-response update
				// this makes little sense for continuous traits - should not happen...
				// takes entire population (mean-field) or entire neighborhood into account.
				// for details check updatePlayerBestReply() in DPopulation.java
				switched = updatePlayerBestResponse(me, refGroup, rGroupSize);
				break;

			case BEST: // best update
				switched = updatePlayerBest(me, refGroup, rGroupSize);
				break;

			case BEST_RANDOM: // best update - equal payoffs 50% chance to switch
				switched = updatePlayerBestHalf(me, refGroup, rGroupSize);
				break;

			case PROPORTIONAL: // proportional update
				switched = updateProportionalAbs(me, refGroup, rGroupSize);
				break;

			case IMITATE_BETTER: // imitation update (better traits only)
				switched = updateReplicatorPlus(me, refGroup, rGroupSize);
				break;

			case IMITATE: // imitation update
				switched = updateReplicatorHalf(me, refGroup, rGroupSize);
				break;

			case THERMAL: // fermi update
				switched = updateThermal(me, refGroup, rGroupSize);
				break;

			default:
				throw new UnsupportedOperationException("Unknown update method for players (" + playerUpdate + ")");
		}
		if (maybeMutateAt(me, switched))
			return true;
		if (playerScoring.equals(ScoringType.RESET_ON_CHANGE))
			// signal change only if actual change of trait occurred
			return switched && !isSameTrait(me);
		return switched;
	}

	/**
	 * Updates the focal individual with index {@code me} by adopting the trait
	 * of the best performing reference individual among the {@code rGroupSize}
	 * models in the array {@code refGroup}. Returns {@code true} if the individual
	 * adopted the trait of the reference individual. Does not imply that the trait
	 * changed in discrete modules. Whether the individuals score is reset depends
	 * on {@link #playerScoring}.
	 * 
	 * <h3>Notes:</h3>
	 * <ol>
	 * <li>If the scores of two reference individuals tie but exceed the focal
	 * individual's score, expert advice is needed.
	 * <li>If the focal individual's score is highest but ties with one or more
	 * reference individuals the focal individual keeps its trait.
	 * <li>For the best update it does not matter whether scores are averaged or
	 * accumulated.
	 * </ol>
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #preferredPlayerBest(int, int, int)
	 * @see #resetScoreAt(int)
	 */
	protected boolean updatePlayerBest(int me, int[] refGroup, int rGroupSize) {

		// neutral case: no one is better -> nothing happens
		if (isNeutral)
			return false;

		int bestPlayer = me;
		// if the individual's score is highest but ties with a reference, the
		// individual sticks to it's trait.
		double bestScore = getFitnessAt(me) + Model.EPS;
		boolean switched = false;

		for (int i = 0; i < rGroupSize; i++) {
			int aPlayer = refGroup[i];
			double aScore = getFitnessAt(aPlayer);
			double bScore = aScore;
			if (Math.abs(bestScore - bScore) < Model.EPS) {
				// we need some expert advice on which trait is the preferred one
				// does 'me' prefer 'aPlayer' over 'bestPlayer'?
				if (preferredPlayerBest(me, bestPlayer, aPlayer))
					bScore += Model.EPS;
				else
					bScore -= Model.EPS;
			}
			if (bestScore > bScore)
				continue;
			bestScore = aScore;
			bestPlayer = aPlayer;
			switched = true;
		}
		if (!switched)
			return false;
		updateFromModelAt(me, bestPlayer);
		return true;
	}

	/**
	 * Updates the focal individual with index {@code me} by adopting the trait
	 * of the best performing reference individual among the the {@code rGroupSize}
	 * models in the array {@code refGroup}. If the scores of two (or more)
	 * references or the score of the focal individual and one (or more)
	 * reference(s) tie, then a coin toss decides which trait to keep/adopt.
	 * Returns {@code true} if the individual adopted the trait of the reference
	 * individual. Does not imply that the trait changed in discrete modules.
	 * Whether the individuals score is reset depends on
	 * {@link #playerScoring}.
	 * 
	 * <h3>Notes:</h3>
	 * For the best update it does not matter whether scores are averaged or
	 * accumulated.
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #resetScoreAt(int)
	 */
	protected boolean updatePlayerBestHalf(int me, int[] refGroup, int rGroupSize) {
		int bestPlayer = me;
		double bestScore = getFitnessAt(me);
		boolean switched = false;

		for (int i = 0; i < rGroupSize; i++) {
			int aPlayer = refGroup[i];
			double aScore = getFitnessAt(aPlayer);
			if (aScore > bestScore) {
				bestScore = aScore;
				bestPlayer = aPlayer;
				switched = true;
				continue;
			}
			if (Math.abs(aScore - bestScore) < Model.EPS && random01() < 0.5) {
				// equal scores - switch with probability 50%
				bestPlayer = aPlayer;
				switched = true;
			}
		}
		if (!switched)
			return false;
		updateFromModelAt(me, bestPlayer);
		return true;
	}

	/**
	 * Updates the focal individual with index {@code me} by adopting the trait
	 * of one reference individual (including itself) among the the
	 * {@code rGroupSize} models in the array {@code refGroup} with a probability
	 * proportional to their scores. Returns {@code true} if the individual adopted
	 * the trait of the reference individual. Does not imply that the trait changed
	 * in discrete modules. Whether the individuals score is reset depends on
	 * {@link #playerScoring}.
	 *
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #resetScoreAt(int)
	 */
	protected boolean updateProportionalAbs(int me, int[] refGroup, int rGroupSize) {
		// neutral case: choose random neighbor or individual itself
		if (isNeutral) {
			int hit = random0n(rGroupSize + 1);
			if (hit == rGroupSize)
				return false;
			updateFromModelAt(me, refGroup[hit]);
			return true;
		}

		double myFitness = getFitnessAt(me) - minFitness;
		double totFitness = myFitness;
		for (int i = 0; i < rGroupSize; i++) {
			double aScore = getFitnessAt(refGroup[i]) - minFitness;
			groupScores[i] = aScore;
			totFitness += aScore;
		}
		if (totFitness <= 0.0) { // everybody has the minimal score - pick at random
			int hit = random0n(rGroupSize + 1);
			if (hit == rGroupSize)
				return false;
			updateFromModelAt(me, refGroup[hit]);
			return true;
		}

		double choice = random01() * totFitness;
		double bin = myFitness;
		if (choice <= bin)
			return false; // individual keeps its place

		choice -= bin;
		for (int i = 0; i < rGroupSize; i++) {
			bin = groupScores[i];
			if (choice <= bin) {
				updateFromModelAt(me, refGroup[i]);
				return true;
			}
			choice -= bin;
		}
		// should not get here!
		throw new IllegalStateException("Problem in updateProportionalAbs()...");
	}

	/**
	 * Updates the focal individual with index {@code me} by adopting the trait
	 * of one reference individual among the the {@code rGroupSize} models in the
	 * array {@code refGroup}. The focal individual \(i\) imitates the trait of a
	 * <em>better</em> performing reference individual \(j\) with a probability
	 * proportional to the difference in fitness:
	 * \[p_{i\to j} = \frac{(f_i-f_j)_+}\alpha,\]
	 * where \(\alpha\) denotes a normalization factor to ensure \(p_{i\to
	 * j}\in[0,1]\). Returns {@code true} if the individual adopted the trait
	 * of the reference individual. Does not imply that the trait changed in
	 * discrete modules. Whether the individuals score is reset depends on
	 * {@link #playerScoring}.
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #resetScoreAt(int)
	 */
	protected boolean updateReplicatorPlus(int me, int[] refGroup, int rGroupSize) {
		return updateReplicator(me, refGroup, rGroupSize, true);
	}

	/**
	 * Updates the focal individual with index {@code me} by adopting the trait
	 * of one reference individual among the the {@code rGroupSize} models in the
	 * array {@code refGroup}. The focal individual \(i\) imitates the trait of a
	 * reference individual \(j\) with a probability proportional to the difference
	 * in fitness:
	 * \[p_{i\to j} = \frac{f_i-f_j}\alpha\]
	 * where \(\alpha\) denotes a normalization factor to ensure \(p_{i\to
	 * j}\in[0,1]\). This corresponds to the microscopic updating which recovers the
	 * standard replicator equation in the continuum limit. Returns {@code true} if
	 * the individual adopted the trait of the reference individual. Does not imply
	 * that the trait changed in discrete modules. Whether the individuals score is
	 * reset depends on {@link #playerScoring}.
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #resetScoreAt(int)
	 */
	protected boolean updateReplicatorHalf(int me, int[] refGroup, int rGroupSize) {
		return updateReplicator(me, refGroup, rGroupSize, false);
	}

	/**
	 * Helper method for replicator type updates. Returns {@code true} if the
	 * individual adopted the trait of the reference individual. Does not imply that
	 * the trait changed in discrete modules. Whether the individuals score is reset
	 * depends on {@link #playerScoring}.
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @param betterOnly the flag to indicate whether only better performing
	 *                   reference individuals are considered
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #updateReplicatorPlus(int, int[], int)
	 * @see #updateReplicatorHalf(int, int[], int)
	 */
	private boolean updateReplicator(int me, int[] refGroup, int rGroupSize, boolean betterOnly) {
		// neutral case
		if (isNeutral)
			return updateReplicatorNeutral(me, refGroup, rGroupSize, betterOnly);

		double myFitness = getFitnessAt(me);
		double noise = playerUpdate.getNoise();
		double nProb;
		// generalize update to competition among arbitrary numbers of players
		if (noise <= 0.0) // zero noise
			nProb = updateReplicatorNoNoise(refGroup, rGroupSize, myFitness, betterOnly);
		else // some noise
			nProb = updateReplicatorNoise(refGroup, rGroupSize, myFitness, betterOnly);
		double norm = cProbs[rGroupSize - 1];

		if (norm <= 0.0)
			return false;

		double choice = random01();
		if (choice >= 1.0 - nProb)
			return false;

		// optimization
		if (rGroupSize == 1) {
			updateFromModelAt(me, refGroup[0]);
			return true;
		}

		// normalize cumulative probabilities only if and when needed
		norm = (1.0 - nProb) / norm;
		for (int i = 0; i < rGroupSize; i++) {
			if (choice < cProbs[i] * norm) {
				updateFromModelAt(me, refGroup[i]);
				return true;
			}
		}
		/* should not get here! */
		throw new IllegalStateException(
				"Problem in " + (betterOnly ? "updateReplicatorPlus()..." : "updateReplicatorHalf()..."));
	}

	/**
	 * Replicator type update in the neutral case.
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @param betterOnly the flag to indicate whether only better performing
	 *                   reference individuals are considered
	 * @return {@code true} if trait of reference adopted
	 */
	private boolean updateReplicatorNeutral(int me, int[] refGroup, int rGroupSize, boolean betterOnly) {
		// return if betterOnly because no one is better
		if (betterOnly)
			return false;
		// choose random neighbor or individual itself
		int hit = random0n(rGroupSize + 1);
		if (hit == rGroupSize)
			return false;
		updateFromModelAt(me, refGroup[hit]);
		return true;

	}

	/**
	 * Replicator type update without noise.
	 * 
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @param myFitness  the fitness of the focal individual
	 * @param betterOnly the flag to indicate whether only better performing
	 *                   reference individuals are considered
	 * @return the probability of no adoption
	 */
	private double updateReplicatorNoNoise(int[] refGroup, int rGroupSize, double myFitness, boolean betterOnly) {
		double error = playerUpdate.getError();
		double aProb;
		double equalProb = betterOnly ? error : 0.5;
		double aDiff = getFitnessAt(refGroup[0]) - myFitness;
		if (aDiff > 0.0)
			aProb = 1.0 - error;
		else if (aDiff < 0.0)
			aProb = error;
		else
			aProb = equalProb;
		double nProb = 1.0 - aProb;
		cProbs[0] = aProb;
		if (rGroupSize > 1) {
			for (int i = 1; i < rGroupSize; i++) {
				aDiff = getFitnessAt(refGroup[i]) - myFitness;
				if (aDiff > 0.0)
					aProb = 1.0 - error;
				else if (aDiff < 0.0)
					aProb = error;
				else
					aProb = equalProb;
				cProbs[i] = cProbs[i - 1] + aProb;
				nProb *= 1.0 - aProb;
			}
		}
		return nProb;
	}

	/**
	 * Replicator type update with noise.
	 * 
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @param myFitness  the fitness of the focal individual
	 * @param betterOnly the flag to indicate whether only better performing
	 *                   reference individuals are considered
	 * @return the probability of no adoption
	 */
	private double updateReplicatorNoise(int[] refGroup, int rGroupSize, double myFitness, boolean betterOnly) {
		if (playerScoreAveraged || adjustScores || playerScoring.equals(ScoringType.EPHEMERAL)) {
			double error = playerUpdate.getError();
			double noise = playerUpdate.getNoise();
			double inoise = (noise <= 0.0 ? 1.0 : 1.0 / noise);
			double shift = 0.0;
			if (!betterOnly) {
				inoise *= 0.5;
				shift = 0.5;
			}
			inoise /= (maxFitness - minFitness);
			// generalize update to competition among arbitrary numbers of players
			double aProb = Math.min(1.0 - error,
					Math.max(error, (getFitnessAt(refGroup[0]) - myFitness) * inoise + shift));
			double nProb = 1.0 - aProb;
			cProbs[0] = aProb;
			if (rGroupSize > 1) {
				for (int i = 1; i < rGroupSize; i++) {
					aProb = Math.min(1.0 - error,
							Math.max(error, (getFitnessAt(refGroup[i]) - myFitness) * inoise + shift));
					cProbs[i] = cProbs[i - 1] + aProb;
					nProb *= 1.0 - aProb;
				}
			}
			return nProb;
		}
		// not ready for unbounded accumulated payoffs... check() should catch this
		throw new UnsupportedOperationException("cannot handle unbounded accumulated scores");
	}

	/**
	 * Updates the focal individual with index {@code me} by adopting the trait
	 * of one reference individual among the the {@code rGroupSize} models in the
	 * array {@code refGroup}. The focal individual \(i\) imitates the trait of a
	 * reference individual \(j\) with a probability proportional to the difference
	 * in fitness:
	 * \[p_{i\to j} = \frac1{1+\exp(-(f_i-f_j)/T)}\]
	 * where \(T\) denotes the temperature (or noise) in adopting a trait. In the
	 * limit \(T\to\infty\) imitation reduces to a coin toss, \(p_{i\to j}=1/2\). In
	 * contrast, for \(T\to 0\) it converges to the step-function, with
	 * \(\Theta(x)=1\) for positive \(x\), \(\Theta(x)=0\) for \(x\) negative and
	 * \(\Theta(0)=1/2\). Returns {@code true} if the individual adopted the trait
	 * of the reference individual. Does not imply that the trait changed in
	 * discrete modules. Whether the individuals score is reset depends on
	 * {@link #playerScoring}.
	 *
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return {@code true} if trait of reference adopted
	 * 
	 * @see #resetScoreAt(int)
	 */
	protected boolean updateThermal(int me, int[] refGroup, int rGroupSize) {
		// neutral case: choose random neighbor or individual itself
		if (isNeutral) {
			int hit = random0n(rGroupSize + 1);
			if (hit == rGroupSize)
				return false;
			updateFromModelAt(me, refGroup[hit]);
			return true;
		}

		double nProb;
		// generalize update to competition among arbitrary numbers of players
		if (playerUpdate.getNoise() <= 0.0) // zero noise
			nProb = updateThermalNoNoise(me, refGroup, rGroupSize);
		else // some noise
			nProb = updateThermalNoise(me, refGroup, rGroupSize);
		double norm = cProbs[rGroupSize - 1];
		if (norm <= 0.0)
			return false;

		double choice = random01();
		if (choice >= 1.0 - nProb)
			return false;

		// optimization
		if (rGroupSize == 1) {
			updateFromModelAt(me, refGroup[0]);
			return true;
		}

		// normalize cumulative probabilities only if and when needed
		norm = (1.0 - nProb) / norm;
		for (int i = 0; i < rGroupSize; i++) {
			if (choice < cProbs[i] * norm) {
				updateFromModelAt(me, refGroup[i]);
				return true;
			}
		}
		// should not get here! doesn't return
		return updateFailed(me, rGroupSize, nProb, norm, choice);
	}

	/**
	 * Thermal update without noise.
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return the probability of no adoption
	 */
	private double updateThermalNoNoise(int me, int[] refGroup, int rGroupSize) {
		double aProb;
		double error = playerUpdate.getError();
		double myFitness = getFitnessAt(me);
		double aDiff = getFitnessAt(refGroup[0]) - myFitness;
		if (aDiff > 0.0)
			aProb = 1.0 - error;
		else
			aProb = (aDiff < 0.0 ? error : 0.5);
		double nProb = 1.0 - aProb;
		cProbs[0] = aProb;
		if (rGroupSize > 1) {
			for (int i = 1; i < rGroupSize; i++) {
				aDiff = getFitnessAt(refGroup[i]) - myFitness;
				if (aDiff > 0)
					aProb = 1.0 - error;
				else
					aProb = (aDiff < 0.0 ? error : 0.5);
				cProbs[i] = cProbs[i - 1] + aProb;
				nProb *= 1.0 - aProb;
			}
		}
		return nProb;
	}

	/**
	 * Thermal update with noise.
	 * 
	 * @param me         the index of the focal individual
	 * @param refGroup   the group of reference individuals
	 * @param rGroupSize the number of reference individuals
	 * @return the probability of no adoption
	 */
	private double updateThermalNoise(int me, int[] refGroup, int rGroupSize) {
		double noise = playerUpdate.getNoise();
		double error = playerUpdate.getError();
		double inoise = 1.0 / noise;
		double myFitness = getFitnessAt(me);
		// the increased accuracy of Math.expm1(x) for x near 0 is not so important but
		// hopefully this also means the accuracy is more symmetrical for x and 1/x
		double aProb = Math.min(1.0 - error, Math.max(error,
				1.0 / (2.0 + Math.expm1(-(getFitnessAt(refGroup[0]) - myFitness) * inoise))));
		double nProb = 1.0 - aProb;
		cProbs[0] = aProb;
		if (rGroupSize > 1) {
			for (int i = 1; i < rGroupSize; i++) {
				aProb = Math.min(1.0 - error, Math.max(error,
						1.0 / (2.0 + Math.expm1(-(getFitnessAt(refGroup[i]) - myFitness) * inoise))));
				cProbs[i] = cProbs[i - 1] + aProb;
				nProb *= 1.0 - aProb;
			}
		}
		return nProb;
	}

	/**
	 * Handle failed adoption decision and log diagnostic details before aborting.
	 * 
	 * @param me         the focal individual index
	 * @param rGroupSize number of reference individuals considered
	 * @param nProb      residual probability of no adoption
	 * @param norm       normalization constant for cumulative probabilities
	 * @param choice     sampled random number that failed to match a candidate
	 * @return never returns control
	 */
	private boolean updateFailed(int me, int rGroupSize, double nProb, double norm, double choice) {
		debugUpdate(me, rGroupSize, nProb, norm, choice);
		engine.fatal("failed to pick individual...");
		// does not get here,
		return false;
	}

	/**
	 * Log report if updating failed to shed better light on what might be the root
	 * cause for the failure.
	 * 
	 * @param me         the index of the focal individual
	 * @param rGroupSize number of reference individuals considered
	 * @param nProb      residual probability of no adoption
	 * @param norm       normalization constant for cumulative probabilities
	 * @param choice     sampled random value that failed to match a candidate
	 */
	protected void debugUpdate(int me, int rGroupSize, double nProb, double norm, double choice) {
		Logger logger = engine.getLogger();
		if (!logger.isLoggable(Level.FINE))
			return;
		StringBuilder sb = new StringBuilder();
		sb.append("Report: myScore=").append(getFitnessAt(me))
				.append(", nProb=").append(nProb)
				.append(", norm=").append(norm)
				.append(", choice=").append(choice)
				.append("\nCumulative probabilities: ");
		for (int i = 0; i < rGroupSize; i++)
			sb.append(cProbs[i]).append('\t');
		logger.fine(sb.toString());
	}

	/**
	 * Returns the minimum score {@code min} in this population, taking the
	 * population structure and payoff accounting into account.
	 * 
	 * @return the processed minimum score
	 */
	public double getMinScore() {
		double min = ((Payoffs) module).getMinPayoff();
		// with vacant sites, isolated individuals do not interact and score zero
		if (vacantIdx >= 0)
			min = Math.min(min, 0.0);
		if (playerScoreAveraged)
			return min;
		// accumulated payoffs
		GeometryFeatures features = interaction.getFeatures();
		return processScore(min, (min < 0.0 ? features.maxOut : features.minOut));
	}

	/**
	 * Returns the maximum score {@code min} in this population, taking the
	 * population structure and payoff accounting into account.
	 * 
	 * @return the processed maximum score
	 */
	public double getMaxScore() {
		double max = ((Payoffs) module).getMaxPayoff();
		// with vacant sites, isolated individuals do not interact and score zero
		if (vacantIdx >= 0)
			max = Math.max(max, 0.0);
		if (playerScoreAveraged)
			return max;
		// accumulated payoffs
		GeometryFeatures features = interaction.getFeatures();
		return processScore(max, (max < 0.0 ? features.minOut : features.maxOut));
	}

	/**
	 * Process the accumulated {@code score} in this population, taking the
	 * updating into account. In heterogeneous networks {@code count} must refer to
	 * the highest degree for maximum scores and the lowest degree for minimum
	 * scores.
	 * 
	 * @param score the minimum or maximum score
	 * @param count the number of interactions for the score
	 * @return the processed extremal score
	 */
	protected double processScore(double score, int count) {
		if (adjustScores) {
			// getMinGameScore in module must deal with structure and games
			if (module.isPairwise()) {
				// count == 0 for well-mixed populations, with vacancies, at most
				// nPopulation-1 interactions
				if (count == 0)
					return 2 * (nPopulation - 1) * score;
				return 2 * count * score;
			}
			// each individual participates in at most nGroup interactions
			return module.getNGroup() * score;
		}
		if (playerScoring == ScoringType.EPHEMERAL) {
			// count == 0 for well-mixed populations
			int nNeigh = (count == 0 ? nPopulation - 1 : count);
			if (interGroup.nSamples > 0) {
				// random sampling of nSamples interactions, see IBSGroup#nMembers
				if (module.isPairwise())
					// distinct partners, limited by the number of neighbours
					return Math.min(interGroup.nSamples, nNeigh) * score;
				// independently sampled groups; a single group if all neighbours are
				// needed to fill it
				return (nNeigh <= module.getNGroup() - 1 ? 1 : interGroup.nSamples) * score;
			}
			// pairwise interactions with all neighbours
			if (module.isPairwise())
				return nNeigh * score;
			// a single group interaction with all neighbours or, for groups smaller than
			// the neighbourhood, one interaction per neighbour (regular structures only)
			return (nNeigh > module.getNGroup() - 1 ? nNeigh : 1) * score;
		}
		// not ready for unbounded accumulated payoffs... check() should catch this
		throw new IllegalStateException("cannot handle unbounded accumulated scores");
	}

	/**
	 * Retrieve and store extremal scores and fitnesses to reduce calls to
	 * {@link Module}.
	 */
	public void updateMinMaxScores() {
		// maximum rate of ecological events depends on maxFitness
		maxRate = -1.0;
		if (!(module instanceof Payoffs))
			return;
		minScore = getMinScore();
		maxScore = getMaxScore();
		isNeutral = ((Payoffs) module).isNeutral();
		minFitness = map2fit.map(minScore);
		maxFitness = map2fit.map(maxScore);
	}

	/**
	 * Check all model parameters for consistency and adjust if necessary (and
	 * feasible). Returns {@code true} if adjustments require a reset. Free memory
	 * if possible and request a reset if new memory needs to be allocated.
	 * 
	 * @return {@code true} if reset is required
	 * 
	 * @see Model#check()
	 * @see Model#reset()
	 * @see #reset()
	 */
	public boolean check() {
		staticmodule = module.isStatic() ? (Features.Static) module : null;
		int ot = nTraits;
		nTraits = module.getNTraits();
		boolean doReset = (ot != nTraits);
		int ovi = vacantIdx;
		vacantIdx = module.getVacantIdx();
		doReset |= (ovi != vacantIdx);
		nPopulation = module.getNPopulation();
		map2fit = module.getMap2Fitness();
		playerUpdate = module.getPlayerUpdate();
		// rates of ecological events may have changed
		maxRate = -1.0;

		doReset |= checkGeometry();
		// Note: now that interaction and competition are set, we still cannot set
		// structure to null because of subsequent CLO parsing

		int nGroup = module.getNGroup();
		doReset |= checkInteractions(nGroup);

		// check consistency of migration settings
		checkMigration();

		// check settings for modules implementing Payoffs
		if (module instanceof Payoffs)
			doReset |= checkPayoffs(nGroup);
		else {
			// free up resources, module has no payoffs, e.g. contact process
			nMixedInter = -1;
			adjustScores = false;
			playerScoring = ScoringType.NONE;
			scores = null;
			fitness = null;
			interactions = null;
			typeFitness = null;
			typeScores = null;
			maxFitness = 0.0;
			// populations with a vacant trait never sample contacts
			if (vacantIdx < 0)
				checkContacts();
		}

		if (useTags) {
			if (tags == null || tags.length != nPopulation)
				tags = new double[nPopulation];
		} else
			tags = null;

		// check for scenarios that are untested or work in progress
		checkLimitedTesting();
		return doReset || checkOptimizations();
	}

	/**
	 * Check the number of contacts in contact processes. In well-mixed populations
	 * a susceptible individual receives \(k\,p\,x\) transmissions per update, where
	 * \(k\) denotes the number of contacts, \(p\) the probability of transmission
	 * and \(x\) the frequency of the transmitting trait. Only for \(k\,p\,x\ll1\)
	 * do those act independently and the dynamics reduces to mass action, i.e. to
	 * the mean-field dynamics of the corresponding differential equations. For more
	 * contacts the exposures overlap, at most one of them can take effect per
	 * update, and the effective rate of transmission saturates. A single contact,
	 * \(k=1\), recovers mass action exactly and is the default.
	 * <p>
	 * In structured populations \(k\) is bounded by the neighbourhood size and does
	 * not scale with the population size. No mean-field limit is expected there in
	 * the first place, hence no warning.
	 *
	 * @see IBS#cloContacts
	 * @see IBSDPopulation#countContactsAt(int, int)
	 */
	void checkContacts() {
		if (!competition.isType(GeometryType.WELLMIXED))
			return;
		int nContacts = compGroup.getNSamples();
		int nOthers = nPopulation - 1;
		int k = (nContacts == IBSGroup.SAMPLING_ALL || nContacts >= nOthers) ? nOthers : nContacts;
		if (k > 1)
			engine.logWarning(
					"effective rates scale with the number of contacts (" + k
							+ ") and may saturate; use --contacts 1 for mean-field dynamics.");
	}

	/**
	 * Check the interaction and competition geometries for consistency and adjust
	 * if necessary (and feasible).
	 *
	 * @return {@code true} if reset is required
	 */
	boolean checkGeometry() {
		boolean doReset = false;
		// competition geometry in use, possibly a fallback to the interaction geometry
		AbstractGeometry previous = competition;
		// restore requested competition geometry if the previous check fell back
		AbstractGeometry rejected = rejectedCompetition;
		if (rejected != null) {
			competition = rejected;
			rejectedCompetition = null;
		}
		// --geometry provides sane defaults
		AbstractGeometry structure = module.getGeometry();
		IBS ibs = (IBS) engine.getModel();
		if (!ibs.cloGeometryInteraction.isSet()) {
			doReset |= (interaction != structure);
			// use default for interaction
			interaction = structure;
		}
		boolean derivedCompetition = false;
		if (!ibs.cloGeometryCompetition.isSet()) {
			boolean keepDerived = opponent != this && competition != null && interaction != null
					&& competition.isDerivedFrom(interaction);
			if (!keepDerived) {
				doReset |= (competition != structure);
				// use default for competition
				competition = structure;
			} else {
				derivedCompetition = true;
			}
		}
		boolean sameGeometry = interaction.equals(competition) || derivedCompetition;
		interaction.setSingle(sameGeometry);
		competition.setSingle(sameGeometry);
		interGroup.setGeometry(interaction);
		compGroup.setGeometry(competition);

		// set names of geometries
		setGeometryNames();

		// check geometries
		// Note: interaction and competition geometries may require different population
		// sizes. Settle on a common size first such that the geometries change at most
		// once and only if the common size does.
		int request = nPopulation;
		if (!interaction.isSingle()) {
			int common = interaction.commonSize(competition, nPopulation);
			if (common > 0) {
				nPopulation = common;
				doReset |= updateGeometry(competition, 1);
			} else {
				// the interaction geometry prevails. keep the requested competition geometry
				// to recognize the same fallback in subsequent checks. if the fallback is
				// unchanged, keep the geometry in use, which reset() may have derived from
				// the interaction geometry.
				boolean unchanged = rejected == competition && previous != null
						&& (previous == interaction || previous.isDerivedFrom(interaction));
				if (!unchanged) {
					engine.logWarning("interaction and competition geometries '" + interaction.getType().getTitle()
							+ "' and '" + competition.getType().getTitle()
							+ "' have no common size - using interaction geometry for competition!");
					doReset = true;
				}
				rejectedCompetition = competition;
				competition = unchanged ? previous : interaction;
				interaction.setSingle(true);
				compGroup.setGeometry(competition);
				setGeometryNames();
			}
		}
		doReset |= updateGeometry(interaction, 0);
		// population structure may require special population sizes
		warnSize(request);
		module.setNPopulation(interaction.getSize());
		nPopulation = interaction.getSize(); // keep local copy in sync
		// check consistency of geometry (only if --consistency is set)
		if (checkConsistency) {
			if (!interaction.checkConsistency())
				nIssues++;
			if (!interaction.isSingle() && !competition.checkConsistency())
				nIssues++;
		}
		return doReset;
	}

	/**
	 * Report the adjustment of the requested population size to the size required
	 * by the geometries, but only if the population size was set explicitly and
	 * not for the same adjustment again, e.g. when re-applying the same options.
	 * Requesting the adjusted size itself does not count as a different
	 * adjustment, but changing the geometries does.
	 *
	 * @param request the requested population size
	 */
	private void warnSize(int request) {
		int size = interaction.getSize();
		// note: identical geometries are only recognized as such once initialized.
		// hence, always include the requested competition geometry
		String geometries = ":" + interaction.getCLOArg() + ":" + getRequestedCompetition().getCLOArg();
		if (request == size) {
			// forget adjustments of other geometries, such that switching back warns again
			if (sizeAdjustment != null && !sizeAdjustment.endsWith(geometries))
				sizeAdjustment = null;
			return;
		}
		boolean common = !interaction.isSingle();
		String adjustment = request + "->" + size + geometries;
		if (adjustment.equals(sizeAdjustment))
			return;
		sizeAdjustment = adjustment;
		if (!module.cloNPopulation.isSet())
			return;
		if (!common) {
			engine.logWarning(interaction.describeSizeAdjustment(size, "size"));
			return;
		}
		String inter = interaction.getSizeRequirement();
		String comp = competition.getSizeRequirement();
		String reasons = (inter == null ? comp
				: (comp == null || comp.equals(inter) ? inter : inter + " and " + comp));
		engine.logWarning("interaction and competition geometries require size " + size
				+ (reasons == null ? "" : " (" + reasons + ")") + "!");
	}

	/**
	 * Update the size of {@code geometry} as well as its probabilities for rewiring
	 * and adding links, if requested.
	 *
	 * @param geometry the geometry to update
	 * @param idx      the index of the probabilities, {@code 0} for interaction and
	 *                 {@code 1} for competition
	 * @return {@code true} if the geometry changed
	 *
	 * @see #pRewire
	 * @see #rewireFixed
	 * @see #pAddwire
	 */
	private boolean updateGeometry(AbstractGeometry geometry, int idx) {
		return geometry.updateSize(nPopulation,
				pRewire == null ? geometry.getRewire() : pRewire[idx],
				pRewire == null ? geometry.isRewireFixed() : rewireFixed[idx],
				pAddwire == null ? geometry.getAddwire() : pAddwire[idx]);
	}

	/**
	 * Ensure a well-mixed geometry instance is available, sized, and initialized.
	 *
	 * @param geometry the geometry to reuse when already well-mixed
	 * @param size     the number of nodes to enforce
	 * @return the well-mixed geometry instance
	 */
	private AbstractGeometry ensureWellmixed(AbstractGeometry geometry, int size) {
		if (!geometry.isType(GeometryType.WELLMIXED))
			geometry = AbstractGeometry.create(engine, GeometryType.WELLMIXED);
		geometry.setSize(size);
		geometry.check();
		return geometry;
	}

	/**
	 * Set the names of the interaction and competition geometries based on the
	 * module name and whether the geometries are the same or different.
	 */
	void setGeometryNames() {
		String name = module.getName();
		if (interaction.isSingle() || AbstractGeometry.displaySingle(interaction, competition)) {
			if (name.isEmpty())
				name = "Structure";
			else
				name = name + ": Structure";
			interaction.setName(name);
			competition.setName(name);
			return;
		}
		if (name.isEmpty()) {
			interaction.setName("Interaction");
			competition.setName("Competition");
		} else {
			interaction.setName(name + ": Interaction");
			competition.setName(name + ": Competition");
		}
	}

	/**
	 * Check consistency of migration settings and adjust if necessary (and
	 * feasible).
	 */
	void checkMigration() {
		if (migrationType == MigrationType.NONE)
			return;
		String incompatible = null;
		if (!interaction.isUndirected())
			incompatible = "no migration on directed graphs!";
		else if (!interaction.isSingle())
			incompatible = "no migration on graphs with different interaction and competition neighborhoods!";
		else if (interaction.isType(GeometryType.WELLMIXED))
			incompatible = "no migration in well-mixed populations!";
		else if (populationUpdate.getType() == PopulationUpdate.Type.ECOLOGY
				&& migrationType != MigrationType.DIFFUSION)
			// ecological (vacancy) populations draw death/birth/competition as
			// competing rates in updatePlayerEcologyAt(); diffusive migration has
			// been folded into that same rate-based draw (see updatePlayerEcologyAt()), but
			// birth-death/death-birth migration - a global, non-local process - has
			// no equivalent there and remains unsupported for this population update
			incompatible = "only diffusive migration supported for ecological population updates!";
		if (incompatible == null)
			return;
		engine.logWarning(incompatible);
		setMigrationType(MigrationType.NONE);
	}

	/**
	 * Validate interaction structures and adjust incompatible settings.
	 * 
	 * @param nGroup interaction group size
	 * @return {@code true} if changes require a reset
	 */
	boolean checkInteractions(int nGroup) {
		boolean doReset = false;
		interaction.setInterspecies(opponent != this);
		// each random interaction involves nGroup-1 neighbours
		interGroup.setNMembers(nGroup - 1);
		// check sampling in special geometries
		if (interaction.isType(GeometryType.SQUARE) && interaction.isRegular() && interaction.getConnectivity() > 8 &&
				interGroup.isSampling(IBSGroup.SAMPLING_ALL) && nGroup > 2 && nGroup < 9) {
			// if connectivity > 8 then the interaction pattern Group.SAMPLING_ALL with a
			// group size between 2 and 8 (excluding boundaries is not allowed because this
			// pattern requires a particular (internal) arrangement of the neighbors.
			interGroup.setNSamples(1);
			engine.logWarning(
					"square " + interaction.getName()
							+ " geometry has incompatible interaction pattern and neighborhood size"
							+ " - using random sampling of interaction partners!");
		}
		if (interaction.isType(GeometryType.CUBE) && interGroup.isSampling(IBSGroup.SAMPLING_ALL) &&
				nGroup > 2 && nGroup <= interaction.getConnectivity()) {
			// Group.SAMPLING_ALL only works with pairwise interactions or all neighbors
			// restrictions do not apply for PDE's
			interGroup.setNSamples(1);
			engine.logWarning(
					"cubic " + interaction.getName()
							+ " geometry has incompatible interaction pattern and neighborhood size"
							+ " - using random sampling of interaction partners!");
		}

		// currently: if pop has interaction structure different from WELLMIXED its
		// opponent population needs to be of the same size
		// IMPORTANT: the parameters of modules with higher ID may not yet been checked!
		if (module.getOpponent().getId() < module.getId()
				&& module.getNPopulation() != opponent.getModule().getNPopulation()
				&& opponent.interaction != null // opponent geometry may not yet be initialized
												// check will be repeated for opponent
				&& (!interaction.isType(GeometryType.WELLMIXED)
						|| !opponent.interaction.isType(GeometryType.WELLMIXED))) {
			// at least for now, both populations need to be of the same size - except for
			// well-mixed populations
			engine.logWarning(
					"inter-species interactions with populations of different size limited to well-mixed structures"
							+ " - well-mixed structure forced!");
			interaction = ensureWellmixed(interaction, module.getNPopulation());
			opponent.interaction = ensureWellmixed(opponent.interaction, opponent.getModule().getNPopulation());
			doReset = true;
		}
		// combinations of unstructured and structured populations in inter-species
		// interactions require more attention. exclude for now.
		if (module.getOpponent().getId() < module.getId()
				&& interaction.isInterspecies() && opponent.interaction != null &&
				(interaction.getType() != opponent.interaction.getType()) &&
				(interaction.isType(GeometryType.WELLMIXED) ||
						opponent.interaction.isType(GeometryType.WELLMIXED))) {
			// enforce after both species were checked
			engine.logWarning(
					"interspecies interactions combining well-mixed and structured populations not (yet) tested"
							+ " - well-mixed structure forced!");
			interaction = ensureWellmixed(interaction, module.getNPopulation());
			opponent.interaction = ensureWellmixed(opponent.interaction, opponent.getModule().getNPopulation());
			doReset = true;
		}
		return doReset;
	}

	/**
	 * Check settings for modules implementing Payoffs.
	 * 
	 * @param nGroup the interaction group size
	 * @return {@code true} if reset is required
	 */
	boolean checkPayoffs(int nGroup) {
		boolean doReset = false;
		boolean ephemeralScores;
		if (module.isStatic()) {
			adjustScores = true;
			playerScoring = ScoringType.RESET_ALWAYS;
			ephemeralScores = false;
		} else {
			// check if adjustScores can be used - subclasses may have different opinions
			adjustScores = doAdjustScores();
			ephemeralScores = playerScoring.equals(ScoringType.EPHEMERAL);
			if (!adjustScores && !playerScoreAveraged && !ephemeralScores) {
				// non-adjustable and accumulated scores result in potentially unbounded payoffs
				// - revert to averaged scores
				setPlayerScoreAveraged(true);
				engine.logWarning("accumulated scores may result in unbounded fitness - forcing averaged scores.");
				adjustScores = doAdjustScores(); // should now be true
			}
		}

		// check if lookup tables can be used
		doReset |= checkLookupTable(nGroup, ephemeralScores);

		// number of interactions can also be determined in structured populations with
		// well-mixed demes
		if (adjustScores && interaction.isType(GeometryType.HIERARCHY) && //
				((HierarchicalGeometry) interaction).isSubtype(GeometryType.WELLMIXED)) {
			HierarchicalGeometry hgeom = (HierarchicalGeometry) interaction;
			int[] hierarchy = hgeom.getHierarchyLevels();
			nMixedInter = hierarchy[hierarchy.length - 1]
					- (interaction.isInterspecies() ? 0 : 1);
		}
		checkCompSampling();
		return doReset;
	}

	/**
	 * Check whether lookup tables for scores and fitness can be used and allocate
	 * (or free) the corresponding memory. Lookup tables hold a single entry per
	 * trait rather than per individual and are possible for modules with static
	 * payoffs as well as in well-mixed populations if scores are adjusted or are
	 * ephemeral with all neighbours sampled.
	 * <p>
	 * <strong>Note:</strong> ephemeral scores are the only case that requires the
	 * per-individual arrays {@link #scores}, {@link #fitness} and
	 * {@link #interactions} <em>in addition</em> to the lookup tables because the
	 * number of interactions varies between individuals.
	 *
	 * @param nGroup          the interaction group size
	 * @param ephemeralScores the flag for ephemeral scores
	 * @return {@code true} if reset is required
	 *
	 * @see #resetEphemeral(int)
	 * @see IBSDPopulation#getScoreAt(int)
	 */
	boolean checkLookupTable(int nGroup, boolean ephemeralScores) {
		hasLookupTable = module.isStatic() || //
				(adjustScores && interaction.isType(GeometryType.WELLMIXED)) || //
				(ephemeralScores && interaction.isType(GeometryType.WELLMIXED) //
						&& interGroup.isSampling(IBSGroup.SAMPLING_ALL));

		if (!hasLookupTable || ephemeralScores) {
			if (scores == null || scores.length != nPopulation)
				scores = new double[nPopulation];
			if (fitness == null || fitness.length != nPopulation)
				fitness = new double[nPopulation];
			if (interactions == null || interactions.length != nPopulation)
				interactions = new int[nPopulation];
		} else {
			// with lookup tables scores, fitness and interaction arrays not needed
			scores = null;
			fitness = null;
			interactions = null;
		}

		if (!hasLookupTable) {
			// request reset if lookup tables had been in use because scores and
			// fitness now need to be recalculated for every individual
			boolean doReset = (typeFitness != null || typeScores != null);
			typeFitness = null;
			typeScores = null;
			nMixedInter = -1;
			return doReset;
		}

		// allocate memory for fitness lookup table
		if (typeFitness == null || typeFitness.length != nTraits)
			typeFitness = new double[nTraits];
		if (module.isStatic()) {
			// initialize lookup table for static modules
			typeScores = staticmodule.getStaticScores();
			for (int n = 0; n < nTraits; n++)
				typeFitness[n] = map2fit.map(typeScores[n]);
			maxEffScoreIdx = -1;
			nMixedInter = -1;
			return false;
		}
		// allocate memory for score lookup table
		if (typeScores == null || typeScores.length != nTraits)
			typeScores = new double[nTraits];
		nMixedInter = getNMixedInteractions(nGroup);
		return false;
	}

	/**
	 * Determine the number of interactions in well-mixed populations with
	 * lookup tables.
	 * 
	 * @param nGroup the interaction group size
	 * @return the number of interactions
	 */
	int getNMixedInteractions(int nGroup) {
		// determine number of interactions in well-mixed populations with adjustScores
		int oPop = opponent.getModule().getNPopulation();
		if (interaction.isInterspecies()) {
			// XXX check how to count the number of interactions for inter-species group
			// interactions only max. population size is known at this point (if sizes can
			// vary)
			return oPop * nGroup;
		}
		// this can easily exceed the range of int's... would cause issues with
		// accumulated payoffs; excluded in check()
		// should not affect averaged payoffs. catch exception and set to MAX_VALUE
		try {
			return Combinatorics.combinations(oPop - 1, nGroup - 1);
		} catch (ArithmeticException ae) {
			// note: nMixedInter < 0 means no interactions (static modules)
			return Integer.MAX_VALUE;
		}
	}

	/**
	 * Validate competition sampling rules for well-mixed populations and adjust if
	 * required.
	 */
	void checkCompSampling() {
		// Moran type and ecological updates ignore playerUpdate
		if (populationUpdate.isMoran()
				|| populationUpdate.getType().equals(PopulationUpdate.Type.ECOLOGY)
				|| !competition.isType(GeometryType.WELLMIXED))
			return;

		// best-response in well-mixed populations should skip sampling of references
		if (playerUpdate.getType() == PlayerUpdate.Type.BEST_RESPONSE) {
			compGroup.setNSamples(IBSGroup.SAMPLING_NONE);
		} else if (compGroup.isSampling(IBSGroup.SAMPLING_ALL)) {
			// 010320 using everyone as a reference in mean-field simulations is not
			// feasible - except for best-response
			// ecological updates are based on births and deaths rather than references
			engine.logWarning("reference type 'all' unfeasible in well-mixed populations - using single reference!");
			compGroup.setNSamples(1);
		}
	}

	/**
	 * Check whether optimizations for homogeneous states can be used. Disable if
	 * necessary (and log warnings).
	 * 
	 * @return {@code true} if reset is required
	 */
	boolean checkOptimizations() {
		if (!optimizeHomo)
			return false;

		boolean doReset = false;
		if (populationUpdate.getType() == PopulationUpdate.Type.ECOLOGY) {
			optimizeHomo = false;
			engine.logWarning(
					"optimizations for homogeneous states disabled (incompatible with variable population sizes).");
			doReset = true;
		}
		double pMutation = mutation.getProbability();
		if (pMutation <= 0.0) {
			optimizeHomo = false;
			engine.logWarning("optimizations for homogeneous states disabled (small mutations required).");
			doReset = true;
		}
		if (pMutation < 0.0 || pMutation > 0.1 * nPopulation) {
			engine.logWarning(
					"optimizations for homogeneous states not recommended (mutations in [0, "
							+ (0.1 / nPopulation)
							+ ") recommended, now " + Formatter.format(pMutation, 4)
							+ ", proceeding)");
			doReset = true;
		}
		return doReset;
	}

	/**
	 * Emit warnings for configurations whose support status is limited.
	 * <p>
	 * Subclasses may override this hook to suppress or refine warnings for
	 * configurations that are expected and exercised in a particular population
	 * implementation.
	 */
	protected void checkLimitedTesting() {
		if (!engine.getLogger().isLoggable(Level.WARNING))
			return;
		if (!interaction.isUndirected()
				&& !module.isStatic())
			engine.logWarning((isMultispecies ? module.getName() + ": " : "")
					+ "interactions on directed graphs have received very limited testing...");
		if (vacantIdx >= 0 && module.getNGroup() > 2)
			engine.logWarning("group interactions with vacant sites have NOT been tested...");
	}

	/**
	 * The array containing the probabilities for rewiring links of the interaction
	 * and competition graphs.
	 * 
	 * @see AbstractGeometry#rewire()
	 */
	protected double[] pRewire;

	/**
	 * The array containing the flags whether rewiring preserves degrees in the
	 * interaction and competition graphs.
	 *
	 * @see AbstractGeometry#isRewireFixed()
	 */
	protected boolean[] rewireFixed;

	/**
	 * Set the probabilities for rewiring links of the interaction and competition
	 * graphs and whether rewiring preserves the degrees of all nodes. A single
	 * value applies to both graphs.
	 * 
	 * @param rewire the array
	 *               <code>double[] {&lt;interaction&gt;, &lt;competition&gt;}</code>
	 * @param fixed  the array
	 *               <code>boolean[] {&lt;interaction&gt;, &lt;competition&gt;}</code>
	 *               or {@code null} if rewiring changes degrees in both graphs
	 *
	 * @see AbstractGeometry#rewire()
	 */
	public void setRewire(double[] rewire, boolean[] fixed) {
		if (pRewire == null) {
			pRewire = new double[2];
			rewireFixed = new boolean[2];
		}
		Arrays.fill(rewireFixed, false);
		if (rewire == null || rewire.length < 1) {
			Arrays.fill(pRewire, 0.0);
			return;
		}
		pRewire[0] = Math.max(Math.min(rewire[0], 1.0), 0.0);
		if (fixed != null && fixed.length > 0)
			rewireFixed[0] = fixed[0];
		if (rewire.length == 1) {
			pRewire[1] = pRewire[0];
			rewireFixed[1] = rewireFixed[0];
			return;
		}
		pRewire[1] = Math.max(Math.min(rewire[1], 1.0), 0.0);
		if (fixed != null && fixed.length > 1)
			rewireFixed[1] = fixed[1];
	}

	/**
	 * The array containing the probabilities for adding links to the interaction
	 * and competition graphs.
	 * 
	 * @see AbstractGeometry#rewire()
	 */
	protected double[] pAddwire;

	/**
	 * Set the probabilities for adding links to the interaction
	 * and competition graphs.
	 * 
	 * @param addwire the array
	 *                <code>double[] {&lt;interaction&gt;, &lt;competition&gt;}</code>
	 */
	public void setAddwire(double[] addwire) {
		if (pAddwire == null)
			pAddwire = new double[2];
		if (addwire == null || addwire.length < 1) {
			Arrays.fill(pAddwire, 0.0);
			return;
		}
		pAddwire[0] = Math.max(Math.min(addwire[0], 1.0), 0.0);
		if (addwire.length == 1) {
			pAddwire[1] = pAddwire[0];
			return;
		}
		pAddwire[1] = Math.max(Math.min(addwire[1], 1.0), 0.0);
	}

	/**
	 * Check if scores can be adjusted rather than recalculated after an individual
	 * changed its trait. This requires that individuals interact with all their
	 * neighbours and that the structure of the population is not well-mixed. Some
	 * implementations may be able to extend adjustments to other structures. For
	 * example, adjusting scores is feasible in well-mixed populations for discrete
	 * traits.
	 * 
	 * <h3>Requirements:</h3>
	 * <dl>
	 * <dt>Group.SAMPLING_ALL</dt>
	 * <dd>individuals need to be interacting with all their neighbours (not just a
	 * randomly selected subset).</dd>
	 * <dt>AbstractGeometry.MEANFIELD</dt>
	 * <dd>interactions with everyone are not feasible (impossible to model
	 * efficiently), in general, for unstructured populations (subclasses can do
	 * better, e.g. for discrete trait it is possible, see
	 * {@link IBSDPopulation#doAdjustScores()}).</dd>
	 * <dt>playerScoreReset</dt>
	 * <dd>if scores are reset whenever an individual adopts the trait of another
	 * (regardless of whether an actual trait change occurred) then the expected
	 * number of interactions of each individual remains constant over time (even
	 * though the interaction count may differ for individuals on heterogeneous
	 * structures).
	 * </dd>
	 * </dl>
	 *
	 * @return <code>true</code> if adjusting scores is feasible
	 * 
	 * @see ScoringType
	 * @see IBSDPopulation
	 */
	protected abstract boolean doAdjustScores();

	/**
	 * Check whether interactions with all neighbours are compatible with the group
	 * size. If the groups are smaller than the neighbourhood, the focal individual
	 * interacts sequentially with consecutive neighbours, see e.g.
	 * {@link IBSMCPopulation#playGroupSequentiallyAt(int, IBSGroup, int)}. This
	 * relies on a regular arrangement of neighbours. On irregular structures,
	 * including lattices with fixed boundaries, interactions revert to a single
	 * random group of {@code nGroup-1} neighbours. Must be called after the
	 * interaction structure is initialized because regularity is only known then.
	 * Well-mixed and hierarchical structures as well as modules without group
	 * interactions are exempt.
	 */
	private void checkGroupSampling() {
		if (module.isStatic() || module.getNGroup() <= 2 || !interGroup.isSampling(IBSGroup.SAMPLING_ALL)
				|| interaction.isType(GeometryType.WELLMIXED) || interaction.isType(GeometryType.HIERARCHY)
				|| interaction.isRegular())
			return;
		GeometryFeatures feats = interaction.getFeatures();
		if (module.getNGroup() - 1 >= Math.max(feats.maxIn, feats.maxOut))
			// groups include all neighbours of every individual
			return;
		interGroup.setNSamples(1);
		adjustScores = doAdjustScores();
		engine.logWarning("interactions with all neighbours require groups of size > "
				+ Math.max(feats.maxIn, feats.maxOut) + " on irregular geometry '"
				+ interaction.getType().getTitle() + "' - using single random group!");
	}

	/**
	 * Reset the model. All parameters must be consistent at this point. Allocate
	 * memory and initialize the interaction and competition structures. If
	 * structures include random elements, e.g. random regular graphs, a new
	 * structure is generated. Generate initial configuration. Subclasses must
	 * override this method to allocate memory for the trait and call super.
	 * 
	 * @see #check()
	 * @see Model#reset()
	 */
	public synchronized void reset() {
		interaction.init();
		interaction.rewire();
		checkGroupSampling();

		// for accumulated payoffs the min and max scores can only be determined
		// after the structure of the population is known. note scores are potentially
		// unbounded for accumulated scores with random interactions (not adjustable)
		updateMinMaxScores();

		// avoid numerical overflow for strong selection (mainly applies to exponential
		// payoff-to-fitness mapping)
		if (maxFitness > Double.MAX_VALUE / nPopulation) {
			double mScore = map2fit.invmap(Double.MAX_VALUE / nPopulation) * 0.99; // only go to 99% of maximum, just in
																					// case
			map2fit.setSelection(Functions.round(mScore / maxScore * map2fit.getSelection()));
			// note: the maximum selection strength may be significantly higher if
			// populations,
			// on average, are unable to achieve the highest individual payoffs
			engine.logWarning(
					"selection strength too strong (numerical overflow) - reduced to (conservative) maximum of "
							+ Formatter.format(map2fit.getSelection(), 4));
			updateMinMaxScores();
		}

		if (interaction.isSingle()) {
			if (opponent != this) {
				// interspecies interaction
				competition = interaction.deriveCompetitionGeometry();
			} else {
				competition = interaction;
			}
		} else {
			competition.init();
			competition.rewire();
		}
		// competition may have just been replaced with a new instance; keep
		// compGroup in sync (checkGeometry() set it to the pre-reset instance)
		compGroup.setGeometry(competition);
		// ensure positive fitness for Moran updates; must run after competition is
		// finalized above, because it reads competition's (new) type for compGroup
		resetMoran();
		// determine maximum reasonable group size
		GeometryFeatures iFeats = interaction.getFeatures();
		GeometryFeatures cFeats = competition.getFeatures();
		int maxGroup = Math.max(Math.max(iFeats.maxIn, iFeats.maxOut),
				Math.max(cFeats.maxIn, cFeats.maxOut));
		// on directed graphs, adjusting scores may involve in- as well as
		// out-neighbours, see e.g. IBSMCPopulation#adjustPairGameScoresAt(int)
		if (!interaction.isUndirected())
			maxGroup = Math.max(maxGroup, iFeats.maxIn + iFeats.maxOut);
		int nGroup = module.getNGroup();
		maxGroup = Math.max(maxGroup, nGroup);
		// random sampling of pairwise interactions with nSamples distinct partners (at
		// most the entire population); groups are processed one at a time
		int nSamples = interGroup.getNSamples();
		if (nSamples > 0 && nGroup == 2)
			maxGroup = Math.max(maxGroup, Math.min(nSamples, opponent.getModule().getNPopulation()));
		maxGroup++; // add 1 in case focal is part of group
		if (groupScores == null || groupScores.length != maxGroup)
			groupScores = new double[maxGroup]; // can hold scores for any group size!
		if (smallScores == null || smallScores.length != maxGroup)
			smallScores = new double[maxGroup]; // can hold scores for any group size!
		if (cProbs == null || cProbs.length != maxGroup)
			cProbs = new double[maxGroup]; // can hold groups of any size!

		// initialize ephemeral interactions
		resetEphemeral(nGroup);
	}

	/**
	 * Ensure that Moran type population updates have non-negative fitness values.
	 * Adjust the payoff-to-fitness mapping if necessary. Also configures
	 * {@code compGroup} for the Moran process based on the current
	 * {@code competition} geometry.
	 * <p>
	 * <strong>Note:</strong> must be called from {@link #reset()} only after
	 * {@code competition} has been finalized for the current reset, otherwise
	 * {@code compGroup} would be configured based on the geometry type from the
	 * previous reset.
	 */
	void resetMoran() {
		// check for specific population update types
		if (!populationUpdate.isMoran())
			return;
		// avoid negative fitness for Moran type updates
		if (minFitness < 0.0) {
			engine.logWarning("Moran updates require fitness>=0 (score range [" + Formatter.format(minScore, 6)
					+ ", " + Formatter.format(maxScore, 6) + "]; " + "fitness range ["
					+ Formatter.format(minFitness, 6) + ", " + Formatter.format(maxFitness, 6) + "]).\n"
					+ "Changed baseline fitness to " + map2fit.getBaseline()
					+ (!map2fit.isMap(Map2Fitness.Map.STATIC) ? " with static payoff-to-fitness map" : ""));
			// just change to something meaningful
			map2fit.setMap(Map2Fitness.Map.STATIC);
			map2fit.setBaseline(-minFitness);
			updateMinMaxScores();
			if (minFitness < 0.0) {
				throw new IllegalStateException("Adjustment of selection failed... (minimal fitness: "
						+ Formatter.format(minScore, 6) + " should be positive)");
			}
		}
		// use referenceGroup for picking random neighbour in Moran process
		// (birth-death)
		// reason: referenceGroup properly deals with hierarchies
		// future: pick parent to populate vacated site (death-birth, fitness dependent)
		compGroup.setNSamples(1);
		// in the original Moran process offspring can replace the parent
		compGroup.setSelf(competition.isType(GeometryType.WELLMIXED));
	}

	/**
	 * Precalculate the number of interactions for ephemeral payoffs and store in
	 * the interactions array.
	 * 
	 * @param nGroup the group size
	 */
	void resetEphemeral(int nGroup) {
		// number of interactions can be determined for ephemeral payoffs
		// store in interactions array
		if (!playerScoring.equals(ScoringType.EPHEMERAL))
			return;

		if (interGroup.isSampling(IBSGroup.SAMPLING_ALL)) {
			if (nGroup > 2) {
				// single interaction with all members in neighbourhood
				Arrays.fill(interactions, 1);
			} else {
				// pairwise interactions
				if (interaction.isRegular())
					Arrays.fill(interactions, (int) (interaction.getConnectivity() + 0.5));
				else
					System.arraycopy(interaction.kin, 0, interactions, 0, interactions.length);
			}
			return;
		}
		// random sampling: nSamples interactions in pairs or groups
		Arrays.fill(interactions, interGroup.nSamples);
	}

	/**
	 * Initialize the model. All parameters must be consistent. Subclasses must
	 * override this method to generate the initial trait configuration and call
	 * super.
	 * <p>
	 * <strong>Note:</strong> Initialization leaves the interaction and competition
	 * structures untouched
	 * 
	 * @see #check()
	 * @see Model#init()
	 */
	public void init() {
		// initialize tags
		if (tags != null)
			for (int n = 0; n < nPopulation; n++)
				tags[n] = n;
		// reset issue counter for the current model state
		nIssues = 0;
		maxRate = -1.0;
	}

	/**
	 * The number of consistency issues encountered in the state of the IBS model.
	 * 
	 * @see #checkConsistency()
	 */
	int nIssues;

	/**
	 * The flag to indicate whether consistency checks on the state of the IBS model
	 * are requested.
	 * 
	 * @see #checkConsistency()
	 */
	boolean checkConsistency;

	/**
	 * Enable consistency checks of the state of the IBS model. Never use in
	 * production.
	 * <p>
	 * Consistency issues are only ever reported as warnings; callers should check
	 * whether warnings are loggable before requesting checks, see
	 * {@link IBS#cloConsistency}.
	 *
	 * @param check {@code true} to request consistency checks
	 */
	public void setCheckConsistency(boolean check) {
		checkConsistency = check;
	}

	/**
	 * Convenience method during development to perform a number of consistency
	 * checks of the current state. Once an inconsistency is found there is no need
	 * to keep looking and no further checks are performed.
	 * <p>
	 * Execution time is of little concern here. Never use in the final simulation
	 * code.
	 * 
	 * @return {@code true} if no inconsistencies were found, consistency checks
	 *         are disabled, or inconsistencies already found.
	 */
	public final boolean checkConsistency() {
		if (!checkConsistency || nIssues > 0)
			return true;
		checkState();
		if (module instanceof Payoffs)
			checkFitness();
		if (interaction.getType() == GeometryType.DYNAMIC) {
			if (!interaction.checkConsistency())
				nIssues++;
			if (!interaction.isSingle() && !competition.checkConsistency())
				nIssues++;
		}
		if (nIssues > 0) {
			engine.logWarning(nIssues + " inconsistencies found @ " + engine.getModel().getUpdates());
			return false;
		}
		return true;
	}

	/**
	 * Check consistency of the state of the IBS model. Subclasses may override this
	 * method to add checks for consistency of the state of the model. Never use in
	 * production.
	 */
	void checkState() {
	}

	/**
	 * Check consistency of scores and fitness values for modules that implement
	 * Payoffs.
	 */
	void checkFitness() {
		for (int n = 0; n < nPopulation; n++)
			checkIndividual(n);

		if (adjustScores) {
			if (hasLookupTable)
				checkLookupTable();
			else
				checkAdjustScores();

		} else {
			double checkFitness = 0.0;
			for (int n = 0; n < nPopulation; n++)
				checkFitness += getFitnessAt(n);
			// see checkFitnessSum for why the tolerance is scaled to sumFitness
			if (Math.abs(checkFitness - sumFitness) > Combinatorics.pow(10.0, -12 + Functions.magnitude(sumFitness)))
				logAccountingIssue(checkFitness, sumFitness);
		}
	}

	/**
	 * Check consistency of scores for a single individual.
	 * 
	 * @param n the index of the individual
	 */
	private void checkIndividual(int n) {
		double scoren = getScoreAt(n);
		if (Double.isNaN(scoren))
			logScoringIssue(n, scoren, "is NaN...");

		if (isVacantAt(n)) {
			// vacant sites have neither scores nor fitness
			if (Math.abs(scoren) > Model.EPS_SMALL)
				logScoringIssue(n, scoren, "of vacant site should be zero");
			if (Math.abs(getFitnessAt(n)) > Model.EPS_SMALL)
				logScoringIssue(n, getFitnessAt(n), "fitness of vacant site should be zero");
			return;
		}
		// check score range
		if (scoren + Model.EPS_SMALL < minScore || scoren - Model.EPS_SMALL > maxScore)
			logScoringIssue(n, scoren, "not in [" + minScore + ", " + maxScore + "]");
		// check fitness
		double fitn = getFitnessAt(n);
		if (fitn + Model.EPS_SMALL < minFitness || fitn - Model.EPS_SMALL > maxFitness)
			logScoringIssue(n, fitn, "not in [" + minFitness + ", " + maxFitness + "]");
		if (Math.abs(map2fit.map(scoren) - fitn) > Model.EPS_SMALL)
			logMapIssue(n, scoren, fitn);
	}

	/**
	 * Check consistency of scores when using lookup tables.
	 */
	private void checkLookupTable() {
		double[] typeScoresStore = typeScores;
		double[] typeFitnessStore = ArrayMath.clone(typeFitness);
		Arrays.fill(typeFitness, Double.MAX_VALUE);
		double sumFitnessStore = sumFitness;

		if (!module.isStatic()) {
			typeScoresStore = ArrayMath.clone(typeScores);
			Arrays.fill(typeScores, Double.MAX_VALUE);
			sumFitness = 0.0;
			engine.getModel().update();
		}

		checkTraitScores(typeScoresStore, typeFitnessStore);
		checkFitnessSum(sumFitnessStore);

		// restore data
		typeScores = typeScoresStore;
		typeFitness = typeFitnessStore;
		sumFitness = sumFitnessStore;
	}

	/**
	 * Check consistency of scores for all traits.
	 * 
	 * @param typeScoresStore  the stored type scores
	 * @param typeFitnessStore the stored type fitness
	 */
	private void checkTraitScores(double[] typeScoresStore, double[] typeFitnessStore) {
		for (int n = 0; n < nTraits; n++) {
			if (n == vacantIdx && typeScores[n] != typeScoresStore[n])
				logScoringIssue(n, typeScoresStore[n], "instead of " + typeScores[n] + " (NaN)");
			if (Math.abs(typeScores[n] - typeScoresStore[n]) > Model.EPS_SMALL)
				logScoringIssue(n, typeScoresStore[n], typeScores[n]);

			typeFitness[n] = map2fit.map(typeScores[n]);
			if (Math.abs(typeFitness[n] - typeFitnessStore[n]) > Model.EPS_SMALL)
				logFitnessIssue(n, typeFitnessStore[n], typeFitness[n]);
			if (Math.abs(map2fit.map(typeScores[n]) - typeFitness[n]) > Model.EPS_SMALL)
				logMapIssue(n, typeScores[n], typeFitness[n]);
		}
	}

	/**
	 * Check consistency of total fitness.
	 * 
	 * @param sumFitnessStore the stored fitness sum
	 */
	private void checkFitnessSum(double sumFitnessStore) {
		if (Math.abs(sumFitness - sumFitnessStore) > Model.EPS_SMALL)
			logAccountingIssue(sumFitnessStore, sumFitness);

		double checkFitness = 0.0;
		for (int n = 0; n < nPopulation; n++)
			checkFitness += getFitnessAt(n);

		// tolerance scales with sumFitness's magnitude (re-summing nPopulation
		// doubles in a different order can drift by more than a flat epsilon);
		// -12 matches EPS_SMALL at the low end of each magnitude bracket
		if (Math.abs(sumFitness - checkFitness) > Combinatorics.pow(10.0, -12 + Functions.magnitude(sumFitness)))
			logAccountingIssue("sum of fitness is ", sumFitnessStore, sumFitness,
					"(delta=" + Math.abs(sumFitness - checkFitness) + ", max="
							+ Combinatorics.pow(10.0, -12 + Functions.magnitude(sumFitness)) + ")");
	}

	/**
	 * Check consistency when not using lookup tables.
	 */
	private void checkAdjustScores() {
		double[] scoresStore = scores;
		scores = new double[nPopulation];
		double[] fitnessStore = fitness;
		fitness = new double[nPopulation];
		double sumFitnessStore = sumFitness;

		engine.getModel().update();

		for (int n = 0; n < nPopulation; n++) {
			if (Math.abs(scores[n] - scoresStore[n]) > Model.EPS_SMALL)
				logScoringIssue(n, scoresStore[n], scores[n]);
			if (Math.abs(fitness[n] - fitnessStore[n]) > Model.EPS_SMALL)
				logFitnessIssue(n, fitnessStore[n], fitness[n]);
			// vacant sites have zero fitness, regardless of the payoff-to-fitness map
			if (!isVacantAt(n) && Math.abs(map2fit.map(scores[n]) - fitness[n]) > Model.EPS_SMALL)
				logMapIssue(n, scores[n], fitness[n]);
		}

		// see checkFitnessSum for why the tolerance is scaled to sumFitness
		double tolerance = Combinatorics.pow(10.0, -12 + Functions.magnitude(sumFitness));
		if (Math.abs(sumFitness - sumFitnessStore) > tolerance)
			logAccountingIssue(sumFitnessStore, sumFitness);

		double checkFitness = ArrayMath.norm(fitness);
		if (Math.abs(sumFitness - checkFitness) > tolerance)
			logAccountingIssue(checkFitness, sumFitness);

		// restore data
		scores = scoresStore;
		fitness = fitnessStore;
		sumFitness = sumFitnessStore;
	}

	/**
	 * Log a scoring issue.
	 * 
	 * @param idx    the index of the individual
	 * @param actual the actual score
	 * @param issue  the issue description
	 */
	void logScoringIssue(int idx, double actual, String issue) {
		engine.logWarning("score issue @ " + idx + ": score=" + actual + " " + issue);
		nIssues++;
	}

	/**
	 * Log a scoring issue.
	 * 
	 * @param idx      the index of the individual
	 * @param actual   the actual score
	 * @param expected the expected score
	 */
	void logScoringIssue(int idx, double actual, double expected) {
		logScoringIssue(idx, actual, "instead of " + expected);
	}

	/**
	 * String for formatting log messages
	 */
	private static final String INSTEAD_OF = " instead of ";

	/**
	 * Log a mapping issue.
	 * 
	 * @param idx      the index of the individual
	 * @param actual   the actual score
	 * @param expected the expected score
	 */
	void logMapIssue(int idx, double actual, double expected) {
		engine.logWarning("map issue @ " + idx + ": score=" + actual + " maps to " + map2fit.map(actual)
				+ INSTEAD_OF + expected);
		nIssues++;
	}

	/**
	 * Log a fitness issue.
	 * 
	 * @param idx      the index of the individual
	 * @param actual   the actual fitness
	 * @param expected the expected fitness
	 */
	void logFitnessIssue(int idx, double actual, double expected) {
		engine.logWarning("fit issue @ " + idx + ": fitness=" + actual + INSTEAD_OF + expected);
		nIssues++;
	}

	/**
	 * Log an accounting issue.
	 * 
	 * @param actual   the actual value
	 * @param expected the expected value
	 */
	void logAccountingIssue(double actual, double expected) {
		logAccountingIssue("sum of fitness is ", actual, expected, "");
	}

	/**
	 * Log an accounting issue.
	 * 
	 * @param descr    the description of the value
	 * @param actual   the actual value
	 * @param expected the expected value
	 * @param issue    the issue description
	 */
	void logAccountingIssue(String descr, double actual, double expected, String issue) {
		engine.logWarning(
				"accounting issue: " + descr + actual + INSTEAD_OF + expected + " " + issue);
		nIssues++;
	}

	/**
	 * Clear transient trait state that should persist only until the current model
	 * update has been reported.
	 */
	public void clearTraits() {
	}

	/**
	 * Return the number of mean values for this population (for traits or fitness).
	 * <p>
	 * <strong>Note:</strong> The number of mean traits in a model may differ from
	 * the number of traits in the corresponding module. This is the case for
	 * example for {@link GeometryType#SQUARE_NEUMANN_2ND} with two disjoint
	 * interaction or competition graphs.
	 *
	 * @return the number of mean values
	 * 
	 * @see IBS#getNMean()
	 */
	public int getNMean() {
		return nTraits;
	}

	/**
	 * Returns the mean trait(s) of this population in the array {@code mean}. Used
	 * by GUI to visualize the current state of this IBS model.
	 * 
	 * @param mean the array for returning the trait values
	 * @return the array {@code mean} containing the mean trait values
	 * 
	 * @see Model#getMeanTraits(int, double[])
	 */
	public abstract double[] getMeanTraits(double[] mean);

	/**
	 * Returns the traits of all individuals in this population coded as colors in
	 * the array {@code colors} using the map {@code colorMap}. Used by GUI to
	 * visualize the current state of this IBS model. Colors are coded in different
	 * data types {@code <T>} depending on the runtime environment (GWT or JRE) as
	 * well as the graph (e.g. {@link org.evoludo.graphics.PopGraph2D
	 * PopGraph2D} or {@link org.evoludo.graphics.PopGraph3D PopGraph3D}).
	 * 
	 * @param <T>      the type of color data ({@link String} or
	 *                 {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *                 MeshLambertMaterial} for GWT and {@link Color} for JRE).
	 * @param colors   the array where the colors of all nodes are stored
	 * @param colorMap the map that converts traits into colors
	 */
	public abstract <T> void getTraitData(T[] colors, ColorMap<T> colorMap);

	/**
	 * Returns the mean fitness of this population in the array {@code mean}. Used
	 * by GUI to visualize the current state of this IBS model. Returns {@code true}
	 * if data point belongs to the same time series and {@code false} if a new
	 * series was started through {@link #init()} or {@link #reset()}.
	 * 
	 * @param mean the array for storing the mean fitness values
	 * @return the array {@code mean} containing the mean fitness values
	 * 
	 * @see Model#getMeanFitness(int, double[])
	 */
	public abstract double[] getMeanFitness(double[] mean);

	/**
	 * Returns the fitness of all individuals in this population coded as colors in
	 * the array {@code colors} using the map {@code colorMap}. Used by GUI to
	 * visualize the current state of this IBS model. Colors are coded in different
	 * data types {@code <T>} depending on the runtime environment (GWT or JRE) as
	 * well as the graph (e.g. {@link org.evoludo.graphics.PopGraph2D
	 * PopGraph2D} or {@link org.evoludo.graphics.PopGraph3D PopGraph3D}).
	 * 
	 * @param <T>      the type of color data ({@link String} or
	 *                 {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *                 MeshLambertMaterial} for GWT and {@link Color} for JRE).
	 * @param colors   the array where the colors of all nodes are stored
	 * @param colorMap the map that converts traits into colors
	 */
	public <T> void getFitnessData(T[] colors, ColorMap.Gradient1D<T> colorMap) {
		if (hasLookupTable) {
			if (vacantIdx < 0) {
				for (int n = 0; n < nPopulation; n++)
					colors[n] = colorMap.translate(getFitnessAt(n));
				return;
			}
			T vacant = colorMap.color2Color(Color.WHITE);
			for (int n = 0; n < nPopulation; n++) {
				if (isVacantAt(n)) {
					// how to color vacant sites?
					colors[n] = vacant;
					continue;
				}
				colors[n] = colorMap.translate(getFitnessAt(n));
			}
			return;
		}
		if (vacantIdx < 0) {
			colorMap.translate(fitness, colors);
			return;
		}
		T vacant = colorMap.color2Color(Color.WHITE);
		for (int n = 0; n < nPopulation; n++) {
			if (isVacantAt(n)) {
				// how to color vacant sites?
				colors[n] = vacant;
				continue;
			}
			colors[n] = colorMap.translate(getFitnessAt(n));
		}
	}

	/**
	 * Generates a histogram of the fitness distribution in this population. The
	 * result is returned in the array {@code bins}.
	 * 
	 * <h3>Notes:</h3>
	 * <ol>
	 * <li>{@code bins} is a 2D array because discrete models generate histograms
	 * for each trait separately.
	 * <li>By default generate a histogram of the scores in {@code bins[0]}.
	 * <li>Consider moving to {@link IBSDPopulation} and {@link IBSCPopulation} with
	 * arguments {@code bins[][]} and {@code bins[]}, respectively.
	 * </ol>
	 *
	 * @param bins the 2D array to store the histogram(s)
	 */
	public void getFitnessHistogramData(double[][] bins) {
		// clear bins
		Arrays.fill(bins[0], 0.0);
		int nBins = bins[0].length;
		// for neutral selection maxScore==minScore!
		// in that case assume range [score-1, score+1]
		// needs to be synchronized with GUI (e.g. MVFitness, MVFitHistogram, ...)
		double min = minScore;
		double map;
		if (isNeutral) {
			map = nBins * 0.5;
			min -= 1.0;
		} else
			map = nBins / (maxScore - minScore);

		// fill bins
		int max = nBins - 1;
		for (int n = 0; n < nPopulation; n++) {
			if (isVacantAt(n))
				continue;
			int bin = (int) ((scores[n] - min) * map);
			bin = Math.max(0, Math.min(max, bin));
			bins[0][bin]++;
		}
		ArrayMath.multiply(bins[0], 1.0 / nPopulation);
	}

	/**
	 * Gets the scores of all individuals with precision {@code digits}. Scores of
	 * vacant sites are reported as {@value Double#NaN}.
	 * 
	 * @param digits the number of digits for the scores
	 * @return the formatted scores
	 */
	public String getScores(int digits) {
		if (hasLookupTable) {
			StringBuilder buf = new StringBuilder();
			buf.append(Formatter.format(getScoreAt(0), digits));
			for (int n = 1; n < nPopulation; n++)
				buf.append(Formatter.VECTOR_DELIMITER).append(" ").append(Formatter.format(getScoreAt(n), digits));
			return buf.toString();
		}
		return Formatter.format(scores, digits);
	}

	/**
	 * Gets the formatted score of the individual with index {@code idx}.
	 * 
	 * @param idx the index of the individual
	 * @return the formatted score
	 */
	public String getScoreNameAt(int idx) {
		if (isVacantAt(idx))
			return "-";
		return Formatter.format(getScoreAt(idx), 4);
	}

	/**
	 * Gets the fitness of all individuals with precision {@code digits}. Fitness of
	 * vacant sites are reported as {@value Double#NaN}.
	 * 
	 * @param digits the number of digits for the scores
	 * @return the formatted fitness
	 */
	public String getFitness(int digits) {
		if (hasLookupTable) {
			StringBuilder buf = new StringBuilder();
			buf.append(Formatter.format(getFitnessAt(0), digits));
			for (int n = 1; n < nPopulation; n++)
				buf.append(Formatter.VECTOR_DELIMITER).append(" ").append(Formatter.format(getFitnessAt(n), digits));
			return buf.toString();
		}
		return Formatter.format(fitness, digits);
	}

	/**
	 * Gets the formatted fitness of the individual with index {@code idx} as a
	 * string. If the flag {@code pretty} is set the formatting is prettyfied by
	 * replacing the exponent {@code E} in scientific notation to a power of
	 * {@code 10}.
	 *
	 * @param idx    the index of the individual
	 * @param pretty flag to prettify formatting
	 * @return the formatted fitness
	 */
	public String getFitnessNameAt(int idx, boolean pretty) {
		if (isVacantAt(idx))
			return "-";
		// for strong selection fitness can be huge - use scientific notation if >10^7
		double fiti = getFitnessAt(idx);
		if (fiti <= 1e7)
			return Formatter.format(fiti, 4);
		if (pretty)
			return Formatter.formatSci(fiti, 4).replace("E", "⋅10<sup>") + "</sup>";
		return Formatter.formatSci(fiti, 4);
	}

	/**
	 * Gets the formatted and prettyfied fitness of the individual with index
	 * {@code idx} as a string.
	 *
	 * @param idx the index of the individual
	 * @return the formatted fitness
	 */
	public String getFitnessNameAt(int idx) {
		return getFitnessNameAt(idx, true);
	}

	/**
	 * Gets the number of interactions of the individual with index {@code idx}.
	 * Returns {@code -1} if site {@code idx} is vacant or fitness is static, i.e.
	 * not based on interactions.
	 * 
	 * @param idx the index of the individual
	 * @return the number of interactions
	 */
	public int getInteractionsAt(int idx) {
		if (isVacantAt(idx))
			return -1;
		if (hasLookupTable) {
			if (module.isStatic())
				return -1;
			return nMixedInter;
		}
		return interactions[idx];
	}

	/**
	 * Copies the tags of all individuals in the population and returns them in the
	 * array {@code mem}.
	 * 
	 * @param mem the array to copy the tags into
	 * @return the array of tags; {@code mem} unchanged if tags are not tracked
	 */
	public double[] getTags(double[] mem) {
		if (tags == null)
			return mem;
		System.arraycopy(tags, 0, mem, 0, nPopulation);
		return mem;
	}

	/**
	 * Returns the tags of all individuals in this population coded as colors in
	 * the array {@code colors} using the map {@code colorMap}. Used by GUI to
	 * visualize the current state of this IBS model. Colors are coded in different
	 * data types {@code <T>} depending on the runtime environment (GWT or JRE) as
	 * well as the graph (e.g. {@link org.evoludo.graphics.PopGraph2D
	 * PopGraph2D} or {@link org.evoludo.graphics.PopGraph3D PopGraph3D}).
	 * 
	 * @param <T>      the type of color data ({@link String} or
	 *                 {@link thothbot.parallax.core.shared.materials.MeshLambertMaterial
	 *                 MeshLambertMaterial} for GWT and {@link Color} for JRE).
	 * @param colors   the array where the colors of all nodes are stored
	 * @param colorMap the map that converts tags into colors
	 */
	public <T> void getTagData(T[] colors, ColorMap<T> colorMap) {
		if (tags == null)
			return;
		colorMap.translate(tags, colors);
	}

	/**
	 * Gets the tag of the individual with index {@code idx}.
	 *
	 * @param idx the index of the individual
	 * @return the tag number, or {@code Double.NaN} if tags are not tracked
	 */
	public double getTagAt(int idx) {
		if (tags == null)
			return Double.NaN;
		return tags[idx];
	}

	/**
	 * Gets the formatted tag of the individual with index {@code idx} as string.
	 *
	 * @param idx the index of the individual
	 * @return the tag as a string, or {@code null} if tags are not tracked
	 */
	public String getTagNameAt(int idx) {
		if (tags == null)
			return null;
		return Formatter.format(tags[idx], 4);
	}

	/**
	 * Sets the tag of the individual with index {@code idx}.
	 *
	 * @param idx the index of the individual
	 * @param tag the new tag of the individual
	 * @return {@code true} if the tag changed; {@code false} if tags are not
	 *         tracked
	 */
	public boolean setTagAt(int idx, double tag) {
		if (tags == null)
			return false;
		double old = tags[idx];
		tags[idx] = tag;
		return (Math.abs(tag - old) > Model.EPS);
	}

	/**
	 * Gets current population size. For most models with fixed population sizes
	 * this simply returns nPopulation. Ecological models with variable population
	 * sizes must override this method to return the actual population size.
	 *
	 * @return current population size
	 */
	public int getPopulationSize() {
		return nPopulation;
	}

	/**
	 * The fraction of the population that gets updated in synchronous updates.
	 */
	double syncFraction = 1.0;

	/**
	 * Set the fraction of the population that gets updated in synchronous updates.
	 * 
	 * @param sync the fraction that gets updated
	 */
	public void setSyncFraction(double sync) {
		if (sync <= 0.0 || sync > 1.0 || Math.abs(syncFraction - sync) < Model.EPS)
			return;
		syncFraction = sync;
	}

	/**
	 * Get the fraction of the population that gets updated in synchronous updates.
	 * 
	 * @return the fraction that gets updated
	 */
	public double getSyncFraction() {
		return syncFraction;
	}

	/**
	 * Sets the type of migrations to {@code type}. Setting
	 * {@link MigrationType#NONE}
	 * also resets the migration probability to {@code 0.0}, keeping the two in
	 * sync without relying on every caller to pair them.
	 *
	 * @param type the new type of migrations
	 */
	public void setMigrationType(MigrationType type) {
		migrationType = type == null ? MigrationType.NONE : type;
		if (migrationType == MigrationType.NONE)
			pMigration = new double[] { 0.0 };
	}

	/**
	 * Gets the type of migrations.
	 * 
	 * @return the type of migrations
	 */
	public MigrationType getMigrationType() {
		return migrationType;
	}

	/**
	 * Sets the migration probability to {@code aValue} for all traits.
	 *
	 * @param aValue the new migration probability
	 */
	public void setMigrationProb(double aValue) {
		pMigration = new double[] { aValue };
	}

	/**
	 * Sets the migration probability per trait to {@code rates}.
	 *
	 * @param rates the new migration probabilities, one per trait
	 *
	 * @see #getMigrationProb(int)
	 */
	public void setMigrationProb(double[] rates) {
		pMigration = (rates == null || rates.length == 0) ? new double[] { 0.0 } : rates;
	}

	/**
	 * Gets the migration probability for {@code type}. Entries are cycled with
	 * modulo indexing if fewer rates than traits were specified, e.g. a single
	 * rate applies to all traits - so for modules with a single, trait-
	 * independent rate (the common case), {@code getMigrationProb(0)} is simply
	 * that rate, regardless of {@code type}.
	 *
	 * @param type the trait for which to get the migration probability
	 * @return the migration probability of {@code type}
	 */
	public double getMigrationProb(int type) {
		return pMigration[type % pMigration.length];
	}

	/**
	 * Gets the largest migration probability across all traits - trivially equal
	 * to {@link #getMigrationProb(int) getMigrationProb(0)} whenever a single,
	 * trait-independent rate is set. Used as the upper bound to decide
	 * whether/how often a migration event is attempted at all in the first
	 * place, with the individual's own rate then thinning the accepted
	 * attempts, see {@link #rejectMigrant(int)}.
	 *
	 * @return the largest migration probability across all traits
	 */
	public double getMaxMigrationProb() {
		return ArrayMath.max(pMigration);
	}

	/**
	 * Sets the type for managing scores of individuals.
	 * 
	 * @param type the type for managing scores
	 * 
	 * @see ScoringType
	 */
	public void setPlayerScoring(ScoringType type) {
		playerScoring = type;
	}

	/**
	 * Gets the type for managing scores of individuals.
	 * 
	 * @return {@code true} if scores are always reset
	 * 
	 * @see ScoringType
	 */
	public ScoringType getPlayerScoring() {
		return playerScoring;
	}

	/**
	 * Sets whether scores of individuals are averaged over multiple interactions or
	 * accumulated.
	 * 
	 * @param aver the flag to indicate whether scores are averaged
	 */
	public void setPlayerScoreAveraged(boolean aver) {
		playerScoreAveraged = aver;
	}

	/**
	 * Gets whether player scores are averaged (as opposed to accumulated).
	 *
	 * @return {@code true} if player scores are averaged.
	 */
	public boolean getPlayerScoreAveraged() {
		return playerScoreAveraged;
	}

	/**
	 * Called from GUI if node/individual with index {@code idx} received a mouse
	 * click or tap.
	 *
	 * @param hit the index of the node
	 * @return {@code false} if no actions taken
	 */
	public boolean mouseHitNode(int hit) {
		return mouseHitNode(hit, false);
	}

	/**
	 * Called from GUI if node/individual with index {@code idx} received a mouse
	 * click or tap and indicates whether the {@code alt}-key had been pressed.
	 *
	 * @param hit the index of the node
	 * @param alt {@code true} if the {@code alt}-key was pressed
	 * @return {@code false} if no actions taken
	 */
	public boolean mouseHitNode(int hit, boolean alt) {
		return false;
	}

	/**
	 * Encode the fitness of all individuals in the IBS model in a
	 * <code>plist</code> inspired <code>XML</code> string.
	 * 
	 * @param plist the {@link java.lang.StringBuilder StringBuilder} to write the
	 *              encoded state to
	 * 
	 * @see Model#encodeState(StringBuilder)
	 */
	public void encodeFitness(StringBuilder plist) {
		// must be consistent with restoreFitness(Plist)
		if (!(module instanceof Payoffs))
			return;
		if (!hasLookupTable)
			plist.append(Plist.encodeKey("Fitness", scores));
		// the sum is updated incrementally and may differ in the last digits from
		// the sum recalculated upon restoring; encode for exact continuation
		plist.append(Plist.encodeKey(SUM_FITNESS_KEY, sumFitness));
	}

	/**
	 * The key for encoding the (incrementally updated) total fitness,
	 * {@link #sumFitness}.
	 */
	protected static final String SUM_FITNESS_KEY = "SumFitness";

	/**
	 * Restore the total fitness, {@link #sumFitness}, if encoded in {@code plist}.
	 * Otherwise the total fitness calculated upon restoring the fitness of all
	 * individuals is kept. Encoding the total fitness ensures that restored states
	 * continue exactly as the original run because the total fitness is updated
	 * incrementally and may differ in the last digits from the recalculated one.
	 *
	 * @param plist the map of {@code key, value}-pairs
	 */
	protected void restoreSumFitness(Plist plist) {
		Double sum = (Double) plist.get(SUM_FITNESS_KEY);
		if (sum != null)
			sumFitness = sum;
	}

	/**
	 * Restore the fitness of all individuals encoded in the <code>plist</code>
	 * inspired <code>map</code> of {@code key, value}-pairs.
	 * <p>
	 * <strong>Important:</strong> traits must already be restored because vacant
	 * sites have zero fitness, regardless of the payoff-to-fitness map.
	 * 
	 * @param plist the map of {@code key, value}-pairs
	 * @return <code>true</code> if successful
	 * 
	 * @see Model#restoreState(Plist)
	 */
	public boolean restoreFitness(Plist plist) {
		// must be consistent with encodeFitness(StringBuilder)
		if (!(module instanceof Payoffs))
			return true;
		if (!hasLookupTable) {
			@SuppressWarnings("unchecked")
			List<Double> fit = (List<Double>) plist.get("Fitness");
			if (fit == null || fit.size() != nPopulation)
				return false;
			sumFitness = 0.0;
			for (int n = 0; n < nPopulation; n++) {
				double nscore = fit.get(n);
				scores[n] = nscore;
				if (isVacantAt(n)) {
					fitness[n] = 0.0;
					continue;
				}
				double nfit = map2fit.map(nscore);
				fitness[n] = nfit;
				sumFitness += nfit;
			}
			setMaxEffScoreIdx();
		}
		restoreSumFitness(plist);
		return true;
	}

	/**
	 * Encode the interactions of all individuals in the IBS model in a
	 * <code>plist</code> inspired <code>XML</code> string.
	 * 
	 * @param plist the {@link java.lang.StringBuilder StringBuilder} to write the
	 *              encoded state to
	 * 
	 * @see Model#encodeState(StringBuilder)
	 */
	public void encodeInteractions(StringBuilder plist) {
		// must be consistent with restoreInteractions(Plist)
		if (!hasLookupTable && module instanceof Payoffs)
			plist.append(Plist.encodeKey("Interactions", interactions));
	}

	/**
	 * Restore the interactions of all individuals encoded in the <code>plist</code>
	 * inspired <code>map</code> of {@code key, value}-pairs.
	 * 
	 * @param plist the map of {@code key, value}-pairs
	 * @return <code>true</code> if successful
	 * 
	 * @see Model#restoreState(Plist)
	 */
	public boolean restoreInteractions(Plist plist) {
		// must be consistent with encodeInteractions(StringBuilder)
		if (!hasLookupTable && module instanceof Payoffs) {
			@SuppressWarnings("unchecked")
			List<Integer> inter = (List<Integer>) plist.get("Interactions");
			if (inter == null || inter.size() != nPopulation)
				return false;
			for (int n = 0; n < nPopulation; n++)
				interactions[n] = inter.get(n);
		}
		return true;
	}

	/**
	 * Encode the traits of all individuals in the IBS model in a
	 * <code>plist</code> inspired <code>XML</code> string.
	 * 
	 * @param plist the {@link java.lang.StringBuilder StringBuilder} to write the
	 *              encoded state to
	 * 
	 * @see Model#encodeState(StringBuilder)
	 */
	public abstract void encodeTraits(StringBuilder plist);

	/**
	 * Restore the traits of all individuals encoded in the <code>plist</code>
	 * inspired <code>map</code> of {@code key, value}-pairs.
	 * 
	 * @param plist the map of {@code key, value}-pairs
	 * @return <code>true</code> if successful
	 * 
	 * @see Model#restoreState(Plist)
	 */
	public abstract boolean restoreTraits(Plist plist);

	/**
	 * Encode the interaction and competition structures of the IBS model in a
	 * <code>plist</code> inspired <code>XML</code> string.
	 * 
	 * @param plist the {@link java.lang.StringBuilder StringBuilder} to write the
	 *              encoded state to
	 * 
	 * @see Model#encodeState(StringBuilder)
	 */
	public void encodeGeometry(StringBuilder plist) {
		plist.append(
				"<key>" + interaction.getEncodeKey() + "</key>\n" +
						"<dict>\n");
		plist.append(interaction.encodeGeometry());
		plist.append("</dict>\n");
		if (interaction.isSingle())
			return;
		plist.append(
				"<key>" + competition.getEncodeKey() + "</key>\n" +
						"<dict>\n");
		plist.append(competition.encodeGeometry());
		plist.append("</dict>\n");
	}

	/**
	 * Restore the interaction and competition structures encoded in the
	 * <code>plist</code> inspired <code>map</code> of {@code key, value}-pairs.
	 * 
	 * @param plist the map of {@code key, value}-pairs
	 * @return <code>true</code> if successful
	 * 
	 * @see Model#restoreState(Plist)
	 */
	public boolean restoreGeometry(Plist plist) {
		Plist igeo = (Plist) plist.get(interaction.getEncodeKey());
		if (igeo == null)
			return false;
		interaction.decodeGeometry(igeo);
		if (interaction.isSingle()) {
			// same as in reset()
			competition = (opponent != this ? interaction.deriveCompetitionGeometry() : interaction);
			compGroup.setGeometry(competition);
			return true;
		}
		Plist rgeo = (Plist) plist.get(competition.getEncodeKey());
		if (rgeo == null)
			return false;
		competition.decodeGeometry(rgeo);
		return true;
	}

	/**
	 * Draw a uniformly distributed random integer number from the semi-closed
	 * interval {@code [0, n)}.
	 *
	 * @param n the upper limit of interval (exclusive)
	 * @return the random integer number in <code>[0, n)</code>.
	 */
	public int random0n(int n) {
		return rng.random0n(n);
	}

	/**
	 * Draw a uniformly distributed random {@code double} from the semi-closed
	 * interval {@code [0, 1)} with 32bit resolution. This is the default.
	 *
	 * @return the random number in <code>[0, 1)</code>.
	 */
	public double random01() {
		return rng.random01();
	}

	/**
	 * Draw a Gaussian (normal) distributed random {@code double}.
	 *
	 * @param mean the mean of the Gaussian distribution
	 * @param sdev the standard deviation of the Gaussian distribution
	 * @return the Gaussian random number
	 */
	public double randomGaussian(double mean, double sdev) {
		return mean + sdev * rng.nextGaussian();
	}

	/**
	 * Draw a binomially distributed random integer.
	 *
	 * @param p the probability of success
	 * @param n the number of trials
	 * @return the number of successes
	 */
	public int nextBinomial(double p, int n) {
		if (n == 0)
			return 0;
		if (p > 1.0 - Model.EPS)
			return 0;

		// check if gaussian approximation is suitable
		double np = n * p;
		if (np / (1.0 - p) > 9.0 && n * (1.0 - p) / p > 9.0)
			return (int) Math.floor(randomGaussian(np + 0.5, Math.sqrt(np * (1.0 - p))));

		double uRand = random01();
		double pi = Combinatorics.pow(1.0 - p, n);
		double f = p / (1.0 - p);
		double sum = 0.0;

		for (int i = 0; i <= n; i++) {
			sum += pi * Combinatorics.combinations(n, i);
			if (uRand <= sum)
				return i;
			pi *= f;
		}
		if (engine.getLogger().isLoggable(Level.WARNING)) {
			StringBuilder sb = new StringBuilder("What the heck are you doing here!!! (rand: ");
			sb.append(uRand).append(", p: ").append(p).append(", n: ").append(n).append(" → ").append(sum).append(")");
			engine.logWarning(sb.toString());
		}
		return -1;
	}
}
