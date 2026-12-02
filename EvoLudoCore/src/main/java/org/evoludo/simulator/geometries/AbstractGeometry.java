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
import java.util.Objects;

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
		if (cli == null)
			throw new IllegalArgumentException("geometry specification must not be empty");
		String canonical = cli.trim().replaceAll("\\s+", "");
		if (canonical.isEmpty())
			throw new IllegalArgumentException("geometry specification must not be empty");
		if (current != null) {
			String currentCLI = current.cli;
			if (currentCLI == null) {
				String currentSpecs = current.getSpecs();
				currentCLI = current.getType().getKey() + (currentSpecs == null ? "" : currentSpecs);
			}
			if (canonical.equals(currentCLI))
				return current;
		}
		CLOption clo = engine.getModule().cloGeometry;
		GeometryType type = (GeometryType) clo.match(canonical);
		AbstractGeometry geometry = AbstractGeometry.create(engine, type);
		String spec = canonical.substring(Math.min(type.key.length(), canonical.length()));
		geometry.specs = spec;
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
		switch (type) {
			case WELLMIXED:
				return new WellmixedGeometry(engine);
			case COMPLETE:
				return new CompleteGeometry(engine);
			case LINEAR:
				return new LinearGeometry(engine);
			case TRIANGULAR:
				return new TriangularGeometry(engine);
			case HEXAGONAL:
				return new HexagonalGeometry(engine);
			case SQUARE_NEUMANN:
				return new VonNeumannGeometry(engine);
			case SQUARE_NEUMANN_2ND:
				return new SecondNeighbourGeometry(engine);
			case SQUARE_MOORE:
				return new MooreGeometry(engine);
			case SQUARE:
				return new SquareGeometry(engine);
			case CUBE:
				return new CubicGeometry(engine);
			case STAR:
				return new StarGeometry(engine);
			case SUPER_STAR:
				return new SuperstarGeometry(engine);
			case WHEEL:
				return new WheelGeometry(engine);
			case FRUCHT:
				return new FruchtGeometry(engine);
			case STRONG_AMPLIFIER:
				return new StrongAmplifierGeometry(engine);
			case STRONG_SUPPRESSOR:
				return new StrongSuppressorGeometry(engine);
			case TIETZE:
				return new TietzeGeometry(engine);
			case FRANKLIN:
				return new FranklinGeometry(engine);
			case HEAWOOD:
				return new HeawoodGeometry(engine);
			case ICOSAHEDRON:
				return new IcosahedronGeometry(engine);
			case DODEKAHEDRON:
				return new DodekahedronGeometry(engine);
			case DESARGUES:
				return new DesarguesGeometry(engine);
			case RANDOM_REGULAR_GRAPH:
				return new RandomRegularGeometry(engine);
			case RANDOM_GRAPH:
				return new RandomGeometry(engine);
			case RANDOM_GRAPH_DIRECTED:
				return new RandomDirectedGeometry(engine);
			case HIERARCHY:
				return new HierarchicalGeometry(engine);
			case SCALEFREE:
				return new ScalefreeGeometry(engine);
			case SCALEFREE_BA:
				return new BarabasiAlbertGeometry(engine);
			case SCALEFREE_KLEMM:
				return new KlemmEguiluzGeometry(engine);
			case DYNAMIC:
				return new DynamicGeometry(engine);
			default:
				throw new UnsupportedOperationException("Geometry type '" + type + "' is not implemented yet.");
		}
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
	 * @see #updateSize(int, double, double)
	 */
	private List<String> deferredWarnings = null;

	/**
	 * The settings requested in the most recent update of the geometry that
	 * resulted in warnings, or {@code null} if none. The size is excluded because
	 * different models may request different sizes for the same geometry. The
	 * connectivity is excluded because it is derived from the specification,
	 * {@link #specs}, and possibly limited by the size.
	 *
	 * @see #updateSize(int, double, double)
	 */
	private String warnedRequest = null;

	/**
	 * The warnings logged for {@link #warnedRequest}. The same warnings for the
	 * same request are not repeated, e.g. when re-applying the same options.
	 *
	 * @see #updateSize(int, double, double)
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
	 */
	double pRewire = -1.0;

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
		if (name == null || name.isEmpty())
			return "Structure";
		return name;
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
		GeometryType interactionType = interaction.getType();
		if (interaction.isLattice()) {
			if (competition == null)
				return interaction.isSingle();
			GeometryType competitionType = competition.getType();
			if (interactionType.isSquareLattice() && competitionType.isSquareLattice())
				return true;
			return competitionType == interactionType;
		}
		return interaction.isSingle();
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
		if (values.length == 0)
			return 2.0;
		return Math.max(2.0, values[0]);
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
		if (requirement == null)
			return getLabel() + "requires " + what + " " + size + "!";
		return getLabel() + "requires " + requirement + " - using " + what + " " + size + "!";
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
		switch (rounded) {
			case 0:
			case 1:
				warn("rewiring needs higher connectivity (should be >3 instead of "
						+ Formatter.format(connectivity, 2) + ") - ignored");
				pRewire = 0.0;
				break;
			case 2:
				warn("consider higher connectivity for rewiring (should be >3 instead of "
						+ Formatter.format(connectivity, 2) + ")");
				break;
			default:
		}
		if (connectivity > size - 2) {
			warn("complete graph, rewiring impossible - ignored");
			pRewire = 0.0;
		} else if (connectivity > size / 2) {
			warn("consider lower connectivity for rewiring ("
					+ Formatter.format(connectivity, 2) + ")");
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
		if (label == null || label.isEmpty())
			return type.name() + ": ";
		return label + " - " + type.name() + ": ";
	}

	/**
	 * Allocate the memory necessary to store the network structure.
	 */
	protected void alloc() {
		if (size <= 0)
			throw new IllegalStateException("size must be set before allocating geometry");
		boolean resized = false;
		if (in == null || in.length != size) {
			in = new int[size][];
			resized = true;
		}
		if (kin == null || kin.length != size) {
			kin = new int[size];
			resized = true;
		}
		if (out == null || out.length != size) {
			out = new int[size][];
			resized = true;
		}
		if (kout == null || kout.length != size) {
			kout = new int[size];
			resized = true;
		}
		allocInOut(false);
		if (resized) {
			isValid = false;
			features = null;
		}
	}

	/**
	 * Clear the network structure while reusing allocated storage whenever
	 * possible.
	 */
	protected void clear() {
		alloc();
		allocInOut(true);
		Arrays.fill(kin, 0);
		Arrays.fill(kout, 0);
		isValid = false;
		features = null;
	}

	/**
	 * Ensure the incoming/outgoing adjacency arrays are allocated consistently with
	 * the current geometry. When {@code clear} is {@code false}, only missing
	 * storage is initialized. When {@code clear} is {@code true}, non-regular
	 * geometries are reset to empty link lists while regular geometries keep their
	 * fixed-size per-node buffers.
	 * 
	 * @param clear {@code true} to reset non-regular adjacency slots to empty link
	 *              lists
	 */
	private void allocInOut(boolean clear) {
		if (isUndirected && isRegular && connectivity >= 0.0) {
			int k = (int) (connectivity + 0.5);
			for (int i = 0; i < size; i++) {
				if (in[i] == null || in[i].length != k)
					in[i] = new int[k];
				if (out[i] == null || out[i].length != k)
					out[i] = new int[k];
			}
			return;
		}
		if (clear) {
			Arrays.fill(in, EMPTY_LINKS);
			Arrays.fill(out, EMPTY_LINKS);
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
		if (isRewired)
			return false;
		return type.isLattice();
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
		if (isRewired)
			return true;
		return type.isUnique();
	}

	/**
	 * Check if graph is connected.
	 *
	 * @return {@code true} if graph is connected
	 */
	public boolean isGraphConnected() {
		if (out == null || kout == null)
			return true;
		boolean[] check = new boolean[size];
		Arrays.fill(check, false);
		return isGraphConnected(0, check);
	}

	/**
	 * Depth-first traversal helper used to determine connectivity.
	 *
	 * @param node  node to visit
	 * @param check bookkeeping array marking visited nodes
	 * @return {@code true} if all nodes have been visited
	 */
	private boolean isGraphConnected(int node, boolean[] check) {
		check[node] = true;
		int[] neighs = out[node];
		int len = kout[node];
		for (int i = 0; i < len; i++) {
			int nn = neighs[i];
			if (!check[nn])
				isGraphConnected(nn, check);
		}
		return ArrayMath.max(check);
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
	 * None.
	 * 
	 * @see #rewireUndirected(double)
	 * @see #rewireDirected()
	 */
	public void rewire() {

		if (isUndirected) {
			if (pRewire > 0.0) {
				rewireUndirected(pRewire);
				isRewired = true;
			}
			if (pAddwire > 0.0) {
				addUndirected();
				isRegular = false;
				isRewired = true;
			}
		} else {
			// graph is directed
			if (pRewire > 0.0) {
				rewireDirected();
				isRewired = true;
			}
			if (pAddwire > 0.0) {
				addDirected();
				isRegular = false;
				isRewired = true;
			}
		}
		canonicalizeInlinks();
	}

	/**
	 * Bring the incoming links of unique geometries into canonical order, which
	 * {@link #decodeGeometry(Plist)} reproduces from the outgoing links alone.
	 * The order matters because random neighbours are drawn based on their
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
	 * <li>Geometries that are not unique are never exported and hence left
	 * untouched.</li>
	 * </ol>
	 *
	 * @see #reconstructInlinks()
	 */
	private void canonicalizeInlinks() {
		if (!isUnique() || in == null)
			return;
		for (int n = 0; n < size; n++) {
			if (isUndirected)
				// undirected: kin[n] == kout[n]
				System.arraycopy(out[n], 0, in[n], 0, kout[n]);
			else
				Arrays.sort(in[n], 0, kin[n]);
		}
	}

	/**
	 * Rewire undirected links.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Requires an undirected graph.
	 * <li>Rewiring preserves connectivity of all nodes.
	 * <li>Resulting graph obviously remains undirected.
	 * <li>The number of rewired links is \(N_\text{rewired}=\min {N_\text{links},
	 * N_\text{links} \log(1-p_\text{undir})}\), i.e. at most the number undirected
	 * links in the graph. Thus, the expected fraction of original links rewired at
	 * most an \(1-1/e\) (or \(~63%\)).
	 * <li>Any rewiring attempts that disconnect the graph are reverted (but still
	 * count towards the number of rewired links to prevent deadlocks in graphs with
	 * low connectivity).
	 * </ol>
	 * 
	 * @param prob the probability of rewiring an undirected link
	 */
	protected void rewireUndirected(double prob) {
		RNGDistribution rng = engine.getRNG();
		int nLinks = (int) Math
				.floor(ArrayMath.norm(kout) * 0.5 * Math.min(1.0, -Math.log(1.0 - prob)) + 0.5);
		long done = 0;
		while (done < nLinks) {
			int first;
			int len;
			do {
				first = rng.random0n(size);
				len = kin[first];
			} while (len <= 1 || len == size - 1);
			int firstneigh = in[first][rng.random0n(len)];
			int second;
			do {
				second = rng.random0n(size - 1);
				if (second >= first)
					second++;
				len = kin[second];
			} while (len <= 1 || len == size - 1);
			int secondneigh = in[second][rng.random0n(len)];

			if (!swapEdges(first, firstneigh, second, secondneigh))
				continue;
			if (!isGraphConnected()) {
				// revert swap if graph got disconnected: now first-secondneigh and
				// second-firstneigh are linked
				swapEdges(first, secondneigh, second, firstneigh);
			}
			done += 2;
		}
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
		if (a == bn || b == an || an == bn)
			return false;
		if (isNeighborOf(a, bn) || isNeighborOf(b, an))
			return false;

		int[] aout = out[a];
		int ai = -1;
		while (aout[++ai] != an) {
			// advance index until we locate 'an' in a's adjacency list
		}
		aout[ai] = bn;
		int[] bout = out[b];
		int bi = -1;
		while (bout[++bi] != bn) {
			// advance index until we locate 'bn' in b's adjacency list
		}
		bout[bi] = an;

		int[] ain = in[a];
		ai = -1;
		while (ain[++ai] != an) {
			// advance index until we locate 'an' in a's incoming list
		}
		ain[ai] = bn;
		int[] bin = in[b];
		bi = -1;
		while (bin[++bi] != bn) {
			// advance index until we locate 'bn' in b's incoming list
		}
		bin[bi] = an;

		aout = out[an];
		ai = -1;
		while (aout[++ai] != a) {
			// advance index until we locate 'a' in an's adjacency list
		}
		aout[ai] = b;
		bout = out[bn];
		bi = -1;
		while (bout[++bi] != b) {
			// advance index until we locate 'b' in bn's adjacency list
		}
		bout[bi] = a;

		ain = in[an];
		ai = -1;
		while (ain[++ai] != a) {
			// advance index until we locate 'a' in an's incoming list
		}
		ain[ai] = b;
		bin = in[bn];
		bi = -1;
		while (bin[++bi] != b) {
			// advance index until we locate 'b' in bn's incoming list
		}
		bin[bi] = a;
		return true;
	}

	/**
	 * Add undirected links.
	 *
	 * <h3>Requirements/notes:</h3>
	 * The number of links added is \(N_\text{add}=N_\text{links}
	 * p_\text{undir}\).
	 * 
	 * @return {@code true} if adding of undirected links successfult
	 */
	public boolean addUndirected() {
		// retrieve the shared RNG to ensure reproducibility of results
		RNGDistribution rng = engine.getRNG();
		double avgOut = getFeatures().avgOut;

		// add at most the number of links already present in the system
		int nLinks = (int) Math.floor(avgOut * size * pAddwire / 2.0 + 0.5);
		int nodea;
		int nodeb;
		while (nLinks > 0) {
			nodea = rng.random0n(size);
			nodeb = rng.random0n(size - 1);
			if (nodeb >= nodea)
				nodeb++; // avoid self-connections
			if (isNeighborOf(nodea, nodeb))
				continue; // avoid double connections
			addEdgeAt(nodea, nodeb);
			nLinks--;
		}
		return true;
	}

	/**
	 * Rewire directed links.
	 *
	 * <h3>Requirements/notes:</h3>
	 * <ol>
	 * <li>Only undirected graphs are guaranteed to remain connected.
	 * <li>Resulting graph is obviously directed (even if original was undirected).
	 * <li>Rewiring preserves connectivity of all nodes (both inlinks
	 * and outlinks).
	 * <li>The number of rewired links is \(N_\text{rewired}=\min {N_\text{links},
	 * N_\text{links} \log(1-p_\text{dir})}\), i.e. at most the number directed
	 * links in the graph. Thus, at most an expected fraction of \(1-1/e\) (or
	 * \(~63%\)) of original links get rewired.
	 * <li>The implementation follows the same idea as
	 * {@link #rewireUndirected(double)}
	 * but keeps the directionality constraints intact.
	 * </ol>
	 * 
	 * @return {@code true} if rewiring succeeded
	 */
	public boolean rewireDirected() {
		// retrieve the shared RNG to ensure reproducibility of structures
		RNGDistribution rng = engine.getRNG();
		double avgOut = getFeatures().avgOut;

		// make sure the right fraction of original links is replaced!
		// rewire at most the number of directed links present in the system
		// (corresponds to a fraction of 1-1/e (~63%) of links rewired)
		int nLinks = (int) Math.floor((int) (avgOut * size + 0.5) * Math.min(1.0, -Math.log(1.0 - pRewire)) + 0.5);
		int done = 0;
		int last = -1;
		int prev;
		int from;
		int to = -1;
		int len;
		int neigh;
		isUndirected = false;
		do {
			// draw first node - avoid sources (nodes without inlinks) and fully connected
			// nodes
			last = drawRewiringStart(rng);
			len = kin[last];
			neigh = len == 1 ? 0 : rng.random0n(len);
			from = in[last][neigh]; // link used to come from here
			// note that 'from' must have at least one outlink to 'last'.
			if (kout[from] == size - 1)
				continue; // already linked to everybody else
			// draw random node 'to' that is not a neighbor of 'from' (avoid double
			// connections)
			// in addition, 'to' must not be a source
			to = drawRewiringTarget(rng, from);
			// 'from' -> 'last' rewired to 'from' -> 'to'
			rewireLinkAt(from, to, last);
			done++;

			// rewiring is tricky if there are few highly connected hubs and many nodes with
			// few (single) connections
			// the following may still get stuck...
			while (done < nLinks) {
				// 'to' just got a new inlink -> len>1
				len = kin[to];
				// draw random neighbor of 'to' but exclude newly drawn link
				neigh = (len - 1) == 1 ? 0 : rng.random0n(len - 1);
				from = in[to][neigh]; // link used to come from here
				from = selectRewiringSource(to, len, from);
				prev = to;
				// draw random node 'to' that is not a neighbor of 'from' (avoid double
				// connections)
				// in addition, 'to' must not be a source
				to = drawRewiringTarget(rng, from);
				// 'from' -> 'prev' rewired to 'from' -> 'to'
				rewireLinkAt(from, to, prev);
				done++;
				if (to == last)
					break;
			}
		} while (nLinks - done > 1); // this accounts for the last link(s)

		// if 'from' happens to be the origin we are done
		if (to == last)
			return true;

		// draw last link from origin to next, if they are already neighbors,
		// then rewire additional links to preserve connectivity
		while (isNeighborOf(last, to)) {
			// 'to' just got a new inlink -> len>1
			len = kin[to];
			// draw random neighbor of 'to' but exclude newly drawn link
			neigh = (len - 1) == 1 ? 0 : rng.random0n(len - 1);
			from = in[to][neigh]; // link used to come from here
			from = selectRewiringSource(to, len, from);
			prev = to;
			// draw random node 'to' that is not a neighbor of 'from' (avoid double
			// connections)
			// in addition, 'to' must not be a source
			to = drawRewiringTarget(rng, from);
			rewireLinkAt(from, to, prev);
		}
		// 'to' just got a new inlink -> len>1
		len = kin[to];
		// draw random neighbor of 'to' but exclude last drawn link
		neigh = (len - 1) == 1 ? 0 : rng.random0n(len - 1);
		rewireLinkAt(to, last, in[to][neigh]);
		return true;
	}

	/**
	 * Draw a starting node for directed rewiring.
	 *
	 * @param rng the shared random number generator
	 * @return a node with at least one inlink and at least one missing outgoing
	 *         link
	 */
	private int drawRewiringStart(RNGDistribution rng) {
		// try cheap random draws first; most nodes are usually eligible, so this
		// almost always succeeds in O(1) and avoids the O(size) scan below.
		// draws are with replacement, so 'size' attempts alone can still miss a
		// rare eligible node too often for small networks (e.g. 25% miss chance
		// for size=2 with a single eligible node); 8 is a cheap floor that keeps
		// that miss chance well under 1%.
		int attempts = Math.max(8, size);
		for (int i = 0; i < attempts; i++) {
			int candidate = rng.random0n(size);
			if (kin[candidate] > 0 && kin[candidate] < size - 1)
				return candidate;
		}
		int selected = -1;
		int seen = 0;
		for (int candidate = 0; candidate < size; candidate++) {
			if (kin[candidate] == 0 || kin[candidate] == size - 1)
				continue;
			seen++;
			if (rng.random0n(seen) == 0)
				selected = candidate;
		}
		if (selected >= 0)
			return selected;
		throw new IllegalStateException("No feasible start node for directed rewiring.");
	}

	/**
	 * Draw a target node for directed rewiring.
	 *
	 * @param rng  the shared random number generator
	 * @param from the source node that must not already connect to the target
	 * @return a node that is neither a source nor already a neighbour of
	 *         {@code from}
	 */
	private int drawRewiringTarget(RNGDistribution rng, int from) {
		// see drawRewiringStart() for why random draws are tried first and why 8
		// is a floor on the number of attempts.
		int attempts = Math.max(8, size);
		for (int i = 0; i < attempts; i++) {
			int candidate = rng.random0n(size - 1);
			if (candidate >= from)
				candidate++;
			if (kin[candidate] == 0 || isNeighborOf(from, candidate))
				continue;
			return candidate;
		}
		int selected = -1;
		int seen = 0;
		for (int candidate = 0; candidate < size; candidate++) {
			if (candidate == from || kin[candidate] == 0 || isNeighborOf(from, candidate))
				continue;
			seen++;
			if (rng.random0n(seen) == 0)
				selected = candidate;
		}
		if (selected >= 0)
			return selected;
		throw new IllegalStateException("No feasible target node for directed rewiring.");
	}

	/**
	 * Resolve the predecessor used for the next rewiring step.
	 *
	 * @param to   the current node being rewired through
	 * @param len  the number of valid in-neighbours of {@code to}
	 * @param from the initially selected predecessor of {@code to}
	 * @return a predecessor that still has room for one more outgoing link
	 */
	private int selectRewiringSource(int to, int len, int from) {
		if (kout[from] < size - 1)
			return from;
		for (int n = 0; n < len - 1; n++) {
			int candidate = in[to][n];
			if (kout[candidate] < size - 1)
				return candidate;
		}
		if (kout[in[to][len - 1]] == size - 1)
			throw new IllegalStateException("Rewiring troubles - giving up...");
		return in[to][len - 1];
	}

	/**
	 * Add directed links to network.
	 *
	 * <h3>Requirements/notes:</h3>
	 * The number of links added is \(N_\text{add}=N_\text{links}
	 * p_\text{dir}\).
	 * 
	 * @return {@code true} if adding links succeeded
	 */
	public boolean addDirected() {
		// retrieve the shared RNG to ensure reproducibility of results
		RNGDistribution rng = engine.getRNG();
		double avgOut = getFeatures().avgOut;
		// add at most the number of directed links already present in the system
		int nLinks = (int) Math.floor(avgOut * size * pAddwire + 0.5);
		int from;
		int to;
		while (nLinks > 0) {
			from = rng.random0n(size);
			to = rng.random0n(size - 1);
			if (to >= from)
				to++; // avoid self-connections
			if (isNeighborOf(from, to))
				continue; // avoid double connections
			addLinkAt(from, to);
			nLinks--;
		}
		return true;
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
	 * them in canonical order (see {@link #canonicalizeInlinks()}).</li>
	 * <li>Marks the geometry as requiring recomputation of statistics (via
	 * {@link #getFeatures()}) before cached values are used again.</li>
	 * </ol>
	 *
	 * @param from the source node index
	 * @param to   the destination node index
	 */
	public void addLinkAt(int from, int to) {
		int[] mem = out[from];
		int max = mem.length;
		int ko = kout[from];
		if (max <= ko) {
			int[] newmem = new int[max + 10];
			if (max > 0)
				System.arraycopy(mem, 0, newmem, 0, max);
			out[from] = newmem;
			mem = newmem;
		}
		mem[ko] = to;
		kout[from]++;

		mem = in[to];
		max = mem.length;
		int ki = kin[to];
		if (max <= ki) {
			int[] newmem = new int[max + 10];
			if (max > 0)
				System.arraycopy(mem, 0, newmem, 0, max);
			in[to] = newmem;
			mem = newmem;
		}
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
		removeInLink(from, to);
		removeOutLink(from, to);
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
			removeInLink(idx, neigh[i]);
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
			removeOutLink(neigh[i], idx);
		kin[idx] = 0;
		features = null;
	}

	/**
	 * Remove an incoming link (directed) to node {@code to} from node
	 * {@code from}. Does not shrink the backing arrays.
	 * 
	 * @param from the node that previously pointed to {@code to}
	 * @param to   the node that received the incoming edge
	 */
	private void removeInLink(int from, int to) {
		int[] mem = in[to];
		int k = kin[to];
		for (int i = 0; i < k; i++) {
			if (mem[i] == from) {
				if (i < k - 1)
					System.arraycopy(mem, i + 1, mem, i, k - 1 - i);
				kin[to]--;
				features = null;
				return;
			}
		}
	}

	/**
	 * Remove an outgoing link (directed) from node {@code from} to node
	 * {@code to}. Does not shrink the backing arrays.
	 * 
	 * @param from the node whose outgoing edge should be removed
	 * @param to   the neighbor to disconnect from {@code from}
	 */
	private void removeOutLink(int from, int to) {
		int[] mem = out[from];
		int k = kout[from];
		for (int i = 0; i < k; i++) {
			if (mem[i] == to) {
				if (i < k - 1)
					System.arraycopy(mem, i + 1, mem, i, k - 1 - i);
				kout[from]--;
				features = null;
				return;
			}
		}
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
		if (out == null)
			return false;
		int[] neighs = out[focal];
		int len = kout[focal];
		for (int i = 0; i < len; i++)
			if (neighs[i] == check)
				return true;
		return false;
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
	public boolean checkConsistency() {
		boolean ok = true;
		ok &= checkMultiple(kin, in, "in");
		ok &= checkMultiple(kout, out, "out");
		ok &= checkInOut();
		if (!isInterspecies)
			ok &= checkSelfing();

		if (isRegular)
			ok &= checkRegular();

		if (isUndirected)
			ok &= checkUndirected();

		return ok;
	}

	/**
	 * Check for multiple connections in the given links.
	 * 
	 * @param degree the degree of each node
	 * @param links  the adjacency list
	 * @param type   the type of connection ("in" or "out")
	 * @return {@code true} if no multiple connections found
	 */
	private boolean checkMultiple(int[] degree, int[][] links, String type) {
		engine.logMessage("Checking multiple " + type + "-connections... ");
		boolean ok = true;
		for (int i = 0; i < size; i++) {
			// double connections 'in'
			int k = degree[i];
			for (int j = 0; j < k; j++) {
				int idx = links[i][j];
				for (int n = j + 1; n < k; n++)
					if (links[i][n] == idx) {
						ok = false;
						logNodeIssue(i, "has double " + type + "-connection with node " + idx);
					}
			}
		}
		logCheckResult("Multiple " + type + "-connections check:", ok);
		return ok;
	}

	/**
	 * Check consistency of in- and out-connections. Every in-connection must be
	 * balanced by a corresponding out-connection and vice versa.
	 * 
	 * @return {@code true} if all connections are consistent
	 */
	private boolean checkInOut() {
		engine.logMessage("Checking consistency of in-, out-connections... ");
		boolean ok = true;
		for (int i = 0; i < size; i++) {
			// each 'out' connection must be balanced by an 'in' connection
			int[] outi = out[i];
			int nout = kout[i];
			for (int j = 0; j < nout; j++) {
				ok &= hasNeigh(i, outi[j], in[outi[j]], kin[outi[j]], "out");
			}
		}
		logCheckResult("Consistency of in-, out-connections check:", ok);
		return ok;
	}

	/**
	 * Check for self-connections (loops).
	 * 
	 * @return {@code true} if no self-connections found
	 */
	private boolean checkSelfing() {
		// self-connections are only acceptable for inter-species interactions
		engine.logMessage("Checking self-connections... ");
		boolean ok = true;
		for (int i = 0; i < size; i++) {
			// report loops
			int[] outi = out[i];
			int nout = kout[i];
			for (int j = 0; j < nout; j++) {
				if (outi[j] == i) {
					ok = false;
					logNodeIssue(i, "has loop in 'out'-connections");
				}
			}
			int[] ini = in[i];
			int nin = kin[i];
			for (int j = 0; j < nin; j++) {
				if (ini[j] == i) {
					ok = false;
					logNodeIssue(i, "has loop in 'in'-connections");
				}
			}
		}
		logCheckResult("Self-connections check:", ok);
		return ok;
	}

	/**
	 * Check regularity of the graph.
	 * 
	 * @return {@code true} if the graph is regular
	 */
	private boolean checkRegular() {
		boolean ok = true;
		engine.logMessage("Checking regularity... ");
		GeometryFeatures f = getFeatures();
		int nout = f.minOut;
		int nin = f.minIn;
		for (int i = 0; i < size; i++) {
			if (kout[i] != nout) {
				ok = false;
				logNodeIssue(i, "has wrong 'out'-link count - " + kout[i] + " instead of " + nout);
			}
			if (kin[i] != nin) {
				ok = false;
				logNodeIssue(i, "has wrong 'in'-link count - " + kin[i] + " instead of " + nin);
			}
		}
		logCheckResult("Regularity check:", ok);
		return ok;
	}

	/**
	 * Check undirected structure of the graph. Every outgoing link must be
	 * balanced by a corresponding incoming link and vice versa.
	 * 
	 * @return {@code true} if the graph is undirected
	 */
	private boolean checkUndirected() {
		engine.logMessage("Checking undirected structure... ");
		boolean ok = true;
		for (int i = 0; i < size; i++) {
			// each connection must go both ways
			int[] outa = out[i];
			int nouta = kout[i];
			for (int j = 0; j < nouta; j++)
				ok &= hasNeigh(i, outa[j], out[outa[j]], kout[outa[j]], "out");

			int[] ina = in[i];
			int nina = kin[i];
			for (int j = 0; j < nina; j++)
				ok &= hasNeigh(i, ina[j], in[ina[j]], kin[ina[j]], "in");
		}
		logCheckResult("Undirected structure check:", ok);
		return ok;
	}

	/**
	 * Log a standardized pass/fail outcome for consistency checks.
	 *
	 * @param label message prefix describing the check
	 * @param ok    {@code true} if the check passed
	 */
	private void logCheckResult(String label, boolean ok) {
		if (ok)
			engine.logMessage(label + " pass");
		else
			engine.logWarning(label + " failed!");
	}

	/**
	 * Log a standardized node-centric message for consistency checks.
	 *
	 * @param node    node identifier referenced in the message
	 * @param message message suffix describing the issue
	 */
	private void logNodeIssue(int node, String message) {
		engine.logWarning("Node " + node + " " + message);
	}

	/**
	 * Helper that checks whether {@code neighs} contains {@code src} and logs an
	 * error if it does not.
	 * 
	 * @param src    the node whose reciprocal connection is required
	 * @param target the node whose adjacency list is being inspected
	 * @param neighs adjacency list of {@code target}
	 * @param nNeigh number of valid entries in {@code neighs}
	 * @param dir    textual description of the direction being verified
	 * @return {@code true} if a reciprocal connection is present
	 */
	private boolean hasNeigh(int src, int target, int[] neighs, int nNeigh, String dir) {
		for (int k = 0; k < nNeigh; k++)
			if (neighs[k] == src)
				return true;
		logNodeIssue(src, "has '" + dir + "'-link to node " + target + ", but not vice versa");
		return false;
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
		if (kin != null)
			clone.kin = Arrays.copyOf(kin, kin.length);
		if (kout != null)
			clone.kout = Arrays.copyOf(kout, kout.length);
		if (in != null) {
			clone.in = Arrays.copyOf(in, in.length);
			for (int i = 0; i < in.length; i++)
				clone.in[i] = Arrays.copyOf(in[i], in[i].length);
		}
		if (out != null) {
			clone.out = Arrays.copyOf(out, out.length);
			for (int i = 0; i < out.length; i++)
				clone.out[i] = Arrays.copyOf(out[i], out[i].length);
		}
		return clone;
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
	 * structure, see {@link #updateSize(int, double, double)}.
	 *
	 * @param request the requested size
	 * @return {@code true} if the geometry changed and a reset is required
	 */
	public boolean updateSize(int request) {
		return updateSize(request, pRewire, pAddwire);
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
	 * @param addwire the requested probability for adding links
	 * @return {@code true} if the geometry changed and a reset is required
	 *
	 * @see #similar(AbstractGeometry)
	 */
	public boolean updateSize(int request, double rewire, double addwire) {
		AbstractGeometry previous = cloneConfig();
		setSize(request);
		setRewire(rewire);
		setAddwire(addwire);
		String requested = getCLOArg() + "|" + pRewire + "|" + pAddwire + "|" + isInterspecies;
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
				isInterspecies, isSingle, connectivity, pRewire, pAddwire);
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
		for (String idxs : plist.keySet()) {
			int idx = Integer.parseInt(idxs);
			@SuppressWarnings("unchecked")
			List<Integer> neighs = (List<Integer>) plist.get(idxs);
			links[idx] = Plist.list2int(neighs);
			counts[idx] = links[idx].length;
		}
	}

	/**
	 * Reconstruct the incoming links from the outgoing links in canonical order:
	 * for undirected graphs the incoming links are in the same order as the
	 * outgoing ones, for directed graphs in ascending order. The order matters
	 * because random neighbours are drawn based on their position.
	 *
	 * @see #canonicalizeInlinks()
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
