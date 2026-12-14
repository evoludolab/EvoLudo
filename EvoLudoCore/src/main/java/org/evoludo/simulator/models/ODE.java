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
import org.evoludo.math.Functions;
import org.evoludo.simulator.ColorMap;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.models.ODEInitialize.InitType;
import org.evoludo.simulator.modules.Discrete;
import org.evoludo.simulator.modules.Features;
import org.evoludo.simulator.modules.Features.Payoffs;
import org.evoludo.simulator.modules.Map2Fitness;
import org.evoludo.simulator.modules.Module;
import org.evoludo.simulator.modules.Mutation;
import org.evoludo.simulator.modules.PlayerUpdate;
import org.evoludo.util.CLOCategory;
import org.evoludo.util.CLODelegate;
import org.evoludo.util.CLOParser;
import org.evoludo.util.CLOption;
import org.evoludo.util.Formatter;
import org.evoludo.util.Plist;

/**
 * Common base class for all differential equations models. Provides the basic
 * Euler method for the numerical integration of systems of ordinary
 * differential equations.
 * <p>
 * <strong>Note:</strong> Currently differential equation models are restricted
 * to sets of discrete traits.
 *
 * @author Christoph Hauert
 */
public class ODE extends Model implements DModel {

	/**
	 * Helper responsible for parsing and initializing ODE state vectors.
	 */
	private final ODEInitialize initializer;

	/**
	 * Discretization of time increment for continuous time models. This is the
	 * attempted size of next step to take.
	 * <p>
	 * <strong>Important:</strong> always positive regardless of direction of
	 * integration.
	 * 
	 * @see #dtTaken
	 * @see #forward
	 * @see #cloDEdt
	 * @see #setDt(double)
	 */
	double dt;

	/**
	 * The attempted size of next step to take. In {@code ODE} this is always
	 * equal to {@code dt} but for more sophisticated integrators,
	 * {@link RungeKutta} for example, the attempted step size may get adjusted.
	 * <p>
	 * <strong>Important:</strong> always positive regardless of direction of
	 * integration.
	 * 
	 * @see #next(double)
	 * @see #deStep(double)
	 */
	double dtTry;

	/**
	 * The size of step taken by integrator. This can be less than the step size
	 * attempted, <code>dtTaken &le; dtTry</code>.
	 * <p>
	 * <strong>Important:</strong> always positive regardless of direction of
	 * integration.
	 * <p>
	 * <strong>Note:</strong> PDE models need the size of the last step to recalculate
	 * the reaction, see {@link PDE#update()}.
	 * 
	 * @see #deStep(double)
	 */
	double dtTaken;

	/**
	 * The flag is <code>true</code> if the numerical integration moves forward in
	 * time.
	 * 
	 * @see #setTimeReversed(boolean)
	 */
	boolean forward = true;

	/**
	 * Total number of traits (dynamical variables) in the ODE.
	 */
	int nDim = -1;

	/**
	 * The initial frequencies/densities of the ODE. In multi-species modules the
	 * initial states of each species are concatenated into this single array. The
	 * initial frequencies/densities of the first species are stored in
	 * <code>yt[0]</code> through <code>yt[n1]</code> where <code>n1</code> denotes
	 * the number of traits in the first species. The initial frequencies/densities
	 * of the second species are stored in <code>yt[n1+1]</code> through
	 * <code>yt[n1+n2]</code> where <code>n2</code> denotes the number of traits in
	 * the second species, etc.
	 */
	double[] y0;

	/**
	 * The current frequencies/densities of the ODE. In multi-species modules the
	 * current states of each species are concatenated into this single array. The
	 * current frequencies/densities of the first species are stored in
	 * <code>yt[0]</code> through <code>yt[n1]</code> where <code>n1</code> denotes
	 * the number of traits in the first species. The current frequencies/densities
	 * of the second species are stored in <code>yt[n1+1]</code> through
	 * <code>yt[n1+n2]</code> where <code>n2</code> denotes the number of traits in
	 * the second species, etc.
	 */
	double[] yt;

	/**
	 * The current fitness of all traits in the ODE. In multi-species modules the
	 * current fitness of each species are concatenated into this single array. The
	 * current fitness of the first species are stored in <code>ft[0]</code> through
	 * <code>ft[n1]</code> where <code>n1</code> denotes the number of traits in the
	 * first species. The current fitness of the second species are stored in
	 * <code>ft[n1+1]</code> through <code>ft[n1+n2]</code> where <code>n2</code>
	 * denotes the number of traits in the second species, etc.
	 */
	double[] ft;

	/**
	 * The frequency/density increments of the ODE between the current state
	 * {@link #yt} and the previous state {@link #yout}. In multi-species modules
	 * the increments of each species are concatenated into this single array. The
	 * increments in the first species are stored in <code>dyt[0]</code> through
	 * <code>dyt[n1]</code> where <code>n1</code> denotes the number of traits in
	 * the first species. The increments in the second species are stored in
	 * <code>dyt[n1+1]</code> through <code>dyt[n1+n2]</code> where <code>n2</code>
	 * denotes the number of traits in the second species, etc.
	 */
	double[] dyt;

	/**
	 * The previous frequencies/densities of the ODE. In multi-species modules the
	 * previous states of each species are concatenated into this single array. The
	 * previous frequencies/densities of the first species are stored in
	 * <code>yout[0]</code> through <code>yout[n1]</code> where <code>n1</code>
	 * denotes the number of traits in the first species. The current
	 * frequencies/densities of the second species are stored in
	 * <code>yout[n1+1]</code> through <code>yout[n1+n2]</code> where
	 * <code>n2</code> denotes the number of traits in the second species, etc.
	 */
	double[] yout;

	/**
	 * Pointer to temporarily store a reference to the current state
	 * <code>yt</code>. This affects only multi-species modules because fitness
	 * calculations for the derivatives may need access to the state of the other
	 * populations. To allow this {@link #getMeanTraits(int, double[])} uses
	 * <code>dstate</code> while the derivative calculations are in progress
	 * (<code>dstate != null</code>). Otherwise <code>yt</code> is used.
	 */
	double[] dstate;

	/**
	 * For {@link Module}s with static fitness, e.g. the original Moran process
	 * {@link org.evoludo.simulator.modules.Moran}, this array stores the fitness of
	 * all types for efficiency reasons. In multi-species modules the static fitness
	 * of each species are concatenated into this single array. The fitness of the
	 * first species are stored in <code>staticfit[0]</code> through
	 * <code>staticfit[n1]</code> where <code>n1</code> denotes the number of traits
	 * in the first species. The static fitness of the second species are stored in
	 * <code>staticfit[n1+1]</code> through <code>staticfit[n1+n2]</code> where
	 * <code>n2</code> denotes the number of traits in the second species, etc. If
	 * only some species have static fitness only those are stored here. All other
	 * entries in the array are unused but the size remains unchanged and is always
	 * the same as e.g. {@link #yt} or <code>null</code> if no species has static
	 * fitness.
	 */
	double[] staticfit;

	/**
	 * Type of initial configuration for each species.
	 * 
	 * @see #cloInit
	 */
	protected InitType[] initType;

	/**
	 * Array containing indices that delimit individual species in the ODE state
	 * variables. In a module with <code>N</code> species the array has
	 * <code>N+1</code> entries. For example, for a single species module with
	 * <code>n1</code> traits <code>idxSpecies = int[] { 0, n1 }</code> holds,
	 * whereas for a two species module with <code>n1</code> and <code>n2</code>
	 * traits, respectively, <code>idxSpecies = int[] { 0, n1, n1+n2 }</code> holds,
	 * and for three species
	 * <code>idxSpecies = int[] { 0, n1, n1+n2, n1+n2+n3 }</code> etc. In other
	 * words, the first entry is always zero and the last always contains the total
	 * number of dynamical variables in this ODE, <code>idxSpecies[N]==nDim</code>.
	 * This means that, e.g. the frequencies/densities referring to species
	 * <code>i</code> are stored in <code>yt[idxSpecies[i]]</code> through
	 * <code>yt[idxSpecies[i+1]]</code>.
	 *
	 * @see #nDim
	 */
	int[] idxSpecies;

	/**
	 * Array containing the mutation rates/probabilities for each species.
	 * 
	 * @see Module#getMutation()
	 */
	Mutation.Discrete[] mutation;

	/**
	 * Array containing the indices of the dependent trait in each species.
	 * Dependent traits make only sense in replicator type model with frequencies,
	 * i.e. normalized states. The dependent trait is the one that gets derived from
	 * the changes in all others in order to maintain normalization.
	 * 
	 * @see HasDE#getDependent()
	 */
	int[] dependents;

	/**
	 * Array containing the inverse of the fitness range:
	 * <code>1.0/(maxFitness - minFitness)</code> for each species. This is used to
	 * normalize imitation rules of players.
	 * 
	 * @see PlayerUpdate.Type#IMITATE
	 */
	double[] invFitRange;

	/**
	 * Relative tolerance, as a fraction of each species' (static) fitness range
	 * <code>maxFitness - minFitness</code>, for treating two fitness values as
	 * tied.
	 *
	 * @see #tieTolerance
	 */
	private static final double TIE_TOLERANCE_RELATIVE = 1e-6;

	/**
	 * Array containing the absolute payoff-tie tolerance for each species,
	 * <code>{@link #TIE_TOLERANCE_RELATIVE} * (maxFitness - minFitness)</code>,
	 * precomputed once whenever the species configuration changes (see
	 * {@link #evaluateSpecies()}) rather than recomputed on every call. Used by
	 * {@link #updateBest} and {@link #processBR} to avoid discrete rule flips
	 * being driven by platform-dependent floating-point noise (e.g. last-ULP
	 * differences between the JRE and GWT/JavaScript builds) rather than a
	 * genuine fitness difference. Allocated only if at least one species uses
	 * {@link PlayerUpdate.Type#BEST}, {@link PlayerUpdate.Type#BEST_RANDOM} or
	 * {@link PlayerUpdate.Type#BEST_RESPONSE}; entries are left at the default
	 * {@link #TIE_TOLERANCE_RELATIVE} for species that don't need them.
	 */
	double[] tieTolerance;

	/**
	 * Relative tolerance, as a fraction of each species' (static) fitness range
	 * <code>maxFitness - minFitness</code>, for declaring the best-response
	 * dynamics converged (payoff spread negligible) and freezing further
	 * updates. Deliberately much looser than {@link #TIE_TOLERANCE_RELATIVE}:
	 * this only ever triggers once the state is essentially settled, whereas a
	 * game such as rock-paper-scissors passes through momentary near-ties in
	 * the payoff spread whenever the best response switches from one trait to
	 * another (a kink in the trajectory) without actually having converged - a
	 * tolerance as tight as {@link #TIE_TOLERANCE_RELATIVE} would risk freezing
	 * the dynamics right at such a kink instead of letting the state move
	 * through it.
	 *
	 * @see #convToleranceBR
	 */
	private static final double CONV_TOLERANCE_RELATIVE_BR = 1e-4;

