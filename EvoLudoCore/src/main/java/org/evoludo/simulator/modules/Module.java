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

package org.evoludo.simulator.modules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import org.evoludo.math.ArrayMath;
import org.evoludo.math.RNGDistribution;
import org.evoludo.simulator.ColorMap;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.geometries.AbstractGeometry;
import org.evoludo.simulator.geometries.GeometryType;
import org.evoludo.simulator.models.ChangeListener;
import org.evoludo.simulator.models.IBS;
import org.evoludo.simulator.models.IBSPopulation;
import org.evoludo.simulator.models.LifecycleListener;
import org.evoludo.simulator.models.Model;
import org.evoludo.simulator.models.Model.DensityDynamics;
import org.evoludo.simulator.models.Model.DualDynamics;
import org.evoludo.simulator.models.Model.FrequencyDynamics;
import org.evoludo.simulator.models.Model.DualDynamics.Dynamics;
import org.evoludo.simulator.models.Model.HasDE;
import org.evoludo.simulator.models.Model.HasIBS;
import org.evoludo.simulator.models.ModelType;
import org.evoludo.simulator.models.PDE;
import org.evoludo.simulator.models.RunListener;
import org.evoludo.simulator.models.SDE;
import org.evoludo.simulator.views.HasPhase2D;
import org.evoludo.simulator.views.HasPhase2D.Data2Phase;
import org.evoludo.util.CLOCategory;
import org.evoludo.util.CLODelegate;
import org.evoludo.util.CLOParser;
import org.evoludo.util.CLOProvider;
import org.evoludo.util.CLOption;
import org.evoludo.util.Color;

/**
 * Parent class of all EvoLudo modules.
 * 
 * @param <T> the type of the module (self-referential generic)
 * 
 * @author Christoph Hauert
 */
