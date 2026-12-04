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

package org.evoludo.simulator.geometries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntPredicate;

import org.evoludo.math.ArrayMath;
import org.evoludo.math.RNGDistribution;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.Network2D;
import org.evoludo.simulator.Network3D;
import org.evoludo.util.CLOParser;
import org.evoludo.util.CLOption;
import org.evoludo.util.Formatter;
import org.evoludo.util.Plist;

/**
 * Abstract implementation of the population interaction and competition
 * structures. Instances of {@code AbstractGeometry} describe neighbourhood
 * graphs for IBS, PDE's and graphical representations, such as trait
 * distributions in 1D or 2D.
 */
@SuppressWarnings("java:S2629") // GWT does not support String.format()
public abstract class AbstractGeometry {

	/**
	 * Instantiate the requested geometry based on {@code cli}. Parsing of
	 * geometry
	 * specific arguments is left to the created instance via
	 * {@link AbstractGeometry#parse(String)}.
	 *
	 * @param engine the EvoLudo engine providing module/CLI metadata
	 * @param cli    the command line style geometry descriptor
	 * @return the instantiated geometry (arguments not yet parsed)
	 */
	public static AbstractGeometry create(EvoLudo engine, String cli) {
		return create(engine, cli, null);
	}

	/**
	 * Instantiate the requested geometry based on {@code cli} if it differs from
	 * {@code current}. Returns {@code current} if no new geometry is needed.
	 *
	 * @param engine  the EvoLudo engine providing module/CLI metadata
	 * @param cli     the command line style geometry descriptor
	 * @param current the existing geometry to compare against (optional)
	 * @return the instantiated geometry (arguments not yet parsed), or
	 *         {@code current}
	 */
	public static AbstractGeometry create(EvoLudo engine, String cli, AbstractGeometry current) {
		if (engine == null)
			throw new IllegalArgumentException("engine must not be null");
		String canonical = cli == null ? "" : cli.trim().replaceAll("\\s+", "");
		if (canonical.isEmpty())
			throw new IllegalArgumentException("geometry specification must not be empty");
		if (current != null && canonical.equals(
				current.cli != null ? current.cli : current.type.getKey() + Objects.toString(current.specs, "")))
			return current;
		GeometryType type = (GeometryType) engine.getModule().cloGeometry.match(canonical);
		AbstractGeometry geometry = create(engine, type);
		geometry.specs = canonical.substring(Math.min(type.key.length(), canonical.length()));
		geometry.cli = canonical;
		return geometry;
	}

	/**
	 * Factory method for creating geometry instances by type.
	 * 
	 * @param type   geometry type to instantiate
	 * @param engine pacemaker used by the geometry
	 * @return the instantiated geometry
	 */
	public static AbstractGeometry create(EvoLudo engine, GeometryType type) {
		if (type == null)
			throw new IllegalArgumentException("type must not be null");
		return type.create(engine);
	}

	/**
	 * Derive competition geometry from current (interaction) geometry for
	 * inter-species interactions with {@code isSingle == true}. This clones
	 * the interaction geometry and simply removes links to self, which corresponds
	 * to interactions with individuals at the same location in the other species.
	 *
	 * @return the derived competition geometry
	 */
	public AbstractGeometry deriveCompetitionGeometry() {
		if (!isSingle)
			throw new IllegalStateException(
					"Cannot derive competition geometry when isSingle == false.");
		// nothing to remove: competition coincides exactly with interaction, no
		// need to pay for a deep clone of the (potentially huge) adjacency lists
		if (isType(GeometryType.WELLMIXED) || !hasSelfLinks())
			return this;
		AbstractGeometry competition = clone();
		competition.markDerivedFrom(this);
		// remove competition with self
		for (int n = 0; n < size; n++)
			competition.removeLinkAt(n, n);
		return competition;
	}

	/**
	 * Check whether any node in this geometry links to itself.
	 *
	 * @return {@code true} if at least one node has a self-link
	 */
	private boolean hasSelfLinks() {
		for (int n = 0; n < size; n++)
			if (isNeighborOf(n, n))
				return true;
		return false;
	}

	/**
	 * Empty link arrays used for well-mixed geometries and while allocating
	 * networks lazily.
	 */
	static final int[] EMPTY_LINKS = new int[0];

	/**
	 * The pacemaker of all models. Interface with the outside world.
	 */
	final EvoLudo engine;

	/**
	 * The shared random number generator of the {@link #engine} to ensure
	 * reproducibility of results.
	 *
	 * @see EvoLudo#getRNG()
	 */
	final RNGDistribution rng;

	/**
	 * Local storage for the 2D representation of this graph.
	 */
	Network2D network2D = null;

	/**
	 * Local storage for the 3D representation of this graph.
	 */
	Network3D network3D = null;

	/**
	 * Optional CLI specification used to configure this geometry.
	 */
	String specs;

	/**
	 * Optional canonical CLI string used to create this geometry, with whitespace
	 * removed.
	 */
	String cli;

	/**
	 * Optional descriptive name.
	 */
	String name;

	/**
	 * Current geometry type handled by this instance.
	 */
	GeometryType type = GeometryType.WELLMIXED;

	/**
	 * Unique identifier for this geometry instance.
	 */
	private static int nextGeometryId = 1;

	/**
	 * Identifier for this geometry instance.
	 */
	final int geometryId;

	/**
	 * Identifier of the geometry this one was derived from, or {@code -1} if this
	 * geometry was not derived.
	 */
	int derivedId = -1;

	/**
	 * The number of nodes in the graph.
	 */
	int size = -1;

	/**
	 * Flag indicating whether the network structure is undirected.
	 */
	boolean isUndirected = true;

	/**
	 * {@code true} if the network structure is regular (all nodes have the same
	 * number of neighbours).
	 */
	boolean isRegular = false;

	/**
	 * Warnings collected while updating the geometry, or {@code null} if warnings
	 * are logged immediately.
	 *
	 * @see #updateSize(int, double, boolean, double)
	 */
	private List<String> deferredWarnings = null;

	/**
	 * The settings requested in the most recent update of the geometry that
	 * resulted in warnings, or {@code null} if none. The size is excluded because
	 * different models may request different sizes for the same geometry. The
	 * connectivity is excluded because it is derived from the specification,
	 * {@link #specs}, and possibly limited by the size.
	 *
	 * @see #updateSize(int, double, boolean, double)
	 */
	private String warnedRequest = null;

	/**
	 * The warnings logged for {@link #warnedRequest}. The same warnings for the
	 * same request are not repeated, e.g. when re-applying the same options.
	 *
	 * @see #updateSize(int, double, boolean, double)
	 */
	private List<String> warned = null;

	/**
	 * {@code true} if rewiring should be applied.
	 */
	boolean isRewired = false;

	/**
	 * {@code true} if this geometry links different species/populations.
	 */
	protected boolean isInterspecies = false;

	/**
	 * Lazily computed summary statistics for the geometry.
	 */
	GeometryFeatures features = null;

	/**
	 * {@code true} if the network structure has been successfully initialized.
	 */
	boolean isValid = false;

	/**
	 * Convenience flag denoting whether intra- and interspecific competitions are
	 * identical.
	 */
	boolean isSingle = true;

	/**
	 * The connectivity of the geometry, i.e. the number of interaction partners
	 * of each node, or their targeted average for heterogeneous structures. This
	 * is a parameter of the geometry: the requested connectivity, which is
	 * retained in {@link #specs}, see {@link #parseConnectivity(String)}, adjusted
	 * to the size and type of the geometry. Includes the partner at the same
	 * location for lattices with interspecies interactions. Structures without
	 * such a parameter, e.g. star, wheel or superstar graphs, leave it at
	 * {@code -1}. The realized degrees are measured by {@link GeometryFeatures}.
	 *
	 * @see #getConnectivity()
	 */
	double connectivity = -1.0;

	/**
	 * Probability for rewiring.
	 *
	 * @see #isRewireFixed
	 */
	double pRewire = -1.0;

	/**
	 * {@code true} if rewiring preserves the degrees of all nodes. Otherwise links
	 * are rewired following Watts and Strogatz (1998), which changes degrees.
	 *
	 * @see #rewire()
	 */
	boolean isRewireFixed = false;

	/**
	 * Probability for adding new links.
	 */
	double pAddwire = -1.0;

	/**
	 * The array storing the neighbourhood of each node by listing the indices of
	 * nodes that connect to this one.
	 */
	public int[][] in = null;

	/**
	 * The array storing the neighbourhood of each node by listing the indices of
	 * nodes that this one connects to.
	 */
	public int[][] out = null;

	/**
	 * The array storing the number of incoming neighbours for each node.
	 */
	public int[] kin = null;

	/**
	 * The array storing the number of outgoing neighbours for each node.
	 */
	public int[] kout = null;

	/**
	 * Create a new geometry scaffold linked to the given pacemaker.
	 *
	 * @param engine the EvoLudo engine coordinating simulations
	 */
	protected AbstractGeometry(EvoLudo engine) {
		this.engine = engine;
		this.rng = engine.getRNG();
		this.isInterspecies = engine.getModule().getNSpecies() > 1;
		this.geometryId = nextGeometryId++;
	}