	/**
	 * Array containing the absolute convergence tolerance for each species,
	 * <code>{@link #CONV_TOLERANCE_RELATIVE_BR} * (maxFitness -
	 * minFitness)</code>, precomputed once whenever the species configuration
	 * changes (see {@link #evaluateSpecies()}). Used by
	 * {@link #isBestResponseSettled(double[])} to detect when the payoff spread
	 * has become negligible in all best-response species and the dynamics can be
	 * frozen. Allocated only if at least one
	 * species uses {@link PlayerUpdate.Type#BEST_RESPONSE}.
	 */
	double[] convToleranceBR;

	/**
	 * Reusable scratch space for the effective birth rate of every trait of
	 * every species, indexed globally exactly like {@link #yt}/{@link #dyt}
	 * (see {@link #idxSpecies}). Used by single-threaded ODE and SDE models;
	 * PDEs use per-call buffers to remain thread safe.
	 *
	 * @see #computeEffRates(double[], double[], double[])
	 */
	protected double[] effBirth;

	/**
	 * Reusable scratch space for the effective death rate of every trait of
	 * every species, indexed globally exactly like {@link #yt}/{@link #dyt}
	 * (see {@link #idxSpecies}). Used by single-threaded ODE and SDE models;
	 * PDEs use per-call buffers to remain thread safe.
	 *
	 * @see #computeEffRates(double[], double[], double[])
	 */
	protected double[] effDeath;

	/**
	 * The names of the traits (dynamical variables) in the ODE. In multi-species
	 * modules all names are concatenated into this single array. The names of the
	 * first species are stored in <code>names[0]</code> through
	 * <code>names[n1]</code> where <code>n1</code> denotes the number of traits in
	 * the first species. The names of the second species are stored in
	 * <code>names[n1+1]</code> through <code>names[n1+n2]</code> where
	 * <code>n2</code> denotes the number of traits in the second species, etc.
	 */
	String[] names;

	/**
	 * Set to <code>true</code> to requests that the numerical integration stops
	 * once the population reaches a monomorphic state.
	 *
	 * @see org.evoludo.simulator.modules.Discrete#cloMonoStop
	 * @see org.evoludo.simulator.modules.Discrete#getMonoStop()
	 *      Discrete.getMonoStop()
	 * @see #isMonomorphic()
	 * @see #checkConvergence(double)
	 * @see #setAccuracy(double)
	 */
	protected boolean monoStop = false;

	/**
	 * <code>true</code> if {@link #next(double)} halted merely because the
	 * population turned monomorphic under {@link #monoStop}, not true numerical
	 * convergence (see {@link #converged}). Unlike {@link #converged}, it
	 * doesn't block future calls - it remains resumable, like {@code --timestop}.
	 *
	 * @see #checkConvergence(double)
	 */
	protected boolean monoStopped = false;

	/**
	 * <code>true</code> if the adjusted replicator dynamics should be applied.
	 * Compared to the standard replicator equation nothing changes in terms of
	 * trajectories, location of fixed points or their stability. However, the speed
	 * of evolutionary changes depend inversely proportional on the overall fitness
	 * of the population(s) such that changes happen rapidly in a population with
	 * low fitness but slowly in populations with high fitness. The adjusted
	 * replicator dynamics requires that all payoffs are positive.
	 * 
	 * @see #setAdjustedDynamics(boolean)
	 * @see #cloAdjustedDynamics
	 */
	boolean isAdjustedDynamics = false;

	/**
	 * Desired accuracy to determine whether numerical integration has converged or
	 * a population has become monomorphic.
	 * 
	 * @see #cloDEAccuracy
	 * @see #setAccuracy(double)
	 * @see #hasConverged()
	 * @see #isMonomorphic()
	 */
	protected double accuracy = 1e-4;

	// REVIEW
	// - implement/check disabled traits
	// - review/check calculations for static and ecological cases as well as
	// mutations
	// - check convergence in PDE (advection example seems to stop at fairly high
	// densities)

	/**
	 * Constructs a new model for the numerical integration of the system of
	 * ordinary differential equations representing the dynamics specified by the
	 * {@link Module} <code>module</code> using the {@link EvoLudo} pacemaker
	 * <code>engine</code> to control the numerical evaluations. The integrator
	 * implements Euler's method (fixed step size).
	 * 
	 * @param engine the pacemaker for running the model
	 */
	public ODE(EvoLudo engine) {
		super(engine);
		type = ModelType.EM;
		initializer = new ODEInitialize(this);
	}

	@Override
	public void load() {
		super.load();
		initType = new InitType[nSpecies];
		mutation = new Mutation.Discrete[nSpecies];
		dependents = new int[nSpecies];
		int idx = 0;
		for (Module<?> mod : species) {
			mutation[idx] = (Mutation.Discrete) mod.getMutation();
			idx++;
		}
	}

	@Override
	public void unload() {
		initType = null;
		mutation = null;
		dependents = null;
		effBirth = effDeath = null;
		yt = ft = dyt = yout = null;
		staticfit = null;
		names = null;
		invFitRange = null;
		tieTolerance = null;
		convToleranceBR = null;
		idxSpecies = null;
		cloInit.clearKeys();
		super.unload();
	}

	@Override
	public boolean check() {
		boolean wasDensity = isDensity;
		// super.check() refreshes isDensity from the species before it's used below
		boolean doReset = super.check();
		dstate = null;
		doReset |= evaluateSpecies();
		names = getMeanNames();

		// refresh dependent indices for the (possibly new) dynamics mode; cannot mix
		// and match density and frequency based dynamics
		if (isDensity) {
			Arrays.fill(dependents, -1);
		} else {
			int idx = 0;
			for (Module<?> mod : species) {
				dependents[idx] = ((HasDE) mod).getDependent();
				idx++;
			}
		}
		doReset |= (wasDensity != isDensity);
		return doReset;
	}

	/**
	 * Validate modules and derive aggregate state vector dimensions and scaling
	 * factors.
	 * 
	 * @return {@code true} if a reset is required due to module changes
	 */
	private boolean evaluateSpecies() {
		invFitRange = null;
		tieTolerance = null;
		convToleranceBR = null;
		idxSpecies = new int[nSpecies + 1];
		nDim = 0;
		boolean doReset = false;
		boolean hasPayoffs = false;
		double minFit = Double.MAX_VALUE;
		int idx = 0;

		for (Module<?> mod : species) {
			doReset |= mod.check();
			int nTraits = mod.getNTraits();
			idxSpecies[idx] = nDim;
			if (mod instanceof Payoffs) {
				if (!hasPayoffs) {
					invFitRange = new double[nSpecies];
					Arrays.fill(invFitRange, 1.0);
				}
				hasPayoffs = true;
				// tieTolerance/convTolerance are only ever read by updateBest/processBR
				// (BEST, BEST_RANDOM, BEST_RESPONSE) and updateBestResponse (BEST_RESPONSE),
				// respectively - allocate and populate them only for species that use those
				// player updates.
				PlayerUpdate.Type put = mod.getPlayerUpdate().getType();
				boolean needsTie = put == PlayerUpdate.Type.BEST || put == PlayerUpdate.Type.BEST_RANDOM
						|| put == PlayerUpdate.Type.BEST_RESPONSE;
				boolean needsConv = put == PlayerUpdate.Type.BEST_RESPONSE;
				if (needsTie && tieTolerance == null) {
					tieTolerance = new double[nSpecies];
					Arrays.fill(tieTolerance, TIE_TOLERANCE_RELATIVE);
				}
				if (needsConv && convToleranceBR == null) {
					convToleranceBR = new double[nSpecies];
					Arrays.fill(convToleranceBR, CONV_TOLERANCE_RELATIVE_BR);
				}
				Map2Fitness map2fit = mod.getMap2Fitness();
				Payoffs pmod = (Payoffs) mod;
				double mappedMin = map2fit.map(pmod.getMinPayoff());
				double mappedMax = map2fit.map(pmod.getMaxPayoff());
				minFit = Math.min(minFit, mappedMin);
				double range = mappedMax - mappedMin;
				if (range > 0.0) {
					invFitRange[idx] = 1.0 / range;
					if (needsTie)
						tieTolerance[idx] = TIE_TOLERANCE_RELATIVE * range;
					if (needsConv)
						convToleranceBR[idx] = CONV_TOLERANCE_RELATIVE_BR * range;
				}
			}
			idx++;
			nDim += nTraits;
		}
		idxSpecies[nSpecies] = nDim;
		if (hasPayoffs && isAdjustedDynamics && minFit <= 0.0) {
			// fitness is not guaranteed to be positive
			engine.logWarning(getClass().getSimpleName()
					+ " - fitness >0 must hold for adjusted dynamics (revert to standard dynamics).");
			isAdjustedDynamics = false;
		}
		allocArrays(hasPayoffs);
		return doReset;
	}

	/**
	 * Allocate working arrays for the current dimensionality and payoff mode.
	 * 
	 * @param hasPayoffs {@code true} if at least one module provides payoffs
	 */
	private void allocArrays(boolean hasPayoffs) {
		if (yt == null || yt.length != nDim) {
			yt = new double[nDim];
			dyt = new double[nDim];
			yout = new double[nDim];
		}
		if (hasPayoffs && (ft == null || ft.length != nDim))
			ft = new double[nDim];
		if (effBirth == null || effBirth.length != nDim) {
			effBirth = new double[nDim];
			effDeath = new double[nDim];
		}
	}

	@Override
	public void reset() {
		int skip = 0;
		staticfit = null;
		for (Module<?> pop : species) {
			if (!pop.isStatic())
				continue;
			// allocate memory after the first population with static fitness is found
			if (staticfit == null || staticfit.length != nDim)
				staticfit = new double[nDim];
			int nTraits = pop.getNTraits();
			System.arraycopy(((Features.Static) pop).getStaticScores(), 0, staticfit, skip,
					nTraits);
			Map2Fitness map2fit = pop.getMap2Fitness();
			for (int n = 0; n < nTraits; n++)
				staticfit[skip + n] = map2fit.map(staticfit[skip + n]);
			skip += nTraits;
		}
		normalizeState(y0);
		// check if stop is requested if population becomes monomorphic
		// for multi-species models only first species checked
		// cast is safe because ODEs only avaliable for Discrete modules
		monoStop = ((org.evoludo.simulator.modules.Discrete) species.get(0)).getMonoStop();
	}