public abstract class Module<T extends Module<T>>
		implements Features, LifecycleListener, RunListener, CLOProvider, Runnable {

	/**
	 * The name of the species. Mainly used in multi-species modules.
	 */
	protected String name;

	/**
	 * Gets the name of this species
	 * 
	 * @return the name of the species
	 */
	public String getName() {
		return name == null ? "" : name;
	}

	/**
	 * Sets the name of this species. If {@code name == null} the name is
	 * cleared.
	 * 
	 * @param name the new name of the species
	 */
	public final void setName(String name) {
		this.name = name;
	}

	/**
	 * The pacemaker of all models. Interface with the outside world.
	 */
	protected EvoLudo engine;

	/**
	 * Reference to current model.
	 */
	protected Model model;

	/**
	 * Gets the type of the current model or {@link ModelType#NONE} if no model
	 * is loaded.
	 *
	 * @return the model type or {@link ModelType#NONE}
	 */
	public ModelType getModelType() {
		return model == null ? ModelType.NONE : model.getType();
	}

	/**
	 * List with all species in module including this one.
	 * 
	 * <h4>Important:</h4>
	 * List should be shared with other populations (to simplify bookkeeping) but
	 * the species list <em>CANNOT</em> be static! Otherwise it is impossible to run
	 * multiple instances of modules/models concurrently!
	 */
	ArrayList<T> species;

	/**
	 * In multi-species modules each species is represented by a Module, see
	 * {@link #species}. The {@code ID} provides a unique identifier for each
	 * species.
	 */
	final int id;

	/**
	 * Gets unique identifier {@code ID} of species.
	 * 
	 * @return the unique identifier of the species.
	 */
	public int getId() {
		return id;
	}

	/**
	 * Instantiate a new Module with {@code engine} and {@code partner}.
	 * If {@code partner == null} this is a single species module and
	 * interactions within species ({@code opponent == this} holds).
	 * 
	 * @param engine  the pacemaker for running the model
	 * @param partner the module of the partner species or {@code null} for single
	 *                species modules
	 */
	@SuppressWarnings("unchecked")
	protected Module(EvoLudo engine, T partner) {
		this.engine = engine;
		cloDynamics.addKeys(Dynamics.values());
		// parse before any option whose meaning depends on the regime, e.g. --init
		cloDynamics.setPriority(-1);
		T mod = (T) this;
		if (partner == null) {
			id = 0;
			opponent = mod;
			return;
		}
		id = partner.species.size();
		species = partner.species;
		opponent = partner;
		partner.opponent = mod;
		add(mod);
	}

	/**
	 * Add {@code pop} to list of species. Duplicate entries are ignored.
	 * Allocate new list if necessary. Assign generic name to species if none
	 * provided.
	 *
	 * @param pop the module to add to species list.
	 * @return {@code true} if {@code dpop} successfully added;
	 *         {@code false} adding failed or already included in list.
	 */
	public boolean add(T pop) {
		// do not add duplicates
		if (species.contains(pop))
			return false;
		if (!species.add(pop))
			return false;
		switch (species.size()) {
			case 1:
				break;
			case 2:
				// start naming species (if needed)
				for (T mod : species) {
					if (mod.getName().isEmpty())
						mod.setName("Species-" + mod.id);
				}
				break;
			default:
				if (pop.getName().isEmpty())
					pop.setName("Species-" + pop.id);
		}
		return true;
	}

	/**
	 * Creates a model of type {@code type} for <code>module</code>.
	 * <p>
	 * <strong>Note:</strong> Override to provide custom model implementations.
	 * <p>
	 * <strong>Important:</strong> any custom model implementations that involve
	 * random numbers, must use the shared random number generator for
	 * reproducibility
	 * 
	 * @param type the type of {@link Model} to create
	 * @return the model for <code>module</code> or {@code null} if the module
	 *         does not support the requested model type
	 * 
	 * @see EvoLudo#getRNG()
	 */
	public Model createModel(ModelType type) {
		if (getModelType() == type)
			return model;
		if (!getModelTypes().contains(type))
			return null;
		return engine.createModel(type);
	}

	/**
	 * Set the current model. This is available before the model get loaded. Useful
	 * for custom implementations of models.
	 * 
	 * @param model the current model
	 */
	public void setModel(Model model) {
		for (T pop : species) {
			pop.model = model;
		}
	}

	/**
	 * Reference to Module of opponent. For Modules referring to intra-species
	 * interactions {@code opponent == this} must hold.
	 */
	T opponent;

	/**
	 * Gets the opponent of this module/population. By default, for intra-species
	 * interactions, simply returns this module/population, i.e
	 * {@code opponent == this}.
	 * 
	 * @return the opponent of this population
	 */
	public T getOpponent() {
		return opponent;
	}

	/**
	 * Sets the opponent of this module/population. By default, for intra-species
	 * interactions, {@code opponent == this} holds.
	 * 
	 * @param opponent the opponent of this population
	 */
	public void setOpponent(T opponent) {
		this.opponent = opponent;
	}

	/**
	 * Gets module of species at index {@code idx}.
	 * 
	 * @param idx the index of species to retrieve
	 * @return the module of species
	 */
	public T getSpecies(int idx) {
		if (idx < 0 || idx >= species.size())
			return null;
		return species.get(idx);
	}

	/**
	 * Gets list with all species.
	 * 
	 * @return the list with all species
	 */
	public List<T> getSpecies() {
		return species;
	}

	/**
	 * Gets the number of different species in this module.
	 * 
	 * @return the number of species in this module
	 */
	public int getNSpecies() {
		return species.size();
	}

	/**
	 * Returns identifier of the active module. For example, 2x2 games in
	 * {@link org.evoludo.simulator.modules.TBT} return "2x2". This corresponds to
	 * the argument for the {@code --module} option to load a particular module. The
	 * default is to use the class name.
	 * 
	 * @return the identifying key of this module
	 */
	public String getKey() {
		return getClass().getSimpleName();
	}

	/**
	 * Returns a string with information about the authors of the module.
	 * 
	 * @return the names of the authors
	 */
	public String getAuthors() {
		return null;
	}

	/**
	 * Load new module and perform basic initializations.
	 * 
	 * @see EvoLudo#loadModule(String)
	 * @see LifecycleListener#moduleLoaded()
	 */
	public void load() {
		if (this instanceof Payoffs) {
			map2fitness = new Map2Fitness(this, Map2Fitness.Map.NONE);
			playerUpdate = new PlayerUpdate(this);
		}
		// currently only the Test module uses neither Discrete nor Continuous classes.
		if (species == null)
			species = new ArrayList<>();
		// activate all traits by default; subclasses with only a subset
		// must override this after calling super.load(). skip if nTraits
		// isn't set yet - some subclasses only call setNTraits() later in
		// their own load(), which takes care of this itself
		if (nTraits > 0)
			setActiveTraits(null);
		engine.addCLOProvider(this);
		engine.addLifecycleListener(this);
		engine.addRunListener(this);
		if (this instanceof ChangeListener)
			engine.addChangeListener((ChangeListener) this);
	}

	/**
	 * Unload module and free all resources.
	 * 
	 * @see EvoLudo#unloadModule()
	 * @see LifecycleListener#moduleUnloaded()
	 */
	@SuppressWarnings("unchecked")
	public void unload() {
		traitName = null;
		traitColor = null;
		trajectoryColor = null;
		map2fitness = null;
		playerUpdate = null;
		// in multispecies modules reset opponent to this in order to allow
		// freeing the memory of the other species. loading the module again
		// will regenerate the other species.
		opponent = (T) this;
		engine.removeCLOProvider(this);
		engine.removeLifecycleListener(this);
		engine.removeRunListener(this);
		if (this instanceof ChangeListener)
			engine.removeChangeListener((ChangeListener) this);
		ibspop = null;
		structure = null;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Discard the geometry, which may carry settings of the unloaded model, e.g.
	 * {@code --rewire} in {@link IBS}. The geometry is created again when parsing
	 * the options for the new model.
	 */
	@Override
	public void modelUnloaded() {
		structure = null;
	}

	/**
	 * Check all parameters. After this call all parameters must be consistent. If
	 * parameter adjustments require a reset then this method must return
	 * {@code true}.
	 * <p>
	 * <strong>Note:</strong> All parameter changes that don't require a reset can
	 * be made on the fly, in particular also while a model is running.
	 * <p>
	 * <strong>Important:</strong> overriding subclasses must incorporate the
	 * result of {@code super.check()} into their own return value (typically
	 * {@code doReset |= super.check()}) so that a pending
	 * {@link #setNTraits(int, int)} change is not silently dropped.
	 *
	 * @return {@code true} to trigger reset
	 *
	 * @see EvoLudo#modelCheck()
	 * @see EvoLudo#paramsDidChange()
	 */
	public boolean check() {
		boolean doReset = nTraitsChanged;
		nTraitsChanged = false;
		return doReset;
	}

	/**
	 * Flags that {@link #setNTraits(int, int)} changed {@link #nTraits} or
	 * {@link #vacantIdx} since the last call to {@link #check()}. Changing either
	 * alters the dimension of essentially everything derived from them -
	 * population arrays, color/name caches, view history buffers, etc. - so it
	 * must always trigger a reset, regardless of whether the module's own
	 * {@link #check()} override happens to resize its parameter arrays (e.g. via
	 * a CLO re-parse triggered by {@link EvoLudo#requestParseCLO()}) before
	 * noticing the change itself.
	 *
	 * @see #check()
	 */
	private boolean nTraitsChanged = false;

	/**
	 * Initialize Module based on current parameters. This requires that parameters
	 * are consistent, i.e. {@code check()} has been called before.
	 * <p>
	 * <strong>Note:</strong> The difference between {@link #init()} and
	 * {@link #reset()} is that {@link #init()} leaves population structures
	 * untouched and only initializes the traits.
	 * 
	 * @see EvoLudo#modelInit()
	 * @see RunListener#modelDidInit()
	 */
	public void init() {
	}

	/**
	 * Reset Module based on current parameters. This requires that parameters are
	 * consistent, i.e. {@code check()} has been called before.
	 * <p>
	 * <strong>Note:</strong> The difference between {@link #init()} and
	 * {@link #reset()} is that {@link #init()} leaves population structures
	 * untouched and only initializes the traits.
	 * 
	 * @see EvoLudo#modelReset()
	 * @see RunListener#modelDidReset()
	 */
	public void reset() {
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Default run-loop for modules. Opportunity to override in subclasses for
	 * running customized simulations. Currently only called from
	 * {@link org.evoludo.simulator.EvoLudoJRE#simulation()} if custom
	 * simulation class is specified in {@code jar} file.
	 */
	@Override
	public void run() {
	}

	/**
	 * Return array of Model types that this Module supports.
	 * 
	 * @return the array of supported Model types
	 */
	public List<ModelType> getModelTypes() {
		ArrayList<ModelType> types = new ArrayList<>();
		if (this instanceof HasIBS)
			types.add(ModelType.IBS);
		if (this instanceof HasDE.ODE)
			types.add(ModelType.ODE);
		if (this instanceof HasDE.RK5)
			types.add(ModelType.RK5);
		if (this instanceof HasDE.EM)
			types.add(ModelType.EM);
		if (this instanceof HasDE.SDE)
			types.add(ModelType.SDE);
		if (this instanceof HasDE.PDE)
			types.add(ModelType.PDE);
		if (this instanceof HasDE.PDERD)
			types.add(ModelType.PDERD);
		if (this instanceof HasDE.PDEADV)
			types.add(ModelType.PDEADV);
		return types;
	}

	/**
	 * Preprocess the {@code --model} option based on the selected module.
	 * 
	 * @param cloarray      the raw argument array
	 * @param helpRequested whether help was already requested
	 * @param helpCLO       the option array to trigger help output
	 * @return updated argument array or {@code helpCLO} on failure
	 */
	public String[] preprocessModelOption(String[] cloarray, boolean helpRequested,
			String[] helpCLO) {
		cloModel.clearKeys();
		List<ModelType> types = getModelTypes();
		cloModel.addKeys(types);
		String modelName = cloModel.getName();
		Collection<CLOption.Key> keys = cloModel.getKeys();
		if (keys.isEmpty()) {
			if (!helpRequested)
				engine.logError("model not found!");
			return helpCLO;
		}
		ModelType defaulttype = (ModelType) cloModel.match(cloModel.getDefault());
		if (defaulttype == null && !types.isEmpty())
			defaulttype = types.get(0);
		ModelType type = null;
		for (int i = 0; i < cloarray.length; i++) {
			String param = cloarray[i];
			if (!param.startsWith(modelName))
				continue;
			String newModel = CLOption.stripKey(modelName, param).trim();
			// remove model option
			cloarray = ArrayMath.drop(cloarray, i);
			if (newModel.isEmpty()) {
				type = defaulttype;
				if (!helpRequested)
					warnModel("model key missing " + newModel, type);
				break;
			}
			type = ModelType.parse(newModel);
			if (type == null || !keys.contains(type)) {
				Model activeModel = engine.getModel();
				if (activeModel != null) {
					type = activeModel.getType();
					if (!helpRequested)
						engine.logWarning(
								"invalid model type " + newModel + " - keep current type " + type.getKey() + ".");
				} else {
					type = defaulttype;
					if (!helpRequested)
						warnModel("invalid model type " + newModel, type);
				}
			}
			break;
		}
		if (type == null)
			type = defaulttype;
		// NOTE: currently models cannot be mix'n'matched between species
		engine.loadModel(type);
		if (engine.getModel() == null) {
			if (!helpRequested)
				engine.logError("model type " + (type == null ? "" : "'" + type.getKey() + "' not supported!"));
			return helpCLO;
		}
		return cloarray;
	}

	/**
	 * Helper method to warn about model type.
	 * 
	 * @param prefix the prefix of the warning
	 * @param type   the model type
	 */
	private void warnModel(String prefix, ModelType type) {
		engine.logWarning(
				prefix + " - " + (type == null ? "no default type." : "use default type " + type.getKey() + "."));
	}

	/**
	 * The field point to the IBSPopulation that represents this module in
	 * individual based simulations. {@code null} for all other model types.
	 */
	IBSPopulation<?, ?> ibspop;

	/**
	 * Sets the reference to the IBSPopulation that represents this module in
	 * individual based simulations.
	 * 
	 * @param ibs the individual based population
	 */
	public void setIBSPopulation(IBSPopulation<?, ?> ibs) {
		this.ibspop = ibs;
	}

	/**
	 * Gets the IBSPopulation that represents this module in individual based
	 * simulations or {@code null} for all other types of models.
	 * 
	 * @return the IBSPopulation that represents this module or {@code null}
	 */
	@SuppressWarnings("java:S1452") // impossible to specify generic type here
	public IBSPopulation<?, ?> getIBSPopulation() {
		return ibspop;
	}

	/**
	 * Opportunity to supply custom individual based simulations.
	 * 
	 * @return the custom IBSPopulation or {@code null} to use default.
	 */
	@SuppressWarnings("java:S1452") // impossible to specify generic type here
	public IBSPopulation<?, ?> createIBSPopulation() {
		return null;
	}

	/**
	 * The default name of the vacant type (empty site).
	 */
	public static final String VACANT_NAME = "Vacant";

	/**
	 * The default color of the vacant type (empty site).
	 */
	public static final Color VACANT_COLOR = Color.GRAY;

	/**
	 * The default color of the vacant type (empty site) for displaying trait
	 * densities, e.g. in PDE models: a faint version of {@link #VACANT_COLOR}.
	 * Sparsely populated regions fade out but vacant space remains visible.
	 * 
	 * @see #getDensityColors()
	 */
	public static final Color VACANT_DENSITY_COLOR = VACANT_COLOR.withAlpha(Color.FAINT);

	/**
	 * The index for the vacant type (empty site) or {@code -1} if Module does not
	 * admit empty sites.
	 */
	protected int vacantIdx = -1;

	/**
	 * Get the index for the vacant type or {@code -1} if Module does not admit
	 * empty sites. In {@link Discrete} modules this is the index of the vacant type
	 * e.g. in the name or color vectors. In {@link Continuous} modules vacant sites
	 * are not a trait; by convention they set {@code vacantIdx = nTraits}, i.e.
	 * past the last trait, so that a non-negative value merely flags that empty
	 * sites are admitted, without affecting the trait names or colors.
	 * 
	 * @return the index of the vacant type
	 */
	public int getVacantIdx() {
		return vacantIdx;
	}

	/**
	 * Check if module admits vacant type (empty sites).
	 * 
	 * @return {@code true} if module admits vacant sites
	 */
	public boolean hasVacant() {
		return vacantIdx >= 0;
	}

	/**
	 * The number of traits in this module
	 */
	protected int nTraits = -1;

	/**
	 * Gets the number of traits in this Module. For example, in 2x2 Games
	 * {@link org.evoludo.simulator.modules.TBT} this returns {@code 2}.
	 * 
	 * @return the number of traits
	 */
	public int getNTraits() {
		return nTraits;
	}

	/**
	 * Gets the number of roles that an individual can adopt. For example the role
	 * of a proposer or a responder in the Ultimatum game or the first or second
	 * movers in the Centipede game.
	 * 
	 * @return the number of roles of an individual
	 */
	public int getNRoles() {
		return 1;
	}

	/**
	 * Sets the number of traits in this Module.
	 * 
	 * <h4>Note:</h4>
	 * Changing the number of traits is a fairly involved change because it requires
	 * re-allocating most memory. Most Modules set {@code nTraits} early on and
	 * leave it unchanged.
	 * 
	 * @param nTraits the number of traits
	 */
	public void setNTraits(int nTraits) {
		setNTraits(nTraits, -1);
	}

	/**
	 * Sets the number of traits and the index of the vacant type (empty site).
	 * 
	 * @param nTraits   the number of traits
	 * @param vacantIdx the index of the vacant type
	 */
	public void setNTraits(int nTraits, int vacantIdx) {
		// prevent requesting re-parsing of CLOs on initial load
		if (this.nTraits > 0 && (this.nTraits != nTraits))
			engine.requestParseCLO();
		nTraitsChanged = (this.nTraits != nTraits || this.vacantIdx != vacantIdx);
		this.nTraits = nTraits;
		this.vacantIdx = vacantIdx;
		if (nTraitsChanged) {
			// cached names/colors and the active-trait bitmask are sized (and,
			// for names/colors, populated) for the previous number of traits -
			// discard so they get regenerated
			traitName = null;
			traitColor = null;
			setActiveTraits(null);
		}
	}

	/**
	 * The array indicating which traits are active.
	 */
	boolean[] active;

	/**
	 * The number of active traits. {@code nActive &lt;= nTraits} must hold.
	 */
	protected int nActive;

	/**
	 * Sets which traits are currently active.
	 * 
	 * @param active the array indicating active traits (or {@code null} if all
	 *               traits are active)
	 */
	public void setActiveTraits(boolean[] active) {
		if (active == null) {
			if (this.active == null || this.active.length != nTraits)
				this.active = new boolean[nTraits];
			Arrays.fill(this.active, true);
			nActive = nTraits;
			return;
		}
		this.active = active;
		int n = 0;
		for (int i = 0; i < active.length; i++)
			if (active[i])
				n++;
		nActive = n;
	}

	/**
	 * Gets an array indicating which traits are active.
	 * 
	 * @return the array of active traits
	 */
	public boolean[] getActiveTraits() {
		return active;
	}

	/**
	 * Gets the number of active traits.
	 * 
	 * @return the number of active traits
	 */
	public int getNActive() {
		return nActive;
	}

	/**
	 * Names of traits.
	 */
	String[] traitName;

	/**
	 * Gets the name of the trait with index {@code trait}.
	 * 
	 * @param trait the index of the trait
	 * @return the name of the trait
	 */
	public String getTraitName(int trait) {
		String tname = getTraitNames()[Math.floorMod(trait, nTraits)];
		return trait >= nTraits ? "New " + tname : tname;
	}

	/**
	 * Gets the names of all traits. By default returns
	 * <code>{ "Trait A", "Trait B",...}</code>.
	 * 
	 * @return the array with the names of all traits
	 */
	public String[] getTraitNames() {
		if (traitName == null)
			setTraitNames(null);
		return traitName;
	}

	/**
	 * Set trait names. The number of names must equal {@code nTraits}. For
	 * modules that have vacant sites, the length may also be {@code nTraits - 1},
	 * in which case the vacant type keeps its default name, see
	 * {@link #VACANT_NAME}.
	 * <p>
	 * <strong>Note:</strong> If {@code names == null} then all traits are named
	 * "Trait A", "Trait B", etc. (or {@link #VACANT_NAME} for the vacant type).
	 *
	 * @param names the names of the traits
	 * @return {@code true} if names successfully set
	 *
	 * @see #VACANT_NAME
	 */
	public boolean setTraitNames(String[] names) {
		if (names != null && !(names.length == nTraits || (hasVacant() && names.length == nTraits - 1)))
			return false;
		if (hasVacant() && names != null && names.length == nTraits - 1)
			// caller omitted the vacant name - insert default
			names = ArrayMath.insert(names, null, vacantIdx);
		if (traitName == null || !(traitName.length == nTraits || (traitName.length == nTraits - 1 && hasVacant())))
			traitName = new String[nTraits];
		int idx = 0;
		if (names != null) {
			for (String n : names) {
				if (n == null) {
					traitName[idx] = nameTrait(idx);
					idx++;
					continue;
				}
				traitName[idx++] = n.trim();
			}
		}
		for (int i = idx; i < nTraits; i++)
			traitName[i] = nameTrait(idx++);
		return true;
	}

	/**
	 * Get default name for trait with index {@code trait}.
	 * 
	 * @param trait the index of the trait
	 * @return the default name for the trait
	 */
	private String nameTrait(int trait) {
		if (trait == vacantIdx)
			return VACANT_NAME;
		return "Trait " + (char) ('A' + trait);
	}

	/**
	 * The array with default colors for traits.
	 * 
	 * <strong>Important:</strong> if {@code defaultColor} is set already here
	 * (static allocation), headless mode for simulations is prevented. In order to
	 * avoid this, simply allocate and assign the colors in the constructor.
	 */
	protected static Color[] defaultColor = new Color[] {
			Color.BLUE,
			Color.RED,
			Color.GREEN,
			Color.YELLOW,
			Color.MAGENTA,
			Color.ORANGE,
			Color.PINK,
			Color.CYAN
	};

	/**
	 * The array with trait colors.
	 * 
	 * <strong>Important:</strong> if {@code traitColor} is set already here
	 * (static allocation), headless mode for simulations is prevented. In order to
	 * avoid this, simply allocate and assign the colors in the constructor.
	 */
	protected Color[] traitColor;

	/**
	 * Gets the color for the trait with index {@code trait}.
	 * 
	 * @param trait the index of the trait
	 * @return the color of the trait
	 */
	public Color getTraitColor(int trait) {
		return getTraitColors()[trait];
	}

	/**
	 * Format {@code color} as an <code>(r,g,b)</code> triplet, or an
	 * <code>(r,g,b,a)</code> quadruple if {@code color} is not fully opaque,
	 * matching the syntax accepted by {@link CLOParser#parseColor(String)}.
	 *
	 * @param color the color to format
	 * @return the formatted color triplet (or quadruple with alpha)
	 */
	private static String formatColor(Color color) {
		int alpha = color.getAlpha();
		String rgb = color.getRed() + "," + color.getGreen() + "," + color.getBlue();
		return alpha == Color.OPAQUE ? "(" + rgb + ")" : "(" + rgb + "," + alpha + ")";
	}

	/**
	 * Gets the colors for all traits.
	 * 
	 * @return the array of trait colors
	 */
	public Color[] getTraitColors() {
		if (traitColor == null)
			setTraitColors(null);
		return traitColor;
	}

	/**
	 * {@code true} if the vacant type uses its default color {@link #VACANT_COLOR},
	 * i.e. no color was specified for it, see {@link #setTraitColors(Color[])}.
	 */
	private boolean defaultVacantColor = true;

	/**
	 * Gets the colors for displaying trait densities, e.g. in PDE models, where
	 * the colors of all traits are mixed according to their densities. These are
	 * the {@code nTraits} trait colors except that vacant space is
	 * {@link #VACANT_DENSITY_COLOR} by default, such that sparsely populated regions
	 * fade out while vacant space remains visible. An explicitly specified vacant
	 * color, e.g. {@code black}, takes precedence.
	 * 
	 * @return the array of {@code nTraits} colors for trait densities
	 */
	public Color[] getDensityColors() {
		Color[] colors = Arrays.copyOf(getTraitColors(), nTraits);
		if (defaultVacantColor && hasVacant() && vacantIdx < nTraits)
			colors[vacantIdx] = VACANT_DENSITY_COLOR;
		return colors;
	}

	/**
	 * Gets the colors for the mean values of traits. By default this is the same as
	 * the trait colors. Opportunity for subclasses to return different sets of
	 * colors for plotting mean values.
	 * 
	 * @return the array of mean value colors
	 */
	public Color[] getMeanColors() {
		return getTraitColors();
	}

	/**
	 * Gets the names for the mean values of traits. By default this is the same as
	 * the trait names. Opportunity for subclasses to return different sets of names
	 * for reporting mean values.
	 * <p>
	 * <strong>Note:</strong> the number of names must match the number of mean
	 * values reported by the model, see {@link Model#getNMean(int)}.
	 *
	 * @return the array of mean value names
	 *
	 * @see #getMeanColors()
	 */
	public String[] getMeanNames() {
		return getTraitNames();
	}

	/**
	 * Sets trait colors specified in {@code colors}. If {@code colors} is
	 * {@code null} default colors are used until exhausted and then complemented by
	 * random colors. Otherwise the number of colors must equal {@code nTraits} or
	 * {@code 2 * nTraits}. For modules that have vacant sites, the length may be
	 * {@code nTraits - 1} or {@code 2 * (nTraits - 1)}, respectively. In the latter
	 * case the default colors for vacant sites are used.
	 * <p>
	 * <strong>Note:</strong>The meaning of the second set of {@code nTraits} colors
	 * depends on the module type:
	 * <dl>
	 * <dt>Discrete
	 * <dd>the colors of individuals that switched traits since the last update
	 * <dt>Continuous
	 * <dd>the colors for the mean &#177; standard deviation, see e.g.
	 * {@link org.evoludo.simulator.views.Mean}.
	 * </dl>
	 * Specifying the second set of colors is optional. By default they are
	 * automatically generated as lighter versions of the base colors.
	 * 
	 * @param colors the array of colors for the different traits
	 * @return {@code true} if colors successfuly set
	 * 
	 * @see #defaultColor
	 * @see #VACANT_COLOR
	 */
	public boolean setTraitColors(Color[] colors) {
		if (colors == null) {
			// vacant sites get their color inserted below, like for any other
			// caller-supplied array - so only the active traits need default colors here
			int nColors = hasVacant() ? nTraits - 1 : nTraits;
			colors = new Color[nColors];
			System.arraycopy(defaultColor, 0, colors, 0, Math.min(nColors, defaultColor.length));
			if (nColors > defaultColor.length) {
				// add random colors if needed - do not use the shared RNG to prevent
				// interfering with reproducibility
				RNGDistribution rng = new RNGDistribution.Uniform();
				for (int n = defaultColor.length; n < nColors; n++)
					colors[n] = new Color(rng.random0n(256), rng.random0n(256), rng.random0n(256));
			}
		}
		if (!(colors.length == nTraits || colors.length == 2 * nTraits
				|| (hasVacant() && (colors.length == nTraits - 1
						|| colors.length == 2 * (nTraits - 1)))))
			return false;
		defaultVacantColor = hasVacant() && (colors.length == nTraits - 1 || colors.length == 2 * (nTraits - 1));
		if (defaultVacantColor) {
			// caller omitted the vacant color - insert default(s)
			if (colors.length == 2 * (nTraits - 1))
				colors = ArrayMath.insert(colors, VACANT_COLOR.brighter(0.667),
						nTraits + vacantIdx);
			colors = ArrayMath.insert(colors, VACANT_COLOR, vacantIdx);
		}
		// now the color array is guaranteed to be of length nTraits or 2 * nTraits
		if (colors.length == nTraits) {
			Color[] cols = new Color[nTraits * 2];
			System.arraycopy(colors, 0, cols, 0, nTraits);
			// generate lighter versions for switched colors
			for (int n = nTraits; n < 2 * nTraits; n++)
				cols[n] = colors[n % nTraits].brighter(0.667);
			colors = cols;
		}
		traitColor = colors;
		// now the color array is guaranteed to be of length 2 * nTraits
		if (this instanceof Discrete)
			return true;
		// for Continuous traits the second and third set of nTraits colors are for
		// mean -/+ stddev. simply duplicate the second set.
		traitColor = ArrayMath.merge(colors, ArrayMath.drop(colors, 0, nTraits));
		return true;
	}

	/**
	 * Color for trajectories.
	 * 
	 * <strong>Important:</strong> if {@code trajectoryColor} is set already
	 * here, headless mode for simulations is prevented. In order to avoid this,
	 * simply allocate and assign the colors in the constructor.
	 */
	protected Color trajectoryColor;

	/**
	 * Gets the color of trajectories.
	 * 
	 * @return the trajectory color (defaults to black)
	 */
	public Color getTrajectoryColor() {
		if (trajectoryColor == null)
			return Color.BLACK;
		return trajectoryColor;
	}

	/**
	 * Sets color of trajectories. Default color is black. If {@code color} is
	 * {@code null} reverts to default.
	 * <p>
	 * <strong>Note:</strong> Using transparent colors is useful for models with
	 * noise (simulations or SDE's) to identify regions of attraction (e.g.
	 * stochastic limit cycles) as darker shaded areas because the population spends
	 * much of its time there while less frequently visited areas of the phase space
	 * are lighter in color.
	 * 
	 * @param color the color for the trajectories
	 * @return {@code true} if color changed
	 */
	public boolean setTrajectoryColor(Color color) {
		boolean changed = !getTrajectoryColor().equals(color);
		trajectoryColor = color;
		return changed;
	}

	/**
	 * Opportunity for modules to make adjustments to the color map in graphs such
	 * as {@link org.evoludo.simulator.views.Pop2D} or
	 * {@link org.evoludo.simulator.views.Pop3D}. By default no changes are made.
	 * 
	 * @param <M>      the type of the color map
	 * @param colorMap the color map
	 * @return the processed color map
	 * 
	 * @see org.evoludo.simulator.ColorMap
	 */
	public <M> ColorMap<M> processColorMap(ColorMap<M> colorMap) {
		return colorMap;
	}

	/**
	 * The geometry of population (interaction and competition graphs are the same)
	 */
	protected AbstractGeometry structure;

	/**
	 * Gets the geometry of the population.
	 * 
	 * @return the geometry of the population
	 */
	public AbstractGeometry getGeometry() {
		return structure;
	}

	/**
	 * The population size.
	 */
	protected int nPopulation = 1000;

	/**
	 * Sets the population size. For models with vacancies this is the maximum
	 * population size. Currently this only affects IBS and SDE models. For SDE's it
	 * determines the magnitude of noise. For IBS the reset decision is deferred to
	 * geometry/model checks because some geometries normalize the requested size
	 * without changing the effective population.
	 * 
	 * @param size the population size
	 * @return {@code true} if population size changed
	 * 
	 * @see IBS#check()
	 */
	public boolean setNPopulation(int size) {
		int oldNPopulation = nPopulation;
		nPopulation = Math.max(1, size);
		return (nPopulation != oldNPopulation);
	}

	/**
	 * Gets the population size.
	 * <p>
	 * <strong>Note:</strong> Without vacant sites the population size is fixed. For
	 * ecological models with vacant sites this corresponds to the maximum
	 * population size.
	 * 
	 * @return the population size
	 */
	public int getNPopulation() {
		return nPopulation;
	}

	/**
	 * Per capita birth rate for ecological population updates.
	 */
	protected double birthRate = 0.0;

	/**
	 * Get the per capita birth rate for ecological population updates.
	 * 
	 * @return the birth rate
	 */
	public double getBirthRate() {
		return birthRate;
	}

	/**
	 * Gets the largest per capita birth rate of any individual. Trivially equal to
	 * {@link #getBirthRate()} unless birth rates differ between traits, see e.g.
	 * {@code Discrete#getMaxBirthRate()}.
	 *
	 * @return the largest birth rate
	 */
	public double getMaxBirthRate() {
		return getBirthRate();
	}

	/**
	 * Set the per capita birth rate for ecological population updates.
	 *
	 * @param birthRate the birth rate
	 */
	public void setBirthRate(double birthRate) {
		this.birthRate = checkRate(birthRate, "birth rate");
	}

	/**
	 * Sets the birth rate for the single species of single-species modules from
	 * the (potentially longer) vector {@code rates} parsed on the command line.
	 * The default implementation only supports a single, trait-independent rate
	 * and hence uses the first entry; any additional entries are ignored, with a
	 * warning. Discrete-trait modules override this to interpret additional
	 * entries as one rate per trait, see {@code Discrete#setBirthRate(double[])}.
	 *
	 * @param rates the parsed birth rate(s)
	 *
	 * @see #cloBirthRate
	 */
	public void setBirthRate(double[] rates) {
		if (rates.length > 1) {
			String sn = getName();
			engine.logWarning("birth rate" + (sn.isEmpty() ? "" : " of " + sn)
					+ " only supports a single value - ignoring " + (rates.length - 1)
					+ " additional value(s).");
		}
		setBirthRate(rates[0]);
	}

	/**
	 * Death rate for ecological population updates.
	 */
	protected double deathRate = 0.0;

	/**
	 * Sets the death rate for ecological population updates.
	 *
	 * @param rate the death rate
	 */
	public void setDeathRate(double rate) {
		deathRate = checkRate(rate, "death rate");
	}

	/**
	 * Sets the death rate for the single species of single-species modules from
	 * the (potentially longer) vector {@code rates} parsed on the command line.
	 * The default implementation only supports a single, trait-independent rate
	 * and hence uses the first entry; any additional entries are ignored, with a
	 * warning. Discrete-trait modules override this to interpret additional
	 * entries as one rate per trait, see {@code Discrete#setDeathRate(double[])}.
	 *
	 * @param rates the parsed death rate(s)
	 *
	 * @see #cloDeathRate
	 */
	public void setDeathRate(double[] rates) {
		if (rates.length > 1) {
			String sn = getName();
			engine.logWarning("death rate" + (sn.isEmpty() ? "" : " of " + sn)
					+ " only supports a single value - ignoring " + (rates.length - 1)
					+ " additional value(s).");
		}
		setDeathRate(rates[0]);
	}

	/**
	 * Ensures that an ecological rate is non-negative.
	 *
	 * @param rate     the rate to validate
	 * @param rateName the name of the rate for warnings
	 * @return {@code rate}, or {@code 0.0} when it is negative
	 */
	protected double checkRate(double rate, String rateName) {
		if (rate >= 0.0)
			return rate;
		String sn = getName();
		engine.logWarning(rateName + (sn.isEmpty() ? "" : " of " + sn)
				+ " must be non-negative (changed to 0).");
		return 0.0;
	}

	/**
	 * Makes a validated copy of ecological rates.
	 *
	 * @param rates    the rates to copy and validate
	 * @param rateName the name of the rate for warnings
	 * @return a copy of {@code rates} with negative entries replaced by {@code 0.0}
	 */
	protected double[] checkRates(double[] rates, String rateName) {
		double[] checkedRates = ArrayMath.clone(rates);
		for (int i = 0; i < checkedRates.length; i++)
			checkedRates[i] = checkRate(checkedRates[i], rateName);
		return checkedRates;
	}

	/**
	 * Checks whether, among multiple species, any is a discrete-trait module with
	 * more than one trait and hence able to accept per trait rates, see
	 * {@link #parseRates(String, boolean)}.
	 *
	 * @return {@code true} if there is more than one species and any species has
	 *         more than one discrete trait
	 */
	private boolean hasMultitraitSpecies() {
		if (species.size() <= 1)
			return false;
		for (T pop : species)
			if (pop instanceof Discrete && pop.getNTraits() > 1)
				return true;
		return false;
	}

	/**
	 * Parses a per-capita rate argument and assigns its values to all species.
	 * {@code arg} is a list of per-species entries separated by
	 * {@value CLOParser#SPECIES_DELIMITER}, each of which is itself a rate or, for
	 * discrete-trait species, a vector of per-trait rates separated by
	 * {@value CLOParser#VECTOR_DELIMITER}. As with other multi-species options,
	 * entries are cycled across species if fewer are provided than there are
	 * species - in particular a single entry (no
	 * {@value CLOParser#SPECIES_DELIMITER} at all) is applied to every species.
	 *
	 * @param arg         the rate argument
	 * @param isBirthRate {@code true} for birth rates, {@code false} for death
	 *                    rates
	 * @return {@code true} if at least one rate was parsed
	 */
	private boolean parseRates(String arg, boolean isBirthRate) {
		String[] byspecies = arg.split(CLOParser.SPECIES_DELIMITER);
		int n = 0;
		for (T pop : species) {
			double[] rates = CLOParser.parseVector(byspecies[n++ % byspecies.length]);
			if (rates.length == 0)
				return false;
			if (isBirthRate)
				pop.setBirthRate(rates);
			else
				pop.setDeathRate(rates);
		}
		return true;
	}

	/**
	 * Gets the death rate for ecological population updates.
	 *
	 * @return the death rate
	 */
	public double getDeathRate() {
		return deathRate;
	}

	/**
	 * Gets the largest death rate of any individual. Trivially equal to
	 * {@link #getDeathRate()} unless death rates differ between traits, see e.g.
	 * {@code Discrete#getMaxDeathRate()}.
	 *
	 * @return the largest death rate
	 */
	public double getMaxDeathRate() {
		return getDeathRate();
	}

	/**
	 * Competition rates for multi-species ecological population updates. Note,
	 * rates are positive for competition or predation, and negative for synergistic
	 * interactions (mutualisms).
	 */
	protected double[] competitionRates;

	/**
	 * Competition rate with kin for ecological population updates. This is a
	 * shortcut for single species modules and corresponds to the entry in
	 * {@code competitionRates[ID]}.
	 */
	protected double competitionRate = 0.0;

	/**
	 * Sets the competition rate for ecological population updates.
	 * 
	 * @param rates the competition rates per species
	 * @return {@code true} if the competition rate changed
	 */
	public boolean setCompetitionRates(double[] rates) {
		if (rates == null || rates.length != species.size()
				|| Arrays.equals(competitionRates, rates))
			// invalid or equal, ignore
			return false;
		competitionRates = rates;
		competitionRate = rates[id];
		return true;
	}

	/**
	 * Gets the competition rate for ecological population updates.
	 * 
	 * @return the competition rate
	 */
	public double[] getCompetitionRates() {
		return competitionRates;
	}

	/**
	 * Gets the competition rate for ecological population updates.
	 * 
	 * @return the competition rate
	 */
	public double getCompetitionRate() {
		return competitionRate;
	}

	/**
	 * Gets the mutation type.
	 * 
	 * @return the mutation type
	 */
	public abstract Mutation getMutation();

	/**
	 * Map to convert score/payoff to fitness
	 */
	protected Map2Fitness map2fitness;

	/**
	 * Default implementation of Payoffs interface.
	 * 
	 * @return the score-to-fitness map
	 * 
	 * @see Payoffs#getMap2Fitness()
	 */
	public Map2Fitness getMap2Fitness() {
		return map2fitness;
	}

	/**
	 * Map to convert score/payoff to fitness
	 */
	protected PlayerUpdate playerUpdate;

	/**
	 * Gets the score/payoff to fitness map.
	 * 
	 * @return the score-to-fitness map
	 */
	public PlayerUpdate getPlayerUpdate() {
		return playerUpdate;
	}

	/**
	 * The interaction group size.
	 */
	protected int nGroup = 2;

	/**
	 * Sets the interaction group size. Changes trigger a request to reset the
	 * module.
	 * 
	 * @param size the interaction group size
	 * @return {@code true} if the group size changed
	 */
	public boolean setNGroup(int size) {
		int oldNGroup = nGroup;
		nGroup = Math.max(2, size);
		boolean changed = (nGroup != oldNGroup);
		engine.requiresReset(changed);
		return changed;
	}

	/**
	 * Gets the interaction group size.
	 * 
	 * @return the interaction group size
	 */
	public int getNGroup() {
		return nGroup;
	}

	/**
	 * Command line option to set the type of model (see {@link ModelType}).
	 */
	public static final CLOption cloModel = new CLOption("model", ModelType.IBS.getKey(), CLOCategory.Module,
			"--model <m>     model type", new CLODelegate() {
				@Override
				public boolean parse(String arg) {
					// option gets special treatment
					return true;
				}
			});

	/**
	 * Command line option to set the geometry (interaction and competition graphs
	 * identical).
	 * 
	 * @see IBS#cloGeometryInteraction
	 * @see IBS#cloGeometryCompetition
	 */
	public final CLOption cloGeometry = new CLOption("geometry", "M", CLOCategory.Model, null,
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse encoded population structures for a single or multiple
				 * populations/species. {@code arg} can be a single value or an array of
				 * values with the separator {@value CLOParser#SPECIES_DELIMITER}. The parser
				 * cycles through {@code arg} until all populations/species have their
				 * geometries set.
				 * <p>
				 * <strong>Note:</strong> Whether this refers to the interaction geometry, the
				 * competition geometry or both, depends on whether either of them is
				 * explicitly set on the command line. Moreover, this can also refer to the
				 * geometry used for PDE models.
				 * 
				 * @param arg the encoded population structure
				 */
				@Override
				public boolean parse(String arg) {
					// for IBS models, if both --geominter and --geomcomp are specified they
					// override --geometry
					String[] geomargs = arg.split(CLOParser.SPECIES_DELIMITER);
					boolean doReset = false;
					int n = 0;
					StringBuilder canonical = new StringBuilder();
					for (T mod : species) {
						String geomarg = geomargs[n++ % geomargs.length];
						AbstractGeometry current = mod.structure;
						AbstractGeometry next = AbstractGeometry.create(engine, geomarg, current);
						if (next != current) {
							mod.structure = next;
							doReset = true;
						}
						if (n > 1)
							canonical.append(CLOParser.SPECIES_DELIMITER);
						canonical.append(mod.structure.getArg());
					}
					engine.requiresReset(doReset);
					// store the canonical, re-parseable form (e.g. 'N 4f' rather than
					// 'N 4 f'), see AbstractGeometry#getArg()
					cloGeometry.setArg(canonical.toString());
					return true;
				}

				@Override
				public String getDescription() {
					return structure.usage();
				}
			});

	/**
	 * Command line option to set the fraction of links to rewire. By default,
	 * links are rewired following Watts and Strogatz (1998), which changes the
	 * degrees of nodes. For example, {@code --geometry l 4 --rewire 0.1} results in
	 * the original small-world network. A trailing {@value #REWIRE_FIXED} preserves
	 * the degrees of all nodes instead. Undirected graphs remain undirected and
	 * directed graphs remain directed.
	 * <p>
	 * Parsed after the geometries, which receive the requested fractions from the
	 * model, see
	 * {@link Model#setRewire(Module, double[], boolean[])}.
	 *
	 * @see AbstractGeometry#rewire()
	 */
	public final CLOption cloGeometryRewire = new CLOption("rewire", "0", CLOCategory.Model, null,
			new CLODelegate() {

				@Override
				public String getDescription() {
					if (model instanceof IBS)
						return "--rewire <i[f][,c[f]]>  rewire fraction of links (interaction/competition)\n"
								+ "                following Watts-Strogatz; f: fixed degrees";
					return "--rewire <r[f]>  rewire fraction of links following Watts-Strogatz\n"
							+ "                f: fixed degrees";
				}

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse fraction of links to rewire in geometry. {@code arg} rewiring of
				 * interaction and competition graphs can be specified by two values separated
				 * by {@value CLOParser#VECTOR_DELIMITER}. {@code arg} can be a single
				 * value or an array of values with the separator
				 * {@value CLOParser#SPECIES_DELIMITER}. The parser cycles through {@code arg}
				 * until all populations/species have the rewiring set. A trailing
				 * {@value #REWIRE_FIXED} after a fraction preserves the degrees of all nodes
				 * when rewiring the respective graph. The fractions are applied only if all
				 * are valid.
				 * 
				 * @param arg the (array of) rewiring fraction(s)
				 * 
				 * @see #parseWiring(String, boolean[][])
				 */
				@Override
				public boolean parse(String arg) {
					boolean[][] fixed = new boolean[species.size()][];
					double[][] rewire = parseWiring(arg, fixed);
					if (rewire == null)
						return false;
					int n = 0;
					for (Module<?> mod : species) {
						model.setRewire(mod, rewire[n], fixed[n]);
						n++;
					}
					return true;
				}
			}).setPriority(CLO_WIRING_PRIORITY);

	/**
	 * Command line option to set the fraction of links to add. If graph is
	 * undirected only undirected links are added and if graph is directed only
	 * directed links are added.
	 * <p>
	 * Parsed after the geometries, which receive the requested fractions from the
	 * model, see
	 * {@link Model#setAddwire(Module, double[])}.
	 */
	public final CLOption cloGeometryAddwire = new CLOption("addwire", "0", CLOCategory.Model, null,
			new CLODelegate() {

				@Override
				public String getDescription() {
					if (model instanceof IBS)
						return "--addwire <i[,c]>  add fraction of links (interaction/competition)";
					return "--addwire <a>   add fraction of links";
				}

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse fraction of links to add in geometry. {@code arg} adding links to
				 * interaction and competition graphs can be specified by two values separated
				 * by {@value CLOParser#VECTOR_DELIMITER}. {@code arg} can be a single
				 * value or an array of values with the separator
				 * {@value CLOParser#SPECIES_DELIMITER}. The parser cycles through {@code arg}
				 * until all populations/species have the fraction of added links set. The
				 * fractions are applied only if all are valid.
				 * 
				 * @param arg the (array of) fraction(s) of links to add
				 * 
				 * @see #parseWiring(String, boolean[][])
				 */
				@Override
				public boolean parse(String arg) {
					double[][] add = parseWiring(arg, null);
					if (add == null)
						return false;
					int n = 0;
					for (Module<?> mod : species)
						model.setAddwire(mod, add[n++]);
					return true;
				}
			}).setPriority(CLO_WIRING_PRIORITY);

	/**
	 * The parse priority of {@link #cloGeometryRewire} and
	 * {@link #cloGeometryAddwire}. Both are parsed after the geometries, see
	 * {@link #cloGeometry}, {@link IBS#cloGeometryInteraction} and
	 * {@link IBS#cloGeometryCompetition}, because these may create new geometries.
	 */
	private static final int CLO_WIRING_PRIORITY = 1;

	/**
	 * The suffix of rewiring fractions to preserve the degrees of all nodes, see
	 * {@link #cloGeometryRewire}.
	 */
	public static final String REWIRE_FIXED = "f";

	/**
	 * Parse the fractions of links to rewire or add for all species, see
	 * {@link #cloGeometryRewire} and {@link #cloGeometryAddwire}. The species
	 * entries in {@code arg} are separated by {@value CLOParser#SPECIES_DELIMITER}
	 * and the parser cycles through them until all species are set. Each entry is
	 * either a single value for both the interaction and competition graphs or two
	 * values separated by {@value CLOParser#VECTOR_DELIMITER}. If {@code fixed} is
	 * not {@code null}, each value may carry the suffix {@value #REWIRE_FIXED},
	 * which is recorded in {@code fixed}; otherwise suffixes are invalid.
	 * <p>
	 * All entries are parsed before any is applied, which ensures that an invalid
	 * entry for one species does not leave the other species with new values.
	 *
	 * @param arg   the (array of) fraction(s)
	 * @param fixed the array to store the suffix flags for each species, or
	 *              {@code null} if suffixes are not permitted
	 * @return the fractions for each species or {@code null} if any entry is
	 *         empty or invalid
	 */
	private double[][] parseWiring(String arg, boolean[][] fixed) {
		String[] args = arg.split(CLOParser.SPECIES_DELIMITER);
		int nSpec = species.size();
		double[][] wiring = new double[nSpec][];
		for (int n = 0; n < nSpec; n++) {
			String[] values = args[n % args.length].split(CLOParser.VECTOR_DELIMITER);
			double[] fractions = new double[values.length];
			boolean[] flags = new boolean[values.length];
			for (int i = 0; i < values.length; i++) {
				String value = values[i].trim();
				if (fixed != null && value.endsWith(REWIRE_FIXED)) {
					flags[i] = true;
					value = value.substring(0, value.length() - REWIRE_FIXED.length()).trim();
				}
				// note: Double.parseDouble accepts type suffixes such as 'f' or 'd' in Java
				// (but not in GWT), require a number instead
				if (value.isEmpty() || !(Character.isDigit(value.charAt(value.length() - 1))
						|| value.endsWith(".")))
					return null;
				double[] fraction = CLOParser.parseVector(value);
				if (fraction.length != 1)
					return null;
				fractions[i] = fraction[0];
			}
			wiring[n] = fractions;
			if (fixed != null)
				fixed[n] = flags;
		}
		return wiring;
	}

	/**
	 * Command line option to set the population size.
	 */
	public final CLOption cloNPopulation = new CLOption("popsize", "100", CLOCategory.Model, null,
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse population size(s) for a single or multiple populations/species.
				 * {@code arg} can be a single value or an array of values. The parser cycles
				 * through {@code arg} until all populations/species have their population size
				 * set.
				 * <p>
				 * <strong>Note:</strong> For population size specifications of the form
				 * '&lt;n&gt;x&lt;n&gt;' or '&lt;n&gt;X&lt;n&gt;' a square lattice is assumed
				 * and the population size is set to {@code n<sup>2</sup>}. The number
				 * after the 'x' or 'X' is ignored.
				 * 
				 * @param arg the (array of) population size(s)
				 */
				@Override
				public boolean parse(String arg) {
					String[] sizes = arg.contains(CLOParser.SPECIES_DELIMITER) ? arg.split(CLOParser.SPECIES_DELIMITER)
							: arg.split(CLOParser.VECTOR_DELIMITER);
					int n = 0;
					for (T pop : species) {
						int size = CLOParser.parseDim(sizes[n]);
						if (size < 1)
							continue;
						pop.setNPopulation(size);
						n = (n + 1) % sizes.length;
					}
					return true;
				}

				@Override
				public String getDescription() {
					String descr = "";
					int nSpecies = species.size();
					String flag = "--" + cloNPopulation.getName();
					switch (nSpecies) {
						case 1:
							return flag + " <n>|<nxn>  population size n (or nxn, nXn)";
						case 2:
							descr = flag + " <n0,n1>  size ni of population i, with\n";
							break;
						case 3:
							descr = flag + " <n0,n1,n2>  size ni of population i, with\n";
							break;
						default:
							descr = flag + " <n0,...,n" + nSpecies + ">  size ni of population i, with\n";
					}
					StringBuilder sb = new StringBuilder(descr);
					for (int i = 0; i < nSpecies; i++)
						sb.append("            n").append(i).append(": ").append(species.get(i).getName()).append("\n");
					sb.append("                (or nixni, niXni e.g. for lattices)");
					return sb.toString();
				}
			});

	/**
	 * Command line option to set the birth rate uninfected hosts.
	 */
	public final CLOption cloBirthRate = new CLOption("birthrate", "0.0", CLOCategory.Module,
			"--birthrate <b>  host rate of reproduction", new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse birth rate for ecological population updates for a single or multiple
				 * populations/species, see {@link #parseRates(String, boolean)}.
				 *
				 * @param arg birth rate
				 */
				@Override
				public boolean parse(String arg) {
					return parseRates(arg, true);
				}

				@Override
				public String getDescription() {
					String descr = "";
					int nSpecies = species.size();
					switch (nSpecies) {
						case 1:
							T pop = species.get(0);
							int nRates = pop.getNTraits() - (pop.hasVacant() ? 1 : 0);
							if (pop instanceof Discrete && nRates > 1)
								return "--birthrate <b0[," + (nRates > 2 ? "...," : "") + "b" + (nRates - 1)
										+ "]>  per capita rates of reproduction of each trait";
							return "--birthrate <b>  per capita rate of reproduction";
						case 2:
							descr = "--birthrate <b0[" + CLOParser.SPECIES_DELIMITER
									+ "b1]>  per capita rates of reproduction";
							break;
						default:
							descr = "--birthrate <b0[" + CLOParser.SPECIES_DELIMITER + "..."
									+ CLOParser.SPECIES_DELIMITER + "b" + (nSpecies - 1)
									+ "]>  per capita rates of reproduction";
					}
					if (hasMultitraitSpecies())
						descr += "\n            (or <b0trait0,...>" + CLOParser.SPECIES_DELIMITER
								+ "<b1trait0,...>... for per trait\n            rates of non-vacant traits; entries cycle if fewer than "
								+ nSpecies + "\n            given, e.g. a single <btrait0,...> applies to every species)";
					return descr;
				}
			});

	/**
	 * Command line option to set death rate for ecological population updates.
	 */
	public final CLOption cloDeathRate = new CLOption("deathrate", "0.0", CLOCategory.Module, null,
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse death rate for ecological population updates for a single or multiple
				 * populations/species, see {@link #parseRates(String, boolean)}.
				 *
				 * @param arg the (array of) death rate(s)
				 */
				@Override
				public boolean parse(String arg) {
					return parseRates(arg, false);
				}

				@Override
				public String getDescription() {
					String descr = "";
					int nSpecies = species.size();
					switch (nSpecies) {
						case 1:
							T pop = species.get(0);
							int nRates = pop.getNTraits() - (pop.hasVacant() ? 1 : 0);
							if (pop instanceof Discrete && nRates > 1)
								return "--deathrate <d0[," + (nRates > 2 ? "...," : "") + "d" + (nRates - 1)
										+ "]>  rates of dying of each trait";
							return "--deathrate <d>  rate of dying";
						case 2:
							descr = "--deathrate <d0[" + CLOParser.SPECIES_DELIMITER + "d1]>  rates of dying";
							break;
						default:
							descr = "--deathrate <d0[" + CLOParser.SPECIES_DELIMITER + "..."
									+ CLOParser.SPECIES_DELIMITER + "d" + (nSpecies - 1) + "]>  rates of dying";
					}
					if (hasMultitraitSpecies())
						descr += "\n            (or <d0trait0,...>" + CLOParser.SPECIES_DELIMITER
								+ "<d1trait0,...>... for per trait\n            rates of non-vacant traits; entries cycle if fewer than "
								+ nSpecies + "\n            given, e.g. a single <dtrait0,...> applies to every species)";
					return descr;
				}
			});

	/**
	 * Command line option to set the competition rate for ecological population
	 * updates.
	 */
	public final CLOption cloCompRate = new CLOption("comprate", "0.0", CLOCategory.Module, null,
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse competition rate for ecological population updates for a single or
				 * multiple populations/species. {@code arg} can be a single value, an array, or
				 * a matrix. The parser cycles through {@code arg} until all populations/species
				 * have their competition rates set, where the entry {@code [i][j]} captures the
				 * rates of competition/predation/synergies on species {@code i} exerted by
				 * species {@code j}.
				 * 
				 * @param arg the (matrix of) competition rate(s)
				 */
				@Override
				public boolean parse(String arg) {
					double[][] cMat = CLOParser.parseMatrix(arg);
					int nSpecies = species.size();
					if (cMat.length == 0 || cMat[0].length != nSpecies) {
						// if only single value provided, expand to constant matrix
						if (cMat.length != 1 || cMat[0].length != 1)
							return false;
						double val = cMat[0][0];
						cMat = new double[1][nSpecies];
						Arrays.fill(cMat[0], val);
					}
					int n = 0;
					for (T pop : species) {
						double[] cVec = cMat[n++ % cMat.length];
						// sanity checks
						if (cVec[pop.getId()] >= 0.0) {
							pop.setCompetitionRates(cVec);
							continue;
						}
						String sn = pop.getName();
						engine.logWarning("competition rate" + (sn.isEmpty() ? "" : " of " + sn + " with kin ")
								+ " must be non-negative.");
						return false;
					}
					return true;
				}

				@Override
				public String getDescription() {
					String descr = "";
					int nSpecies = species.size();
					switch (nSpecies) {
						case 1:
							return "--comprate <d>  rate of competition";
						case 2:
							descr = "--comprate <d00[,d01[;d10,d11]]>  rates of competition";
							break;
						default:
							descr = "--comprate <d00[,...,d0" + (nSpecies - 1) + "[;d10,...,d1" + (nSpecies - 1) +
									";...;d" + (nSpecies - 1) + "0,...,d" + (nSpecies - 1) + (nSpecies - 1) +
									"]>  rates of competition";
					}
					return descr;
				}
			});

	/**
	 * Command line option to set the size of interaction groups.
	 */
	public final CLOption cloNGroup = new CLOption("groupsize", "2", CLOCategory.Module,
			"--groupsize <n>  size of interaction groups",
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse interaction group size(s) for a single or multiple populations/species.
				 * {@code arg} can be a single value or an array of values with the
				 * separator {@value CLOParser#SPECIES_DELIMITER}. The parser cycles through
				 * {@code arg} until all populations/species have the interaction group
				 * size set.
				 * 
				 * @param arg the (array of) interaction group size(s)
				 */
				@Override
				public boolean parse(String arg) {
					int[] sizes;
					if (arg.contains(CLOParser.SPECIES_DELIMITER))
						sizes = CLOParser.parseIntVector(arg, CLOParser.SPECIES_DELIMITER);
					else
						sizes = CLOParser.parseIntVector(arg);
					if (sizes.length == 0)
						return false;
					int n = 0;
					for (T pop : species)
						pop.setNGroup(sizes[n++ % sizes.length]);
					return true;
				}
			});

	/**
	 * Command line option to disable individual traits. Any module offering this
	 * capability needs to add cloTrai to the set of available options. By default
	 * all traits are activated.
	 */
	public final CLOption cloTraitDisable = new CLOption("disable", null, CLOCategory.Module,
			"--disable <d1[" + CLOParser.VECTOR_DELIMITER + "d2...]>  indices of disabled traits.",
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse disabled traits for a single or multiple populations/species.
				 * {@code arg} can be a single value or an array of values with the
				 * separator {@value CLOParser#SPECIES_DELIMITER}. The parser cycles through
				 * {@code arg} until all populations/species have the trait(s) disabled. The
				 * indices of the traits are given by an array of values with the separator
				 * {@value CLOParser#VECTOR_DELIMITER}.
				 * 
				 * @param arg the (array of) array of trait name(s)
				 */
				@Override
				public boolean parse(String arg) {
					// activate all traits first: parse() re-runs from scratch on every
					// CLO re-parse (unlike load(), which only runs once per module
					// switch), so a previous --disable must be cleared before
					// (re-)applying the current one - or none, if arg == null
					for (T pop : species)
						pop.setActiveTraits(null);
					if (arg == null)
						return true;
					String[] disabledtraits = arg.split(CLOParser.SPECIES_DELIMITER);
					int n = 0;
					for (T pop : species) {
						int[] dtraits = CLOParser.parseIntVector(disabledtraits[n++ % disabledtraits.length]);
						int mint = model.isContinuous() ? 1 : 2;
						if (pop.nTraits - mint < dtraits.length)
							return false;
						int vac = pop.getVacantIdx();
						for (int t : dtraits) {
							// vacant trait cannot be disabled
							if (t < 0 || t >= pop.nTraits || t == vac)
								return false;
							pop.active[t] = false;
							pop.nActive--;
						}
						// need at least two active traits (including vacant)
						if (pop.nActive < 2) {
							pop.setActiveTraits(null);
							return false;
						}
					}
					return true;
				}
			});

	/**
	 * Command line option to set the color of traits.
	 */
	public final CLOption cloTraitColors = new CLOption("colors", null, CLOCategory.GUI, null,
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse trait colors for a single or multiple populations/species.
				 * {@code arg} can be a single value or an array of values with the
				 * separator {@value CLOParser#SPECIES_DELIMITER}. The parser cycles through
				 * {@code arg} until all populations/species have the trait colors set. The
				 * colors for each species should be an array of values with the separator
				 * {@value CLOParser#MATRIX_DELIMITER}, see
				 * {@link Module#setTraitColors(Color[])} for details.
				 * <p>
				 * <strong>Note:</strong> Colors can be specified in various ways:
				 * <dl>
				 * <dt>Named</dt>
				 * <dd>any named color of {@link Color}, e.g. {@code red} or
				 * {@code lightgray}, see {@link Color#forName(String)}</dd>
				 * <dt>(g)</dt>
				 * <dd>gray scale value with {@code g = 0, ..., 255}.</dd>
				 * <dt>(r,g,b)</dt>
				 * <dd>a color determined by a red, blue, green triple with
				 * {@code r, g, b = 0, ..., 255}.</dd>
				 * <dt>(r,g,b,a)</dt>
				 * <dd>a transparent color determined by a red, blue, green, alpha quadruple
				 * with {@code r, g, b, a = 0, ..., 255}.</dd>
				 * <dl>
				 * If the parsing of a color fails it is replaced by black.
				 * 
				 * @param arg the (nested) array of trait color(s)
				 */
				@Override
				public boolean parse(String arg) {
					// default colors are set in load()
					if (arg == null)
						return true;
					String[] colorsets = arg.split(CLOParser.SPECIES_DELIMITER);
					if (colorsets == null)
						return false;
					int n = 0;
					for (T mod : species) {
						String[] colors = colorsets[n++ % colorsets.length].split(CLOParser.MATRIX_DELIMITER);
						Color[] myColors = new Color[colors.length];
						for (int i = 0; i < colors.length; i++) {
							Color newColor = CLOParser.parseColor(colors[i]);
							// if color was not recognized, choose random color
							if (newColor == null)
								return false;
							myColors[i] = newColor;
						}
						// setTraitColor deals with missing colors and adding shades
						if (!mod.setTraitColors(myColors))
							return false;
					}
					return true;
				}

				@Override
				public String getDescription() {
					String descr;
					int nt = -Integer.MAX_VALUE;
					for (T pop : species)
						nt = Math.max(nt, pop.getNTraits());

					switch (nt) {
						case 1:
							descr = "--colors <c;n>  trait colors (c: regular, n: new)\n" +
									"          c, n: color name or (r,g,b) triplet (in 0-255)";
							break;
						case 2:
							descr = "--colors <c1;c2;n1;n2>  trait colors (c: regular, n: new)";
							break;
						default:
							descr = "--colors <c1;...;c" + nTraits + ";n1;...;n" + nTraits
									+ ">  trait colors (c: regular, n: new)";
					}
					descr += "\n        ci, ni: color name or (r,g,b) triplet (in 0-255) with i:";
					int idx = 0;
					StringBuilder sb = new StringBuilder(descr);
					for (T mod : species) {
						nt = mod.getNTraits();
						for (int n = 0; n < nt; n++) {
							String aTrait = "              " + (idx++) + ": ";
							int traitlen = aTrait.length();
							sb.append("\n")
									.append(aTrait.substring(traitlen - 16, traitlen))
									.append(species.size() > 1 ? mod.getName() + "." : "")
									.append(mod.getTraitName(n))
									.append(" [").append(formatColor(mod.getTraitColor(n))).append(", ")
									.append(formatColor(mod.getTraitColor(n + nt))).append(']');
						}
					}
					if (species.size() > 1)
						sb.append("\n      settings for multi-species separated by '" + CLOParser.SPECIES_DELIMITER
								+ "'");
					return sb.toString();
				}

				@Override
				public boolean showsCurrent() {
					// current colors are already listed per trait above
					return false;
				}
			});

	/**
	 * Command line option to assign trait names.
	 */
	public final CLOption cloTraitNames = new CLOption("traitnames", null, CLOCategory.Module, null,
			new CLODelegate() {

				/**
				 * {@inheritDoc}
				 * <p>
				 * Parse trait names for a single or multiple populations/species.
				 * {@code arg} can be a single value or an array of values with the
				 * separator {@value CLOParser#SPECIES_DELIMITER}. The parser cycles through
				 * {@code arg} until all populations/species have the trait colors set. The
				 * trait names for each species should be an array of values with the separator
				 * {@value CLOParser#VECTOR_DELIMITER}.
				 * 
				 * @param arg the (array of) array of trait name(s)
				 */
				@Override
				public boolean parse(String arg) {
					// default trait names are set in load()
					if (arg == null)
						return true;
					String[] namespecies = arg.split(CLOParser.SPECIES_DELIMITER);
					int n = 0;
					for (T pop : species) {
						String[] names = namespecies[n++ % namespecies.length].split(CLOParser.VECTOR_DELIMITER);
						// setTraitNames deals with an omitted vacant name
						if (!pop.setTraitNames(names))
							return false;
					}
					return true;
				}

				// note: report(...) not overridden because trait names are reported in
				// {@link Discrete#cloInit} or {@link Continuous#cloInit}, respectively

				@Override
				public String getDescription() {
					int nt = -Integer.MAX_VALUE;
					for (T pop : species)
						nt = Math.max(nt, pop.getNTraits());

					StringBuilder sb;
					switch (nt) {
						case 1:
							sb = new StringBuilder("--traitnames <n>  override trait name");
							break;
						case 2:
							sb = new StringBuilder("--traitnames <n1,n2>  override trait names");
							break;
						default:
							sb = new StringBuilder("--traitnames <n1,...,n").append(nt)
									.append(">  override trait names");
					}
					int idx = 0;
					for (T mod : species) {
						String speciesName = mod.getName();
						if (species.size() > 1 && !speciesName.isEmpty())
							sb.append("\n       Species: ").append(speciesName);
						nt = mod.getNTraits();
						for (int n = 0; n < nt; n++) {
							sb.append("\n             ")
									.append(idx + n)
									.append(": ")
									.append(mod.getTraitName(n));
							if (mod instanceof HasDE && ((HasDE) mod).getDependent() == n)
								sb.append(" (dependent)");
						}
						idx += nt;
					}
					if (species.size() > 1)
						sb.append("\n      settings for multi-species separated by '" + CLOParser.SPECIES_DELIMITER
								+ "'");
					return sb.toString();
				}

				@Override
				public boolean showsCurrent() {
					// current trait names are already listed per trait above
					return false;
				}
			});

	/**
	 * Command line option to set the traits on phase plane axes.
	 * <p>
	 * <strong>Note:</strong> option not automatically added. Modules that supports
	 * multiple traits should load it in {@link #collectCLO(CLOParser)}.
	 */
	public final CLOption cloPhase2DAxes = new CLOption("phase2daxes", null, CLOCategory.Module, null,
			new CLODelegate() {
				@Override
				public boolean parse(String arg) {
					if (arg == null)
						return true;
					int[][] phase2daxes = CLOParser.parseIntMatrix(arg);
					if (phase2daxes.length != 2)
						return false;
					// cast check should be unnecessary. --phase2daxes should only be available if
					// module implements at least HasPhase2D (plus some other conditions).
					if (Module.this instanceof HasPhase2D) {
						Data2Phase map = ((HasPhase2D) Module.this).getPhase2DMap();
						if (map != null && map.hasSetTraits())
							map.setTraits(phase2daxes[0], phase2daxes[1]);
					}
					return true;
				}

				@Override
				public String getDescription() {
					String descr = "--phase2daxes <t>  indices of traits shown on phase plane axes\n" + //
							"        format: <i0>,<i1>,..." + CLOParser.MATRIX_DELIMITER + //
							"<j0>,<j1>... with \n" + //
							"                <in>, <jn> indices of traits on x-/y-axis";
					if (species.size() > 1) {
						// multi-species module
						descr += "\n      (for second, third etc. species add the total" + //
								"\n       number of previous traits)";
					}
					return descr;
				}
			});

	/**
	 * Whether the active dynamics regime is density based, for modules that
	 * implement {@link DualDynamics}. Declared here - like
	 * {@link Model#isDensity()} - so the plumbing is available to any module that
	 * needs it without every implementer duplicating it; unused by modules that
	 * don't implement {@link DualDynamics}.
	 */
	protected boolean isDensity = false;

	/**
	 * Check whether the active dynamics regime is density based. Modules that
	 * implement {@link DualDynamics} report the selected regime, all others the
	 * regime declared by the marker interfaces {@link DensityDynamics} and
	 * {@link FrequencyDynamics}, which is the default.
	 *
	 * @return {@code true} if the dynamics regime is density based
	 * @see DualDynamics
	 */
	public boolean isDensity() {
		if (this instanceof DualDynamics)
			return isDensity;
		return this instanceof DensityDynamics;
	}

	/**
	 * Set the active dynamics regime.
	 *
	 * @param isDensity {@code true} for density based, {@code false} for
	 *                  frequency based dynamics
	 * @see DualDynamics
	 */
	public void setDensity(boolean isDensity) {
		this.isDensity = isDensity;
	}

	/**
	 * Command line option to select the dynamics regime, for modules that
	 * implement {@link DualDynamics}.
	 * <p>
	 * <strong>Note:</strong> option not automatically added. Modules that
	 * implement {@link DualDynamics} get it registered by
	 * {@link #collectCLO(CLOParser)} below.
	 */
	public final CLOption cloDynamics = new CLOption("dynamics", Dynamics.FREQUENCY.getKey(), CLOCategory.Module,
			"--dynamics <d>  growth regime:", new CLODelegate() {
				@Override
				public boolean parse(String arg) {
					Dynamics d = CLOption.match(arg, Dynamics.values());
					if (d == null)
						return false;
					setDensity(d == Dynamics.DENSITY);
					return true;
				}
			});

	/**
	 * Get the command line option for selecting the dynamics regime.
	 *
	 * @return the command line option for {@code --dynamics}
	 */
	public CLOption getCLODynamics() {
		return cloDynamics;
	}

	@Override
	public void collectCLO(CLOParser parser) {
		if (this instanceof Features.Multispecies)
			return;

		// prepare command line options
		if (this instanceof Features.Groups)
			parser.addCLO(cloNGroup);
		if (this instanceof DualDynamics)
			parser.addCLO(cloDynamics);

		if (nTraits > 0) {
			parser.addCLO(cloTraitColors);
			parser.addCLO(cloTraitNames);
		}
		// set traits on axes of phase plane (if implemented by module)
		if (this instanceof HasPhase2D) {
			Data2Phase map = ((HasPhase2D) Module.this).getPhase2DMap();
			if (map != null && map.hasSetTraits())
				parser.addCLO(cloPhase2DAxes);
		}

		boolean anyVacant = false;
		boolean anyNonVacant = false;
		boolean anyPayoffs = false;
		int minTraits = Integer.MAX_VALUE;
		int maxTraits = -Integer.MAX_VALUE;
		for (T mod : species) {
			boolean hasVacant = (mod.getVacantIdx() >= 0);
			anyVacant |= hasVacant;
			anyNonVacant |= !hasVacant;
			anyPayoffs |= (mod instanceof Payoffs);
			int nt = mod.getNTraits();
			minTraits = Math.min(minTraits, nt);
			maxTraits = Math.min(maxTraits, nt);
		}
		if (anyPayoffs) {
			for (T mod : species) {
				if (!(mod instanceof Payoffs))
					continue;
				map2fitness = ((Payoffs) mod).getMap2Fitness();
				map2fitness.clo.addKeys(Map2Fitness.Map.values());
				// only add to first species implementing Payoffs
				parser.addCLO(map2fitness.clo);
				break;
			}
			if (anyNonVacant) {
				// additional options that only make sense without vacant sites
				playerUpdate.clo.addKeys(PlayerUpdate.Type.values());
				parser.addCLO(playerUpdate.clo);
			}
		}
		if (anyVacant) {
			parser.addCLO(cloBirthRate);
			parser.addCLO(cloDeathRate);
			parser.addCLO(cloCompRate);
		}
		// add option to disable traits if >=3 traits, except >=2 traits for
		// continuous modules with no vacancies (cannot disable vacancies)
		if (minTraits > 2 || (anyNonVacant && minTraits > 1))
			parser.addCLO(cloTraitDisable);

		parser.addCLO(cloModel);

		if (model == null)
			return;
		// population size option only acceptable for IBS and SDE models
		if (model instanceof IBS || model instanceof SDE) {
			parser.addCLO(cloNPopulation);
		}
		// geometry option only acceptable for IBS and PDE models
		if (model instanceof IBS || model instanceof PDE) {
			cloGeometry.addKeys(GeometryType.values());
			// by default remove DYNAMIC and SQUARE_NEUMANN_2ND geometries
			cloGeometry.removeKey(GeometryType.DYNAMIC);
			cloGeometry.removeKey(GeometryType.SQUARE_NEUMANN_2ND);
			parser.addCLO(cloGeometry);
			parser.addCLO(cloGeometryRewire);
			parser.addCLO(cloGeometryAddwire);
		}
	}
}