	/**
	 * Set a descriptive name for this geometry (used in UI/tooltips).
	 *
	 * @param name the human-readable name
	 */
	public void setName(String name) {
		this.name = name;
	}

	/**
	 * Retrieve the display name of the geometry (sans trailing structural suffixes
	 * such as {@code ": Structure"}).
	 *
	 * @return the display name or the empty string for anonymous structures
	 */
	public String getName() {
		if (name == null || name.equals("Structure"))
			return "";
		if (name.endsWith(": Structure"))
			return name.substring(0, name.length() - ": Structure".length());
		return name;
	}

	/**
	 * Retrieve the name of the key for storing geometry in plist.
	 *
	 * @return the plist key
	 */
	public String getEncodeKey() {
		return name == null || name.isEmpty() ? "Structure" : name;
	}

	/**
	 * Mark this geometry as derived from {@code source}.
	 *
	 * @param source the geometry this one was derived from
	 */
	public void markDerivedFrom(AbstractGeometry source) {
		derivedId = source == null ? -1 : source.geometryId;
	}

	/**
	 * Check whether this geometry was derived from {@code source}.
	 *
	 * @param source the source geometry to compare against
	 * @return {@code true} if this geometry was derived from {@code source}
	 */
	public boolean isDerivedFrom(AbstractGeometry source) {
		return source != null && derivedId == source.geometryId;
	}

	/**
	 * Get the current {@link GeometryType} that defines this structure.
	 * 
	 * @return the current geometry {@link GeometryType}
	 */
	public GeometryType getType() {
		return type;
	}

	/**
	 * Update the geometry {@link GeometryType}.
	 *
	 * @param type the new type
	 */
	protected void setType(GeometryType type) {
		this.type = type;
	}

	/**
	 * Store the 2D network representation.
	 *
	 * @param net the 2D network
	 */
	public void setNetwork2D(Network2D net) {
		network2D = net;
	}

	/**
	 * Retrieve (and lazily create) the 2D representation associated with this
	 * geometry.
	 * 
	 * @return the stored 2D network representation (may be {@code null})
	 */
	public Network2D getNetwork2D() {
		if (network2D == null)
			network2D = engine.createNetwork2D(this);
		return network2D;
	}

	/**
	 * Store the 3D network representation.
	 *
	 * @param net the 3D network
	 */
	public void setNetwork3D(Network3D net) {
		network3D = net;
	}

	/**
	 * Retrieve (and lazily create) the 3D representation associated with this
	 * geometry.
	 * 
	 * @return the stored 3D network representation (may be {@code null})
	 */
	public Network3D getNetwork3D() {
		if (network3D == null)
			network3D = engine.createNetwork3D(this);
		return network3D;
	}

	/**
	 * Checks whether a single graphical representation can be used for the
	 * interaction and competition graphs. Two distinct graphical representations
	 * are generally required if the two graphs differ but not if they both refer to
	 * the same lattice structure even if connectivities or boundary conditions are
	 * different.
	 *
	 * <h3>Examples:</h3>
	 * A single graphical representation is adequate:
	 * <ol>
	 * <li>if the interaction and competition graphs are identical,
	 * <li>if both the interaction and competition graphs are lattices, even if the
	 * boundary conditions or the connectivities are different,
	 * <li>but not if the interaction and competition graphs are separate instances
	 * of the same random structure, e.g. random regular graphs.
	 * </ol>
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Tooltips need to be careful to report the different graphs and
	 * neighborhoods properly.
	 * </ol>
	 *
	 * @param interaction the interaction geometry (required)
	 * @param competition the competition geometry (optional)
	 * @return {@code true} if a single representation can be reused for both
	 *         structures
	 */
	public static boolean displaySingle(AbstractGeometry interaction, AbstractGeometry competition) {
		if (interaction == null)
			throw new IllegalArgumentException("interaction geometry must not be null");
		if (!interaction.isLattice() || competition == null)
			return interaction.isSingle();
		GeometryType interactionType = interaction.getType();
		GeometryType competitionType = competition.getType();
		return competitionType == interactionType
				|| (interactionType.isSquareLattice() && competitionType.isSquareLattice());
	}

	/**
	 * Get the CLI specification string that configured this geometry.
	 * 
	 * @return the CLI specification string that configured this geometry, or
	 *         {@code null}
	 */
	public String getSpecs() {
		return specs;
	}

	/**
	 * Get the canonical CLI string that created this geometry (if available).
	 *
	 * @return the canonical CLI specification string, or {@code null}
	 */
	public String getCLI() {
		return cli;
	}

	/**
	 * Get the canonical, re-parseable command line argument for this geometry,
	 * with the key separated from its specification by a single space, e.g.
	 * {@code "N 4f"}, rather than either the fully fused {@link #getCLI()} form
	 * ({@code "N4f"}) or the original, possibly whitespace-scattered, input
	 * ({@code "N 4 f"}). Keeping the key on its own isolates it as a single
	 * token for the generic {@link CLOption} argument report, so a
	 * comma-separated specification (e.g. hierarchical geometry level sizes)
	 * round-trips as a single, correctly comma-joined item instead of being
	 * torn apart by a key fused to its first element.
	 *
	 * @return the key and specification, separated by a single space if a
	 *         specification is present
	 */
	public String getCLOArg() {
		return specs == null || specs.isEmpty() ? type.getKey() : type.getKey() + " " + specs;
	}

	/**
	 * Parse geometry-specific CLI options.
	 *
	 * @param spec the argument string without the geometry key
	 * @return {@code true} if parsing succeeded, {@code false} if invalid
	 */
	boolean parse(String spec) {
		if (spec == null || spec.isEmpty())
			return true;
		warn("geometry '" + type + "' does not accept parameters - ignoring '" + spec + "'");
		return false;
	}

	/**
	 * Re-parse the stored specification string.
	 *
	 * @return {@code true} if parsing succeeded
	 */
	public boolean parse() {
		return parse(specs);
	}

	/**
	 * Parse the requested connectivity from the geometry specification. Because
	 * the specification is retained in {@link #specs}, the requested connectivity
	 * can be recovered after {@link #connectivity} was limited, e.g. by the size
	 * of the geometry.
	 *
	 * The connectivity is the first entry of the specification, followed by
	 * optional geometry specific parameters separated by
	 * {@value CLOParser#VECTOR_DELIMITER}.
	 *
	 * @param spec the geometry specification without the key
	 * @return the requested connectivity, at least {@code 2}, or {@code 2} if
	 *         {@code spec} is empty or invalid
	 */
	protected static double parseConnectivity(String spec) {
		double[] values = CLOParser.parseVector(spec);
		return values.length == 0 ? 2.0 : Math.max(2.0, values[0]);
	}

	/**
	 * Set the size of the network.
	 *
	 * @param size the desired number of nodes
	 * @return {@code true} if the size changed (requiring a reset)
	 */
	public boolean setSize(int size) {
		if (size <= 0 || this.size == size)
			return false;
		this.size = size;
		return true;
	}

	/**
	 * Report the current number of nodes contained in the geometry.
	 * 
	 * @return the number of nodes in the network
	 */
	public int getSize() {
		return size;
	}

	/**
	 * Convenience helper to check the geometry type.
	 *
	 * @param type the type to compare to
	 * @return {@code true} if {@link #getType()} matches {@code type}
	 */
	public boolean isType(GeometryType type) {
		return getType() == type;
	}

	/**
	 * Sets the probability for rewiring existing links.
	 *
	 * @param probability rewiring probability
	 */
	public void setRewire(double probability) {
		pRewire = probability;
	}

	/**
	 * Get the probability used when rewiring existing links.
	 * 
	 * @return the rewiring probability
	 */
	public double getRewire() {
		return pRewire;
	}

	/**
	 * Sets whether rewiring preserves the degrees of all nodes.
	 *
	 * @param fixed {@code true} to preserve degrees, {@code false} for rewiring
	 *              following Watts and Strogatz (1998)
	 *
	 * @see #rewire()
	 */
	public void setRewireFixed(boolean fixed) {
		isRewireFixed = fixed;
	}

	/**
	 * Check whether rewiring preserves the degrees of all nodes.
	 *
	 * @return {@code true} if rewiring preserves degrees
	 *
	 * @see #rewire()
	 */
	public boolean isRewireFixed() {
		return isRewireFixed;
	}

	/**
	 * Sets the probability for adding links to the network.
	 *
	 * @param probability link-addition probability
	 */
	public void setAddwire(double probability) {
		pAddwire = probability;
	}

	/**
	 * Get the probability used when adding new links.
	 * 
	 * @return the link-addition probability
	 */
	public double getAddwire() {
		return pAddwire;
	}

	/**
	 * Check if the geometry was modified by rewiring.
	 * 
	 * @return {@code true} if the geometry has been rewired.
	 */
	public boolean isRewired() {
		return isRewired;
	}

	/**
	 * Sets whether a single geometry is used for both interaction and competition
	 * graphs.
	 *
	 * @param single {@code true} if both graphs are identical
	 */
	public void setSingle(boolean single) {
		isSingle = single;
	}

	/**
	 * Check if a single geometry suffices for interaction and competition
	 * structures.
	 * 
	 * @return {@code true} if a single geometry suffices for interaction and
	 *         competition structures
	 */
	public boolean isSingle() {
		return isSingle;
	}