	@Override
	public void init() {
		super.init();
		dtTry = dt;
		if (isPDE())
			return; // PDE models handle initialization themselves
		init(true);
	}

	/**
	 * Sets the discretization of time increments in continuous time models.
	 * <p>
	 * <strong>Note:</strong> Some models may need to adjust, i.e. reduce,
	 * <code>deltat</code> (see {@link PDE#checkDt()}) or choose a variable step
	 * size in which case <code>deltat</code> is ignored (see
	 * {@link RungeKutta#getAutoDt()}).
	 *
	 * @param deltat the time increments in continuous time models.
	 */
	public void setDt(double deltat) {
		deltat = Math.max(0.0, deltat);
		if (deltat == 0.0) {
			engine.logWarning(getClass().getSimpleName() + " - time step must be >0 (dt=" + Formatter.formatSci(dt, 5)
					+ " kept; requested dt=" + Formatter.formatSci(deltat, 5) + " ignored).");
			return;
		}
		dt = deltat;
	}

	/**
	 * Gets the discretization of time increments in continuous time models.
	 * <p>
	 * <strong>Note:</strong> This may be different from <code>dt</code> set through
	 * {@link #setDt(double)} if the model required adjustments.
	 *
	 * @return the time increment in continuous time models.
	 */
	public double getDt() {
		return dt;
	}

	@Override
	public double getTimeStep() {
		return (timeStep > 0.0 ? timeStep : dt);
	}

	@Override
	public boolean setInitialTraits(double[] init) {
		if (init.length != nDim)
			return false;
		applyDependentTraits(init);
		System.arraycopy(init, 0, y0, 0, nDim);
		return true;
	}

	@Override
	public void getInitialTraits(double[] init) {
		System.arraycopy(y0, 0, init, 0, nDim);
	}

	@Override
	public boolean setInitialTraits(int id, double[] init) {
		int start = idxSpecies[id];
		if (init.length != idxSpecies[id + 1] - start)
			return false;
		processDependentTrait(init, 0, init.length, dependents[id]);
		System.arraycopy(init, start, y0, 0, idxSpecies[id + 1] - start);
		init(false);
		return true;
	}

	/**
	 * Adjust dependent traits for all species in frequency-based dynamics so each
	 * species' frequencies sum to one.
	 *
	 * @param state the state vector covering all species
	 */
	private void applyDependentTraits(double[] state) {
		if (isDensity || dependents == null)
			return;
		for (int idx = 0; idx < species.size(); idx++) {
			int nTraits = species.get(idx).getNTraits();
			int start = idxSpecies[idx];
			if (start + nTraits > state.length)
				return;
			processDependentTrait(state, start, nTraits, dependents[idx]);
		}
	}

	/**
	 * Adjust the dependent trait for a single species slice in frequency-based
	 * dynamics: {@code state[dependent] = max(0, 1 - sum(others))}.
	 *
	 * @param state     the state vector containing the slice to adjust
	 * @param start     the start offset of the species slice
	 * @param nTraits   the number of traits for the species
	 * @param dependent the dependent trait index (relative to the slice)
	 */
	private void processDependentTrait(double[] state, int start, int nTraits, int dependent) {
		processDependentTrait(state, start, nTraits, dependent, 1.0, true);
	}

	/**
	 * Adjust the dependent trait of a single species slice so its traits
	 * (including the dependent one) sum to {@code target}: {@code 1.0} for a
	 * state (frequencies), {@code 0.0} for its derivative (frequencies summing
	 * to 1 implies their combined drift sums to 0). A derivative may legitimately
	 * be negative, so {@code clamp} should be {@code false} for it.
	 *
	 * @param state     the state vector or derivative containing the slice
	 * @param start     the start offset of the species slice
	 * @param nTraits   the number of traits for the species
	 * @param dependent the dependent trait index (relative to the slice)
	 * @param target    the value the slice's traits must sum to
	 * @param clamp     whether to floor the result at 0
	 */
	protected void processDependentTrait(double[] state, int start, int nTraits, int dependent, double target,
			boolean clamp) {
		if (isDensity || nTraits <= 0 || dependent < 0 || dependent >= nTraits)
			return;
		if (start < 0 || start + nTraits > state.length)
			return;
		double sum = 0.0;
		for (int n = 0; n < nTraits; n++) {
			if (n == dependent)
				continue;
			sum += state[start + n];
		}
		double value = target - sum;
		state[start + dependent] = clamp ? Math.max(0.0, value) : value;
	}

	@Override
	public void getInitialTraits(int id, double[] init) {
		int start = idxSpecies[id];
		System.arraycopy(y0, start, init, 0, idxSpecies[id + 1] - start);
	}

	@Override
	public double getMonoScore(int id, int idx) {
		org.evoludo.simulator.modules.Discrete module = (org.evoludo.simulator.modules.Discrete) species.get(id);
		return module.getMonoPayoff(idx % module.getNTraits());
	}

	@Override
	public int getNMean() {
		return nDim;
	}

	@Override
	public int getNMean(int id) {
		return idxSpecies[id + 1] - idxSpecies[id];
	}

	@Override
	public boolean getMeanTraits(int id, double[] mean) {
		double[] state = (dstate == null ? yt : dstate);
		int start = idxSpecies[id];
		System.arraycopy(state, start, mean, 0, idxSpecies[id + 1] - start);
		return connect;
	}

	@Override
	public boolean getMeanTraits(double[] mean) {
		double[] state = (dstate == null ? yt : dstate);
		System.arraycopy(state, 0, mean, 0, nDim);
		return connect;
	}

	/**
	 * Unused interface method.
	 */
	@Override
	public <T> void getTraitData(int id, T[] colors, ColorMap<T> colorMap) {
		// not applicable
	}

	@Override
	public double getMinScore(int id) {
		return ((Payoffs) getSpecies(id)).getMinPayoff();
	}

	@Override
	public double getMaxScore(int id) {
		return ((Payoffs) getSpecies(id)).getMaxPayoff();
	}

	@Override
	public double getMinFitness(int id) {
		Module<?> mod = getSpecies(id);
		Map2Fitness map2fit = mod.getMap2Fitness();
		return map2fit.map(((Payoffs) mod).getMinPayoff());
	}

	@Override
	public double getMaxFitness(int id) {
		Module<?> mod = getSpecies(id);
		Map2Fitness map2fit = mod.getMap2Fitness();
		return map2fit.map(((Payoffs) mod).getMaxPayoff());
	}

	@Override
	public boolean getMeanFitness(int id, double[] mean) {
		double sum = 0.0;
		int start = idxSpecies[id];
		int end = idxSpecies[id + 1];
		for (int n = start; n < end; n++) {
			double ftn = ft[n];
			mean[n - start] = ftn;
			sum += ftn * yt[n];
		}
		mean[end - start] = sum;
		return connect;
	}

	@Override
	public boolean getMeanFitness(double[] mean) {
		System.arraycopy(ft, 0, mean, 0, nDim);
		return connect;
	}

	@Override
	public <T> void getFitnessData(int id, T[] colors, ColorMap.Gradient1D<T> colorMap) {
		// not applicable
	}

	@Override
	public void getFitnessHistogramData(int id, double[][] bins) {
		// tmp variables
		int nBins = bins[0].length;
		int maxBin = nBins - 1;
		// for neutral selection maxScore==minScore! assume range [score-1, score+1]
		// needs to be synchronized with GUI (e.g. MVFitness, MVFitHistogram, ...)
		Module<?> mod = species.get(id);
		Map2Fitness map2fit = mod.getMap2Fitness();
		Payoffs pmod = (Payoffs) mod;
		double minFit = map2fit.map(pmod.getMinPayoff());
		double maxFit = map2fit.map(pmod.getMaxPayoff());
		double map;
		if (maxFit - minFit < EPS) {
			// close enough to neutral
			map = nBins * 0.5;
			minFit -= 1.0;
		} else
			map = nBins / (maxFit - minFit);
		int idx = 0;
		int vacant = mod.getVacantIdx();
		// fill bins
		int offset = idxSpecies[id];
		int dim = idxSpecies[id + 1] - offset;
		for (int n = 0; n < dim; n++) {
			if (n == vacant)
				continue;
			Arrays.fill(bins[idx], 0.0);
			int bin = (int) ((ft[offset + idx] - minFit) * map);
			bin = Math.max(0, Math.min(maxBin, bin));
			bins[idx][bin] = yt[offset + idx];
			idx++;
		}
	}

	/**
	 * {@inheritDoc}
	 * 
	 * <h4>Implementation Notes:</h4> Before:
	 * <ol>
	 * <li><code>yt</code> current state
	 * <li><code>ft</code> current fitness
	 * <li><code>dyt</code> current derivatives fitness
	 * <li><code>dtTry</code> size of time step attempting to make
	 * </ol>
	 * After:
	 * <ol>
	 * <li><code>yt</code> next state
	 * <li><code>ft</code> next fitness
	 * <li><code>dyt</code> next derivatives
	 * <li><code>yout</code> contains previous state (i.e. <code>yt</code> when
	 * entering method)
	 * <li><code>stepTaken</code> the time between <code>yt</code> and
	 * <code>yout</code>
	 * </ol>
	 */
	@Override
	public boolean next(double step) {
		if (converged)
			return false;
		atHalt = false;
		monoStopped = false;
		double nextHalt = getNextHalt();
		// continue if milestone reached in previous call, i.e. deltat < EPS, see
		// IBS#next(double).
		double deltat = Math.abs(nextHalt - time);
		if (deltat < EPS)
			return false;
		connect = true;
		step = Math.min(step, deltat);
		// NOTE: dt is always >0
		double elapsed = 0.0;
		double timeBefore = time;
		while (Math.abs(step - elapsed) > EPS) {
			double nextstep = Math.min(dtTry, step - elapsed);
			double d2 = deStep(forward ? nextstep : -nextstep);
			if (!Double.isFinite(d2))
				return stopDiverged();
			// elapsed may not change if dtTaken is too small
			double prev = elapsed;
			elapsed += dtTaken;
			if (Math.abs(elapsed - prev) <= 1e-16) {
				// emergency brake - step size too small
				engine.logWarning(getClass().getSimpleName()
						+ ": aborted, step size too small, dt=" + Formatter.formatSci(dtTaken, 5));
				converged = true;
			} else {
				checkConvergence(d2);
			}
			if (converged || monoStopped)
				break;
		}
		// try to minimize rounding errors
		time = timeBefore + (forward ? elapsed : -elapsed);
		if (Math.abs(nextHalt - time) < EPS) {
			// snap to the milestone exactly rather than leaving a floating-point
			// residual - lets getNextHalt() recognize the milestone as reached with
			// a plain equality-based comparison, same as e.g. IBS's exact update
			// counter, instead of requiring an epsilon-tolerant comparison there.
			time = nextHalt;
			atHalt = true;
			return false;
		}
		// re-evaluated fresh on the next call, so a --monostop halt stays resumable
		return !(converged || monoStopped);
	}

