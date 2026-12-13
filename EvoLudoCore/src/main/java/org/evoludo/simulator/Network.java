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

package org.evoludo.simulator;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.Iterator;

import org.evoludo.geom.BarnesHutTree;
import org.evoludo.geom.Node;
import org.evoludo.geom.StressLayout;
import org.evoludo.math.RNGDistribution;
import org.evoludo.simulator.geometries.AbstractGeometry;
import org.evoludo.simulator.geometries.GeometryFeatures;
import org.evoludo.simulator.geometries.GeometryType;
import org.evoludo.simulator.geometries.HierarchicalGeometry;
import org.evoludo.simulator.models.Model;
import org.evoludo.util.CLOption;
import org.evoludo.util.Formatter;

/**
 * Abstract graphical representation for generic population geometries. A
 * network corresponds to a (possibly ephemeral) collection and configuration of
 * nodes. Implementations are available in 2D and 3D.
 * 
 * @param <N> the node type managed by the network
 * 
 * @author Christoph Hauert
 * 
 * @see Network2D
 * @see Network3D
 */
public abstract class Network<N extends Node<? super N>> extends AbstractList<N> implements Iterator<N> {

	/**
	 * Interface for GUI elements that are interested in receiving updates regarding
	 * the process of laying out the network.
	 */
	public interface LayoutListener {

		/**
		 * Requests an update of the current layout after a complete sweep, or
		 * reports the initial progress before layout starts.
		 * 
		 * @param progress the current progress
		 * 
		 * @see org.evoludo.graphics.GenericPopGraph#hasAnimatedLayout()
		 */
		public void layoutUpdate(double progress);

		/**
		 * Reports progress between scheduler slices without requiring a redraw of a
		 * partially updated layout. Listeners that do not distinguish partial
		 * updates receive the usual update.
		 *
		 * @param progress the current progress
		 */
		public default void layoutUpdatePartial(double progress) {
			layoutUpdate(progress);
		}

		/**
		 * Notification that the layouting process has completed. This get called if the
		 * desired accuracy has been achieved or if the maximum computational time for
		 * the layouting process has been reached.
		 * 
		 * @see Network#getLayoutTimout()
		 */
		public void layoutComplete();
	}

	/**
	 * Status of the layout process of networks:
	 * <dl>
	 * <dt>{@link #HAS_LAYOUT}
	 * <dd>network layout complete.
	 * <dt>{@link #NEEDS_LAYOUT}
	 * <dd>network does not have a layout.
	 * <dt>{@link #ADJUST_LAYOUT}
	 * <dd>network has layout but adjustments requested.
	 * <dt>{@link #LAYOUT_IN_PROGRESS}
	 * <dd>layout of network in progress.
	 * <dt>{@link #NO_LAYOUT}
	 * <dd>no layout needed (e.g. lattices have predetermined structure).
	 * <dt>{@link #HAS_MESSAGE}
	 * <dd>no layout needed; instead of the network a message is displayed (e.g. if
	 * no layout available or too many links or nodes).
	 * </dl>
	 */
	public enum Status {
		/**
		 * layout completed
		 */
		HAS_LAYOUT,

		/**
		 * layout pending, process not started
		 */
		NEEDS_LAYOUT,

		/**
		 * layout adjustments/improvements requested
		 */
		ADJUST_LAYOUT,

		/**
		 * layout in progress
		 */
		LAYOUT_IN_PROGRESS,

		/**
		 * no layout needed (e.g. lattices)
		 */
		NO_LAYOUT,

		/**
		 * message displayed instead of network
		 */
		HAS_MESSAGE;

		/**
		 * Checks if network requires layout.
		 * 
		 * @return {@code true} if layout is required
		 */
		public boolean requiresLayout() {
			return (this == NEEDS_LAYOUT || this == ADJUST_LAYOUT);
		}
	}

	/**
	 * The status of the network layout.
	 */
	protected Status status;

	/**
	 * The number of nodes in the network. Convenience variable. This must remain in
	 * sync with {@code geometry.getSize()} and {@code nodes.length}.
	 */
	protected int nNodes = 0;

	/**
	 * The number of links in the network. If networks has too many links only some
	 * or none may be drawn.
	 * 
	 * @see #MAX_LINK_COUNT
	 */
	protected int nLinks = 0;

	/**
	 * The maximum number of links drawn in a graphical representation of the
	 * network.
	 */
	protected static final int MAX_LINK_COUNT = 10000;

	/**
	 * Smallest admissible center-to-center distance during layout calculations.
	 * This avoids divisions by zero for coincident nodes.
	 */
	protected static final double MIN_DISTANCE = 1.0e-4;

	/**
	 * Smallest admissible normalized distance used by the long-range repulsion.
	 */
	protected static final double MIN_SCALED_DISTANCE = 1.0e-4;

	/**
	 * Stiffness of the hard-core penalty that separates overlapping nodes. The
	 * penalty is quadratic in the overlap depth measured in units of the baseline
	 * universe size. The value remains moderate because dense graphs may require a
	 * small amount of residual overlap.
	 */
	protected static final double HARD_CORE_STIFFNESS = 400.0;

	/**
	 * Minimum network size for using the Barnes-Hut approximation.
	 */
	protected static final int BARNES_HUT_MIN_NODES = 512;

	/**
	 * Whether the current sweep uses a Barnes-Hut tree.
	 */
	protected boolean useBarnesHut;

	/**
	 * The schemes for laying out networks. Both start from a layout that reflects
	 * the hop distances between nodes, see {@link StressLayout}, and treat all
	 * nodes alike. They differ in the forces acting on distant nodes.
	 */
	public enum LayoutScheme implements CLOption.Key {

		/**
		 * Distant nodes attract each other, which confines the network to a disk (or
		 * ball in 3D) and spreads nodes evenly (default).
		 */
		COMPACT("compact", "compact layout, spread nodes evenly (default)"),

		/**
		 * Distant nodes only attract each other if they belong to separate connected
		 * components, which keeps components together but leaves their shape
		 * unconstrained. This emphasizes clusters, loops and shortcuts. The strength
		 * of the repulsion and the size of nodes are adjusted to the network.
		 */
		STRUCTURE("structure", "layout emphasizing clusters, loops and shortcuts");

		/**
		 * The key of the scheme on the command line.
		 */
		private final String key;

		/**
		 * The brief description of the scheme for the help screen.
		 */
		private final String title;

		/**
		 * Create a layout scheme with the given key and description.
		 *
		 * @param key   the key of the scheme
		 * @param title the description of the scheme
		 */
		LayoutScheme(String key, String title) {
			this.key = key;
			this.title = title;
		}

		@Override
		public String getKey() {
			return key;
		}

		@Override
		public String getTitle() {
			return title;
		}
	}

	/**
	 * The scheme for laying out the network.
	 */
	private LayoutScheme layoutScheme = LayoutScheme.COMPACT;

	/**
	 * Get the scheme for laying out the network.
	 *
	 * @return the layout scheme
	 */
	public LayoutScheme getLayoutScheme() {
		return layoutScheme;
	}

	/**
	 * Set the scheme for laying out the network. Changing the scheme discards any
	 * existing or running layout, such that a new one is required. Networks without
	 * layout, such as lattices, are not affected.
	 *
	 * @param scheme the layout scheme
	 */
	public void setLayoutScheme(LayoutScheme scheme) {
		if (scheme == layoutScheme)
			return;
		layoutScheme = scheme;
		cancelLayout();
		if (status == Status.HAS_LAYOUT || status == Status.ADJUST_LAYOUT)
			setStatus(Status.NEEDS_LAYOUT);
	}

	/**
	 * Whether the linear part of the pair force acts only between nodes of
	 * different connected components, see {@link LayoutScheme#STRUCTURE}. The
	 * linear part turns repulsion into attraction at large distances. Summed over
	 * all nodes it amounts to a harmonic pull towards the center of mass, which
	 * compresses the network into a ball. Set by {@link #doLayoutPrep()} and
	 * remains fixed for the duration of a layout.
	 */
	protected boolean componentLinear;

	/**
	 * Strength of the repulsion relative to the springs. The scale is {@code 1} for
	 * {@link LayoutScheme#COMPACT} and otherwise derived from the positions of the
	 * nodes, see {@link #fitRepulsionScale()}.
	 */
	protected double repulsionScale = 1.0;

	/**
	 * Size of nodes relative to their default. The scale is {@code 1} for
	 * {@link LayoutScheme#COMPACT}, see {@link #fitNodeRadii(boolean)}.
	 */
	protected double nodeScale = 1.0;