	/**
	 * Get the connectivity, i.e. the (average) number of interaction partners.
	 * For structures without a connectivity parameter this is the average
	 * out-degree of the realized structure, see {@link GeometryFeatures#avgOut},
	 * which equals the average in-degree, or {@code -1} if the structure is not
	 * yet initialized.
	 *
	 * @return the connectivity
	 *
	 * @see #connectivity
	 */
	public double getConnectivity() {
		if (connectivity >= 0.0 || !isValid)
			return connectivity;
		return getFeatures().avgOut;
	}

	/**
	 * Check whether all links are undirected.
	 * 
	 * @return {@code true} if this geometry is undirected.
	 */
	public boolean isUndirected() {
		return isUndirected;
	}

	/**
	 * Check whether the geometry is regular (all nodes share the same degree).
	 * 
	 * @return {@code true} if this geometry is regular (all nodes have identical
	 *         degree).
	 */
	public boolean isRegular() {
		return isRegular;
	}

	/**
	 * Validate geometry parameters and adjust infeasible settings.
	 *
	 * @return {@code true} if adjustments require a reset
	 */
	public final boolean check() {
		boolean doReset = setSize(feasibleSize(size));
		doReset |= checkSettings();
		validateRewiring();
		if (doReset)
			isValid = false;
		alloc();
		return doReset;
	}

	/**
	 * Determine the size of this geometry that is closest to the requested size.
	 * This is the only place where geometries impose restrictions on their size,
	 * e.g. lattices require square numbers of nodes or named graphs a fixed number
	 * of nodes. By default any size is feasible.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Must neither change the geometry nor log warnings. Warnings about
	 * adjusted sizes are up to the caller, which knows whether the size was
	 * actually requested.</li>
	 * <li>Feasible sizes must map to themselves, i.e.
	 * {@code feasibleSize(feasibleSize(n)) == feasibleSize(n)}.</li>
	 * <li>Called by {@link #check()} before {@link #checkSettings()}, which hence
	 * sees a feasible size.</li>
	 * </ol>
	 *
	 * @param request the requested size
	 * @return the feasible size closest to {@code request}
	 *
	 * @see #commonSize(AbstractGeometry, int)
	 */
	protected int feasibleSize(int request) {
		return request;
	}

	/**
	 * Describe the restrictions on the size of this geometry for warnings about
	 * adjusted sizes, e.g. {@code "integer square size"}, see
	 * {@link #feasibleSize(int)}.
	 *
	 * @return the description of the size requirement or {@code null} if none
	 */
	public String getSizeRequirement() {
		return null;
	}

	/**
	 * Report an adjusted size {@code size} in a warning message, including the
	 * size requirement if available, see {@link #getSizeRequirement()}.
	 *
	 * @param size the adjusted size
	 * @param what the quantity that was adjusted, e.g. {@code "size"}
	 * @return the warning message
	 */
	public String describeSizeAdjustment(int size, String what) {
		String requirement = getSizeRequirement();
		return getLabel() + "requires " + (requirement == null ? "" : requirement + " - using ") + what + " " + size
				+ "!";
	}

	/**
	 * Apply {@link #checkSettings()} to a copy of the configuration with size
	 * {@code request} and discard its warnings. Useful for geometries whose size
	 * restrictions cannot be determined independently of their other settings.
	 * Neither changes this geometry nor logs warnings.
	 *
	 * @param request the requested size
	 * @return the checked copy of the configuration
	 *
	 * @see #feasibleSize(int)
	 */
	protected final AbstractGeometry checkedCopy(int request) {
		AbstractGeometry probe = cloneConfig();
		probe.deferredWarnings = new ArrayList<>();
		probe.size = request;
		probe.checkSettings();
		return probe;
	}

	/**
	 * Hook for subclasses to implement geometry specific checks. The size of the
	 * geometry is already feasible, see {@link #feasibleSize(int)}.
	 *
	 * @return {@code true} if adjustments require a reset
	 */
	protected boolean checkSettings() {
		return false;
	}

	/**
	 * Ensure rewiring parameters are feasible for the current connectivity and
	 * adjust them if needed. Skipped for structures without connectivity
	 * parameter, which impose their own restrictions, if any.
	 */
	private void validateRewiring() {
		// structures without connectivity parameter impose their own restrictions
		if (pRewire <= 0.0 || connectivity < 0.0)
			return;
		int rounded = (int) (connectivity + 1e-6);
		String k = Formatter.format(connectivity, 2);
		if (rounded < 2) {
			warn("rewiring needs higher connectivity (should be >3 instead of " + k + ") - ignored");
			pRewire = 0.0;
		} else if (rounded == 2 && isRewireFixed)
			// degree preserving swaps mostly disconnect graphs with connectivity 2
			warn("consider higher connectivity for rewiring with fixed degrees (should be >3 instead of " + k + ")");
		if (connectivity > size - 2) {
			warn("complete graph, rewiring impossible - ignored");
			pRewire = 0.0;
		} else if (connectivity > size / 2) {
			warn("consider lower connectivity for rewiring (" + k + ")");
		}
	}

	/**
	 * Log a warning message using the geometry-conditioned label.
	 *
	 * @param message the message to log
	 */
	protected void warn(String message) {
		if (deferredWarnings != null) {
			deferredWarnings.add(getLabel() + message);
			return;
		}
		engine.logWarning(getLabel() + message);
	}

	/**
	 * Compose a human readable prefix for log messages.
	 *
	 * @return the label to prepend to log output
	 */
	public String getLabel() {
		String label = getName();
		return (label == null || label.isEmpty() ? "" : label + " - ") + type.name() + ": ";
	}