	/**
	 * Indicates whether {@link #next(double)} halted in its most recent call
	 * because the model's time reached the next requested milestone (see
	 * {@link #getNextHalt()}), as opposed to converging or diverging.
	 */
	protected boolean atHalt = false;

	/**
	 * Report that the numerical integration has diverged - i.e. accumulated a
	 * non-finite ({@code NaN} or infinite) change in state, typically the result
	 * of a numerical overflow, e.g. an excessively steep
	 * {@link org.evoludo.simulator.modules.Map2Fitness Map2Fitness} - and request
	 * a stop.
	 * <p>
	 * <strong>Important:</strong> a non-finite squared distance must not be
	 * treated as converged, and must not be silently ignored either. Comparisons
	 * against a {@code NaN} value are always {@code false}, so a naive comparison
	 * such as {@code dist2 < acc*acc} could easily and silently return the wrong
	 * verdict depending on how the comparison happens to be written; e.g. treating
	 * divergence as convergence, or never detecting it at all and looping
	 * indefinitely while {@link #time} itself becomes {@code NaN}.
	 *
	 * @return {@code false} to request a stop
	 */
	protected boolean stopDiverged() {
		engine.logError(getClass().getSimpleName() + ": integration diverged (non-finite change in state) at time="
				+ Formatter.formatFix(time, 4) + " - stopping.");
		return false;
	}

	/**
	 * Helper method to check whether the model has converged, i.e. whether the
	 * current rate of change, <code>|dy/dt|</code>, is less than the desired
	 * {@link #accuracy}. This depends only on the current state and hence also
	 * applies to restored states, where the last step is unknown.
	 * 
	 * <h4>Implementation Notes:</h4>
	 * <ol>
	 * <li>ODE's can converge even with non-zero mutation rates
	 * <li>step size may keep decreasing without ever reaching the accuracy
	 * threshold (or reach step). This scenario requires an emergency brake
	 * (otherwise the browser becomes completely unresponsive - nasty!). Emergency
	 * brake triggered if <code>stepTaken</code> is so small that more than
	 * <code>1/(accuracy * stepTaken)</code> updates are required to complete
	 * <code>dt</code>.
	 * <li>the squared distance <code>dist2</code> is not used here but required by
	 * subclasses, see {@link SDE#checkConvergence(double)}.
	 * </ol>
	 * 
	 * @param dist2 the squared distance between the current and previous states
	 *              <code>(y[t+dt]-y[t])<sup>2</sup></code>.
	 * @return <code>true</code> if convergence criteria passed
	 */
	protected boolean checkConvergence(double dist2) {
		if (converged)
			return true;
		// dyt refers to the current state
		converged = (ArrayMath.dot(dyt, dyt) < accuracy * accuracy);
		// monoStop alone isn't true convergence - keep it resumable, see #monoStopped
		if (!converged && monoStop)
			monoStopped = isMonomorphic();
		return converged || monoStopped;
	}

	/**
	 * Check if population is monomorphic. Note, in multi-species modules all
	 * species need to be monomorphic.
	 * 
	 * @return <code>true</code> if criteria for monomorphic state passed
	 */
	public boolean isMonomorphic() {
		int idx = 0;
		int from = 0;
		for (Module<?> pop : species) {
			int to = from + pop.getNTraits();
			if (!isMonomorphic(from, to, dependents[idx], pop.getVacantIdx()))
				return false;
			from = to;
			idx++;
		}
		return true;
	}

	/**
	 * Helper method to check if the species with trait indices {@code start}
	 * through {@code stop} is monomorphic. The species may have dependent trait
	 * {@code dep} and allow for vacant sites (with index {@code vac}).
	 * 
	 * @param start the start index of the species
	 * @param stop  the stop index of the species
	 * @param dep   the index of the dependent trait
	 * @param vac   the index of the vacant trait
	 * @return <code>true</code> if the species is monomorphic
	 */
	private boolean isMonomorphic(int start, int stop, int dep, int vac) {
		boolean mono = false;
		for (int n = start; n < stop; n++) {
			if (n == dep || n == vac || yt[n] < accuracy)
				continue;
			if (mono)
				return false;
			mono = true;
		}
		return true;
	}

	/**
	 * Attempts a numerical integration step of size <code>step</code> with step
	 * size adjustment. Starts with an Euler step but if the result yields:
	 * <ol>
	 * <li>negative densities/frequencies
	 * <li>frequencies exceeding 1.0
	 * </ol>
	 * the step size is reduced such that densities/frequencies are set to
	 * {@code 0.0} or {@code 1.0}, respectively, and the effective step size is
	 * adjusted and recorded in {@link #dtTaken}.
	 *
	 * @param step the time step to attempt
	 * @return squared distance between this state and previous one,
	 *         <code>(yt-yout)<sup>2</sup></code>.
	 */
	protected double deStep(double step) {
		ArrayMath.addscale(yt, dyt, step, yout); // yout = yt+step*dyt
		// polish result
		int idx = ArrayMath.minIndex(yout);
		if (yout[idx] < 0.0) {
			// step too big, resulted in negative densities/frequencies
			// note, yt[idx]>0 must hold (from previous step) but
			// sign of dyt[idx] depends on direction of integration
			step = -yt[idx] / dyt[idx];
			ArrayMath.addscale(yt, dyt, step, yout);
			yout[idx] = 0.0; // avoid roundoff errors
		}
		if (!isDensity) {
			idx = ArrayMath.maxIndex(yout);
			if (yout[idx] > 1.0) {
				// step too big, resulted in frequencies >1
				step = (1.0 - yt[idx]) / dyt[idx];
				ArrayMath.addscale(yt, dyt, step, yout);
				yout[idx] = 1.0; // avoid roundoff errors
			}
			normalizeState(yout);
		}
		// the new state is in yout - swap and determine new fitness
		double[] swap = yt;
		yt = yout;
		yout = swap;
		// determine fitness of new state
		getDerivatives(time, yt, ft, dyt);
		time += step;
		dtTaken = Math.abs(step);
		return ArrayMath.distSq(yout, yt);
	}

	/**
	 * Convenience method to normalize state in frequency based models. For density
	 * models nothing needs to be done.
	 *
	 * @param state the array that needs to be normalized if appropriate
	 */
	protected void normalizeState(double[] state) {
		if (isDensity)
			return;
		// multi-species: normalize sections
		int from = 0;
		for (Module<?> pop : species) {
			int to = from + pop.getNTraits();
			ArrayMath.normalize(state, from, to);
			from = to;
		}
	}

	/**
	 * Calculate the rates of change for all species in {@code state} at
	 * {@code time} given the fitness {@code fitness} and returned in
	 * {@code change}. For replicator models the dynamics depends on the selected
	 * type of player updating, see {@link PlayerUpdate.Type}, while for modules
	 * with variable population sizes (density based or with vaccant 'space'
	 * (reproductive opportunities)) the fitness denotes the rate of reproduction
	 * moderated by the available 'space'.
	 * <p>
	 * <strong>IMPORTANT:</strong> parallel processing for PDE's in JRE requires
	 * this method to be thread safe.
	 * <p>
	 * <strong>Note:</strong> adding <code>synchronized</code> to
	 * this method would seem to make sense but this results in a deadlock for
	 * multiple threads in PDE's and JRE. However, apparently not needed as
	 * javascript and java yield the exact same results (after 15k generations!)
	 *
	 * @param t       the time at which to calculate the derivative
	 * @param state   the array of frequencies/densities denoting the state
	 *                population
	 * @param fitness the array of fitness values of types in population
	 * @param change  the array to return the rate of change of each type in the
	 *                population
	 * 
	 * @see #updateBest(Module, double[], double[], int, int, double[])
	 * @see #updateBestResponse(Module, double[], double[], int, int, double[])
	 * @see #updateEcology(Module, double[], double[], int, double[], double[],
	 *      double[])
	 * @see #updateImitate(Module, double[], double[], int, int, double[])
	 * @see #updateThermal(Module, double[], double[], int, int, double[])
	 */
	protected void getDerivatives(double t, double[] state, double[] fitness, double[] change) {
		dstate = state;
		computeFitness(state, fitness);
		applyUpdates(state, fitness, change);
		dstate = null;
		postProcessChanges(state, fitness, change);
	}

	/**
	 * Compute fitness values for all species based on the current state.
	 * 
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array to return the fitness values of types in population
	 */
	private void computeFitness(double[] state, double[] fitness) {
		if (fitness == null)
			return;
		int index = 0;
		for (Module<?> mod : species) {
			int nTraits = mod.getNTraits();
			int skip = idxSpecies[index++];
			if (!(mod instanceof Payoffs)) {
				Arrays.fill(fitness, skip, skip + nTraits, 0.0);
				continue;
			}
			int nGroup = mod.getNGroup();
			if (mod.isStatic()) {
				System.arraycopy(staticfit, skip, fitness, skip, nTraits);
				continue;
			}
			// models that implement HasDE may neither implement DGroups nor DPairs
			// and, instead, provide getDerivatives(...) to integrate the DE-model
			if (mod instanceof HasDE.DGroups)
				((HasDE.DGroups) mod).avgScores(state, nGroup, fitness);
			else if (mod instanceof HasDE.DPairs)
				((HasDE.DPairs) mod).avgScores(state, fitness);
			Map2Fitness map2fit = mod.getMap2Fitness();
			for (int n = skip; n < skip + nTraits; n++)
				fitness[n] = map2fit.map(fitness[n]);
		}
	}