	/**
	 * Size of nodes relative to their default as seen by the forces. This remains
	 * the same while the layout is running, whereas {@link #nodeScale} follows the
	 * layout whenever it is displayed, see {@link #restoreLayout()}.
	 */
	private double layoutNodeScale = 1.0;

	/**
	 * Magnification of the layout for display, see {@link #zoomLayout(double)}.
	 */
	private double displayZoom = 1.0;

	/**
	 * The connected component of each node, only if {@link #componentLinear}.
	 */
	protected int[] component;

	/**
	 * The number of nodes in each connected component, only if
	 * {@link #componentLinear}.
	 */
	protected int[] componentSize;

	/**
	 * The sum of the coordinates of the nodes in each connected component, with
	 * {@link #getDimension()} consecutive entries per component. Only maintained
	 * if {@link #componentLinear} and the Barnes-Hut {@link #tree} is used.
	 */
	protected double[] componentSum;

	/**
	 * Number of sweeps at full step size for {@link LayoutScheme#STRUCTURE}, see
	 * {@link #annealing}.
	 */
	private static final int ANNEAL_SWEEPS = 50;

	/**
	 * Multiplier for the steps of all nodes, which decreases with the number of
	 * sweeps if {@link #componentLinear}. The forces between the nodes of a
	 * component do not cancel because springs are averaged over the links of each
	 * node. Hence irregular components propel themselves and may never come to rest
	 * unless the attraction between distant nodes confines them.
	 */
	private double annealing = 1.0;

	/**
	 * Number of completed sweeps of the current layout.
	 */
	private int nSweeps;

	/**
	 * Maximum number of (directed) links for seeding layouts based on hop
	 * distances. Networks with more links retain the default seed because of the
	 * computational costs and because their layouts reveal little structure.
	 */
	private static final int MAX_SEED_LINKS = 500000;

	/**
	 * Maximum number of nodes to sample for estimating the typical distance between
	 * nearest neighbours, see {@link #fitNodeRadii(boolean)}.
	 */
	private static final int MAX_NEAREST_SAMPLES = 1024;

	/**
	 * Whether presentation changed node positions after the tree was built.
	 */
	protected boolean treeNeedsRebuild;

	/**
	 * The Barnes-Hut tree to approximate the long-range repulsion in large
	 * networks, created on first use.
	 *
	 * @see #prepareSweep()
	 */
	protected BarnesHutTree tree;

	/**
	 * The coordinates of the nodes when building the {@link #tree}, with
	 * {@link #getDimension()} consecutive entries per node.
	 */
	private double[] treePos = new double[0];

	/**
	 * The minimum distance of a node from the center of mass of a cell, in
	 * addition to the Barnes-Hut opening criterion, for approximating the cell.
	 * Twice the largest node radius, combined with the cell extent and movement
	 * bound, ensures that overlapping nodes are handled exactly.
	 */
	protected double treeMargin;

	/**
	 * Scalar coefficient of the distance vector in the force exerted by the cell
	 * most recently passed to {@link #farField(double, double, double, double)}.
	 */
	protected double farForce;

	/**
	 * Scalar coefficient of the second moments applied to the distance vector,
	 * {@code Q v}, in the force exerted by the cell most recently passed to
	 * {@link #farField(double, double, double, double)}. The force is
	 * {@code farForce v - farQuad Q v}.
	 */
	protected double farQuad;

	/**
	 * Golden-angle increment used by deterministic phyllotactic seed layouts.
	 */
	protected static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

	/**
	 * Reference population size for the baseline node radius law.
	 */
	private static final double UNIT_RADIUS_REFERENCE_SIZE = 1000.0;

	/**
	 * Baseline radius at {@link #UNIT_RADIUS_REFERENCE_SIZE}. This preserves the
	 * former visual scale around medium-sized populations while allowing the size
	 * law to become slightly steeper overall.
	 */
	private static final double UNIT_RADIUS_AT_REFERENCE = Math.pow(0.8 / UNIT_RADIUS_REFERENCE_SIZE, 0.25);

	/**
	 * Exponent of the baseline node radius law. The value is moderately steeper
	 * than the former inverse-fourth-root scaling so small populations get
	 * noticeably larger nodes and very large populations get a bit smaller still
	 * while the reference size remains unchanged.
	 */
	private static final double UNIT_RADIUS_EXPONENT = 0.45;

	/**
	 * The array with all nodes of this network.
	 */
	protected N[] nodes = null;

	/**
	 * The structure of the population.
	 */
	protected AbstractGeometry geometry;

	/**
	 * The timestamp of the last time the layouting process has completed.
	 */
	protected double timestamp = -1.0;

	/**
	 * The fraction of links in the network to be drawn. If {@code fLinks < 1.0}
	 * links are randomly selected and drawn.
	 * 
	 * @see Network#linkNodes()
	 */
	protected double fLinks = 1.0;

	/**
	 * The radius of the network.
	 */
	double radius = 1.0;

	/**
	 * The flag to indicate whether the layouting process is running.
	 */
	protected boolean isRunning = false;

	/**
	 * The ways a layouting process can end.
	 *
	 * @see #getLayoutOutcome()
	 */
	public enum LayoutOutcome {

		/**
		 * The layout converged.
		 */
		COMPLETE("complete"),

		/**
		 * The layout did not converge before the time-out.
		 */
		TIMED_OUT("timed-out"),

		/**
		 * The layout was stopped early on request.
		 *
		 * @see Network#abortLayout()
		 */
		ABORTED("aborted");

		/**
		 * The label of the outcome for log messages.
		 */
		private final String label;