	/**
	 * Allocate the memory necessary to store the network structure. Regular,
	 * undirected geometries with known connectivity get fixed-size link buffers
	 * for every node, while all other geometries start with empty link lists that
	 * grow as needed (see {@link #addLinkAt(int, int)}). Existing storage is
	 * reused.
	 */
	protected void alloc() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before allocating geometry");
		if (in == null || kin == null || out == null || kout == null || in.length != size || kin.length != size
				|| out.length != size || kout.length != size) {
			in = new int[size][];
			out = new int[size][];
			kin = new int[size];
			kout = new int[size];
			isValid = false;
			features = null;
		}
		if (hasFixedLinks()) {
			int k = (int) (connectivity + 0.5);
			for (int i = 0; i < size; i++) {
				if (in[i] == null || in[i].length != k)
					in[i] = new int[k];
				if (out[i] == null || out[i].length != k)
					out[i] = new int[k];
			}
			return;
		}
		for (int i = 0; i < size; i++) {
			if (in[i] == null)
				in[i] = EMPTY_LINKS;
			if (out[i] == null)
				out[i] = EMPTY_LINKS;
		}
	}

	/**
	 * Clear the network structure. Regular, undirected geometries keep their
	 * fixed-size link buffers, all others are reset to empty link lists.
	 */
	protected void clear() {
		alloc();
		if (!hasFixedLinks()) {
			Arrays.fill(in, EMPTY_LINKS);
			Arrays.fill(out, EMPTY_LINKS);
		}
		Arrays.fill(kin, 0);
		Arrays.fill(kout, 0);
		isValid = false;
		features = null;
	}

	/**
	 * Check whether the geometry uses fixed-size link buffers, which applies to
	 * regular, undirected geometries with known connectivity.
	 *
	 * @return {@code true} if every node has a link buffer of size
	 *         {@code connectivity}
	 */
	private boolean hasFixedLinks() {
		return isUndirected && isRegular && connectivity >= 0.0;
	}

	/**
	 * Evaluate geometry. Convenience method to set frequently used quantities such
	 * as {@code minIn, maxOut, avgTot} etc.
	 * 
	 * @return cached or freshly computed {@link GeometryFeatures}
	 */
	public GeometryFeatures getFeatures() {
		if (features == null) {
			if (isType(GeometryType.DYNAMIC))
				return new GeometryFeatures(this);
			features = new GeometryFeatures(this);
		}
		return features;
	}

	/**
	 * Utility method to determine whether a given geometry type is a lattice.
	 * 
	 * @return {@code true} if {@link #getType()} is lattice, {@code false}
	 *         otherwise.
	 */
	public boolean isLattice() {
		return !isRewired && type.isLattice();
	}

	/**
	 * Check if current geometry unique. Only unique geomteries need to be encoded.
	 * 
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Lattices etc. are not unique because they can be identically recreated.
	 * <li>Complete graphs, stars, wheels, etc. are not unique.
	 * <li>All geometries involving random elements are unique.
	 * <li>All rewired geometries are unique.
	 * <li>Hierarchical geometries require recursive checks of uniqueness.
	 * </ol>
	 *
	 * @return {@code true} if geometry is unique
	 */
	public boolean isUnique() {
		return isRewired || type.isUnique();
	}

	/**
	 * Check if graph is connected, i.e. whether all nodes can be reached from node
	 * {@code 0} along outgoing links.
	 *
	 * <h3>Requirements/notes:</h3>
	 * The breadth-first search is iterative and requires \(O(N+L)\) time for
	 * \(N\) nodes and \(L\) links.
	 *
	 * @return {@code true} if graph is connected
	 */
	public boolean isGraphConnected() {
		if (out == null || kout == null || size <= 1)
			return true;
		return countReachable(0, -1) == size;
	}

	/**
	 * Check whether this geometry connects individuals from different populations.
	 * 
	 * @return {@code true} if this geometry links two different populations.
	 */
	public boolean isInterspecies() {
		return isInterspecies;
	}

	/**
	 * Set whether this geometry links different populations.
	 *
	 * @param interspecies {@code true} for inter-species interactions
	 */
	public void setInterspecies(boolean interspecies) {
		this.isInterspecies = interspecies;
	}

	/**
	 * Add/rewire directed and undirected random links.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>By default links are rewired following Watts and Strogatz (1998): each
	 * link is rewired with probability {@code pRewire} by keeping one end and
	 * reconnecting the other to a random node, which changes degrees. For example,
	 * a ring lattice rewired this way results in the original small-world
	 * network.</li>
	 * <li>If {@link #isRewireFixed} is set, rewiring preserves the degrees of all
	 * nodes instead.</li>
	 * </ol>
	 * 
	 * @see #rewireRandom(double)
	 * @see #rewireFixed(double)
	 */
	public void rewire() {
		if (pRewire > 0.0) {
			if (!isRewireFixed)
				rewireRandom(pRewire);
			else
				rewireFixed(pRewire);
			isRegular &= isRewireFixed;
			isRewired = true;
		}
		if (pAddwire > 0.0) {
			addwire();
			isRegular = false;
			isRewired = true;
		}
		if (isUnique())
			reconstructInlinks();
	}

	/**
	 * Draw a node uniformly at random that is neither {@code node} itself nor
	 * one of its (outgoing) neighbours and has at least {@code minIn} incoming
	 * links.
	 *
	 * @param node  the node
	 * @param minIn the minimum number of incoming links
	 * @return the drawn node
	 * @throws IllegalStateException if no such node exists
	 */
	private int drawNonNeighbor(int node, int minIn) {
		return drawNode(node, n -> kin[n] >= minIn && !isNeighborOf(node, n));
	}

	/**
	 * The marks of nodes visited by {@link #countReachable(int, int)}. Nodes
	 * visited
	 * in the current search are marked with {@link #reachStamp}, which avoids
	 * clearing the marks for every search.
	 */
	private int[] reachMarks = null;

	/**
	 * The mark of nodes visited by the current search of
	 * {@link #countReachable(int, int)}.
	 */
	private int reachStamp = 0;

	/**
	 * The queue of nodes to visit in {@link #countReachable(int, int)}.
	 */
	private int[] reachQueue = null;

	/**
	 * Check whether node {@code to} can be reached from node {@code from} along
	 * outgoing links. The breadth-first search stops as soon as {@code to} is
	 * found, which is typically fast if both nodes are close.
	 * <p>
	 * After rewiring a single link {@code from->to} of a (strongly) connected
	 * graph, the graph remains connected if and only if {@code from} can still
	 * reach {@code to}. For undirected graphs this applies to either end of the
	 * link.
	 *
	 * @param from the node to start from
	 * @param to   the node to reach
	 * @return {@code true} if {@code to} is reachable from {@code from}
	 */
	private boolean isReachable(int from, int to) {
		return from == to || countReachable(from, to) < 0;
	}

	/**
	 * Breadth-first search along outgoing links starting at node {@code from}.
	 * The search stops early if node {@code to} is found.
	 *
	 * @param from the node to start from
	 * @param to   the node to look for, or {@code -1} to visit all reachable
	 *             nodes
	 * @return {@code -1} if {@code to} was found, otherwise the number of nodes
	 *         reachable from {@code from}, including {@code from}
	 */
	private int countReachable(int from, int to) {
		if (reachMarks == null || reachMarks.length != size) {
			reachMarks = new int[size];
			reachQueue = new int[size];
			reachStamp = 0;
		}
		if (++reachStamp == Integer.MAX_VALUE) {
			Arrays.fill(reachMarks, 0);
			reachStamp = 1;
		}
		int stamp = reachStamp;
		int head = 0;
		int tail = 0;
		reachQueue[tail++] = from;
		reachMarks[from] = stamp;
		while (head < tail) {
			int node = reachQueue[head++];
			int[] neighs = out[node];
			int k = kout[node];
			for (int i = 0; i < k; i++) {
				int n = neighs[i];
				if (n == to)
					return -1;
				if (reachMarks[n] != stamp) {
					reachMarks[n] = stamp;
					reachQueue[tail++] = n;
				}
			}
		}
		return tail;
	}

	/**
	 * Rewire links following Watts and Strogatz (1998), which changes degrees.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Every link is considered once and rewired with probability
	 * {@code prob}: one end is kept and the other is reconnected to a node drawn
	 * uniformly at random, see {@link #rewireEdgeAt(int, int, int)} and
	 * {@link #rewireLinkAt(int, int, int)}, respectively.</li>
	 * <li>Undirected graphs: each link is owned by its end with the lower index,
	 * which is the end that is kept. For lattices this mostly corresponds to the
	 * original procedure, where nodes keep their links to, e.g., clockwise
	 * neighbours on a ring; only links across periodic boundaries are owned by
	 * the other end. Only the owner rewires a link, hence all owned links still
	 * exist when it is their turn. The number of links is preserved.</li>
	 * <li>Directed graphs: the source is kept and the link is redirected. Hence,
	 * out-degrees are preserved but in-degrees change.</li>
	 * <li>Self-connections and double links are avoided. Nodes that are already
	 * linked to all others are skipped.</li>
	 * <li>Unlike the original procedure, rewiring that disconnects the graph (or
	 * breaks strong connectivity of directed graphs) is reverted, i.e. every node
	 * remains reachable from all others if this holds for the original
	 * graph.</li>
	 * </ol>
	 *
	 * @param prob the probability of rewiring a link
	 */
	private void rewireRandom(double prob) {
		int[][] original = new int[size][];
		for (int a = 0; a < size; a++)
			original[a] = Arrays.copyOf(out[a], kout[a]);
		for (int a = 0; a < size; a++) {
			for (int b : original[a]) {
				if ((isUndirected && b <= a) || rng.random01() >= prob || kout[a] >= size - 1)
					continue;
				int t = drawNonNeighbor(a, 0);
				rewireAt(a, t, b);
				if (!isReachable(a, b))
					// revert rewiring that disconnects the graph
					rewireAt(a, b, t);
			}
		}
	}

	/**
	 * Rewire the link (or edge for undirected graphs) {@code from -> prev} to
	 * {@code from -> to}.
	 *
	 * @param from the node keeping the link
	 * @param to   the new neighbour
	 * @param prev the old neighbour
	 */
	private void rewireAt(int from, int to, int prev) {
		if (isUndirected)
			rewireEdgeAt(from, to, prev);
		else
			rewireLinkAt(from, to, prev);
	}

	/**
	 * Rewire links while preserving the (in- and out-) degrees of all nodes.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Links are rewired until a fraction {@code prob} of the original links is
	 * rewired, i.e. no longer present. Links that return to their original place
	 * no longer count as rewired. The fraction is capped at the level of a random
	 * graph, see {@link #maxRewiredFraction()}, i.e. {@code prob=1} results in a
	 * random graph with the same degrees.</li>
	 * <li>Rewiring stops with a warning if the fraction {@code prob} cannot be
	 * reached within a maximum number of attempts, which may happen e.g. in graphs
	 * with low connectivity. In each attempt a random link is rewired. Rewiring all
	 * {@code nLinks} original links requires on the order of
	 * {@code nLinks log(nLinks)} attempts (coupon collector), which the maximum
	 * exceeds by a comfortable margin.</li>
	 * </ol>
	 *
	 * @param prob the desired fraction of rewired links
	 * 
	 * @see #rewireFixedEdge(int[][], int, long)
	 * @see #rewireFixedLink(int[][], int, long)
	 */
	private void rewireFixed(double prob) {
		int[][] original = copyLinks();
		int nLinks = ArrayMath.norm(kout) / (isUndirected ? 2 : 1);
		int target = (int) Math.floor(Math.min(prob, maxRewiredFraction()) * nLinks + 0.5);
		long maxAttempts = (long) (nLinks * (Math.log(nLinks + 1.0) + 10.0)) + 100L;
		int rewired;
		if (isUndirected)
			rewired = rewireFixedEdge(original, target, maxAttempts);
		else
			rewired = rewireFixedLink(original, target, maxAttempts);
		if (rewired < target)
			warn("rewiring with fixed degrees stopped at fraction "
					+ Formatter.format((double) rewired / nLinks, 3) + " instead of "
					+ Formatter.format(prob, 3) + ".");
	}

	/**
	 * Rewire undirected links while preserving the degrees of all nodes.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Pairs of links swap their ends, see
	 * {@link #swapEdges(int, int, int, int)}, which preserves the degrees of all
	 * nodes.</li>
	 * <li>Swaps that disconnect the graph are reverted and do not count.</li>
	 * </ol>
	 *
	 * @param original    the sorted links of the original graph, see
	 *                    {@link #copyLinks()}
	 * @param target      the desired number of rewired links
	 * @param maxAttempts the maximum number of attempts
	 * @return the number of rewired links
	 */
	private int rewireFixedEdge(int[][] original, int target, long maxAttempts) {
		IntPredicate swappable = n -> kin[n] > 1 && kin[n] != size - 1;
		int rewired = 0;
		for (long attempts = 0; rewired < target && attempts < maxAttempts; attempts++) {
			int first = drawNode(-1, swappable);
			int firstneigh = in[first][rng.random0n(kin[first])];
			int second = drawNode(first, swappable);
			int secondneigh = in[second][rng.random0n(kin[second])];
			if (!swapEdges(first, firstneigh, second, secondneigh))
				continue;
			if (!isGraphConnected()) {
				// revert swap that disconnects the graph
				swapEdges(first, secondneigh, second, firstneigh);
				continue;
			}
			rewired += isLinked(original, first, firstneigh) + isLinked(original, second, secondneigh)
					- isLinked(original, first, secondneigh) - isLinked(original, second, firstneigh);
		}
		return rewired;
	}

	/**
	 * Rewire directed links while preserving the in- and out-degrees of all nodes.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Only undirected graphs are guaranteed to remain connected.</li>
	 * <li>Resulting graph is obviously directed (even if original was
	 * undirected).</li>
	 * <li>Links are rewired in chains: redirecting a link to node {@code to}
	 * leaves {@code to} with one inlink too many, hence another inlink of
	 * {@code to} is redirected next, and so on. Chains end when they return to
	 * their first node or are closed by redirecting a link to it. Closing the last
	 * chain may change the number of rewired links by one.</li>
	 * </ol>
	 *
	 * @param original    the sorted links of the original graph, see
	 *                    {@link #copyLinks()}
	 * @param target      the desired number of rewired links
	 * @param maxAttempts the maximum number of attempts
	 * @return the number of rewired links
	 */
	private int rewireFixedLink(int[][] original, int target, long maxAttempts) {
		int rewired = 0;
		int last = -1;
		int from = -1;
		int to = -1;
		for (long attempts = 0; rewired < target && attempts < maxAttempts; attempts++) {
			int prev = to;
			if (to == last) {
				// start new chain: node 'last' loses an inlink
				prev = to = last = drawNode(-1, n -> kin[n] > 0 && kin[n] < size - 1);
				from = in[last][rng.random0n(kin[last])];
				if (kout[from] == size - 1)
					continue; // already linked to everybody else
			} else
				from = drawChainSource(prev, from);
			to = drawNonNeighbor(from, 1);
			rewireLinkAt(from, to, prev);
			rewired += isLinked(original, from, prev) - isLinked(original, from, to);
		}
		// close chain: node 'to' has one inlink too many and node 'last' one too few;
		// redirect an inlink of 'to' that is neither from 'last' (no self-connections)
		// nor from a node that already links to 'last' (no double links), or else
		// continue the chain
		int sink = last;
		while (to != sink) {
			int prev = to;
			int src = pickAmong(in[prev], kin[prev], n -> n != sink && !isNeighborOf(n, sink));
			if (src >= 0) {
				rewireLinkAt(src, sink, prev);
				break;
			}
			from = drawChainSource(prev, from);
			to = drawNonNeighbor(from, 1);
			rewireLinkAt(from, to, prev);
		}
		return rewired;
	}

	/**
	 * Copy the links of all nodes. The copies of the outgoing links of each node
	 * are sorted to permit binary searches, see
	 * {@link #isLinked(int[][], int, int)}.
	 *
	 * @return the sorted outgoing links of all nodes
	 */
	private int[][] copyLinks() {
		int[][] links = new int[size][];
		for (int a = 0; a < size; a++) {
			links[a] = Arrays.copyOf(out[a], kout[a]);
			Arrays.sort(links[a]);
		}
		return links;
	}

	/**
	 * Check whether the link {@code from -> to} is present in {@code links}.
	 *
	 * @param links the sorted outgoing links of all nodes, see {@link #copyLinks()}
	 * @param from  the source of the link
	 * @param to    the destination of the link
	 * @return {@code 1} if the link is present and {@code 0} otherwise
	 */
	private static int isLinked(int[][] links, int from, int to) {
		return Arrays.binarySearch(links[from], to) >= 0 ? 1 : 0;
	}

	/**
	 * Get the maximum fraction of rewired links for rewiring with fixed degrees.
	 * Even in a random graph with the same degrees some of the original links are
	 * present by chance: the link {@code a -> b} exists with probability
	 * \(k^\text{out}_a k^\text{in}_b / L\), where \(L\) denotes the number of
	 * (directed) links. Averaged over all original links this yields the expected
	 * fraction of original links that are present in a random graph. Rewiring
	 * cannot reliably exceed the remaining fraction, which is approximately
	 * \(1-k/N\) for regular graphs with degree \(k\) and \(N\) nodes. The same
	 * holds for undirected graphs, where each link counts in both directions.
	 *
	 * @return the maximum fraction of rewired links
	 */
	private double maxRewiredFraction() {
		double nLinks = 0.0;
		double present = 0.0;
		for (int a = 0; a < size; a++) {
			int ka = kout[a];
			nLinks += ka;
			int[] neighs = out[a];
			for (int i = 0; i < ka; i++)
				present += (double) ka * kin[neighs[i]];
		}
		if (nLinks <= 0.0)
			return 0.0;
		return 1.0 - present / (nLinks * nLinks);
	}

	/**
	 * Utility method to swap edges (undirected links) between nodes: change link
	 * {@code a-an} to {@code a-bn} and {@code b-bn} to {@code b-an}.
	 *
	 * <h3>Requirements/notes:</h3>
	 * Equivalent to invoking {@code rewireEdgeAt(a, bn, an);} followed by
	 * {@code rewireEdgeAt(b, an, bn);} but avoids the additional allocations of
	 * those helper methods.
	 *
	 * @param a  the first node
	 * @param an the neighbour of {@code a} to replace
	 * @param b  the second node
	 * @param bn the neighbour of {@code b} to replace
	 * @return {@code true} if the swap succeeded
	 */
	boolean swapEdges(int a, int an, int b, int bn) {
		if (a == bn || b == an || an == bn || isNeighborOf(a, bn) || isNeighborOf(b, an))
			return false;
		swapNeighbor(a, an, bn);
		swapNeighbor(b, bn, an);
		swapNeighbor(an, a, b);
		swapNeighbor(bn, b, a);
		return true;
	}

	/**
	 * Utility method to replace neighbour {@code prev} of {@code node} by
	 * {@code next} in both, the outgoing and incoming links of {@code node}.
	 * Assumes that {@code prev} is present in both lists.
	 *
	 * @param node the node whose neighbourhood changes
	 * @param prev the neighbour to replace
	 * @param next the new neighbour
	 */
	private void swapNeighbor(int node, int prev, int next) {
		out[node][indexOf(out[node], kout[node], prev)] = next;
		in[node][indexOf(in[node], kin[node], prev)] = next;
	}

	/**
	 * Add random links (or edges for undirected graphs).
	 *
	 * <h3>Requirements/notes:</h3>
	 * The number of links added is \(N_\text{add}=N_\text{links}
	 * p_\text{add}\). Self-connections and double links are avoided.
	 */
	private void addwire() {
		int nLinks = (int) Math.floor(getFeatures().avgOut * size * pAddwire / (isUndirected ? 2.0 : 1.0) + 0.5);
		while (nLinks > 0) {
			int from = rng.random0n(size);
			int to = randomNode(from);
			if (isNeighborOf(from, to))
				continue;
			if (isUndirected)
				addEdgeAt(from, to);
			else
				addLinkAt(from, to);
			nLinks--;
		}
	}

	/**
	 * Draw the source of the next link in a chain of directed rewirings. Node
	 * {@code to} just received the new link from {@code newest} and the source is
	 * drawn uniformly at random among its other inlinks, excluding nodes that are
	 * already linked to all others. Only if no such inlink exists is
	 * {@code newest} returned.
	 *
	 * @param to     the node with an excess inlink
	 * @param newest the source of the link that {@code to} just received
	 * @return the source of the link to rewire next
	 * @throws IllegalStateException if all sources are linked to all others
	 */
	private int drawChainSource(int to, int newest) {
		int selected = pickAmong(in[to], kin[to], n -> n != newest && kout[n] < size - 1);
		if (selected >= 0)
			return selected;
		if (kout[newest] < size - 1)
			return newest;
		throw new IllegalStateException("Rewiring troubles - giving up...");
	}

	/**
	 * Draw a node, other than {@code exclude}, that satisfies {@code ok}. Cheap
	 * random draws are tried first; most nodes are usually eligible, so this
	 * almost always succeeds in O(1) and avoids the O(size) scan of
	 * {@link #pickAmong(int[], int, IntPredicate)}. Draws are
	 * with replacement, so 'size' attempts alone can still miss a rare eligible
	 * node too often for small networks (e.g. 25% miss chance for size=2 with a
	 * single eligible node); 8 is a cheap floor that keeps that miss chance well
	 * under 1%.
	 *
	 * @param exclude the node to exclude or {@code -1} to consider all nodes
	 * @param ok      the condition the node must satisfy
	 * @return the eligible node
	 * @throws IllegalStateException if no eligible node exists
	 */
	private int drawNode(int exclude, IntPredicate ok) {
		for (int i = Math.max(8, size); i > 0; i--) {
			int candidate = randomNode(exclude);
			if (ok.test(candidate))
				return candidate;
		}
		int selected = pickAmong(null, size, n -> n != exclude && ok.test(n));
		if (selected >= 0)
			return selected;
		throw new IllegalStateException("No feasible node for rewiring.");
	}

	/**
	 * Draw a node uniformly at random, excluding node {@code exclude}.
	 *
	 * @param exclude the node to exclude or {@code -1} to consider all nodes
	 * @return the random node
	 */
	private int randomNode(int exclude) {
		if (exclude < 0)
			return rng.random0n(size);
		int node = rng.random0n(size - 1);
		return node >= exclude ? node + 1 : node;
	}

	/**
	 * Pick one of the first {@code n} {@code candidates} that satisfy {@code ok}
	 * uniformly at random (reservoir sampling).
	 *
	 * @param candidates the candidate nodes or {@code null} for nodes
	 *                   {@code 0,...,n-1}
	 * @param n          the number of candidates
	 * @param ok         the condition the candidate must satisfy
	 * @return the selected node or {@code -1} if no candidate is eligible
	 */
	private int pickAmong(int[] candidates, int n, IntPredicate ok) {
		int selected = -1;
		int seen = 0;
		for (int i = 0; i < n; i++) {
			int candidate = candidates == null ? i : candidates[i];
			if (ok.test(candidate) && rng.random0n(++seen) == 0)
				selected = candidate;
		}
		return selected;
	}

	/**
	 * Add edge (undirected link) by inserting a pair of directed links.
	 *
	 * @param nodea the index of the first node
	 * @param nodeb the index of the second node
	 */
	public void addEdgeAt(int nodea, int nodeb) {
		addLinkAt(nodea, nodeb);
		addLinkAt(nodeb, nodea);
	}

	/**
	 * Add a directed link from {@code from} to {@code to}, allocating storage as
	 * needed.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Allocates additional memory for adjacency lists as needed.</li>
	 * <li>Outgoing links are appended. Incoming links are appended for undirected
	 * graphs but inserted in ascending order for directed graphs, which keeps
	 * them in canonical order (see {@link #reconstructInlinks()}).</li>
	 * <li>Marks the geometry as requiring recomputation of statistics (via
	 * {@link #getFeatures()}) before cached values are used again.</li>
	 * </ol>
	 *
	 * @param from the source node index
	 * @param to   the destination node index
	 */
	public void addLinkAt(int from, int to) {
		reserve(out, from, kout[from])[kout[from]++] = to;
		int[] mem = reserve(in, to, kin[to]);
		int ki = kin[to];
		int pos = ki;
		if (!isUndirected) {
			// insertion point; duplicate links (e.g. in dynamical networks) are
			// inserted next to the existing one
			pos = Arrays.binarySearch(mem, 0, ki, from);
			if (pos < 0)
				pos = -pos - 1;
			System.arraycopy(mem, pos, mem, pos + 1, ki - pos);
		}
		mem[pos] = from;
		kin[to]++;
		features = null;
	}

	/**
	 * Utility method to ensure that the links of {@code node} can hold at least
	 * {@code k+1} entries. If necessary, the backing array is enlarged.
	 *
	 * @param links the array of links
	 * @param node  the index of the node
	 * @param k     the number of links of {@code node}
	 * @return the (possibly enlarged) links of {@code node}
	 */
	private static int[] reserve(int[][] links, int node, int k) {
		if (links[node].length <= k)
			links[node] = Arrays.copyOf(links[node], links[node].length + 10);
		return links[node];
	}

	/**
	 * Remove edge (undirected link) from {@code nodea} to {@code nodeb}. The
	 * convenience method simply removes the directed link in both directions.
	 *
	 * @param nodea the index of the first node
	 * @param nodeb the index of the second node
	 */
	public void removeEdgeAt(int nodea, int nodeb) {
		removeLinkAt(nodea, nodeb);
		removeLinkAt(nodeb, nodea);
	}

	/**
	 * Remove a directed link from node {@code from} to node {@code to}. Statistics
	 * are not updated immediately; call {@link #getFeatures()} afterwards if fresh
	 * metrics are required.
	 *
	 * @param from the index of the first node
	 * @param to   the index of the second node
	 */
	public void removeLinkAt(int from, int to) {
		removeEntry(in, kin, to, from);
		removeEntry(out, kout, from, to);
	}

	/**
	 * Remove all outgoing links from node {@code idx}. Memory is retained for
	 * potential reuse.
	 * 
	 * @param idx the index of the node whose outgoing links should be removed
	 */
	public void clearLinksFrom(int idx) {
		int len = kout[idx];
		int[] neigh = out[idx];
		for (int i = 0; i < len; i++)
			removeEntry(in, kin, neigh[i], idx);
		kout[idx] = 0;
		features = null;
	}

	/**
	 * Remove all incoming links to node {@code idx}. Memory is retained for
	 * potential reuse.
	 * 
	 * @param idx the index of the node whose incoming links should be removed
	 */
	public void clearLinksTo(int idx) {
		int len = kin[idx];
		int[] neigh = in[idx];
		for (int i = 0; i < len; i++)
			removeEntry(out, kout, neigh[i], idx);
		kin[idx] = 0;
		features = null;
	}

	/**
	 * Utility method to remove the first occurrence of {@code entry} from the
	 * links of {@code node}. Does not shrink the backing arrays.
	 *
	 * @param links  the array of (incoming or outgoing) links
	 * @param degree the array of (in- or out-) degrees
	 * @param node   the index of the node
	 * @param entry  the neighbour to remove
	 */
	private void removeEntry(int[][] links, int[] degree, int node, int entry) {
		int[] mem = links[node];
		int i = indexOf(mem, degree[node], entry);
		if (i < 0)
			return;
		System.arraycopy(mem, i + 1, mem, i, --degree[node] - i);
		features = null;
	}

	/**
	 * Rewire a directed link so that an edge formerly connecting {@code from} to
	 * {@code prev} now connects to {@code to}. Statistics are not updated until
	 * {@link #getFeatures()} is called to recompute them.
	 *
	 * @param from the node whose outgoing link should change
	 * @param to   the new neighbour
	 * @param prev the previous neighbour to disconnect
	 */
	public void rewireLinkAt(int from, int to, int prev) {
		removeLinkAt(from, prev);
		addLinkAt(from, to);
	}

	/**
	 * Rewire an undirected edge so that an edge formerly connecting {@code focal}
	 * and {@code oldneigh} now connects {@code focal} and {@code newneigh}. The
	 * degree of {@code focal} is unchanged, while {@code oldneigh} loses and
	 * {@code newneigh} gains one neighbour. Hence, the geometry is no longer
	 * regular and is marked as rewired, see {@link #isRegular()} and
	 * {@link #isRewired()}. Statistics are not updated until
	 * {@link #getFeatures()} is called to recompute them.
	 * <p>
	 * <strong>Note:</strong> the caller must ensure that {@code focal} and
	 * {@code oldneigh} are connected, and that {@code newneigh} differs from
	 * {@code focal} and is not yet a neighbour of {@code focal}, see
	 * {@link #isNeighborOf(int, int)}. Otherwise the graph ends up with
	 * self-loops or double links.
	 *
	 * @param focal    the node whose neighbour should change
	 * @param newneigh the new neighbour
	 * @param oldneigh the previous neighbour to disconnect
	 */
	public void rewireEdgeAt(int focal, int newneigh, int oldneigh) {
		removeEdgeAt(focal, oldneigh);
		addEdgeAt(focal, newneigh);
		isRegular = false;
		isRewired = true;
	}

	/**
	 * Check whether {@code check} is currently a neighbour of {@code focal}.
	 *
	 * @param focal the node whose adjacency list to scan
	 * @param check the node to test for adjacency
	 * @return {@code true} if {@code check} occurs among {@code focal}'s outgoing
	 *         links
	 */
	public boolean isNeighborOf(int focal, int check) {
		return out != null && indexOf(out[focal], kout[focal], check) >= 0;
	}

	/**
	 * Utility method to find {@code value} among the first {@code k} entries of
	 * {@code links}.
	 *
	 * @param links the array of links
	 * @param k     the number of links
	 * @param value the entry to find
	 * @return the index of the first occurrence of {@code value} or {@code -1} if
	 *         not found
	 */
	private static int indexOf(int[] links, int k, int value) {
		for (int i = 0; i < k; i++)
			if (links[i] == value)
				return i;
		return -1;
	}

	/**
	 * Initialise the geometry.
	 */
	public abstract void init();

	/**
	 * Get the usage description for the command line option
	 * <code>--geometry</code>.
	 * 
	 * @return the usage description
	 */
	public String usage() {
		CLOption clo = engine.getModule().cloGeometry;
		boolean fixedBoundariesAvailable = (clo.isValidKey(GeometryType.LINEAR) || clo.isValidKey(GeometryType.SQUARE)
				|| clo.isValidKey(GeometryType.CUBE)
				|| clo.isValidKey(GeometryType.HEXAGONAL) || clo.isValidKey(GeometryType.TRIANGULAR));
		return "--geometry <>   geometry " //
				+ (engine.getModel().isIBS() ? "- interaction==competition\n" : "\n") //
				+ "      argument: <g><k>" //
				+ (fixedBoundariesAvailable ? "[f|F]" : "") + " (g type, k neighbours)\n" //
				+ clo.getDescriptionKey() + "\n      further specifications:" //
				+ (fixedBoundariesAvailable ? "\n           f|F: fixed lattice boundaries (default periodic)" : "");
	}

	/**
	 * Check consistency of links.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Self connections are unacceptable.
	 * <li>Double links between nodes are unacceptable.
	 * <li>For undirected networks every outgoing link must correspond to an
	 * incoming link.
	 * </ol>
	 * 
	 * @return {@code true} if no inconsistencies found
	 */
	// non-short-circuit '&' is intentional: all checks must run to report all
	// issues
	@SuppressWarnings("java:S2178")
	public boolean checkConsistency() {
		boolean ok = checkNodes("multiple in-connections", i -> isSimple(i, in[i], kin[i], "in"))
				& checkNodes("multiple out-connections", i -> isSimple(i, out[i], kout[i], "out"))
				& checkNodes("consistency of in-, out-connections", i -> isMutual(i, out, kout, in, kin, "out"));
		if (!isInterspecies)
			ok &= checkNodes("self-connections",
					i -> hasNoLoop(i, out[i], kout[i], "out") & hasNoLoop(i, in[i], kin[i], "in"));
		if (isRegular) {
			GeometryFeatures f = getFeatures();
			ok &= checkNodes("regularity",
					i -> hasDegree(i, kout[i], f.minOut, "out") & hasDegree(i, kin[i], f.minIn, "in"));
		}
		if (isUndirected)
			ok &= checkNodes("undirected structure",
					i -> isMutual(i, out, kout, out, kout, "out") & isMutual(i, in, kin, in, kin, "in"));
		return ok;
	}

	/**
	 * Utility method to apply the consistency check {@code test} to all nodes and
	 * log the result.
	 *
	 * @param what the description of the check
	 * @param test the check of a single node, which logs any issues
	 * @return {@code true} if all nodes pass the check
	 */
	private boolean checkNodes(String what, IntPredicate test) {
		engine.logMessage("Checking " + what + "... ");
		boolean ok = true;
		for (int i = 0; i < size; i++)
			ok &= test.test(i);
		String label = Character.toUpperCase(what.charAt(0)) + what.substring(1) + " check:";
		if (ok)
			engine.logMessage(label + " pass");
		else
			engine.logWarning(label + " failed!");
		return ok;
	}

	/**
	 * Check that node {@code node} has no double links.
	 *
	 * @param node  the index of the node
	 * @param links the links of {@code node}
	 * @param k     the number of links
	 * @param dir   the direction of the links for reporting
	 * @return {@code true} if no double links found
	 */
	private boolean isSimple(int node, int[] links, int k, String dir) {
		boolean ok = true;
		for (int j = 0; j < k; j++)
			for (int n = j + 1; n < k; n++)
				if (links[n] == links[j]) {
					ok = false;
					logNodeIssue(node, "has double " + dir + "-connection with node " + links[j]);
				}
		return ok;
	}

	/**
	 * Check that node {@code node} has no links to itself.
	 *
	 * @param node  the index of the node
	 * @param links the links of {@code node}
	 * @param k     the number of links
	 * @param dir   the direction of the links for reporting
	 * @return {@code true} if no self-connections found
	 */
	private boolean hasNoLoop(int node, int[] links, int k, String dir) {
		if (indexOf(links, k, node) < 0)
			return true;
		logNodeIssue(node, "has loop in '" + dir + "'-connections");
		return false;
	}

	/**
	 * Check that node {@code node} has the expected number of links.
	 *
	 * @param node     the index of the node
	 * @param k        the number of links
	 * @param expected the expected number of links
	 * @param dir      the direction of the links for reporting
	 * @return {@code true} if {@code k == expected}
	 */
	private boolean hasDegree(int node, int k, int expected, String dir) {
		if (k == expected)
			return true;
		logNodeIssue(node, "has wrong '" + dir + "'-link count - " + k + " instead of " + expected);
		return false;
	}

	/**
	 * Check that every link of node {@code node} in {@code links} has a matching
	 * link back to {@code node} in {@code back}.
	 *
	 * @param node    the index of the node
	 * @param links   the links of all nodes
	 * @param degree  the number of links of all nodes
	 * @param back    the links of all nodes that must contain the reverse links
	 * @param bdegree the number of links in {@code back}
	 * @param dir     the direction of the links for reporting
	 * @return {@code true} if all reverse links found
	 */
	private boolean isMutual(int node, int[][] links, int[] degree, int[][] back, int[] bdegree, String dir) {
		boolean ok = true;
		for (int j = 0; j < degree[node]; j++) {
			int target = links[node][j];
			if (indexOf(back[target], bdegree[target], node) < 0) {
				ok = false;
				logNodeIssue(node, "has '" + dir + "'-link to node " + target + ", but not vice versa");
			}
		}
		return ok;
	}

	/**
	 * Log an issue with node {@code node}.
	 *
	 * @param node    the index of the node
	 * @param message the description of the issue
	 */
	private void logNodeIssue(int node, String message) {
		engine.logWarning("Node " + node + " " + message);
	}

	/**
	 * Clone geometry.
	 * 
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Overrides {@link java.lang.Object#clone() clone()} in
	 * {@link java.lang.Object} but conflicts with GWT's aversion to
	 * clone()ing...</li>
	 * <li>Remove <code>@SuppressWarnings("all")</code> to ensure that no other
	 * issues crept in when modifying method.</li>
	 * </ol>
	 * 
	 * @return clone of geometry
	 */
	// @Override
	@SuppressWarnings("all")
	public final AbstractGeometry clone() {
		AbstractGeometry clone = cloneConfig();
		clone.kin = kin == null ? null : kin.clone();
		clone.kout = kout == null ? null : kout.clone();
		clone.in = in == null ? null : deepCopy(in);
		clone.out = out == null ? null : deepCopy(out);
		return clone;
	}

	/**
	 * Utility method to create a deep copy of the links {@code links}.
	 *
	 * @param links the links to copy
	 * @return the copy of the links
	 */
	private static int[][] deepCopy(int[][] links) {
		int[][] copy = new int[links.length][];
		for (int i = 0; i < links.length; i++)
			copy[i] = links[i].clone();
		return copy;
	}

	/**
	 * Clone geometry configuration/parameters but not the (potentially large)
	 * adjacency structure. Subclasses with additional parameters must override
	 * this method to also copy those. Used by {@link #clone()} as well as
	 * {@link #updateSize(int)}, which only needs {@link #similar(AbstractGeometry)}
	 * and hence no adjacency structure.
	 *
	 * @return clone of geometry configuration, without {@code kin}/{@code
	 *         kout}/{@code in}/{@code out}
	 */
	protected AbstractGeometry cloneConfig() {
		AbstractGeometry clone = AbstractGeometry.create(engine, type);
		clone.specs = specs;
		clone.cli = cli;
		clone.name = name;
		clone.size = size;
		clone.type = type;
		clone.features = features == null ? null : new GeometryFeatures(features);
		clone.connectivity = connectivity;
		clone.pRewire = pRewire;
		clone.isRewireFixed = isRewireFixed;
		clone.pAddwire = pAddwire;
		clone.isUndirected = isUndirected;
		clone.isRewired = isRewired;
		clone.isInterspecies = isInterspecies;
		clone.isSingle = isSingle;
		clone.isRegular = isRegular;
		clone.isValid = isValid;
		clone.derivedId = derivedId;
		return clone;
	}

	/**
	 * Update this geometry to the requested size if this changes its effective
	 * structure, see {@link #updateSize(int, double, boolean, double)}.
	 *
	 * @param request the requested size
	 * @return {@code true} if the geometry changed and a reset is required
	 */
	public boolean updateSize(int request) {
		return updateSize(request, pRewire, isRewireFixed, pAddwire);
	}

	/**
	 * Update this geometry to the requested size and probabilities for rewiring
	 * and adding links if this changes its effective structure.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>{@link #check()} reports every adjustment of the requested settings,
	 * including rounding the size to the one the geometry already has, or
	 * rejecting rewiring or adding links again. Neither requires a reset nor
	 * invalidates the network. Hence, the configurations before and after are
	 * compared instead, which requires that the probabilities are set together
	 * with the size.</li>
	 * <li>The size is adjusted to the closest feasible size, see
	 * {@link #feasibleSize(int)}, without warning. Reporting adjusted sizes is up
	 * to the caller.</li>
	 * <li>Other warnings are not repeated for the same request, regardless of the
	 * requested size. In particular, re-applying the same options does not repeat
	 * them.</li>
	 * </ol>
	 *
	 * @param request the requested size
	 * @param rewire  the requested probability for rewiring links
	 * @param fixed   {@code true} if rewiring preserves degrees
	 * @param addwire the requested probability for adding links
	 * @return {@code true} if the geometry changed and a reset is required
	 *
	 * @see #similar(AbstractGeometry)
	 */
	public boolean updateSize(int request, double rewire, boolean fixed, double addwire) {
		AbstractGeometry previous = cloneConfig();
		setSize(request);
		setRewire(rewire);
		setRewireFixed(fixed);
		setAddwire(addwire);
		String requested = getCLOArg() + "|" + pRewire + "|" + isRewireFixed + "|" + pAddwire + "|"
				+ isInterspecies;
		deferredWarnings = new ArrayList<>();
		try {
			check();
		} finally {
			List<String> warnings = deferredWarnings;
			deferredWarnings = null;
			if (!warnings.isEmpty() && !(requested.equals(warnedRequest) && warnings.equals(warned))) {
				for (String warning : warnings)
					engine.logWarning(warning);
				warnedRequest = requested;
				warned = warnings;
			}
		}
		if (!previous.similar(this))
			return true;
		isValid = previous.isValid;
		return false;
	}

	/**
	 * Check whether both this and the {@code other} geometry support
	 * {@code size} without adjustments.
	 *
	 * @param other the other geometry
	 * @param size  the size to check
	 * @return {@code true} if both geometries support the size
	 */
	private boolean isCommonSize(AbstractGeometry other, int size) {
		return feasibleSize(size) == size && other.feasibleSize(size) == size;
	}

	/**
	 * Find a size that is feasible for this and the {@code other} geometry, see
	 * {@link #feasibleSize(int)}. Prefers the size that results from adjusting the
	 * size of one geometry to the other. If those remain incompatible, the closest
	 * size is returned that lies within a factor of two of {@code request}.
	 *
	 * @param other   the other geometry
	 * @param request the requested size
	 * @return the common size or {@code -1} if none was found
	 */
	public int commonSize(AbstractGeometry other, int request) {
		int common = other.feasibleSize(feasibleSize(request));
		if (isCommonSize(other, common))
			return common;
		common = feasibleSize(common);
		if (isCommonSize(other, common))
			return common;
		int min = Math.max(1, request / 2);
		int max = 2 * request;
		// no need to search if the size of one geometry is fixed
		if (feasibleSize(min) == feasibleSize(max) || other.feasibleSize(min) == other.feasibleSize(max))
			return -1;
		for (int d = 1; d <= request; d++) {
			if (request - d >= min && isCommonSize(other, request - d))
				return request - d;
			if (isCommonSize(other, request + d))
				return request + d;
		}
		return -1;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Subclasses contribute their own settings through {@link #hashParameters()}.
	 */
	@Override
	public final int hashCode() {
		int result = Objects.hash(specs, type, size, isUndirected, isRegular, isRewired,
				isInterspecies, isSingle, connectivity, pRewire, isRewireFixed, pAddwire);
		result = 31 * result + hashParameters();
		result = 31 * result + Objects.hash(engine, name, isValid, features);
		result = 31 * result + Arrays.hashCode(kin);
		result = 31 * result + Arrays.hashCode(kout);
		result = 31 * result + Arrays.deepHashCode(in);
		result = 31 * result + Arrays.deepHashCode(out);
		return result;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Subclasses compare their own settings through
	 * {@link #equalParameters(AbstractGeometry)}, see
	 * {@link #similar(AbstractGeometry)}.
	 */
	@Override
	public final boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null || getClass() != obj.getClass())
			return false;
		AbstractGeometry other = (AbstractGeometry) obj;
		if (!similar(other))
			return false;
		return isValid == other.isValid && Objects.equals(features, other.features)
				&& Objects.equals(engine, other.engine) && Objects.equals(name, other.name)
				&& Arrays.equals(kin, other.kin) && Arrays.equals(kout, other.kout)
				&& Arrays.deepEquals(in, other.in) && Arrays.deepEquals(out, other.out);
	}

	/**
	 * Compare geometry configuration while ignoring realized adjacency/layout
	 * state.
	 *
	 * @param other the geometry to compare against
	 * @return {@code true} if both geometries describe effectively the same
	 *         structure
	 */
	public boolean similar(AbstractGeometry other) {
		if (this == other)
			return true;
		if (other == null || getClass() != other.getClass())
			return false;
		return size == other.size && isUndirected == other.isUndirected && isRegular == other.isRegular
				&& isRewired == other.isRewired && isInterspecies == other.isInterspecies
				&& isSingle == other.isSingle
				&& Double.doubleToLongBits(connectivity) == Double.doubleToLongBits(other.connectivity)
				&& Double.doubleToLongBits(pRewire) == Double.doubleToLongBits(other.pRewire)
				&& isRewireFixed == other.isRewireFixed
				&& Double.doubleToLongBits(pAddwire) == Double.doubleToLongBits(other.pAddwire)
				&& Objects.equals(specs, other.specs) && type == other.type
				&& equalParameters(other);
	}

	/**
	 * Compare subclass-specific geometry parameters for semantic equivalence.
	 * Overriding methods must include {@code super.equalParameters(other)}.
	 *
	 * @param other the geometry to compare against
	 * @return {@code true} if subclass-specific settings are equivalent
	 */
	protected boolean equalParameters(AbstractGeometry other) {
		return true;
	}

	/**
	 * Hash subclass-specific geometry parameters used by
	 * {@link #similar(AbstractGeometry)}. Overriding methods must include
	 * {@code super.hashParameters()}.
	 *
	 * @return the hash contribution of subclass-specific settings
	 */
	protected int hashParameters() {
		return 0;
	}

	/**
	 * Encode geometry as a plist string fragment.
	 *
	 * @return the geometry encoded as a plist
	 * 
	 * @see #decodeGeometry(Plist)
	 * @see Plist
	 */
	public String encodeGeometry() {
		StringBuilder plist = new StringBuilder();
		plist.append(Plist.encodeKey("Name", type.getTitle()));
		plist.append(Plist.encodeKey("Code", type.getKey()));
		if (isUnique()) {
			// encode geometry
			plist.append("<key>Graph</key>\n<dict>\n");
			for (int n = 0; n < size; n++)
				plist.append(Plist.encodeKey(Integer.toString(n), out[n], kout[n]));
			plist.append("</dict>\n");
			// note: in[] and kin[] are in canonical order and reconstructed on restore
		}
		return plist.toString();
	}

	/**
	 * Decode the geometry from the plist. The structure is encoded in map which
	 * provides array of neighbor indices for each individual index.
	 * 
	 * <h3>Requirements/notes:</h3>
	 * The population (including its geometry/geometries) must already have been
	 * initialized. This only restores a particular (unique) geometry.
	 * 
	 * @param plist the plist encoding the geometry
	 * 
	 * @see #encodeGeometry()
	 */
	public void decodeGeometry(Plist plist) {
		if (!isUnique())
			return;
		// decode geometry
		Plist graph = (Plist) plist.get("Graph");
		if (graph == null) {
			engine.logWarning(getLabel() + "structure missing in state - keeping current one.");
			return;
		}
		decodeLinks(graph, out, kout);
		reconstructInlinks();
		features = null;
	}

	/**
	 * Decode the links of all nodes.
	 *
	 * @param plist  the plist with the array of neighbours for each node
	 * @param links  the array for storing the neighbours of each node
	 * @param counts the array for storing the number of neighbours of each node
	 */
	private static void decodeLinks(Plist plist, int[][] links, int[] counts) {
		for (Map.Entry<String, Object> entry : plist.entrySet()) {
			int idx = Integer.parseInt(entry.getKey());
			@SuppressWarnings("unchecked")
			List<Integer> neighs = (List<Integer>) entry.getValue();
			links[idx] = Plist.list2int(neighs);
			counts[idx] = links[idx].length;
		}
	}

	/**
	 * Reconstruct the incoming links from the outgoing links in canonical order,
	 * which {@link #decodeGeometry(Plist)} reproduces from the outgoing links
	 * alone. The order matters because random neighbours are drawn based on their
	 * position, and restored states must continue exactly where they left off.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Undirected graphs: incoming links in the same order as outgoing links.
	 * Undirected networks built with {@link #addEdgeAt(int, int)} already satisfy
	 * this; lattices list their outgoing links in geometric order instead.</li>
	 * <li>Directed graphs: incoming links in ascending order.
	 * {@link #addLinkAt(int, int)} maintains this for links added later, e.g. in
	 * dynamical networks.</li>
	 * <li>Geometries that are not unique are never exported and need no
	 * canonical order.</li>
	 * </ol>
	 */
	private void reconstructInlinks() {
		if (isUndirected) {
			for (int n = 0; n < size; n++) {
				in[n] = Arrays.copyOf(out[n], kout[n]);
				kin[n] = kout[n];
			}
			return;
		}
		// every inlink is an outlink elsewhere
		Arrays.fill(kin, 0);
		for (int n = 0; n < size; n++)
			for (int i = 0; i < kout[n]; i++)
				kin[out[n][i]]++;
		for (int n = 0; n < size; n++)
			in[n] = kin[n] == 0 ? EMPTY_LINKS : new int[kin[n]];
		Arrays.fill(kin, 0);
		// inlinks are sorted because nodes are processed in ascending order
		for (int n = 0; n < size; n++)
			for (int i = 0; i < kout[n]; i++) {
				int to = out[n][i];
				in[to][kin[to]++] = n;
			}
	}
}