	/**
	 * Apply update dynamics (ecological or player-update) to all species.
	 * 
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 */
	private void applyUpdates(double[] state, double[] fitness, double[] change) {
		// PDEs evaluate many grid nodes concurrently and share this ODE instance,
		// so they must use fresh, per-call buffers instead of the reusable fields
		double[] eBirth = isPDE() ? new double[nDim] : effBirth;
		double[] eDeath = isPDE() ? new double[nDim] : effDeath;
		computeEffRates(state, eBirth, eDeath);
		int index = 0;
		for (Module<?> mod : species) {
			if (mod.getVacantIdx() >= 0) {
				updateEcology(mod, state, fitness, index, change, eBirth, eDeath);
				index++;
				continue;
			}

			int nGroup = mod.getNGroup();
			int nTraits = mod.getNTraits();
			int skip = idxSpecies[index];
			double totDelta;
			PlayerUpdate.Type put = mod.getPlayerUpdate().getType();
			switch (put) {
				case THERMAL:
					totDelta = updateThermal(mod, state, fitness, nGroup, index, change);
					break;
				case IMITATE:
					totDelta = updateImitate(mod, state, fitness, nGroup, index, change);
					break;
				case IMITATE_BETTER:
					totDelta = updateImitateBetter(mod, state, fitness, nGroup, index, change);
					break;
				case BEST:
				case BEST_RANDOM:
					totDelta = updateBest(mod, state, fitness, nGroup, index, change);
					break;
				case BEST_RESPONSE:
					totDelta = updateBestResponse(mod, state, fitness, nGroup, index, change);
					break;
				case PROPORTIONAL:
					totDelta = updateProportional(mod, state, fitness, nGroup, index, change);
					break;
				default:
					throw new IllegalArgumentException("Unknown update method for players (" + put + ")");
			}

			// XXX could apply logic similar to processDependentTrait here as well
			// with frequencies totDelta is zero (in theory); correct numerical drift
			if (!isDensity && Math.abs(totDelta) > accuracy) {
				boolean[] active = mod.getActiveTraits();
				totDelta /= mod.getNActive();
				for (int n = 0; n < nTraits; n++)
					if (active[n])
						change[skip + n] -= totDelta;
			}
			index++;
		}
	}

	/**
	 * Apply adjusted dynamics scaling and mutation for all species.
	 * 
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param change  array of rate of change of each type in the population
	 */
	private void postProcessChanges(double[] state, double[] fitness, double[] change) {
		int index = 0;
		int from = 0;
		for (Module<?> pop : species) {
			int dim = pop.getNTraits();
			int to = from + dim;
			if (isAdjustedDynamics) {
				double fbar = 0.0;
				for (int i = from; i < to; i++)
					fbar += state[i] * fitness[i];
				// fbar>0 guaranteed through check() (if not, isAdjustedDynamics is false)
				double ifbar = 1.0 / fbar; // NOSONAR
				for (int i = from; i < to; i++)
					change[i] *= ifbar;
			}
			mutation[index].mutate(state, change, from, to);
			from = to;
			index++;
		}
	}

	/**
	 * Implementation of the player updates for modules with populations of variable
	 * size (density based or with vacant 'space', i.e. reproductive opportunities).
	 * In models with varying reproductive opportunities the rate of reproduction is
	 * given by the product of the individual's fitness moderated by the available
	 * 'space'. This results in the dynamical equation given by
	 * \[\dot x = x_i (z\cdot f_i - d)\]
	 * where \(z\) denotes vacant space, \(f_i\) the fitness of type \(i\) and \(d\)
	 * is the death rate. This works nicely for replicator type equations but may
	 * not fit more general dynamical equations.
	 * 
	 * @param mod     the module representing the current species
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param index   the index of the module <code>mod</code> in multi-species
	 *                modules
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 * @param eBirth  the effective birth rate of every trait, globally indexed,
	 *                see {@link #computeEffRates(double[], double[], double[])}
	 * @param eDeath  the effective death rate of every trait, globally indexed,
	 *                see {@link #computeEffRates(double[], double[], double[])}
	 * 
	 * @return the total change (should be zero in theory)
	 */
	protected double updateEcology(Module<?> mod, double[] state, double[] fitness, int index, double[] change,
			double[] eBirth, double[] eDeath) {
		// XXX what happens if one trait is deactivated!?
		int vacant = mod.getVacantIdx();
		int skip = idxSpecies[index];
		int end = skip + mod.getNTraits();
		double err = 0.0;
		double dz = 0.0;
		double z = 1.0;
		if (!isDensity && vacant >= 0)
			z = state[skip + vacant];
		if (fitness != null && vacant >= 0)
			fitness[skip + vacant] = 0.0;
		double birthFactor = isDensity ? 1.0 : z;
		for (int n = skip; n < end; n++) {
			if (n == skip + vacant)
				continue;
			double fit = (fitness == null) ? 0.0 : fitness[n];
			double dyn = state[n] * (birthFactor * (eBirth[n] + fit) - eDeath[n]);
			change[n] = dyn;
			if (!isDensity && vacant >= 0)
				dz -= dyn;
			err += dyn;
		}
		if (vacant >= 0) {
			if (isDensity) {
				change[skip + vacant] = 0.0;
			} else {
				change[skip + vacant] = dz;
				err += dz;
			}
		}
		return err;
	}

	/**
	 * Compute the occupied density (sum over non-vacant traits) for a species.
	 *
	 * @param speciesIndex the index of the species to query
	 * @param state        the state vector to sample
	 * @return the occupied density for the species
	 */
	protected double getOccupiedDensity(int speciesIndex, double[] state) {
		if (speciesIndex < 0 || speciesIndex >= species.size())
			return 0.0;
		Module<?> mod = species.get(speciesIndex);
		int start = idxSpecies[speciesIndex];
		int end = start + mod.getNTraits();
		int vacant = mod.getVacantIdx();
		double occupied = 0.0;
		for (int n = start; n < end; n++) {
			if (n == start + vacant)
				continue;
			occupied += state[n];
		}
		return occupied;
	}

	/**
	 * Compute the effective birth and death rate of every trait of every
	 * ecological (vacancy-supporting) species in one pass, including
	 * competition adjustments. Results are written to {@code eBirth}/
	 * {@code eDeath}, globally indexed exactly like {@link #yt}/{@link #dyt}
	 * (see {@link #idxSpecies}); entries belonging to non-ecological species,
	 * or to the vacant trait itself, are left untouched since they are never
	 * read by {@link #updateEcology}. The competition adjustment is computed
	 * once per species (competition rates are per-species, not per-trait, see
	 * {@link Module#getCompetitionRates()}) and then applied identically to
	 * every trait of that species; only the underlying birth/death rate,
	 * {@link Discrete#getBirthRate(int)}/{@link Discrete#getDeathRate(int)},
	 * varies by trait.
	 *
	 * @param state  the state vector to sample for occupied densities
	 * @param eBirth the array to receive the effective birth rate of every trait
	 * @param eDeath the array to receive the effective death rate of every trait
	 */
	protected void computeEffRates(double[] state, double[] eBirth, double[] eDeath) {
		int index = 0;
		for (Module<?> mod : species) {
			int vacant = mod.getVacantIdx();
			if (vacant < 0) {
				index++;
				continue;
			}
			int skip = idxSpecies[index];
			int nTraits = mod.getNTraits();
			boolean discrete = mod instanceof Discrete;
			Discrete dmod = discrete ? (Discrete) mod : null;
			double birthAdj = 0.0;
			double deathAdj = 0.0;
			double[] compRates = mod.getCompetitionRates();
			double occupied = getOccupiedDensity(index, state);
			int nSpecies = Math.min(compRates.length, species.size());
			int self = mod.getId();
			if (self < 0 || self >= nSpecies)
				self = index;
			if (self >= 0 && self < nSpecies) {
				double selfRate = compRates[self];
				if (selfRate > 0.0)
					deathAdj += selfRate * occupied;
				else if (selfRate < 0.0)
					birthAdj -= selfRate;
			}
			if (nSpecies > 1) {
				double crossBirth = 0.0;
				double crossDeath = 0.0;
				double oppScale = 1.0 / (nSpecies - 1);
				for (int s = 0; s < nSpecies; s++) {
					if (s == self)
						continue;
					double occ = getOccupiedDensity(s, state);
					if (occ <= 0.0)
						continue;
					double rate = compRates[s];
					if (rate > 0.0)
						crossDeath += rate * occ;
					else if (rate < 0.0)
						crossBirth -= rate * occ;
				}
				birthAdj += crossBirth * oppScale;
				deathAdj += crossDeath * oppScale;
			}
			for (int n = skip, t = 0; t < nTraits; n++, t++) {
				if (t == vacant)
					continue;
				eBirth[n] = (discrete ? dmod.getBirthRate(t) : mod.getBirthRate()) + birthAdj;
				eDeath[n] = (discrete ? dmod.getDeathRate(t) : mod.getDeathRate()) + deathAdj;
			}
			index++;
		}
	}

	/**
	 * Computes the equilibrium frequency of vacant sites, \(z^*\), for a
	 * monomorphic resident population of trait {@code idx} of {@code module} in
	 * the mean-field limit, i.e. the non-trivial fixed point \(x^*=1-z^*>0\) of
	 * \[\dot x = x\big((1-x)(b+f+\beta) - d - x\gamma\big),\]
	 * where \(b\), \(f\) (only for modules implementing {@link Payoffs}; \(0\)
	 * otherwise) and \(d\) are the resident's birth rate, fitness and death
	 * rate, and \(\beta=\max(0,-c)\), \(\gamma=\max(0,c)\) are the birth/death
	 * adjustments for interactions with kin: a positive \(c\) is
	 * competition/predation and raises the death rate with density, a negative
	 * \(c\) is synergy/mutualism and boosts the birth rate at a constant rate.
	 * Solving for \(z^*\) gives
	 * \[z^*=\frac{d+\gamma}{b+f+\beta+\gamma}.\]
	 * Useful e.g. to mark monomorphic equilibria on time series or phase
	 * planes, or to seed individual based simulations at their estimated
	 * carrying capacity, see {@link IBSDPopulation#getVacantEstimate(int)}.
	 *
	 * @param module the module of the resident type
	 * @param idx    the index of the resident trait
	 * @return the equilibrium frequency of vacant sites, or {@link Double#NaN}
	 *         if there is no net growth
	 */
	public static double getVacantAtEQ(Discrete module, int idx) {
		Map2Fitness map2fit = module.getMap2Fitness();
		double fitness = (map2fit == null) ? 0.0 : map2fit.map(module.getMonoPayoff(idx));
		return getVacantAtEQ(module.getBirthRate(idx), module.getDeathRate(idx), fitness,
				module.getCompetitionRate());
	}

	/**
	 * Computes the equilibrium frequency of vacant sites, \(z^*\), for a
	 * monomorphic resident population with birth rate {@code birth}, death rate
	 * {@code death}, fitness {@code fitness} and competition rate with kin
	 * {@code competition} in the mean-field limit, see
	 * {@link #getVacantAtEQ(Discrete, int)} for details.
	 *
	 * @param birth       the birth rate of the resident
	 * @param death       the death rate of the resident
	 * @param fitness     the fitness of the resident
	 * @param competition the rate of competition (positive) or synergy (negative)
	 *                    with kin
	 * @return the equilibrium frequency of vacant sites, or {@link Double#NaN}
	 *         if there is no net growth
	 */
	public static double getVacantAtEQ(double birth, double death, double fitness, double competition) {
		double gamma = Math.max(0.0, competition);
		double effBirth = birth + fitness + Math.max(0.0, -competition);
		double denom = effBirth + gamma;
		if (denom <= 0.0)
			return Double.NaN;
		return Math.min(Math.max((death + gamma) / denom, 0.0), 1.0);
	}