		/**
		 * Create an outcome with the given label.
		 *
		 * @param label the label for log messages
		 */
		LayoutOutcome(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	/**
	 * The outcome of the most recent layouting process, or {@code null} while it
	 * is running or if no relaxation was required.
	 */
	private LayoutOutcome layoutOutcome;

	/**
	 * Monotone estimate of how close the current state is to a relaxed layout.
	 * Values range from 0 initially to 1 when layouting finishes.
	 */
	protected double layoutProgress = 0.0;

	/**
	 * Previous force directions used to damp oscillating nodes.
	 */
	private double[] previousForce;

	/**
	 * Per-node multiplier for the maximum relaxation step.
	 */
	private double[] stepScale;

	/**
	 * Squared, universe-normalized node displacement in the current sweep.
	 */
	private double[] movement2;

	/**
	 * Squared, universe-normalized node force in the current
	 * sweep.
	 */
	private double[] force2;

	/**
	 * Distances from each node to a fixed sample of nodes in the previous sweep.
	 */
	private double[] shapeDistances;

	/**
	 * Whether the previous sweep supplied a valid reference for shape comparison.
	 */
	private boolean hasShapeReference;

	/**
	 * Number of reference nodes used for rotation-invariant shape comparison.
	 */
	private static final int SHAPE_REFERENCE_NODES = 16;

	/**
	 * Maximum per-node sampled distance change relative to the shape tolerance.
	 */
	private static final double SHAPE_OUTLIER_SCALE = 3.0;

	/**
	 * Minimum normalized individual-movement limit when testing shape stability.
	 */
	private static final double SHAPE_MOVEMENT_OUTLIER_LIMIT = 0.004;

	/**
	 * Maximum normalized individual force allowed when testing shape stability.
	 */
	private static final double SHAPE_FORCE_OUTLIER_LIMIT = 0.03;

	/**
	 * Number of sweeps between global structure comparisons.
	 */
	private static final int SUMMARY_INTERVAL = 8;

	/**
	 * Number of consecutive stable structure comparisons required to stop.
	 */
	private static final int STABLE_SUMMARY_INTERVALS = 2;

	/**
	 * Maximum relative change in each global structure summary per interval.
	 */
	private static final double SUMMARY_TOLERANCE = 0.01;

	/**
	 * Movement, in node diameters per sweep, used to identify active nodes.
	 */
	private static final double SUMMARY_ACTIVE_MOVEMENT = 0.5;

	/**
	 * Largest fraction of nodes allowed to move faster than the active threshold.
	 */
	private static final double SUMMARY_ACTIVE_FRACTION = 0.10;

	/**
	 * Maximum movement of any node, in its own diameters per sweep.
	 */
	private static final double SUMMARY_MAX_MOVEMENT = 1.0;

	/**
	 * Maximum normalized residual force allowed in a stable-summary interval.
	 */
	private static final double SUMMARY_MAX_FORCE = 0.15;

	/**
	 * Previous mean and RMS link lengths and sampled RMS pairwise extent.
	 */
	private double[] previousSummary;

	/**
	 * Completed sweeps for the summary check.
	 */
	private int summarySweeps;

	/**
	 * Consecutive stable comparisons for the summary check.
	 */
	private int stableSummaryIntervals;

	/**
	 * Whether motion and force bounds held throughout the current interval.
	 */
	private boolean summaryIntervalValid;

	/**
	 * Number of nodes moving more than half of their diameter in the last
	 * completed sweep, or {@code -1} if unavailable.
	 */
	private int layoutFastNodes = -1;

	/**
	 * The number of fast nodes after the first completed sweep, or {@code -1}
	 * before.
	 *
	 * @see #isLayoutProgressTracked()
	 */
	private int initialFastNodes = -1;

	/**
	 * The minimum fraction of fast nodes after the first sweep for the fast-node
	 * count to be a useful progress indicator. Steps are capped at a fixed
	 * fraction of the universe radius, so in small networks, whose nodes are
	 * large, no node can ever be fast. Those layouts are quick anyway. In practice
	 * the initial fraction is either zero or above 70%.
	 */
	private static final double TRACKED_FAST_FRACTION = 0.25;

	/**
	 * Root-mean-square normalized displacement in the last sweep.
	 */
	private double rmsMovement;

	/**
	 * Root-mean-square normalized force in the last sweep.
	 */
	protected double rmsForce;

	/**
	 * Largest normalized node displacement in the last sweep.
	 */
	private double maxMovement;

	/**
	 * Largest normalized force on nodes in the last sweep.
	 */
	private double maxForce;

	/**
	 * Number of consecutive sweeps satisfying the convergence criteria.
	 */
	private int settledSweeps;

	/**
	 * Maximum individual movement or force relative to its RMS tolerance.
	 */
	private static final double OUTLIER_TOLERANCE_SCALE = 5.0;

	/**
	 * Number of consecutive quiet sweeps required for convergence.
	 */
	private static final int SETTLED_SWEEPS = 8;

	/**
	 * The link to the GUI elements interested in updates about the layouting
	 * progress.
	 */
	protected LayoutListener listener = null;

	/**
	 * The pacemaker of all models. Interface with the outside world.
	 */
	protected EvoLudo engine;

	/**
	 * The random number generator used for layout of networks. Must
	 * <strong>NOT</strong> interfere with modelling and calculations. Do
	 * <strong>NOT</strong> use the shared RNG!
	 * 
	 * @see EvoLudo#getRNG()
	 */
	protected RNGDistribution rng = new RNGDistribution.Uniform();

	/**
	 * Create a new network for the given engine and geometry.
	 * 
	 * @param engine   the pacemaker for running the model
	 * @param geometry the structure of the population
	 */
	protected Network(EvoLudo engine, AbstractGeometry geometry) {
		this.engine = engine;
		this.geometry = geometry;
		this.status = (geometry.isLattice() ? Status.NO_LAYOUT : Status.NEEDS_LAYOUT);
	}

	/**
	 * Set the layout listener for this network. The layout listener gets notified
	 * about the progress of laying out this network.
	 * 
	 * @param ll the layout listener
	 */
	public void setLayoutListener(LayoutListener ll) {
		listener = ll;
	}

	/**
	 * Reset the network (discard any existing layouts).
	 */
	public void reset() {
		cancelLayout();
		// set RNG seed if simulations have seed set. this ensures reproducibility of
		// visual output
		RNGDistribution simrng = engine.getRNG();
		if (simrng.isSeedSet())
			rng.setSeed(simrng.getSeed());
		setRadius(1.0);
		int snapTimeout = engine.getSnapLayoutTimeout();
		if (snapTimeout > 0)
			setLayoutTimout(snapTimeout);

		nNodes = geometry.getSize();
		GeometryType type = geometry.getType();
		boolean isHierarchy = (type == GeometryType.HIERARCHY);
		if (isHierarchy)
			type = ((HierarchicalGeometry) geometry).getSubType();
		// geometries that have special/fixed layout; note rewiring or adding links
		// destroys the regular structure of lattices and requires layouting, just
		// like any other network
		if (type.isLattice() && (isHierarchy || geometry.isLattice())) {
			setStatus(Status.NO_LAYOUT);
			nLinks = 0;
			return;
		}
		if (type == GeometryType.WELLMIXED) {
			nLinks = 0;
			setStatus(Status.NEEDS_LAYOUT);
			return;
		}
		nLinks = countLinks();
		if (geometry.isUndirected())
			nLinks /= 2;
		setStatus(Status.NEEDS_LAYOUT);
	}

	/**
	 * Count the (directed) links of the geometry, i.e. the sum of the out-degrees
	 * of all nodes.
	 *
	 * @return the number of links
	 */
	private int countLinks() {
		int n = 0;
		for (int[] links : geometry.out)
			n += links.length;
		return n;
	}

	/**
	 * Start the layouting process. The layout listener (if any) is informed about
	 * the progress of the layouting process. Implementations can take advantage of
	 * optimizations available for GWT (scheduling) or JRE (multiple threads).
	 * 
	 * @param nll the layout listener
	 * 
	 * @see org.evoludo.graphics.Network2DGWT#doLayout(LayoutListener nll)
	 * @see org.evoludo.graphics.Network3DGWT#doLayout(LayoutListener nll)
	 */
	public abstract void doLayout(LayoutListener nll);

	/**
	 * Minimum delay in milliseconds between subsequent updates of the layout sent
	 * to the {@link #listener}, i.e. at most 20 updates per second.
	 */
	protected static final int MIN_UPDATE_DELAY_MSEC = 50;

	/**
	 * Maximum number of links to process in one slice of a sweep, see
	 * {@link #layoutSlice(double)}. With wall-clock slicing this acts as a
	 * secondary guard against very cheap large batches.
	 */
	protected static final int MAX_LINKS_PER_SLICE = 2000;

	/**
	 * Suggested time budget in milliseconds of slices in interactive
	 * environments, see {@link #layoutSlice(double)}. Bounding layout work by
	 * wall-clock time keeps the GUI responsive even for very large networks.
	 */
	protected static final double MAX_SLICE_MSEC = 20.0;

	/**
	 * The index of the node to relax next. Slices of a sweep resume here.
	 */
	private int nextLayoutNode;

	/**
	 * Time in milliseconds when the current layout started.
	 */
	private int layoutStartedAt;

	/**
	 * Elapsed time in milliseconds of the last update sent after a complete sweep.
	 */
	private int prevUpdate;

	/**
	 * Elapsed time in milliseconds of the last progress report sent in the middle
	 * of a sweep.
	 */
	private int prevPartialUpdate;

	/**
	 * Prepare a new layouting process, unless the current status does not require
	 * one. Well-mixed populations without layout are placed directly.
	 *
	 * @param ll the listener for updates of the layouting process
	 * @return {@code true} if relaxation sweeps are required, see
	 *         {@link #layoutSlice(double)}
	 */
	protected boolean startLayout(LayoutListener ll) {
		Status stat = getStatus();
		if (!stat.requiresLayout())
			return false;
		listener = ll;
		doLayoutPrep();
		if (stat == Status.NEEDS_LAYOUT && geometry.isType(GeometryType.WELLMIXED)) {
			completeLayout();
			return false;
		}
		nextLayoutNode = 0;
		layoutStartedAt = engine.elapsedTimeMsec();
		prevUpdate = -MIN_UPDATE_DELAY_MSEC;
		prevPartialUpdate = -MIN_UPDATE_DELAY_MSEC;
		return true;
	}

	/**
	 * Relax nodes for at most {@code maxMillis} milliseconds, or until a sweep is
	 * complete. Completed sweeps are tested for convergence and time-out, which
	 * ends the layout and logs its outcome. The {@link #listener} is notified at
	 * most every {@link #MIN_UPDATE_DELAY_MSEC} milliseconds.
	 *
	 * @param maxMillis the time budget of the slice in milliseconds, or
	 *                  {@link Double#POSITIVE_INFINITY} to complete the sweep
	 * @return {@code true} if the layouting process continues
	 */
	protected boolean layoutSlice(double maxMillis) {
		if (!isRunning)
			return false;
		int sliceStart = engine.elapsedTimeMsec();
		boolean sliced = maxMillis < Double.POSITIVE_INFINITY;
		int nLinksDone = 0;
		if (nextLayoutNode == 0 || treeNeedsRebuild)
			prepareSweep();
		for (int n = nextLayoutNode; n < nNodes; n++) {
			relax(n);
			nLinksDone += geometry.out[n].length;
			if (sliced && n + 1 < nNodes && (nLinksDone > MAX_LINKS_PER_SLICE
					|| engine.elapsedTimeMsec() - sliceStart > maxMillis)) {
				nextLayoutNode = n + 1;
				int elapsed = engine.elapsedTimeMsec() - layoutStartedAt;
				if (elapsed - prevPartialUpdate > MIN_UPDATE_DELAY_MSEC) {
					listener.layoutUpdatePartial(layoutProgress);
					prevPartialUpdate = engine.elapsedTimeMsec() - layoutStartedAt;
				}
				return isRunning;
			}
		}
		nextLayoutNode = 0;
		boolean converged = completeSweep();
		int elapsed = engine.elapsedTimeMsec() - layoutStartedAt;
		if (converged || elapsed > getLayoutTimout()) {
			endLayout(converged ? LayoutOutcome.COMPLETE : LayoutOutcome.TIMED_OUT, elapsed);
			return false;
		}
		if (elapsed - prevUpdate > MIN_UPDATE_DELAY_MSEC) {
			listener.layoutUpdate(layoutProgress);
			prevUpdate = engine.elapsedTimeMsec() - layoutStartedAt;
			prevPartialUpdate = prevUpdate;
		}
		return isRunning;
	}

	/**
	 * Finish the layouting process and log its outcome together with the final
	 * diagnostics and the remaining time.
	 *
	 * @param outcome the outcome of the layout
	 * @param elapsed the elapsed layout time in milliseconds
	 */
	private void endLayout(LayoutOutcome outcome, int elapsed) {
		nextLayoutNode = 0;
		layoutOutcome = outcome;
		double remaining = Math.max(0.0, (getLayoutTimout() - elapsed) / 1000.0);
		String result = getDimension() + "D layout " + outcome + ": " + getLayoutDiagnostics() + " | "
				+ Formatter.formatFix(remaining, 1) + " s left";
		completeLayout();
		engine.logMessage(result);
	}

	/**
	 * Compute the radius of a node from its total degree relative to the average
	 * degree of the geometry. Positive deviations use {@code pnorm}, negative
	 * deviations use {@code nnorm}.
	 * 
	 * @param nodeidx    the index of the node
	 * @param avgTot     the average total degree of the geometry
	 * @param pnorm      the scaling for nodes above the average degree
	 * @param nnorm      the scaling for nodes below the average degree
	 * @param unitradius the baseline node radius
	 * @return the radius assigned to the node
	 */
	protected double scaledNodeRadius(int nodeidx, double avgTot, double pnorm, double nnorm, double unitradius) {
		int kin = geometry.in[nodeidx].length;
		int kout = geometry.out[nodeidx].length;
		double diff = kout + kin - avgTot;
		return unitradius * (1.0 + diff * (diff > 0.0 ? pnorm : nnorm));
	}

	/**
	 * Compute the baseline node radius used when initializing layouts. The default
	 * is anchored at a medium population size and then scales slightly more
	 * strongly than inverse-square-root with population size.
	 * 
	 * @return the baseline node radius
	 */
	protected double getUnitRadius() {
		if (nNodes <= 0)
			return 0.0;
		return UNIT_RADIUS_AT_REFERENCE * Math.pow(UNIT_RADIUS_REFERENCE_SIZE / nNodes, UNIT_RADIUS_EXPONENT);
	}

	/**
	 * Collect all unique undirected edges that can be rendered for the current
	 * geometry.
	 * 
	 * @param sources the array receiving the source node index of each edge
	 * @param targets the array receiving the target node index of each edge
	 * @return the number of collected edges
	 */
	protected int collectEdges(int[] sources, int[] targets) {
		int edgeCount = 0;
		for (int i = 0; i < nNodes; i++) {
			int[] neighs = geometry.out[i];
			int nn = geometry.out[i].length;
			for (int j = 0; j < nn; j++) {
				int k = neighs[j];
				if (k < i)
					continue;
				sources[edgeCount] = i;
				targets[edgeCount] = k;
				edgeCount++;
			}
		}
		return edgeCount;
	}

	/**
	 * Collect all renderable links of a directed geometry, collapsing reciprocal
	 * pairs into a single undirected edge.
	 * 
	 * @param sources      the array receiving the source node index of each link
	 * @param targets      the array receiving the target node index of each link
	 * @param isUndirected the array receiving whether the collected link is
	 *                     undirected
	 * @return the number of collected renderable links
	 */
	protected int collectLinks(int[] sources, int[] targets, boolean[] isUndirected) {
		int linkCount = 0;
		for (int i = 0; i < nNodes; i++) {
			int[] neighs = geometry.out[i];
			int nn = geometry.out[i].length;
			for (int j = 0; j < nn; j++) {
				int k = neighs[j];
				boolean reciprocal = geometry.isNeighborOf(k, i);
				if (reciprocal && k < i)
					continue;
				sources[linkCount] = i;
				targets[linkCount] = k;
				isUndirected[linkCount] = reciprocal;
				linkCount++;
			}
		}
		return linkCount;
	}

	/**
	 * Draw a random sample without replacement from the integer range
	 * {@code [0, itemCount)}.
	 * 
	 * @param itemCount   the number of available items
	 * @param sampleCount the number of requested samples
	 * @return the sampled indices in randomized order
	 */
	protected int[] sampleIndices(int itemCount, int sampleCount) {
		int[] idxs = new int[itemCount];
		for (int i = 0; i < itemCount; i++)
			idxs[i] = i;
		for (int i = 0; i < sampleCount; i++) {
			int swap = i + rng.random0n(itemCount - i);
			int tmp = idxs[i];
			idxs[i] = idxs[swap];
			idxs[swap] = tmp;
		}
		return Arrays.copyOf(idxs, sampleCount);
	}

	/**
	 * Prepare for the layouting process.
	 */
	public void doLayoutPrep() {
		isRunning = true;
		layoutOutcome = null;
		layoutProgress = 0.0;
		useBarnesHut = false;
		treeNeedsRebuild = true;
		nNodes = geometry.getSize();
		previousForce = new double[getDimension() * nNodes];
		stepScale = new double[nNodes];
		Arrays.fill(stepScale, 1.0);
		movement2 = new double[nNodes];
		force2 = new double[nNodes];
		shapeDistances = null;
		hasShapeReference = false;
		previousSummary = null;
		summarySweeps = 0;
		stableSummaryIntervals = 0;
		summaryIntervalValid = true;
		layoutFastNodes = -1;
		initialFastNodes = -1;
		rmsMovement = Double.POSITIVE_INFINITY;
		rmsForce = Double.POSITIVE_INFINITY;
		maxMovement = Double.POSITIVE_INFINITY;
		maxForce = Double.POSITIVE_INFINITY;
		settledSweeps = 0;
		nSweeps = 0;
		annealing = 1.0;
		listener.layoutUpdate(0.0);
		boolean needsLayout = status.equals(Status.NEEDS_LAYOUT);
		setStatus(Status.LAYOUT_IN_PROGRESS);
		double unitradius = getUnitRadius();
		double pnorm = 0.0;
		double nnorm = 0.0;
		GeometryFeatures gFeats = geometry.getFeatures();
		if (gFeats.minTot != gFeats.maxTot) {
			pnorm = 2.0 / (gFeats.maxTot - gFeats.avgTot); // maximal node size is 2+1 times the average
			nnorm = 0.5 / (gFeats.avgTot - gFeats.minTot); // minimal node size is 0.5 of average
		}

		componentLinear = layoutScheme == LayoutScheme.STRUCTURE && !geometry.isType(GeometryType.WELLMIXED);
		if (componentLinear) {
			component = StressLayout.components(getNeighbours());
			componentSize = StressLayout.componentSizes(component);
			componentSum = new double[getDimension() * componentSize.length];
		}
		// make sure min/max/avg are up to date
		if (needsLayout) {
			initNodes(pnorm, nnorm, unitradius);
			nodeScale = 1.0;
			if (!geometry.isType(GeometryType.WELLMIXED) && !geometry.isType(GeometryType.COMPLETE)
					&& countLinks() <= MAX_SEED_LINKS)
				seedLayout();
			if (componentLinear)
				fitNodeRadii(false);
		}
		// what has been displayed is the starting point for the new layout
		layoutNodeScale = nodeScale;
		displayZoom = 1.0;
		repulsionScale = componentLinear ? fitRepulsionScale() : 1.0;
		nLinks = countLinks();
		if (geometry.isUndirected())
			nLinks /= 2;
		// check geometries and limit number of links to draw
		switch (geometry.getType()) {
			case HIERARCHY:
				// don't draw links for well-mixed hierarchical structures
				if (((HierarchicalGeometry) geometry).isSubtype(GeometryType.WELLMIXED))
					fLinks = 0.0;
				// should not get here for subgeometry SQUARE
				break;
			case COMPLETE:
				// skip drawing links for complete graphs exceeding 100 nodes
				if (geometry.getSize() > 100)
					fLinks = 0.0;
				break;
			default:
				break;
		}
	}

	/**
	 * Finalize the current layout synchronously. This helper is used when a layout
	 * is already in its final configuration and therefore does not need any
	 * relaxation sweeps before being presented.
	 */
	protected void completeLayout() {
		isRunning = false;
		finishLayout();
		layoutProgress = 1.0;
		setStatus(Status.HAS_LAYOUT);
		Model model = engine.getModel();
		if (model != null)
			timestamp = model.getUpdates();
		listener.layoutComplete();
	}

	/**
	 * Reduce the step of a node whose force reverses and gradually restore it
	 * when successive forces point in a consistent direction.
	 *
	 * @param nodeidx the index of the node
	 * @param x       the x component of the force
	 * @param y       the y component of the force
	 * @param z       the z component of the force
	 * @return the multiplier for this node's step
	 */
	protected double adaptStep(int nodeidx, double x, double y, double z) {
		double length = Math.sqrt(x * x + y * y + z * z);
		if (length == 0.0)
			return annealing * stepScale[nodeidx];
		x /= length;
		y /= length;
		z /= length;
		int dim = getDimension();
		int k = dim * nodeidx;
		double dot = x * previousForce[k] + y * previousForce[k + 1] + (dim > 2 ? z * previousForce[k + 2] : 0.0);
		double scale = stepScale[nodeidx];
		if (dot < -0.1)
			scale = Math.max(0.001, scale * 0.5);
		else if (dot > 0.75)
			scale = Math.min(1.0, scale * 1.05);
		stepScale[nodeidx] = scale;
		scale *= annealing;
		previousForce[k] = x;
		previousForce[k + 1] = y;
		if (dim > 2)
			previousForce[k + 2] = z;
		return scale;
	}

	/**
	 * Record a node's force and displacement for the convergence test.
	 *
	 * @param nodeidx  the index of the node
	 * @param force    the length of the force before limiting the step
	 * @param movement the length of the actual step
	 */
	protected void recordMotion(int nodeidx, double force, double movement) {
		double rUniv = getUniverseRadius();
		double normalizedForce = force / rUniv;
		double normalizedMovement = movement / rUniv;
		force2[nodeidx] = normalizedForce * normalizedForce;
		movement2[nodeidx] = normalizedMovement * normalizedMovement;
	}

	/**
	 * Get the number of nodes that moved more than half of their own diameter
	 * in the last completed sweep.
	 *
	 * @return the fast node count, or {@code -1} when unavailable
	 */
	public int getLayoutFastNodes() {
		return layoutFastNodes;
	}

	/**
	 * Check whether the fast-node count tracks the progress of the current
	 * layout, i.e. whether at least half of the nodes were fast after the first
	 * completed sweep.
	 *
	 * @return {@code true} if the fast-node count is worth reporting
	 * @see #getLayoutFastNodes()
	 */
	public boolean isLayoutProgressTracked() {
		return initialFastNodes >= TRACKED_FAST_FRACTION * nNodes && initialFastNodes > 0;
	}

	/**
	 * Get the RMS net force from the last completed sweep, normalized by the
	 * baseline layout radius.
	 *
	 * @return the normalized RMS force, or {@link Double#NaN} before a sweep
	 */
	public double getLayoutNetForce() {
		return Double.isFinite(rmsForce) ? rmsForce : Double.NaN;
	}

	/**
	 * Format the most recent complete-sweep movement and force diagnostics.
	 *
	 * @return the diagnostics, or pending indicators before the first sweep
	 */
	public String getLayoutDiagnostics() {
		double force = getLayoutNetForce();
		boolean completedSweep = Double.isFinite(force);
		int fast = getLayoutFastNodes();
		String fastText;
		if (fast >= 0) {
			fastText = fast + "/" + size();
		} else {
			fastText = completedSweep ? "n/a" : "pending";
		}
		String netForce = completedSweep ? Formatter.formatFix(force, 5) : "pending";
		return "Fast: " + fastText + " | Net force (RMS/R): " + netForce;
	}

	/**
	 * Get the normalized RMS movement required for convergence.
	 *
	 * @return the movement tolerance
	 */
	protected abstract double getMovementTolerance();

	/**
	 * Get the normalized RMS residual force required for convergence.
	 *
	 * @return the force tolerance
	 */
	protected abstract double getForceTolerance();

	/**
	 * Finish a sweep and test whether the nodes have remained nearly stationary
	 * with small residual forces for several consecutive sweeps. Also accepts
	 * bounded motion when sampled inter-node distances remain stable, so a rigid
	 * rotation or translation does not prevent convergence. A separate bounded
	 * check accepts a stable overall structure even when individual nodes drift.
	 *
	 * @return {@code true} when the layout has converged
	 */
	protected boolean completeSweep() {
		double rUniv = getUniverseRadius();
		double sumMovement = 0.0;
		double sumForce = 0.0;
		double largestMovement = 0.0;
		double largestForce = 0.0;
		int activeNodes = 0;
		boolean summaryMovementValid = true;
		boolean validRadii = true;
		for (int i = 0; i < nNodes; i++) {
			sumMovement += movement2[i];
			sumForce += force2[i];
			largestMovement = Math.max(largestMovement, movement2[i]);
			largestForce = Math.max(largestForce, force2[i]);
			double diameter = 2.0 * nodes[i].getR() / rUniv;
			if (diameter <= 0.0 || !Double.isFinite(diameter)) {
				summaryMovementValid = false;
				validRadii = false;
				continue;
			}
			double activeLimit = SUMMARY_ACTIVE_MOVEMENT * diameter;
			if (movement2[i] > activeLimit * activeLimit)
				activeNodes++;
			double maximumLimit = SUMMARY_MAX_MOVEMENT * diameter;
			if (movement2[i] > maximumLimit * maximumLimit)
				summaryMovementValid = false;
		}
		rmsMovement = Math.sqrt(sumMovement / nNodes);
		rmsForce = Math.sqrt(sumForce / nNodes);
		maxMovement = Math.sqrt(largestMovement);
		maxForce = Math.sqrt(largestForce);
		if (!Double.isFinite(rmsMovement) || !Double.isFinite(rmsForce))
			throw new IllegalStateException("Non-finite network layout force or movement");
		layoutFastNodes = validRadii ? activeNodes : -1;
		if (initialFastNodes < 0)
			initialFastNodes = layoutFastNodes;
		double movementTolerance = getMovementTolerance();
		double forceTolerance = getForceTolerance();
		boolean quiet = rmsMovement < movementTolerance
				&& maxMovement < OUTLIER_TOLERANCE_SCALE * movementTolerance
				&& rmsForce < forceTolerance && maxForce < OUTLIER_TOLERANCE_SCALE * forceTolerance;
		boolean shapeCandidate = rmsMovement < 4.0 * movementTolerance
				&& maxMovement < Math.max(SHAPE_MOVEMENT_OUTLIER_LIMIT,
						OUTLIER_TOLERANCE_SCALE * movementTolerance)
				&& rmsForce < forceTolerance && maxForce < SHAPE_FORCE_OUTLIER_LIMIT;
		if (shapeCandidate)
			quiet |= hasStableShape(movementTolerance);
		else
			hasShapeReference = false;
		nSweeps++;
		if (componentLinear && nSweeps > ANNEAL_SWEEPS)
			annealing = (double) ANNEAL_SWEEPS / nSweeps;
		settledSweeps = quiet ? settledSweeps + 1 : 0;
		summaryIntervalValid &= summaryMovementValid && activeNodes <= SUMMARY_ACTIVE_FRACTION * nNodes
				&& maxForce < SUMMARY_MAX_FORCE;
		boolean stableSummary = false;
		if (++summarySweeps == SUMMARY_INTERVAL) {
			summarySweeps = 0;
			stableSummary = updateStructureSummary();
			summaryIntervalValid = true;
		}
		double progress = Math.min(movementTolerance / rmsMovement, forceTolerance / rmsForce);
		progress = Math.min(progress, OUTLIER_TOLERANCE_SCALE * movementTolerance / maxMovement);
		progress = Math.min(progress, OUTLIER_TOLERANCE_SCALE * forceTolerance / maxForce);
		layoutProgress = Math.max(layoutProgress, Math.min(0.99, Math.max(Double.MIN_VALUE, progress)));
		return settledSweeps >= SETTLED_SWEEPS || stableSummary;
	}

	/**
	 * Compare global link-length and sampled pair-distance summaries with the
	 * preceding interval. Motion and force bounds must hold in every sweep of
	 * each accepted interval.
	 *
	 * @return whether the structure has been stable for enough intervals
	 */
	private boolean updateStructureSummary() {
		double rUniv = getUniverseRadius();
		double linkSum = 0.0;
		double linkSum2 = 0.0;
		double extentSum2 = 0.0;
		long linkCount = 0;
		int nReferences = Math.min(nNodes, SHAPE_REFERENCE_NODES);
		for (int i = 0; i < nNodes; i++) {
			for (int neighbor : geometry.out[i]) {
				if (neighbor == i)
					continue;
				double distance = nodes[i].distance(nodes[neighbor]) / rUniv;
				linkSum += distance;
				linkSum2 += distance * distance;
				linkCount++;
			}
			for (int k = 0; k < nReferences; k++) {
				int reference = referenceNode(k, nReferences);
				extentSum2 += nodes[i].distance2(nodes[reference]) / (rUniv * rUniv);
			}
		}
		double[] summary = {
				linkCount == 0 ? 0.0 : linkSum / linkCount,
				linkCount == 0 ? 0.0 : Math.sqrt(linkSum2 / linkCount),
				Math.sqrt(extentSum2 / nNodes / nReferences)
		};
		boolean stable = previousSummary != null && summaryIntervalValid
				&& linkCount > 0 && summary[0] > 0.0 && summary[2] > 0.0;
		for (int i = 0; i < summary.length; i++) {
			if (!Double.isFinite(summary[i]))
				throw new IllegalStateException("Non-finite network layout structure summary");
			if (previousSummary != null && Math.abs(summary[i] - previousSummary[i]) > SUMMARY_TOLERANCE
					* Math.max(summary[i], previousSummary[i]))
				stable = false;
		}
		previousSummary = summary;
		stableSummaryIntervals = stable ? stableSummaryIntervals + 1 : 0;
		return stableSummaryIntervals >= STABLE_SUMMARY_INTERVALS;
	}

	/**
	 * Get the index of the {@code k}-th of {@code nReferences} reference nodes,
	 * evenly sampled across all nodes, for comparing distances between sweeps.
	 *
	 * @param k           the index of the reference
	 * @param nReferences the number of references
	 * @return the index of the reference node
	 */
	private int referenceNode(int k, int nReferences) {
		return (int) ((double) k * nNodes / nReferences);
	}

	/**
	 * Compare distances to evenly sampled reference nodes with the previous
	 * completed sweep. Per-node and aggregate bounds prevent a small average
	 * change from hiding a moving node.
	 *
	 * @param tolerance normalized RMS distance-change tolerance
	 * @return whether the sampled shape has remained stable
	 */
	private boolean hasStableShape(double tolerance) {
		double rUniv = getUniverseRadius();
		int nReferences = Math.min(nNodes, SHAPE_REFERENCE_NODES);
		if (shapeDistances == null)
			shapeDistances = new double[nNodes * nReferences];
		double sumChange = 0.0;
		double maxNodeChange = 0.0;
		for (int i = 0; i < nNodes; i++) {
			double nodeChange = 0.0;
			for (int k = 0; k < nReferences; k++) {
				int reference = referenceNode(k, nReferences);
				int index = i * nReferences + k;
				double distance = nodes[i].distance(nodes[reference]) / rUniv;
				double change = distance - shapeDistances[index];
				shapeDistances[index] = distance;
				nodeChange += change * change;
			}
			nodeChange /= nReferences;
			sumChange += nodeChange;
			maxNodeChange = Math.max(maxNodeChange, nodeChange);
		}
		boolean stable = hasShapeReference && Math.sqrt(sumChange / nNodes) < tolerance
				&& Math.sqrt(maxNodeChange) < SHAPE_OUTLIER_SCALE * tolerance;
		hasShapeReference = true;
		return stable;
	}

	/**
	 * Get the number of spatial dimensions of the layout.
	 *
	 * @return {@code 2} or {@code 3}
	 */
	protected abstract int getDimension();

	/**
	 * Get the baseline radius of the layout universe, which sets the natural length
	 * scale of the forces and normalizes forces and movements.
	 *
	 * @return the radius of the universe
	 */
	protected abstract double getUniverseRadius();

	/**
	 * Copy the coordinates of {@code node} into {@code dest}, starting at
	 * {@code offset}, with {@link #getDimension()} entries.
	 *
	 * @param node   the node
	 * @param dest   the destination array
	 * @param offset the index of the first coordinate in {@code dest}
	 */
	protected abstract void copyCoordinates(N node, double[] dest, int offset);

	/**
	 * Set the coordinates of {@code node} to the {@link #getDimension()} entries
	 * of {@code src}, starting at {@code offset}. The radius of the node remains
	 * unchanged.
	 *
	 * @param node   the node
	 * @param src    the source array
	 * @param offset the index of the first coordinate in {@code src}
	 */
	protected abstract void pasteCoordinates(N node, double[] src, int offset);

	/**
	 * Get the coordinates of all nodes.
	 *
	 * @return the coordinates with {@link #getDimension()} consecutive entries per
	 *         node
	 */
	private double[] getCoordinates() {
		int dim = getDimension();
		double[] coords = new double[dim * nNodes];
		for (int i = 0; i < nNodes; i++)
			copyCoordinates(nodes[i], coords, dim * i);
		return coords;
	}

	/**
	 * Get the neighbours of all nodes irrespective of the direction of links.
	 *
	 * @return the neighbours of each node
	 */
	private int[][] getNeighbours() {
		return geometry.isUndirected() ? geometry.out : StressLayout.merge(geometry.out, geometry.in);
	}

	/**
	 * Move the nodes from their default seed to a layout that reflects the hop
	 * distances between nodes, scaled to the extent of the default seed. Forces
	 * then only need to settle details, which takes fewer sweeps and prevents
	 * large scale tangles.
	 *
	 * @see StressLayout
	 */
	private void seedLayout() {
		int dim = getDimension();
		double[] seed = StressLayout.layout(getNeighbours(), dim, rng);
		double extent = StressLayout.center(seed, dim);
		if (!(extent > 0.0))
			return;
		double scale = StressLayout.center(getCoordinates(), dim) / extent;
		for (int k = 0; k < seed.length; k++)
			seed[k] *= scale;
		for (int i = 0; i < nNodes; i++)
			pasteCoordinates(nodes[i], seed, dim * i);
	}

	/**
	 * Determine the strength of the repulsion for which the network is in
	 * equilibrium at its current size. Without the linear part of the pair force
	 * between nodes of the same component, the size of the layout is set by the
	 * balance of repulsion and springs alone.
	 * <p>
	 * In equilibrium, the forces <code>F<sub>i</sub></code> satisfy
	 * <code>&sum; k<sub>i</sub> F<sub>i</sub> x<sub>i</sub> = 0</code> (virial
	 * theorem) for any weights <code>k<sub>i</sub></code>. The springs pull each
	 * node towards the mean position of its neighbours. With the degrees of nodes
	 * as weights, action equals reaction along each link, such that every link
	 * contributes its length times the gap between its nodes. The repulsion
	 * between two nodes decreases with the inverse of their distance, such that
	 * every pair in the same component contributes the mean of their degrees,
	 * regardless of their positions, times the strength of the repulsion. This
	 * neglects that, on average, hubs are closer to the center. Consequently, the
	 * strength is set by the springs.
	 *
	 * @return the strength of the repulsion or {@code 1} if there are no links
	 */
	private double fitRepulsionScale() {
		int dim = getDimension();
		double[] pos = getCoordinates();
		int[][] links = getNeighbours();
		double springs = 0.0;
		// total degree of each component
		double[] degrees = new double[componentSize.length];
		for (int i = 0; i < nNodes; i++) {
			degrees[component[i]] += links[i].length;
			// every link is counted twice
			for (int neigh : links[i]) {
				double dist = StressLayout.distance(pos, dim, i, neigh);
				springs += 0.5 * dist * (dist - nodes[i].getR() - nodes[neigh].getR());
			}
		}
		double pairs = 0.0;
		for (int c = 0; c < degrees.length; c++)
			pairs += 0.5 * degrees[c] * (componentSize[c] - 1);
		if (!(pairs > 0.0 && springs > 0.0))
			return 1.0;
		double rUniv = getUniverseRadius();
		return springs * nNodes / (pairs * rUniv * rUniv);
	}

	/**
	 * Adjust the size of nodes to the layout, see {@link #nodeScale}. Nodes have
	 * their default size relative to the extent of the layout, except that the mean
	 * diameter exceeds neither the typical (median) distance between nearest
	 * neighbours nor half the mean length of links. Larger nodes would overlap,
	 * repel each other much more strongly and distort the layout. In animated
	 * layouts the size of nodes is adjusted whenever the network is displayed but
	 * without affecting the forces, see {@link #restoreLayout()}.
	 *
	 * @param isDefault {@code true} if nodes currently have their default size and
	 *                  {@code false} if their size is scaled by {@link #nodeScale}
	 */
	protected void fitNodeRadii(boolean isDefault) {
		double current = isDefault ? 1.0 : nodeScale;
		double meanR = 0.0;
		for (N node : nodes)
			meanR += node.getR() / (current * nNodes);
		int dim = getDimension();
		double[] pos = getCoordinates();
		int nSamples = Math.min(nNodes, MAX_NEAREST_SAMPLES);
		double[] nearest = new double[nSamples];
		for (int s = 0; s < nSamples; s++) {
			int i = referenceNode(s, nSamples);
			nearest[s] = Double.POSITIVE_INFINITY;
			for (int j = 0; j < nNodes; j++)
				if (j != i)
					nearest[s] = Math.min(nearest[s], StressLayout.distance(pos, dim, i, j));
		}
		Arrays.sort(nearest);
		double diameter = nearest[nSamples / 2];
		double sumLink = 0.0;
		for (int i = 0; i < nNodes; i++)
			for (int neigh : geometry.out[i])
				sumLink += StressLayout.distance(pos, dim, i, neigh);
		if (sumLink > 0.0)
			diameter = Math.min(diameter, 0.5 * sumLink / countLinks());
		double fitted = Math.min(StressLayout.center(pos, dim) / getUniverseRadius(), 0.5 * diameter / meanR);
		if (fitted > 0.0 && fitted < Double.POSITIVE_INFINITY)
			nodeScale = fitted;
		for (N node : nodes)
			node.scaleR(nodeScale / current);
	}

	/**
	 * Magnify the layout for display. Coordinates and radii of nodes are scaled by
	 * the same factor.
	 *
	 * @param zoom the magnification
	 * @see #restoreLayout()
	 */
	protected void zoomLayout(double zoom) {
		double[] pos = getCoordinates();
		for (int k = 0; k < pos.length; k++)
			pos[k] *= zoom;
		int dim = getDimension();
		for (int i = 0; i < nNodes; i++) {
			pasteCoordinates(nodes[i], pos, dim * i);
			nodes[i].scaleR(zoom);
		}
		nodeScale *= zoom;
		displayZoom *= zoom;
	}

	/**
	 * Undo adjustments of the size of nodes and the magnification for display.
	 * Otherwise they feed back into the forces, such that animated layouts differ
	 * from those that are not animated and may even fail to converge. Only relevant
	 * for {@link LayoutScheme#STRUCTURE}.
	 *
	 * @see #finishLayout()
	 */
	private void restoreLayout() {
		if (!componentLinear)
			return;
		if (displayZoom != 1.0)
			zoomLayout(1.0 / displayZoom);
		displayZoom = 1.0;
		if (nodeScale != layoutNodeScale)
			for (N node : nodes)
				node.scaleR(layoutNodeScale / nodeScale);
		nodeScale = layoutNodeScale;
	}

	/**
	 * Prepare the spatial approximation for the next part of a sweep. Large
	 * networks rebuild the Barnes-Hut {@link #tree} from the current node
	 * positions. Reverts any adjustments for displaying the layout.
	 *
	 * @see #getBarnesHutThreshold()
	 */
	public void prepareSweep() {
		restoreLayout();
		useBarnesHut = nNodes >= getBarnesHutThreshold();
		treeNeedsRebuild = false;
		if (!useBarnesHut)
			return;
		int dim = getDimension();
		if (tree == null)
			tree = new BarnesHutTree(dim);
		if (treePos.length < dim * nNodes)
			treePos = new double[dim * nNodes];
		double maxR = 0.0;
		for (int i = 0; i < nNodes; i++) {
			copyCoordinates(nodes[i], treePos, dim * i);
			maxR = Math.max(maxR, nodes[i].getR());
		}
		treeMargin = 2.0 * maxR;
		tree.build(treePos, nNodes);
		if (!componentLinear)
			return;
		Arrays.fill(componentSum, 0.0);
		for (int i = 0; i < nNodes; i++)
			for (int d = 0; d < dim; d++)
				componentSum[dim * component[i] + d] += treePos[dim * i + d];
	}

	/**
	 * Track the shift of node {@code nodeidx} in the Barnes-Hut {@link #tree} and
	 * in the coordinate sums of its component, see {@link #componentSum}, if used.
	 *
	 * @param nodeidx the index of the node
	 * @param dx      the shift along the first axis
	 * @param dy      the shift along the second axis
	 * @param dz      the shift along the third axis, ignored in 2D
	 */
	protected void trackShift(int nodeidx, double dx, double dy, double dz) {
		if (!useBarnesHut)
			return;
		tree.shift(nodeidx, dx, dy, dz);
		if (!componentLinear)
			return;
		int dim = getDimension();
		int c = dim * component[nodeidx];
		componentSum[c] += dx;
		componentSum[c + 1] += dy;
		if (dim > 2)
			componentSum[c + 2] += dz;
	}

	/**
	 * Calculate the long-range repulsion of a node due to a distant cell of the
	 * Barnes-Hut {@link #tree}, which is approximated by a multipole expansion about
	 * the center of mass of the cell up to the second moments (quadrupole). The
	 * repulsion of a single node at (unscaled) distance vector {@code v} is {@code
	 * R<sup>2</sup> v/|v|<sup>2</sup>}, i.e. the gradient of {@code R<sup>2</sup>
	 * log|v|}, where {@code R} denotes the radius of the universe, times {@link
	 * #repulsionScale}. The linear part of the force is exact and handled
	 * separately. The coefficients of the force are stored in {@link #farForce} and
	 * {@link #farQuad}.
	 * <p>
	 * With {@code Q} denoting the second moments of the cell about its center of
	 * mass, the expansion of the force is
	 * {@code R<sup>2</sup> [(m + (4 v<sup>T</sup>Qv/d<sup>2</sup> - tr Q)/d<sup>2</sup>) v - 2 Qv/d<sup>2</sup>]/d<sup>2</sup>}
	 * for a cell with {@code m} nodes at distance {@code d=|v|}.
	 *
	 * @param mass  the number of nodes in the cell
	 * @param dist2 the squared distance from the center of mass of the cell
	 * @param vQv   the quadratic form {@code v<sup>T</sup>Qv} of the distance
	 *              vector
	 * @param trQ   the trace of the second moments
	 */
	protected void farField(double mass, double dist2, double vQv, double trQ) {
		double rUniv = getUniverseRadius();
		double r2 = repulsionScale * rUniv * rUniv;
		double id2 = 1.0 / dist2;
		double s = vQv * id2;
		farForce = r2 * id2 * (mass + (4.0 * s - trQ) * id2);
		farQuad = 2.0 * r2 * id2 * id2;
	}

	/**
	 * Get the minimum network size for using the spatial approximation.
	 *
	 * @return the minimum number of nodes
	 */
	protected int getBarnesHutThreshold() {
		return BARNES_HUT_MIN_NODES;
	}

	/**
	 * Generate the initial placement of all nodes. The size of nodes scales with
	 * their total number of incoming and outgoing links in heterogeneous networks.
	 * 
	 * @param pnorm      the maximal radius of a node
	 * @param nnorm      the minimal radius of a node
	 * @param unitradius the reference radius of a node
	 */
	public abstract void initNodes(double pnorm, double nnorm, double unitradius);

	/**
	 * Relax a node by adjusting its position in response to attraction from its
	 * neighbours and repulsion from other nodes.
	 * 
	 * @param nodeidx the index of the node to relax
	 */
	public abstract void relax(int nodeidx);

	/**
	 * Relaxes the network node with index {@code nodeidx}. The attraction and
	 * repulsion forces act on the node for a time interval {@code dt}. The actual
	 * step is bounded and may be reduced to damp oscillations.
	 * 
	 * @param nodeidx the index of the node to relax
	 * @param dt      the time interval
	 * 
	 * @see Network#relax(int)
	 */
	public abstract void relax(int nodeidx, double dt);

	/**
	 * Calculate the net repulsion (overall direction and magnitude) acting on the
	 * node with index {@code nodeidx} and store it in {@link #repulsion}.
	 * Implementations may include additional
	 * short-range penalties here, for example to discourage overlap between nodes
	 * with finite size.
	 * 
	 * <h4>Note:</h4>
	 * To prevent disjoint parts of a network (and unstructured populations, in
	 * particular) to continue to fly apart, the repulsion changes sign, i.e. turns
	 * into attraction, once the distance between nodes exceeds the radius of the
	 * universe.
	 * 
	 * @param nodeidx the index of the node to relax
	 */
	protected abstract void repulsion(int nodeidx);

	/**
	 * Calculate the net attraction (overall direction and magnitude) of the node
	 * with index {@code nodeidx} to its neighbours and store it in
	 * {@link #attraction}.
	 * 
	 * @param nodeidx the index of the node to relax
	 */
	protected abstract void attraction(int nodeidx);

	/**
	 * Add the finishing touches to the graph layout:
	 * <ol>
	 * <li>shift center of mass into origin
	 * <li>rescale size of graph
	 * <li>find number of links
	 * </ol>
	 */
	public abstract void finishLayout();

	/**
	 * Stop the layouting process early. The nodes keep their current positions and
	 * the layout completes immediately, including the notification of the
	 * {@link #listener}. Must be called on the thread running the layout.
	 *
	 * @return {@code true} if a running layout was stopped
	 * @see #cancelLayout()
	 */
	public boolean abortLayout() {
		if (!isRunning)
			return false;
		endLayout(LayoutOutcome.ABORTED, engine.elapsedTimeMsec() - layoutStartedAt);
		return true;
	}

	/**
	 * Get the outcome of the most recent layouting process.
	 *
	 * @return the outcome, or {@code null} while the layout is running or if no
	 *         relaxation was required
	 */
	public LayoutOutcome getLayoutOutcome() {
		return layoutOutcome;
	}

	/**
	 * Discard a running layouting process without notifying the
	 * {@link #listener}; the network requires a new layout. Called when the
	 * network is reset.
	 *
	 * @see #abortLayout()
	 */
	public void cancelLayout() {
		if (isRunning)
			setStatus(Status.NEEDS_LAYOUT);
		isRunning = false;
	}

	/**
	 * The minimum default timeout for layout calculations in milliseconds.
	 */
	private static final int DEFAULT_LAYOUT_TIMEOUT = 5000;

	/**
	 * The minimum default timeout, or the explicitly configured timeout, in
	 * milliseconds.
	 */
	protected int layoutTimeout = DEFAULT_LAYOUT_TIMEOUT;

	/**
	 * Whether an explicit timeout overrides the size-aware default.
	 */
	private boolean layoutTimeoutConfigured;

	/**
	 * Maximum node count used when scaling the default timeout.
	 */
	private static final int TIMEOUT_SIZE_LIMIT = 2000;

	/**
	 * Default layout time in milliseconds per node, subject to the minimum and
	 * maximum timeouts.
	 */
	private static final int TIMEOUT_PER_NODE = 20;

	/**
	 * Set an explicit timeout for layout calculations, overriding the size-aware
	 * default.
	 * 
	 * @param msec the timeout in milliseconds, or {@code 0} or less to restore the
	 *             size-aware default
	 */
	public void setLayoutTimout(int msec) {
		if (msec <= 0) {
			layoutTimeout = DEFAULT_LAYOUT_TIMEOUT;
			layoutTimeoutConfigured = false;
			return;
		}
		layoutTimeout = msec;
		layoutTimeoutConfigured = true;
	}

	/**
	 * Get the timeout for layout calculations. Unless explicitly configured, it
	 * increases with the network size from 5 seconds to at most 40 seconds.
	 * 
	 * @return the timeout in milliseconds
	 */
	public int getLayoutTimout() {
		if (layoutTimeoutConfigured)
			return layoutTimeout;
		return Math.max(layoutTimeout, TIMEOUT_PER_NODE * Math.min(geometry.getSize(), TIMEOUT_SIZE_LIMIT));
	}

	/**
	 * Get the geometry that is backing this network.
	 * 
	 * @return the backing geometry
	 */
	public AbstractGeometry getGeometry() {
		return geometry;
	}

	/**
	 * Generate the links for the current configuration of the network.
	 */
	public abstract void linkNodes();

	/**
	 * Shake the network by randomly shifting the position of all nodes by an amount
	 * of up to {@code quake} in any coordinate.
	 * 
	 * @param ll    the layout listener
	 * @param quake the maximum shift in any coordinate
	 */
	public void shake(LayoutListener ll, double quake) {
		if (status.equals(Status.NO_LAYOUT) || status.equals(Status.HAS_MESSAGE))
			return; // nothing to shake (lattice)
		double scaledquake = quake * radius;
		for (N node : nodes)
			node.shake(scaledquake);
		setStatus(Status.ADJUST_LAYOUT);
		doLayout(ll);
	}

	/**
	 * Scale the radius of the network to {@code newradius}. Scales the radii of all
	 * nodes accordingly.
	 * 
	 * @param newradius the new radius of the network
	 */
	public void scaleRadiusTo(double newradius) {
		double scale = newradius / this.radius;
		this.radius = newradius;
		for (N node : nodes)
			node.scaleR(scale);
	}

	/**
	 * Set the radius of the network to {@code radius}.
	 * 
	 * @param radius the radius of the network
	 */
	public void setRadius(double radius) {
		this.radius = radius;
	}

	/**
	 * Get the radius of the network.
	 * 
	 * @return the radius of the network
	 */
	public double getRadius() {
		return radius;
	}

	/**
	 * Set the status of the layouting process to {@code status}.
	 * 
	 * @param status the status of the layouting process
	 * 
	 * @see Status
	 */
	public void setStatus(Status status) {
		this.status = status;
	}

	/**
	 * Get the status of the layouting process.
	 * 
	 * @return the status of the layouting process
	 */
	public Status getStatus() {
		if (geometry.isType(GeometryType.DYNAMIC) && status == Status.HAS_LAYOUT
				&& Math.abs(engine.getModel().getUpdates() - timestamp) > Model.EPS)
			status = Status.ADJUST_LAYOUT;
		return status;
	}

	/**
	 * Checks the status of the layouting process.
	 * 
	 * @param stat the status to check
	 * @return {@code true} if the current status is {@code stat}
	 */
	public boolean isStatus(Status stat) {
		return status.equals(stat);
	}

	/**
	 * Get the timestamp of the last time the layouting process has completed.
	 * 
	 * @return the timestamp
	 */
	public double getTimestamp() {
		return timestamp;
	}

	@Override
	public void clear() {
		nLinks = 0;
		nNodes = 0;
		// set status to lattice
		setStatus(Status.NO_LAYOUT);
		// opportunity to free memory
	}

	@Override
	public int size() {
		return nNodes;
	}

	/**
	 * Get the number of links in the network.
	 * 
	 * @return the number of links
	 */
	public int getNLinks() {
		return nLinks;
	}

	@Override
	public boolean contains(Object o) {
		for (int n = 0; n >= nodes.length; n--) {
			if (nodes[n].equals(o))
				return true;
		}
		return false;
	}

	@Override
	public N set(int index, N element) {
		N old = nodes[index];
		nodes[index] = element;
		return old;
	}

	@Override
	public int indexOf(Object o) {
		for (int n = 0; n >= nodes.length; n--) {
			if (nodes[n].equals(o))
				return n;
		}
		return -1;
	}

	@Override
	public int lastIndexOf(Object o) {
		for (int n = nodes.length - 1; n >= 0; n--) {
			if (nodes[n].equals(o))
				return n;
		}
		return -1;
	}

	/**
	 * Counter for the iterator over all nodes.
	 */
	private int idx = 0;

	@Override
	public boolean hasNext() {
		return (idx >= 0 && idx < nNodes);
	}

	@Override
	public N next() {
		if (!hasNext()) {
			throw new java.util.NoSuchElementException();
		}
		return get(idx++);
	}

	@Override
	public Iterator<N> iterator() {
		return new Iterator<N>() {

			/**
			 * Counter for the iterator over all nodes.
			 */
			private int iidx = 0;

			@Override
			public boolean hasNext() {
				return (iidx >= 0 && iidx < nNodes);
			}

			@Override
			public N next() {
				if (!hasNext()) {
					throw new java.util.NoSuchElementException();
				}
				return get(iidx++);
			}
		};
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null || getClass() != obj.getClass())
			return false;
		Network<?> other = (Network<?>) obj;
		// Compare relevant fields for equality
		if (nNodes != other.nNodes)
			return false;
		if (nLinks != other.nLinks)
			return false;
		if (Double.compare(radius, other.radius) != 0)
			return false;
		if (geometry != null ? !geometry.equals(other.geometry) : other.geometry != null)
			return false;
		// Compare nodes array if needed
		return Arrays.equals(nodes, other.nodes);
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = Integer.hashCode(nNodes);
		result = prime * result + Integer.hashCode(nLinks);
		result = 31 * result + Double.hashCode(radius);
		result = prime * result + (geometry != null ? geometry.hashCode() : 0);
		result = prime * result + Arrays.hashCode(nodes);
		return result;
	}
}