	/**
	 * Implementation of the player update {@link PlayerUpdate.Type#THERMAL}. This
	 * calculates the rates of change for each type in species <code>mod</code> for
	 * the popular choice for 'pairwise comparisons' where the focal player \(i\)
	 * and one of its neighbours \(j\) are randomly chosen. The focal player \(i\)
	 * adopts the trait of player \(j\) with a probability
	 * \[p_{i\to j}=\frac1{1+\exp[w(f_i-f_j)]},\]
	 * where \(w\geq 0\) denotes the selection strength and \(f_i, f_j\) the
	 * payoffs of individuals \(i\) and \(j\), respectively. The resulting dynamics
	 * for the frequencies of the different traits is then given by
	 * \[
	 * \begin{align}
	 * \dot x_i =&amp; \sum_{j=1}^n x_i x_j \left(\frac1{1+\exp[w(f_i-f_j)]} -
	 * \frac1{1+\exp[w(f_j-f_i)]}\right) \\
	 * =&amp; x_i \sum_{j=1}^n \tanh[w(f_i-f_j)/2].
	 * \end{align}
	 * \]
	 *
	 * @param mod     the module representing the current species
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param nGroup  the interaction group size
	 * @param index   the index of the module <code>mod</code> in multi-species
	 *                modules
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 * @return the total change (should be zero in theory)
	 * 
	 * @see <a href="http://dx.doi.org/10.1007/s13235-010-0001-4">Sigmund, K.,
	 *      Hauert, C., Traulsen, A. &amp; De Silva, H. (2011) Social control and
	 *      the social contract: the emergence of sanctioning systems for collective
	 *      action, Dyn. Games &amp; Appl. 1, 149-171</a>
	 */
	protected double updateThermal(Module<?> mod, double[] state, double[] fitness, int nGroup, int index,
			double[] change) {
		// no scaling seems required for comparisons with simulations
		double noise = mod.getPlayerUpdate().getNoise();
		if (noise <= 0.0)
			return updateBest(mod, state, fitness, nGroup, index, change);
		// some noise; factor 2 enters - see e.g. Sigmund et al. Dyn Games & Appl. 2011
		double inoise = 0.5 / noise;
		double err = 0.0;
		int skip = idxSpecies[index];
		int end = skip + mod.getNTraits();
		for (int n = skip; n < end; n++) {
			double dyn = 0.0;
			double ftn = fitness[n];
			for (int i = skip; i < end; i++) {
				if (i == n)
					continue;
				dyn += state[i] * Functions.tanh((ftn - fitness[i]) * inoise);
			}
			dyn *= state[n];
			change[n] = dyn;
			err += dyn;
		}
		return err;
	}

	/**
	 * Implementation of player update {@link PlayerUpdate.Type#BEST}. This
	 * calculates the rate of change individuals adopt the trait of better
	 * performing individuals with certainty (and never those of worse performing
	 * individuals). This calculates the rates of change for each type in species
	 * <code>mod</code> for the popular choice for 'pairwise comparisons' where the
	 * focal player \(i\) and one of its neighbours \(j\) are randomly chosen. The
	 * focal player \(i\) adopts the trait of player \(j\) if \(f_j&gt;f_i\) but
	 * never adopts those of a player \(j\) with \(f_j&lt;f_i\), where \(f_i,f_j\)
	 * denote the fitness of players \(i\) and \(j\), respectively. In case of a tie
	 * \(f_j=f_i\) the individual sticks to its trait. More specifically, the
	 * probability to adopt the trait of \(j\) is given by
	 * \[p_{i\to j}=\theta(f_j-f_i),\]
	 * where \(\theta(x)\) denotes the Heaviside step function with
	 * \(\theta(x)=0\) for \(x&lt;0\), \(\theta(x)=1\) for \(x&gt;0\). In principle
	 * \(\theta(0)=1/2\) but assuming that players need at least a marginal
	 * incentive to switch traits we set \(\theta(0)=0\). In most cases this
	 * choice is inconsequential. The resulting dynamics for the frequencies of the
	 * different traits is then given by
	 * \[
	 * \begin{align}
	 * \dot x_i =&amp; \sum_{j=1}^n x_i x_j \theta[f_j-f_i)].
	 * \end{align}
	 * \]
	 * <p>
	 * <strong>Note:</strong>In the limit of vanishing noise the updates
	 * {@link #updateThermal(Module, double[], double[], int, int, double[])} and
	 * {@link #updateImitate(Module, double[], double[], int, int, double[])}
	 * recover the {@link PlayerUpdate.Type#BEST} updating type as well.
	 * 
	 * @param mod     the module representing the current species
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param nGroup  the interaction group size
	 * @param index   the index of the module <code>mod</code> in multi-species
	 *                modules
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 * @return the total change (should be zero in theory)
	 */
	protected double updateBest(Module<?> mod, double[] state, double[] fitness, int nGroup, int index,
			double[] change) {
		int skip = idxSpecies[index];
		int end = skip + mod.getNTraits();
		double tol = tieTolerance[index];
		double err = 0.0;
		for (int n = skip; n < end; n++) {
			double dyn = 0.0;
			double ftn = fitness[n] - tol;
			for (int i = skip; i < end; i++) {
				if (i == n)
					continue;
				dyn += (ftn > fitness[i] ? state[i] : -state[i]);
			}
			dyn *= state[n];
			change[n] = dyn;
			err += dyn;
		}
		return err;
	}

	/**
	 * Implementation of the player update {@link PlayerUpdate.Type#IMITATE}. This
	 * calculates the rates of change for each type in species <code>mod</code> for
	 * the popular choice for 'pairwise comparisons' where the focal player \(i\)
	 * and one of its neighbours \(j\) are randomly chosen. The focal player \(i\)
	 * adopts the trait of \(j\) with a probability proportional to the payoff
	 * difference \(f_j - f_i\):
	 * \[p_{i\to j}=1/2 \left(1 + (f_j-f_i)/(f_j+f_i)\right),\]
	 * where \(f_i,f_j\) denote the fitness of players \(i\) and \(j\),
	 * respectively. The resulting dynamics for the frequencies of the different
	 * traits is then given by the standard replicator equation \[
	 * \begin{align}
	 * \dot x_i =&amp; x_i (f_i-\bar f)
	 * \end{align}
	 * \]
	 * where \(\bar f\) denotes the the average population payoff.
	 * <p>
	 * <strong>Note:</strong> in multi-species models all rates of change are scaled
	 * by the maximum fitness difference for <em>all</em> species to preserve their
	 * relative time scales.
	 * 
	 * @param mod     the module representing the current species
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param nGroup  the interaction group size
	 * @param index   the index of the module <code>mod</code> in multi-species
	 *                modules
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 * @return the total change (should be zero in theory)
	 */
	protected double updateImitate(Module<?> mod, double[] state, double[] fitness, int nGroup, int index,
			double[] change) {
		return updateReplicate(mod, state, fitness, nGroup, index, change, mod.getPlayerUpdate().getNoise());
	}

	/**
	 * Implementation of the player update {@link PlayerUpdate.Type#IMITATE_BETTER}.
	 * This calculates the rates of change for each type in species <code>mod</code>
	 * for the popular choice for 'pairwise comparisons' where the focal player
	 * \(i\) and one of its neighbours \(j\) are randomly chosen. The focal player
	 * \(i\) adopts the trait of a <em>better performing</em> player \(j\) with a
	 * probability proportional to the payoff difference \(f_j - f_i\):
	 * \[
	 * \begin{align}
	 * \dot x_i =&amp; \sum_{j=1}^n x_i x_j (f_i-f_j)_+ =
	 * \sum_{j=1}^n x_i x_j (f_i-f_j) - \sum_{j=1}^n x_i x_j (f_i-f_j)_- \\
	 * =&amp; \sum_{j=1}^n x_i x_j (f_i-f_j)/2 = x_i (f_i-\bar f)/2.
	 * \end{align}
	 * \]
	 * Incidentally and somewhat surprisingly this update also reduces to the
	 * standard replicator dynamics albeit with a constant rescaling of time such
	 * that the rate of change are half of the standard replicator equation obtained
	 * from {@code PlayerUpdate.Type#IMITATE}.
	 * <p>
	 * <strong>Note:</strong> in multi-species models all rates of change are scaled
	 * by the maximum fitness difference for <em>all</em> species to preserve their
	 * relative time scales.
	 * 
	 * @param mod     the module representing the current species
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param nGroup  the interaction group size
	 * @param index   the index of the module <code>mod</code> in multi-species
	 *                modules
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 * @return the total change (should be zero in theory)
	 */
	protected double updateImitateBetter(Module<?> mod, double[] state, double[] fitness, int nGroup, int index,
			double[] change) {
		return updateReplicate(mod, state, fitness, nGroup, index, change, 0.5 * mod.getPlayerUpdate().getNoise());
	}

	/**
	 * Helper method to calculate the rate of change for the standard replicator
	 * dynamics with different amounts of noise arising from the microscopic update
	 * rule. In the microscopic implementation of the replicator dynamics the noise
	 * arises from focal individuals \(i\) that adopt the trait of a neighbour
	 * \(j\) with a probability proportional to the payoff difference \(f_j-f_i\),
	 * where \(f_i, f_j\) refer to the respective payoffs of \(i\) and \(j\).
	 * However, the noise is cut in half if the focal imitates only better
	 * performing neighbours, i.e. proportional to \((f_j-f_i)_+\).
	 * 
	 * @param mod     the module representing the current species
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param nGroup  the interaction group size
	 * @param index   the index of the module <code>mod</code> in multi-species
	 *                modules
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 * @param noise   the noise arising from probabilistical updates
	 * @return the total change (should be zero in theory)
	 */
	private double updateReplicate(Module<?> mod, double[] state, double[] fitness, int nGroup, int index,
			double[] change, double noise) {
		// if noise becomes very small, this should recover PLAYER_UPDATE_BEST
		if (noise <= 0.0)
			return updateBest(mod, state, fitness, nGroup, index, change);
		double inoise = ArrayMath.min(invFitRange) / noise;
		int skip = idxSpecies[index];
		int end = skip + mod.getNTraits();
		double err = 0.0;
		for (int n = skip; n < end; n++) {
			double dyn = 0.0;
			double ftn = fitness[n];
			for (int i = skip; i < end; i++) {
				if (i == n)
					continue;
				// note: cannot use mean payoff as the transition probabilities must lie in
				// [0,1] - otherwise the timescale gets messed up.
				dyn += state[i] * Math.min(1.0, Math.max(-1.0, (ftn - fitness[i]) * inoise));
			}
			dyn *= state[n];
			change[n] = dyn;
			err += dyn;
		}
		return err;
	}

	/**
	 * Implementation of the player update {@link PlayerUpdate.Type#PROPORTIONAL}.
	 * This calculates the rates of change for each type in species <code>mod</code>
	 * for a 'pairwise comparison' where the focal player
	 * \(i\) and one of its neighbours \(j\) are randomly chosen. The focal player
	 * \(i\) adopts the trait of a player \(j\) with probability:
	 * \[p_{i\to j}=f_j/(f_i+f_j),\]
	 * where \(f_i, f_j\) refer to the respective payoffs of \(i\) and \(j\). In the
	 * continuum limit this yields
	 * \[
	 * \begin{align}
	 * \dot x_i =&amp; x_i \sum_{j=1}^n x_j \frac{f_i-f_j}{f_i+f_j}.
	 * \end{align}
	 * \]
	 * 
	 * @param mod     the module representing the current species
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param nGroup  the interaction group size
	 * @param index   the index of the module <code>mod</code> in multi-species
	 *                modules
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 * @return the total change (should be zero in theory)
	 */
	protected double updateProportional(Module<?> mod, double[] state, double[] fitness, int nGroup, int index,
			double[] change) {
		int skip = idxSpecies[index];
		int end = skip + mod.getNTraits();
		double err = 0.0;
		for (int n = skip; n < end; n++) {
			double dyn = 0.0;
			double ftn = fitness[n];
			for (int i = skip; i < end; i++) {
				if (i == n)
					continue;
				double fiti = fitness[i];
				dyn += state[i] * (ftn - fiti) / (ftn + fiti);
			}
			dyn *= state[n];
			change[n] = dyn;
			err += dyn;
		}
		return err;
	}

	/**
	 * Implementation of the player update {@link PlayerUpdate.Type#BEST_RESPONSE}.
	 * This calculates the rates of change for each type in species <code>mod</code>
	 * for the best-response dynamic where the focal player \(i\) switches to the
	 * trait \(j\) that has the highest payoff given the current state of the
	 * population. Note, in contrast to other player updates, such as
	 * {@link PlayerUpdate.Type#THERMAL} or {@link PlayerUpdate.Type#IMITATE} the
	 * best-response is an innovative update rule, which means that traits
	 * that are currently not present in the population can get introduced.
	 * Consequently, homogeneous states may not be absorbing.
	 * <p>
	 * <strong>Note:</strong> inactive traits are excluded and do not qualify as
	 * a best response.
	 * <p>
	 * <strong>Note:</strong> the dynamics of species <code>mod</code> is frozen
	 * only once <em>all</em> species using best-response dynamics have settled,
	 * see {@link #isBestResponseSettled(double[])}, rather than as soon as
	 * <code>mod</code> itself is (nearly) indifferent.
	 * <p>
	 * <strong>IMPORTANT:</strong> needs to be thread safe (must supply memory for
	 * calculations and results)
	 * 
	 * @param mod     the module representing the current species
	 * @param state   array of frequencies/densities denoting the state population
	 * @param fitness array of fitness values of types in population
	 * @param nGroup  the interaction group size
	 * @param index   the index of the module <code>mod</code> in multi-species
	 *                modules
	 * @param change  array to return the rate of change of each type in the
	 *                population
	 * @return the total change (should be zero in theory)
	 */
	protected double updateBestResponse(Module<?> mod, double[] state, double[] fitness, int nGroup, int index,
			double[] change) {
		int nTraits = mod.getNTraits();
		int skip = idxSpecies[index];
		int end = skip + nTraits;
		boolean[] active = mod.getActiveTraits();

		// reset change, freeze dynamics once all best-response species settled
		for (int i = skip; i < end; i++)
			change[i] = 0.0;
		if (isBestResponseSettled(fitness))
			return 0.0;

		// mark all best responses
		double max = -Double.MAX_VALUE;
		for (int i = skip; i < end; i++) {
			if (active == null || active[i - skip])
				max = Math.max(max, fitness[i]);
		}
		processBR(max, active, fitness, skip, end, tieTolerance[index], change);

		// apply dynamics: move towards best response profile
		double err = 0.0;
		for (int n = skip; n < end; n++) {
			double dyn = change[n] - state[n];
			change[n] = dyn;
			err += dyn;
		}
		return err;
	}

	/**
	 * Checks whether the best-response dynamics has settled in <em>every</em>
	 * species that uses {@link PlayerUpdate.Type#BEST_RESPONSE}. A species has
	 * settled if the spread of fitness values among its active traits,
	 * <code>maxFitness - minFitness</code>, is below its convergence tolerance
	 * {@link #convToleranceBR} and the change this spread could cause over the
	 * next attempted time step, <code>spread * dtTry</code>, is below
	 * {@link #accuracy}.
	 *
	 * <h4>Implementation Notes:</h4>
	 * <ol>
	 * <li>Freezing must be decided jointly for all species. Freezing a species
	 * once it alone is indifferent stalls it just outside the indifference band
	 * of the others, which keep moving. With an interior equilibrium, e.g. in
	 * {@link org.evoludo.simulator.modules.Mutualism Mutualism}, this yields a
	 * persistent limit cycle around the equilibrium: the dynamics never converges
	 * and adaptive integrators crawl along with tiny time steps.
	 * <li>Species using other player updates (or ecological dynamics) are
	 * ignored.
	 * <li>The payoff threshold is delicate, e.g. convergence fails for
	 * {@link org.evoludo.simulator.modules.CDL CDL} with <code>1e-4</code>. The
	 * second condition already triggers when approaching points where the best
	 * response switches.
	 * <li>Must be thread safe (reads only).
	 * </ol>
	 *
	 * @param fitness array of fitness values of types in all species
	 * @return <code>true</code> if the dynamics of all best-response species has
	 *         settled
	 */
	private boolean isBestResponseSettled(double[] fitness) {
		int index = 0;
		for (Module<?> mod : species) {
			// species with vacant sites follow ecological dynamics, see applyUpdates;
			// in multi-species modules player updates are set per species (e.g.
			// --playerupdate best-response:imitate) and species using other updates
			// must not prevent the best-response species from settling
			if (mod.getVacantIdx() < 0
					&& mod.getPlayerUpdate().getType() == PlayerUpdate.Type.BEST_RESPONSE) {
				int skip = idxSpecies[index];
				int end = skip + mod.getNTraits();
				boolean[] active = mod.getActiveTraits();
				double min = Double.MAX_VALUE;
				double max = -Double.MAX_VALUE;
				for (int i = skip; i < end; i++) {
					if (active == null || active[i - skip]) {
						double fiti = fitness[i];
						if (fiti < min)
							min = fiti;
						if (fiti > max)
							max = fiti;
					}
				}
				double diff = max - min;
				// negated test: a NaN spread must not count as settled
				if (!(diff < convToleranceBR[index] && diff * dtTry < accuracy))
					return false;
			}
			index++;
		}
		return true;
	}

	/**
	 * Process best responses for active traits with given fitness values (within
	 * tolerance).
	 * 
	 * @param max     the maximum fitness
	 * @param active  the active traits
	 * @param fitness the fitness values
	 * @param start   the start index
	 * @param end     the end index
	 * @param tol     the absolute tolerance for treating a fitness value as tied
	 *                with {@code max} (see {@link #tieTolerance})
	 * @param change  the change array
	 */
	private void processBR(double max, boolean[] active, double[] fitness, int start, int end, double tol,
			double[] change) {
		int nMax = 0;
		for (int i = start; i < end; i++) {
			if ((active == null || active[i - start]) && Math.abs(fitness[i] - max) < tol) {
				change[i] = 1.0;
				nMax++;
			}
		}
		// normalize in case of multiple best responses
		if (nMax > 1) {
			// sonarcube doesn't know 1>0...
			double norm = 1.0 / nMax; // NOSONAR
			for (int i = start; i < end; i++)
				change[i] *= norm;
		}
	}

	@Override
	public void update() {
		getDerivatives(time, yt, ft, dyt);
	}

	@Override
	public String getStatus() {
		return getStatus(yt);
	}

	/**
	 * Returns a string representation of the current state of the model.
	 * The string contains the trait names and their respective frequencies or
	 * densities, depending on the type of model. Vacant sites are omitted in
	 * density models. In multi-species models, species with a single trait (plus
	 * vacant sites) report only its frequency or density because the species
	 * name identifies the trait and the vacant sites are implied. This is a
	 * convenience method for use by subclasses.
	 * 
	 * @param state the current state of the model
	 * @return a string representation of the current state
	 */
	String getStatus(double[] state) {
		StringBuilder sb = new StringBuilder();
		int from = 0;
		for (Module<?> pop : species) {
			int nTraits = pop.getNTraits();
			int vacant = pop.getVacantIdx();
			boolean single = isMultispecies && vacant >= 0 && nTraits == 2;
			if (isMultispecies)
				sb.append(sb.length() > 0 ? "<br/><i>" : "<i>").append(pop.getName()).append(":</i> ");
			String sep = "";
			for (int i = 0; i < nTraits; i++) {
				if (i == vacant && (isDensity || single))
					continue;
				double s = state[from + i];
				sb.append(sep).append(single ? "" : names[from + i] + ": ")
						.append(isDensity ? Formatter.format(s, 1) : Formatter.formatPercentFix(s, 1));
				sep = ", ";
			}
			from += nTraits;
		}
		return sb.toString();
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * ODE and SDE models return <code>true</code> by default.
	 */
	@Override
	public boolean permitsTimeReversal() {
		return true;
	}

	@Override
	public boolean isTimeReversed() {
		return !forward;
	}

	@Override
	public void setTimeReversed(boolean reversed) {
		if (!permitsTimeReversal() || forward != reversed)
			return; // nothing to do
		forward = !reversed;
		converged = false;
		update();
	}

	/**
	 * Sets whether adjusted dynamics is requested. It may not be possible to honour
	 * the request, e.g. if payoffs can be negative.
	 * 
	 * @param adjusted if <code>true</code> requests adjusted dynamics
	 */
	public void setAdjustedDynamics(boolean adjusted) {
		isAdjustedDynamics = adjusted;
	}

	/**
	 * Sets the desired accuracy for determining convergence. If
	 * <code>|dy/dt|&lt;acc</code> holds, the numerical integration is reported as
	 * having converged and stops. PDE's use the change over the last time step
	 * instead, see {@link PDE#next(double)}.
	 *
	 * @param acc the numerical accuracy
	 */
	public void setAccuracy(double acc) {
		if (acc <= 0.0)
			return;
		accuracy = acc;
	}

	/**
	 * Gets the numerical accuracy for determining convergence.
	 *
	 * @return the numerical accuracy
	 */
	public double getAccuracy() {
		return accuracy;
	}

	/**
	 * Helper method to set the intital state of the model. The method initializes
	 * the state vector {@link #yt} and the initial state vector {@link #y0}. If
	 * {@code doRandom}
	 * is <code>true</code> random initial frequencies are set for species with
	 * {@code InitType.RANDOM}.
	 * 
	 * @param doRandom if <code>true</code> use random initial frequencies as
	 *                 requested
	 * 
	 */
	private void init(boolean doRandom) {
		initializer.init(doRandom);
		normalizeState(yt);
	}

	/**
	 * Parse initializer string {@code arg}. Determine type of initialization and
	 * process its arguments as appropriate.
	 * <p>
	 * <strong>Note:</strong> Not possible to perform parsing in {@code CLODelegate}
	 * of {@link #cloInit} because PDE model provide their own
	 * {@link PDEInitialize.Type}s.
	 * 
	 * @param arg the arguments to parse
	 * @return {@code true} if parsing successful
	 * 
	 * @see InitType
	 */
	public boolean parse(String arg) {
		return initializer.parse(arg);
	}

	/**
	 * Command line option to set the time increment <code>dt</code> in DE models.
	 * If the requested <code>dt</code> turns out to be too big, e.g. due to
	 * diffusion in {@link org.evoludo.simulator.models.PDE}, it is
	 * reduced appropriately. For {@link org.evoludo.simulator.models.RungeKutta}
	 * this represents the initial step.
	 * 
	 * @see #dt
	 * @see #setDt(double)
	 */
	public final CLOption cloDEdt = new CLOption("dt", "0.1", CLOCategory.Model,
			"--dt <t>        time increment for ODE/PDE/SDE integration", new CLODelegate() {
				@Override
				public boolean parse(String arg) {
					setDt(CLOParser.parseDouble(arg));
					return true;
				}
			});

	/**
	 * Command line option to set the initial configuration in ODE/SDE models.
	 * <p>
	 * <strong>Note:</strong> PDE models use their own set of initial
	 * configurations.
	 * 
	 * @see InitType
	 * @see PDEInitialize.Type
	 */
	public final CLOption cloInit = new CLOption("init", InitType.UNIFORM.getKey(), CLOCategory.Model,
			null, new CLODelegate() {
				@Override
				public boolean parse(String arg) {
					// parsing must be 'outsourced' to ODE class to enable
					// PDE models to override it and do their own initialization.
					return ODE.this.parse(arg);
				}

				@Override
				public String getDescription() {
					String descr = "--init <t>      type of initial configuration:\n" + cloInit.getDescriptionKey()
							+ "\n                with r, m indices of resident, mutant traits";
					boolean noVacant = false;
					for (Module<?> mod : species)
						noVacant |= mod.getVacantIdx() < 0;
					if (noVacant)
						return descr.replace("[,v]", "");
					return descr + "\n                and v frequency of vacant sites";
				}
			});

	/**
	 * Command line option to activate adjusted replicator dynamics (if possible) in
	 * ODE models.
	 * 
	 * @see #isAdjustedDynamics
	 * @see #setAdjustedDynamics(boolean)
	 */
	public final CLOption cloAdjustedDynamics = new CLOption("adjusted", CLOCategory.Model,
			"--adjusted      adjusted replicator dynamics",
			new CLODelegate() {
				@Override
				public boolean parse(boolean isSet) {
					setAdjustedDynamics(isSet);
					return true;
				}
			});

	/**
	 * Command line option to set the desired accuracy of ODE calculations as
	 * criteria for convergence and whether population is monomorphic.
	 * 
	 * @see #accuracy
	 * @see #setAccuracy(double)
	 * @see #hasConverged()
	 * @see #isMonomorphic()
	 */
	public final CLOption cloDEAccuracy = new CLOption("accuracy", "0.0001", CLOCategory.Model,
			"--accuracy <a>  accuracy for convergence, |dy/dt|<a", new CLODelegate() {
				@Override
				public boolean parse(String arg) {
					setAccuracy(CLOParser.parseDouble(arg));
					return true;
				}
			});

	/**
	 * Command line option to set the number of generations between reports for
	 * {@link EvoLudo#modelNext()}.
	 */
	public final CLOption cloTimeReversed = new CLOption("timereversed", CLOCategory.Model,
			"--timereversed  reverse time", new CLODelegate() {
				@Override
				public boolean parse(boolean isSet) {
					setTimeReversed(isSet);
					return true;
				}
			});

	@Override
	public void collectCLO(CLOParser parser) {
		super.collectCLO(parser);
		Module<?> mod = species.get(0);
		if (mod instanceof Payoffs)
			// adjusted dynamics only make sense if individuals have fitness
			parser.addCLO(cloAdjustedDynamics);
		parser.addCLO(cloDEAccuracy);
		parser.addCLO(cloDEdt);
		parser.addCLO(cloInit);
		cloInit.clearKeys();
		cloInit.addKeys(InitType.values());
		// the isDensity field may be stale until check() - ask the species directly;
		// density based dynamics trump frequency based dynamics
		boolean density = false;
		for (Module<?> pop : species)
			density |= pop.isDensity();
		if (mod instanceof DualDynamics) {
			// deliberately not pruned, unlike the fixed-regime branch below:
			// (1) --init <key> alone (no --dynamics) must still be able to pick the
			// regime, which needs all the other keys to still be registered, and
			// (2) ODEInitialize.parse() needs a mismatched key to still match so it
			// can reject it by content ("conflicts with --dynamics ..."). just point the
			// default at the active one
			cloInit.setDefault(density ? InitType.UNITY.getKey() : InitType.UNIFORM.getKey());
		} else {
			// fixed regime: prune the keys of the other one from --init
			if (density) {
				// remove frequency specific initialization options; 'uniform' is no longer
				// a valid default, fall back to unit densities instead
				cloInit.removeKey(InitType.RANDOM);
				cloInit.removeKey(InitType.FREQUENCY);
				cloInit.removeKey(InitType.UNIFORM);
				cloInit.setDefault(InitType.UNITY.getKey());
			} else {
				// remove density specific initialization options
				cloInit.removeKey(InitType.DENSITY);
				cloInit.removeKey(InitType.UNITY);
				cloInit.setDefault(InitType.UNIFORM.getKey());
			}
			cloInit.removeKey(InitType.MUTANT);
		}
		if (permitsTimeReversal())
			parser.addCLO(cloTimeReversed);
	}

	@Override
	public void encodeState(StringBuilder plist) {
		super.encodeState(plist);
		plist.append(Plist.encodeKey("Dt", dt));
		// adaptive step sizes are required to resume exactly; omit if unchanged
		if (dtTry != dt)
			plist.append(Plist.encodeKey("DtTry", dtTry));
		plist.append(Plist.encodeKey("Forward", forward));
		plist.append(Plist.encodeKey("AdjustedDynamics", isAdjustedDynamics));
		plist.append(Plist.encodeKey("Accuracy", accuracy));
		encodeTraits(plist);
		encodeFitness(plist);
	}

	@Override
	public boolean restoreState(Plist plist) {
		super.restoreState(plist);
		boolean success = true;
		dt = (Double) plist.get("Dt");
		// missing if step size never changed or for states of older versions
		Double stepTry = (Double) plist.get("DtTry");
		dtTry = (stepTry == null ? dt : stepTry);
		forward = (Boolean) plist.get("Forward");
		isAdjustedDynamics = (Boolean) plist.get("AdjustedDynamics");
		accuracy = (Double) plist.get("Accuracy");
		connect = false;
		if (!restoreTraits(plist)) {
			engine.logWarning("restore traits in " + type + "-model failed.");
			success = false;
		}
		if (!restoreFitness(plist)) {
			engine.logWarning("restore fitness in " + type + "-model failed.");
			success = false;
		}
		// the convergence flag is not stored; recompute it so that a restored state
		// that had already converged halts right away instead of performing an extra
		// step. PDE's check for convergence themselves.
		converged = false;
		if (!isPDE())
			checkConvergence(Double.MAX_VALUE);
		return success;
	}

	/**
	 * Encodes state of the model in the form of a <code>plist</code> string.
	 * 
	 * @param plist the string builder for the encoded state
	 */
	void encodeTraits(StringBuilder plist) {
		plist.append(Plist.encodeKey("State", yt));
		plist.append(Plist.encodeKey("StateChange", dyt));
	}

	/**
	 * Restores the state encoded in <code>plist</code>.
	 * 
	 * @param plist the encoded state
	 * @return <code>true</code> if successful
	 */
	boolean restoreTraits(Plist plist) {
		@SuppressWarnings("unchecked")
		List<Double> state = (List<Double>) plist.get("State");
		@SuppressWarnings("unchecked")
		List<Double> change = (List<Double>) plist.get("StateChange");
		if (state == null || state.size() != nDim || change == null || change.size() != nDim)
			return false;
		for (int n = 0; n < nDim; n++) {
			yt[n] = state.get(n);
			dyt[n] = change.get(n);
		}
		return true;
	}

	/**
	 * Encodes the fitness of the model in the form of a <code>plist</code> string.
	 * 
	 * @param plist the string builder for the encoded state
	 */
	void encodeFitness(StringBuilder plist) {
		// the fitness array is null if modules do not implement the Payoffs interface
		if (ft != null)
			plist.append(Plist.encodeKey("Fitness", ft));
	}

	/**
	 * Restores the fitness encoded in <code>plist</code>. Nothing is encoded for
	 * modules that do not implement the {@link Payoffs} interface and hence there
	 * is no fitness to restore.
	 * 
	 * @param plist the encoded state
	 * @return <code>true</code> if successful
	 */
	boolean restoreFitness(Plist plist) {
		// must be consistent with encodeFitness(StringBuilder)
		if (ft == null) {
			update();
			return true;
		}
		@SuppressWarnings("unchecked")
		List<Double> fit = (List<Double>) plist.get("Fitness");
		if (fit == null || fit.size() != nDim)
			return false;
		for (int n = 0; n < nDim; n++)
			ft[n] = fit.get(n);
		update();
		return true;
	}
}
