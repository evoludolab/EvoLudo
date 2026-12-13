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

package org.evoludo.graphics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.evoludo.graphics.AbstractGraph.Zooming;
import org.evoludo.math.ArrayMath;
import org.evoludo.simulator.ColorMap;
import org.evoludo.simulator.Network;
import org.evoludo.simulator.Network.LayoutOutcome;
import org.evoludo.simulator.Network.LayoutScheme;
import org.evoludo.simulator.Network.Status;
import org.evoludo.simulator.geometries.AbstractGeometry;
import org.evoludo.simulator.geometries.GeometryFeatures;
import org.evoludo.simulator.geometries.GeometryType;
import org.evoludo.simulator.geometries.HierarchicalGeometry;
import org.evoludo.simulator.models.Model;
import org.evoludo.simulator.modules.Module;
import org.evoludo.simulator.views.AbstractView;
import org.evoludo.ui.ContextMenu;
import org.evoludo.ui.ContextMenuCheckBoxItem;
import org.evoludo.ui.ContextMenuItem;
import org.evoludo.ui.ContextMenuRadioItem;
import org.evoludo.ui.Overlay;
import org.evoludo.ui.ProgressBar;
import org.evoludo.util.CLOParser;
import org.evoludo.util.CLOption;
import org.evoludo.util.Formatter;
import org.evoludo.util.NativeJS;

import com.google.gwt.core.client.Duration;
import com.google.gwt.core.client.JsArray;
import com.google.gwt.core.client.Scheduler;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.dom.client.Touch;
import com.google.gwt.event.dom.client.DoubleClickEvent;
import com.google.gwt.event.dom.client.DoubleClickHandler;
import com.google.gwt.event.dom.client.MouseDownEvent;
import com.google.gwt.event.dom.client.TouchMoveEvent;
import com.google.gwt.event.dom.client.TouchStartEvent;
import com.google.gwt.event.shared.HandlerRegistration;
import com.google.gwt.safehtml.shared.SafeHtmlBuilder;
import com.google.gwt.user.client.ui.Label;

/**
 * Abstract base class for visualizing a population as a graph. GenericPopGraph
 * ties a population AbstractGeometry to an optional Network representation and
 * provides common support for layouting, drawing, interaction and debugging for
 * concrete graph views (2D/3D, lattice or general network).
 *
 * <h2>Key responsibilities:</h2>
 * <ul>
 * <li>Manage the backing AbstractGeometry and its Network (if present). The
 * network may be null for models without spatial structure (e.g. ODE/SDE).</li>
 * <li>Coordinate layouting: static lattice layouts are drawn directly via
 * {@link #drawLattice()}; {@link #drawNetwork()} is used for dynamic/network
 * layouts which calls back via {@link Network.LayoutListener} and this class
 * drives the animation and final drawing via {@link #layoutNetwork()} and
 * {@link #drawNetwork()}.</li>
 * <li>Provide common interaction handling: tooltips, double-clicks, touch
 * gestures (single/double tap, long press, pinch zoom), mouse cursor
 * styling when hovering nodes, and context menu entries (network submenu,
 * clear history, debug submenu).</li>
 * <li>Maintain display state such as labelling, color mapping for node
 * traits, invalidation/refresh logic and flags controlling animated
 * layouting.</li>
 * </ul>
 *
 * <h2>Design notes and behavior:</h2>
 * <ul>
 * <li>The class is generic in the node color/type T and the concrete Network
 * implementation N. Subclasses are responsible for converting node data
 * to CSS color strings and for hit-testing nodes at screen coordinates.</li>
 * <li>Subclasses must implement the rendering and hit-testing contract:
 * {@link #drawLattice()}, {@link #drawNetwork()}, {@link #getCSSColorAt(int)}
 * and {@link #findNodeAt(int,int)}. These methods encapsulate geometry-specific
 * drawing and input logic.</li>
 * <li>Layout updates are coordinated with the Network. For animated layouts
 * the class may repeatedly request redraws during progress updates; for
 * non-animated or very large networks animation can be disabled using the
 * animate flag and size threshold constants.</li>
 * <li>{@link #layoutUpdate(double)} and {@link #layoutComplete()} are
 * synchronized and used by the Network to report progress and completion.
 * {@link #layoutNetwork()} ensures that a layout exists before calling
 * {@link #drawNetwork()}.</li>
 * <li>Touch handling distinguishes single tap, double tap, long press and
 * multi-touch gestures to support node selection, tooltip display,
 * pinching zoom and invoking node-specific actions.</li>
 * <li>Context menu population is centralized here. Implementations add
 * graph-specific menu items but benefit from the common items provided
 * (network, clear history and debug/update options). The debug
 * submenu is gated by view capabilities and model type.</li>
 * <li>Invalidation resets the network (if present) and marks the view for
 * redraw; {@link #update(double)} defers layout work using a scheduler
 * to allow dependent views (3D rendering) to become ready.</li>
 * <li>TooltipProvider integration: if the view implements TooltipProvider.Index
 * the class will use it to produce tooltips for nodes; otherwise a fallback
 * basic provider may be used when available.</li>
 * </ul>
 *
 * <h2>Important fields and conventions referenced by subclasses:</h2>
 * <ul>
 * <li>{@code geometry} - the population structure (may be null for non-spatial
 * models).</li>
 * <li>{@code network} - the Network representation derived from the geometry
 * (may be null).</li>
 * <li>{@code data} - array of node trait values used for coloring or other
 * per-node state.</li>
 * <li>{@code colorMap} - maps node trait values (T) to display colors.</li>
 * <li>{@code label} - optional label displayed on the graph wrapper.</li>
 * <li>{@code animation} - whether layout progress is animated, see
 * {@link LayoutOption}.</li>
 * <li>{@code invalidated} / {@code noGraph} / {@code hasMessage} - control
 * redraw and message display behavior.</li>
 * <li>{@code hitNode} - index of last node hit by touch/mouse
 * interactions.</li>
 * <li>Return codes for {@link #findNodeAt(int,int)}:
 * {@code FINDNODEAT_OUT_OF_BOUNDS} and {@code FINDNODEAT_UNIMPLEMENTED} are
 * used to signal special cases.</li>
 * </ul>
 *
 * <h2>Extensibility:</h2>
 * Subclasses should concentrate on rendering and input mapping for a specific
 * geometry (e.g. linear history plot, 2D lattice, 3D view). They should:
 * <ol>
 * <li>Populate and maintain the {@code data} array and {@code colorMap} as
 * needed.</li>
 * <li>Implement {@link #getCSSColorAt(int)} to return a valid CSS color string
 * for a node.</li>
 * <li>Implement {@link #drawLattice()} for static lattice-based layouts and
 * {@link #drawNetwork()} for network-based rendering. {@link #drawNetwork()} is
 * invoked after network layout is finished (or repeatedly during animated
 * layout).</li>
 * <li>Implement {@link #findNodeAt(int,int)} to map screen coordinates to node
 * indices and honor the documented special return values.</li>
 * </ol>
 * 
 * @param <T> the type for storing the color data
 * @param <N> the type of the network representation, 2D or 3D
 * 
 * @see PopGraph2D
 * @see PopGraph3D
 * @see Network2DGWT
 * @see Network3DGWT
 * 
 * @author Christoph Hauert
 */
public abstract class GenericPopGraph<T, N extends Network<?>> extends AbstractGraph<T[]>
		implements Network.LayoutListener, Zooming, DoubleClickHandler {

	/**
	 * Views implementing this interface advertise that their population graphs
	 * should expose the debug submenu.
	 */
	public interface HasDebugMenu {
	}

	/**
	 * The CSS class name for changing the cursor when hovering over a node.
	 */
	public static final String EVOLUDO_CURSOR_NODE = "evoludo-cursorPointNode";

	/**
	 * The structure of the population.
	 */
	protected AbstractGeometry geometry;

	/**
	 * The network representation of the population structure or {@code null} if not
	 * applicable.
	 */
	protected N network;

	/**
	 * The array to store the data for drawing the population structure.
	 */
	protected T[] data;

	/**
	 * Time in milliseconds to keep the overlay showing after a layout finished.
	 */
	static final int LAYOUT_DONE_OVERLAY_MS = 1000;

	/**
	 * Time in milliseconds to keep the overlay showing after a layout was aborted,
	 * long enough to read how to resume it.
	 */
	static final int LAYOUT_ABORTED_OVERLAY_MS = 3000;

	/**
	 * The label of the context menu entry to shake the network.
	 */
	static final String SHAKE_LABEL = "Shake";

	/**
	 * The keyboard shortcut to shake the network.
	 */
	static final String SHAKE_KEY = "S";

	/**
	 * Maximum number of vertices for animated layouts.
	 */
	static final int MAX_ANIMATE_LAYOUT_VERTICES_DEFAULT = 1000;

	/**
	 * Maximum number of edges in network for animated layout.
	 */
	static final int MAX_ANIMATE_LAYOUT_LINKS_DEFAULT = 5000;

	/**
	 * The options of the layouting process, provided as view options and
	 * recognized by {@link GenericPopGraph#parse(String)}.
	 */
	public enum LayoutOption implements CLOption.Key {

		/**
		 * Animate the layout regardless of the size of the network ({@code +animate},
		 * the default if no sign is given) or never ({@code -animate}).
		 */
		ANIMATE("animate", "animate layout (+animate: always, -animate: never)"),

		/**
		 * Time-out of the layouting process in seconds, e.g. {@code timeout=30}.
		 */
		TIMEOUT("timeout", "layout time-out in seconds (timeout=<s>)");

		/**
		 * The key of the option.
		 */
		private final String key;

		/**
		 * The brief description of the option for the help screen.
		 */
		private final String title;

		/**
		 * Create a layout option with the given key and description.
		 *
		 * @param key   the key of the option
		 * @param title the description of the option
		 */
		LayoutOption(String key, String title) {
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
	 * The description of the layout options for the help screen.
	 *
	 * @return the description of the layout options
	 */
	public static String getLayoutOptionsDescription() {
		return CLOption.getDescriptionKey(LayoutOption.values()) + "\n"
				+ CLOption.getDescriptionKey(LayoutScheme.values());
	}

	/**
	 * The animation of the network layouting process.
	 */
	protected enum Animation {

		/**
		 * Animate small networks only (default).
		 */
		AUTO,

		/**
		 * Animate regardless of the size of the network.
		 */
		ALWAYS,

		/**
		 * Never animate.
		 */
		NEVER
	}

	/**
	 * The animation of the network layouting process.
	 */
	protected Animation animation = Animation.AUTO;

	/**
	 * The time-out of the layouting process in milliseconds or {@code 0} for the
	 * default.
	 *
	 * @see Network#setLayoutTimout(int)
	 */
	private int layoutTimeout = 0;

	/**
	 * The layout scheme requested through the view options or {@code null} if none
	 * was requested. The scheme in effect is the one of the {@link #network}, which
	 * may be shared with other views and changed through the context menu.
	 *
	 * @see #setLayoutScheme(LayoutScheme)
	 */
	private LayoutScheme requestedScheme;

	/**
	 * Set the scheme for laying out the network. If the scheme changes, the network
	 * is laid out again.
	 *
	 * @param scheme the layout scheme
	 */
	protected void setLayoutScheme(LayoutScheme scheme) {
		if (network == null || network.getLayoutScheme() == scheme)
			return;
		network.setLayoutScheme(scheme);
		if (hasStaticLayout())
			return;
		invalidate();
		if (view.isActive() && !hasMessage())
			layoutNetwork();
	}

	/**
	 * Restore the default settings of the view options before parsing them.
	 * Subclasses with additional options extend this method.
	 */
	protected void resetOptions() {
		animation = Animation.AUTO;
		requestedScheme = null;
		if (layoutTimeout > 0) {
			layoutTimeout = 0;
			applyLayoutTimeout();
		}
	}

	/**
	 * Apply the time-out of the layouting process to the network, if available.
	 */
	private void applyLayoutTimeout() {
		if (network != null)
			network.setLayoutTimout(layoutTimeout);
	}

	/**
	 * Get the keys of the options understood by this graph. Subclasses with
	 * additional options extend the list.
	 *
	 * @return the keys of the options
	 */
	protected List<CLOption.Key> getOptionKeys() {
		List<CLOption.Key> keys = new ArrayList<>(Arrays.asList(LayoutOption.values()));
		keys.addAll(Arrays.asList(LayoutScheme.values()));
		return keys;
	}

	/**
	 * Parse a single view option. Keys are matched like command line keys, i.e. they
	 * can be abbreviated and the first best match wins. The key may be preceded by
	 * {@code +} or {@code -} and followed by a value, e.g. {@code -animate} or
	 * {@code timeout=30}.
	 *
	 * @param arg the option to parse
	 * @return {@code true} if {@code arg} is a known option (possibly with an
	 *         invalid value, which is reported and ignored)
	 */
	protected boolean parseOption(String arg) {
		boolean on = true;
		String name = arg;
		if (name.startsWith("+") || name.startsWith("-")) {
			on = name.charAt(0) == '+';
			name = name.substring(1);
		}
		int len = 0;
		while (len < name.length() && Character.isLetter(name.charAt(len)))
			len++;
		String value = name.substring(len);
		CLOption.Key key = matchOption(name.substring(0, len));
		if (key == null)
			return false;
		return applyOption(key, on, value);
	}

	/**
	 * Find the option that best matches {@code name}.
	 *
	 * @param name the (possibly abbreviated) name of the option
	 * @return the matching key or {@code null} if none matches
	 *
	 * @see CLOption#match(String, Iterable, int)
	 */
	protected CLOption.Key matchOption(String name) {
		return CLOption.match(name, getOptionKeys(), 1);
	}

	/**
	 * Apply the option {@code key}. Subclasses with additional options override
	 * this method and defer to the super implementation for unknown keys. The last
	 * layout scheme provided applies, a preceding {@code -} restores the default.
	 *
	 * @param key   the key of the option
	 * @param on    {@code false} if the key was preceded by {@code -}
	 * @param value the remainder of the argument after the key
	 * @return {@code true} if the option was recognized
	 */
	protected boolean applyOption(CLOption.Key key, boolean on, String value) {
		if (key == LayoutOption.ANIMATE) {
			animation = on ? Animation.ALWAYS : Animation.NEVER;
			return true;
		}
		if (key instanceof LayoutScheme) {
			requestedScheme = on ? (LayoutScheme) key : LayoutScheme.COMPACT;
			return true;
		}
		if (key == LayoutOption.TIMEOUT) {
			double seconds = CLOParser.parseDouble(value.replaceFirst("^[=:]", ""));
			if (Double.isFinite(seconds) && seconds > 0.0) {
				layoutTimeout = (int) Math.ceil(1000.0 * seconds);
				applyLayoutTimeout();
			} else {
				view.logWarning("view '" + view.getName() + "': invalid layout time-out '" + value + "' - ignored.");
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean parse(String args) {
		if (args.equals(options))
			return true;
		options = args;
		boolean ok = true;
		boolean hadScheme = requestedScheme != null;
		resetOptions();
		for (String arg : args.split(CLOParser.VECTOR_DELIMITER)) {
			arg = arg.trim();
			if (arg.isEmpty() || parseOption(arg))
				continue;
			view.logWarning("view '" + view.getName() + "': unknown option '" + arg + "' - ignored.");
			ok = false;
		}
		// without request retain the scheme selected in the context menu, if any
		if (requestedScheme != null)
			setLayoutScheme(requestedScheme);
		else if (hadScheme)
			setLayoutScheme(LayoutScheme.COMPACT);
		return ok;
	}

	/**
	 * The flag to indicate whether the graph needs to be drawn.
	 * 
	 * @see #hasMessage()
	 */
	boolean noGraph = false;

	/**
	 * The flag to indicate whether the graph has been invalidated and needs to be
	 * redrawn.
	 */
	boolean invalidated = true;

	/**
	 * The map for translating discrete traits into colors.
	 */
	protected ColorMap<T> colorMap;

	/**
	 * The flag to indicate whether individuals that changed trait since the
	 * previous report are marked with a distinct color. Defaults to
	 * {@code true} for modules without vacant sites and to {@code false} for
	 * ecological modules, where turnover is fast enough that marking recent
	 * changes tends to be more distracting than informative.
	 */
	protected boolean markChanged;

	/**
	 * The label of the graph.
	 */
	protected Label label;

	/**
	 * Timestamp when the current layout started.
	 */
	private double layoutStartedAt = Double.NaN;

	/**
	 * Identifies the current layout for deferred completion callbacks.
	 */
	private int layoutSequence;

	/**
	 * Fraction of nodes that are not fast.
	 */
	private ProgressBar relaxedProgress;

	/**
	 * Create the base class for population graphs.
	 * 
	 * @param view   the view of this graph
	 * @param module the module backing the graph
	 */
	protected GenericPopGraph(AbstractView<?> view, Module<?> module) {
		super(view, module);
		markChanged = !module.hasVacant();
		label = new Label("Gugus");
		label.getElement().getStyle().setZIndex(1);
		label.setVisible(false);
		wrapper.add(label);
		if (view instanceof TooltipProvider.Index)
			setTooltipProvider((TooltipProvider.Index) view);
	}

	@Override
	public void activate() {
		super.activate();
		if (network != null)
			network.setLayoutListener(this);
		doubleClickHandler = addDoubleClickHandler(this);
	}

	@Override
	public void onResize() {
		super.onResize();
		if (hasMessage && (network == null || !network.isStatus(Status.LAYOUT_IN_PROGRESS)))
			view.layoutComplete();
	}

	/**
	 * Set the graph label to the string {@code msg} (no HTML formatting).
	 * 
	 * @param msg the text for the label of the graph
	 */
	public void setGraphLabel(String msg) {
		label.setText(msg);
		label.setVisible(msg != null && !msg.isEmpty());
	}

	/**
	 * Set the geometry backing the graph. The layout scheme carries over to the
	 * network of the new geometry.
	 * 
	 * @param geometry the structure of the population
	 */
	@SuppressWarnings("unchecked")
	public void setGeometry(AbstractGeometry geometry) {
		this.geometry = geometry;
		// geometry (and network) may be null for ODE or SDE models
		if (geometry == null)
			return;
		setGraphLabel(geometry.getName());
		N previous = network;
		network = (N) (this instanceof PopGraph2D ? geometry.getNetwork2D() : geometry.getNetwork3D());
		if (previous != null && previous != network)
			network.setLayoutScheme(previous.getLayoutScheme());
		if (layoutTimeout > 0)
			applyLayoutTimeout();
	}

	/**
	 * Get the geometry backing the graph.
	 * 
	 * @return the structure of the population
	 */
	public AbstractGeometry getGeometry() {
		return geometry;
	}

	/**
	 * Set the map for translating trait values into colors.
	 *
	 * @param colorMap the trait-to-colour map
	 */
	public void setColorMap(ColorMap<T> colorMap) {
		this.colorMap = colorMap;
		if (colorMap instanceof ColorMap.Index)
			((ColorMap.Index<T>) colorMap).setMarkChanged(markChanged);
	}

	/**
	 * Get the map for translating trait values into colors.
	 *
	 * @return the trait-to-colour map
	 */
	public ColorMap<T> getColorMap() {
		return colorMap;
	}

	/**
	 * Set whether individuals that changed trait since the previous report are
	 * marked with a distinct color.
	 *
	 * @param markChanged {@code true} to mark recently changed traits
	 */
	public void setMarkChanged(boolean markChanged) {
		this.markChanged = markChanged;
		if (colorMap instanceof ColorMap.Index)
			((ColorMap.Index<T>) colorMap).setMarkChanged(markChanged);
	}

	/**
	 * Check whether individuals that changed trait since the previous report are
	 * marked with a distinct color.
	 *
	 * @return {@code true} if recently changed traits are marked
	 */
	public boolean getMarkChanged() {
		return markChanged;
	}

	/**
	 * Get the color data for all nodes as an array.
	 * 
	 * @return the array of node colors
	 */
	public T[] getData() {
		return data;
	}

	/**
	 * Get the network representation of the graph represented by the geometry.
	 * 
	 * @return the 2D network representation of this graph
	 */
	public N getNetwork() {
		return network;
	}

	@Override
	public boolean hasMessage() {
		return super.hasMessage() || noGraph;
	}

	@Override
	public void reset() {
		// invalidate() clears any transient (e.g. layout) message; run it before
		// super.reset() so the final calcBounds() there is the one that decides
		// whether a display-constraint message (e.g. population too big) applies
		invalidate();
		super.reset();
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The history stores copies of the data.
	 */
	@Override
	protected T[] toEntry(double time, T[] data) {
		return ArrayMath.clone(data);
	}

	/**
	 * Update the graph with the data of the model at time {@code time}. The
	 * data must already be in place, see {@link #getData()}. Graphs with a
	 * history add a copy of the data, see
	 * {@link #addData(double, Object, boolean)}. The layout is redone if it
	 * was invalidated or, for dynamic geometries, if {@code time} is new.
	 * 
	 * @param time the model time of the data
	 */
	public void update(double time) {
		boolean isNew = (buffer == null ? setTimestamp(time) : addData(time, data, false));
		if (!view.isActive() || hasMessage())
			return;
		if (!invalidated && !(isNew && geometry.isType(GeometryType.DYNAMIC)))
			return;
		if (hasStaticLayout())
			view.layoutComplete();
		else
			layoutNetwork();
	}

	/**
	 * Check whether the layout of the graph is static, i.e. a lattice or lattice
	 * hierarchy.
	 * 
	 * @return {@code true} if the layout is static
	 */
	boolean hasStaticLayout() {
		return (geometry.isLattice()
				|| geometry.isType(GeometryType.HIERARCHY)
						&& ((HierarchicalGeometry) geometry).getSubType().isLattice());
	}

	/**
	 * Check whether the layout of the graph is animated.
	 * 
	 * @return {@code true} if the layout is animated
	 */
	boolean hasAnimatedLayout() {
		if (animation != Animation.AUTO)
			return animation == Animation.ALWAYS;
		GeometryFeatures gFeats = geometry.getFeatures();
		int nodeCount = geometry.getSize();
		return (nodeCount <= MAX_ANIMATE_LAYOUT_VERTICES_DEFAULT
				&& (int) (gFeats.avgTot * nodeCount) < 2 * MAX_ANIMATE_LAYOUT_LINKS_DEFAULT);
	}

	/**
	 * Invalidate the network. This forces networks to be regenerated.
	 */
	public void invalidate() {
		layoutSequence++;
		// geometry (and network) may be null for ODE or SDE models
		if (network != null)
			network.reset();
		if (!Double.isNaN(layoutStartedAt))
			view.displayLayoutStatus(null);
		layoutStartedAt = Double.NaN;
		clearMessage();
		hideOverlay();
		if (relaxedProgress != null)
			relaxedProgress.setVisible(false);
		invalidated = true;
		if (hasMessage)
			view.layoutComplete();
	}

	@Override
	public synchronized void layoutUpdate(double progress) {
		boolean newLayout = Double.isNaN(layoutStartedAt);
		double remaining = updateLayoutStatus();
		if (hasAnimatedLayout()) {
			if (progress > 0.0)
				layoutNetwork();
			return;
		}
		int maxWidth = (int) Math.min(bounds.getWidth(), bounds.getHeight());
		int availableWidth = Math.min(wrapper.getOffsetWidth(), wrapper.getOffsetHeight());
		// 3D graphs do not populate bounds; the wrapper also limits resized graphs.
		if (availableWidth > 0 && (maxWidth <= 0 || availableWidth < maxWidth))
			maxWidth = availableWidth;
		overlay.setMaxBoxWidth(maxWidth);
		String message = remaining <= 0.0 ? "Rendering network..."
				: "Laying out network: time-out in " + Formatter.formatFix(remaining, 0) + "s.";
		if (newLayout || !overlay.isShowing())
			showOverlay(message);
		else
			updateOverlay(message);
		boolean newIndicator = relaxedProgress == null;
		if (newIndicator)
			createLayoutIndicators();
		int total = network.size();
		if (newLayout || newIndicator)
			relaxedProgress.setLabelSizeSamples("relaxed: " + total + "/" + total);
		// small networks start with no fast nodes and lay out quickly
		if (!network.isLayoutProgressTracked()) {
			relaxedProgress.setVisible(false);
			return;
		}
		int fast = network.getLayoutFastNodes();
		relaxedProgress.setProgress(1.0 - (double) fast / total);
		relaxedProgress.setLabel("relaxed: " + (total - fast) + "/" + total);
		relaxedProgress.setVisible(true);
	}

	/**
	 * Create the layout-specific indicators and attach them to the overlay.
	 */
	private void createLayoutIndicators() {
		relaxedProgress = new ProgressBar();
		relaxedProgress.addStyleName("evoludo-LayoutProgress");
		relaxedProgress.setWidth("320px");
		relaxedProgress.setTitle("Fraction of nodes moving at most one radius per sweep");
		overlay.add(relaxedProgress);
	}

	/**
	 * Report the layout, or the rendering phase, in the status line. The fast-node
	 * count and the remaining time are only included if the count tracks the
	 * progress of the layout, see {@link Network#isLayoutProgressTracked()}.
	 *
	 * @return the remaining layout time in seconds
	 */
	private double updateLayoutStatus() {
		if (Double.isNaN(layoutStartedAt)) {
			layoutSequence++;
			layoutStartedAt = Duration.currentTimeMillis();
		}
		double elapsed = Duration.currentTimeMillis() - layoutStartedAt;
		double remaining = Math.max(0.0, (network.getLayoutTimout() - elapsed) / 1000.0);
		String message;
		if (remaining <= 0.0)
			message = "Rendering network...";
		else if (network.isLayoutProgressTracked())
			message = "Laying out network: " + network.getLayoutFastNodes() + "/" + network.size()
					+ " fast nodes, time-out in " + Formatter.formatFix(remaining, 0) + "s.";
		else
			message = "Laying out network...";
		view.displayLayoutStatus(message);
		return remaining;
	}

	@Override
	public synchronized void layoutUpdatePartial(double progress) {
		if (hasAnimatedLayout())
			updateLayoutStatus();
		else
			layoutUpdate(progress);
	}

	/**
	 * Registration of the handler that aborts the layout on mouse clicks.
	 */
	private HandlerRegistration abortLayoutHandler;

	@Override
	protected void onLoad() {
		super.onLoad();
		NativeJS.trackWindowFocus();
		abortLayoutHandler = addDomHandler(this::abortLayoutOnClick, MouseDownEvent.getType());
	}

	@Override
	protected void onUnload() {
		if (abortLayoutHandler != null)
			abortLayoutHandler.removeHandler();
		abortLayoutHandler = null;
		super.onUnload();
	}

	/**
	 * Abort a running layout when the left mouse button is pressed on the graph
	 * outside the overlay box while the browser window is active.
	 *
	 * @param event the mouse down event
	 */
	private void abortLayoutOnClick(MouseDownEvent event) {
		if (event.getNativeButton() == NativeEvent.BUTTON_LEFT && NativeJS.hasFocus()
				&& NativeJS.millisSinceWindowFocus() >= ACTIVATION_CLICK_MSEC)
			abortLayout();
	}

	/**
	 * Stop a running layout, retaining the current node positions.
	 * <p>
	 * The overlay briefly reports the abort, unless the graph is invalidated in
	 * the meantime.
	 *
	 * @return {@code true} if a layout was aborted
	 */
	public boolean abortLayout() {
		return network != null && network.abortLayout();
	}

	/**
	 * Minimum time in milliseconds between the window gaining focus and a click
	 * that is treated as a deliberate click on the graph. The click that activates
	 * the window also reports a focused window by the time it arrives.
	 */
	private static final int ACTIVATION_CLICK_MSEC = 300;

	@Override
	public synchronized void layoutComplete() {
		boolean wasAnimated = hasAnimatedLayout();
		LayoutOutcome outcome = network == null ? null : network.getLayoutOutcome();
		boolean aborted = outcome == LayoutOutcome.ABORTED;
		N completedNetwork = network;
		int completedSequence = layoutSequence;
		layoutStartedAt = Double.NaN;
		view.displayLayoutStatus(null);
		if (relaxedProgress != null)
			relaxedProgress.setVisible(false);
		if (!isAttached() || network == null || geometry == null) {
			clearMessage();
			view.layoutComplete();
			return;
		}
		Scheduler.get().scheduleDeferred(() -> {
			if (layoutSequence != completedSequence || network != completedNetwork
					|| !completedNetwork.isStatus(Status.HAS_LAYOUT))
				return;
			clearMessage();
			if (isAttached() && network != null && geometry != null) {
				drawNetwork();
				if (aborted)
					showOverlay(new SafeHtmlBuilder().appendEscaped("Layout aborted (resume with ")
							.append(Overlay.menuItem(SHAKE_LABEL, SHAKE_KEY)).appendEscaped(")").toSafeHtml(),
							LAYOUT_ABORTED_OVERLAY_MS);
				else if (wasAnimated)
					hideOverlay();
				else
					showOverlay(outcome == LayoutOutcome.TIMED_OUT ? "Layout timed out" : "Layout complete",
							LAYOUT_DONE_OVERLAY_MS);
			}
			view.layoutComplete();
		});
	}

	/**
	 * Draws structures with static layout of lattices.
	 * 
	 * @see #hasStaticLayout()
	 */
	protected abstract void drawLattice();

	/**
	 * Draws structures with resulting from dynamic layouting of network.
	 * 
	 * @see #hasStaticLayout()
	 */
	protected void layoutNetwork() {
		if (!isAttached() || network == null || geometry == null)
			return;
		if (!network.isStatus(Status.HAS_LAYOUT) || geometry.isType(GeometryType.DYNAMIC))
			network.doLayout(this);
		network.finishLayout();
		drawNetwork();
	}

	/**
	 * Draws the network.
	 */
	protected abstract void drawNetwork();

	@Override
	public String getTooltipAt(int x, int y) {
		// no network may have been initialized (e.g. for ODE/SDE models)
		// when switching views the graph may not yet be ready to return
		// data for tooltips (colors == null)
		if (leftMouseButton || contextMenu.isVisible() || network == null ||
				network.isStatus(Status.LAYOUT_IN_PROGRESS))
			return null;
		int node = findNodeAt(x, y);
		if (node < 0) {
			element.removeClassName(EVOLUDO_CURSOR_NODE);
			return null;
		}
		element.addClassName(EVOLUDO_CURSOR_NODE);
		if (tooltipProvider instanceof TooltipProvider.Index)
			return ((TooltipProvider.Index) tooltipProvider).getTooltipAt(this, node);
		// last resort, try basic tooltip provider
		if (tooltipProvider != null)
			return tooltipProvider.getTooltipAt(node);
		// false alarm
		element.removeClassName(EVOLUDO_CURSOR_NODE);
		return null;
	}

	/**
	 * Get the color of the node at index {@code node} as a CSS color string.
	 * 
	 * @param node the index of the node
	 * @return the color of the node
	 */
	public abstract String getCSSColorAt(int node);

	/**
	 * Return value if {@link #findNodeAt(int, int)} couldn't find a node at the
	 * mouse position.
	 */
	static final int FINDNODEAT_OUT_OF_BOUNDS = -1;

	/**
	 * Return value if {@link #findNodeAt(int, int)} isn't implemented for the
	 * particular backing geometry.
	 */
	static final int FINDNODEAT_UNIMPLEMENTED = -2;

	/**
	 * The index of the node that was hit by the mouse or a tap.
	 */
	protected int hitNode = -1;

	/**
	 * Find the index of the node at the location with coordinates {@code (x, y)}.
	 * 
	 * @param x the {@code x}-coordinate of the location
	 * @param y the {@code y}-coordinate of the location
	 * @return the index of the node
	 */
	public abstract int findNodeAt(int x, int y);

	@Override
	public void onDoubleClick(DoubleClickEvent event) {
		event.preventDefault();
		if (overlay.isShowing())
			return;
		// ignore if busy or invalid node
		int node = findNodeAt(event.getX(), event.getY());
		if (node >= 0 && !view.isRunning()) {
			// population signals change back to us
			view.mouseHitNode(module.getId(), node, event.isAltKeyDown());
		}
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * A single touch on a node selects the node, e.g. for dragging. Touches
	 * elsewhere close the tooltip. Shifting, pinching and double taps are
	 * processed by the super class.
	 *
	 * @see #onDoubleTap(int, int, Touch)
	 * @see #onTouchMove(TouchMoveEvent)
	 */
	@Override
	public void onTouchStart(TouchStartEvent event) {
		// super processes shifting and pinching
		super.onTouchStart(event);
		JsArray<Touch> touches = event.getTouches();
		if (touches.length() > 1) {
			// more than one touch point
			return;
		}
		Touch touch = touches.get(0);
		int x = touch.getRelativeX(element);
		int y = touch.getRelativeY(element);
		int node = findNodeAt(x, y);
		if (node < 0) {
			// no node touched
			tooltip.close();
			return;
		}
		gesture.start(x, y);
		hitNode = node;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * A double tap on a node changes the trait of the node, if applicable.
	 * Double taps elsewhere are ignored.
	 */
	@Override
	protected boolean onDoubleTap(int x, int y, Touch touch) {
		if (overlay.isShowing())
			return false;
		int node = findNodeAt(x, y);
		if (node < 0)
			return false;
		if (!view.isRunning())
			// population signals change back to us
			view.mouseHitNode(module.getId(), node);
		return true;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Showing the context menu releases any node selected for dragging, e.g.
	 * after a long touch on a node.
	 */
	@Override
	public void populateContextMenuAt(ContextMenu menu, int x, int y) {
		hitNode = -1;
		if (hasMessage) {
			// skip context menu entries
			super.populateContextMenuAt(menu, x, y);
			return;
		}
		addClearMenu(menu);
		// layout and display settings apply to all graphs of the view
		if (colorMap instanceof ColorMap.Index)
			menu.add(new ContextMenuCheckBoxItem("Mark recent changes", markChanged, () -> {
				boolean mark = !markChanged;
				forAllGraphs(g -> g.updateMarkChanged(mark));
			}));
		addNetworkMenu(menu);
		// process debug node update
		addDebugSubmenu(menu, x, y);
		populateGraphContextMenu(menu, x, y);

		super.populateContextMenuAt(menu, x, y);
	}

	/**
	 * Add submenu for controlling the layout of networks, unless the layout is
	 * static, e.g. for lattices.
	 *
	 * @param menu the context menu to populate
	 */
	private void addNetworkMenu(ContextMenu menu) {
		if (hasStaticLayout())
			return;
		ContextMenu networkMenu = new ContextMenu(menu);
		networkMenu.add(new ContextMenuItem(SHAKE_LABEL, () -> forAllGraphs(g -> {
			if (!g.hasStaticLayout())
				g.network.shake(g, 0.05);
		}), SHAKE_KEY));
		networkMenu.add(new ContextMenuCheckBoxItem("Animate layout", animation != Animation.NEVER, () -> {
			Animation next = (animation == Animation.NEVER ? Animation.AUTO : Animation.NEVER);
			forAllGraphs(g -> g.animation = next);
		}));
		networkMenu.addSeparator();
		addLayoutSchemeItem(networkMenu, "Compact", LayoutScheme.COMPACT);
		addLayoutSchemeItem(networkMenu, "Structure", LayoutScheme.STRUCTURE);
		menu.add("Network", networkMenu);
	}

	/**
	 * Add radio item for selecting the layout scheme. The item is disabled for
	 * well-mixed populations, where nodes are placed regardless of the scheme.
	 *
	 * @param menu   the submenu to populate
	 * @param label  the label of the item
	 * @param scheme the layout scheme to select
	 */
	private void addLayoutSchemeItem(ContextMenu menu, String label, LayoutScheme scheme) {
		ContextMenuRadioItem item = new ContextMenuRadioItem(label, network.getLayoutScheme() == scheme,
				() -> forAllGraphs(g -> g.setLayoutScheme(scheme)));
		item.setEnabled(!geometry.isType(GeometryType.WELLMIXED));
		menu.add(item);
	}

	/**
	 * Apply {@code action} to all graphs of the view.
	 *
	 * @param action the action to apply to each graph
	 *
	 * @see AbstractView#forAllGraphs(Consumer)
	 */
	protected void forAllGraphs(Consumer<GenericPopGraph<?, ?>> action) {
		view.forAllGraphs(graph -> action.accept((GenericPopGraph<?, ?>) graph));
	}

	/**
	 * Mark recently changed traits, or not, and update the colors of the nodes.
	 *
	 * @param mark {@code true} to mark recently changed traits
	 *
	 * @see #setMarkChanged(boolean)
	 */
	private void updateMarkChanged(boolean mark) {
		if (!(colorMap instanceof ColorMap.Index))
			return;
		setMarkChanged(mark);
		Model model = view.getModel();
		if (model != null)
			model.getTraitData(module.getId(), data, colorMap);
		paint(true);
	}

	/**
	 * Opportunity for subclasses to contribute menu items after graph-local entries
	 * such as clear/debug and before the generic zoom/view items.
	 *
	 * @param menu the context menu to populate
	 * @param x    the x-coordinate where the menu was invoked
	 * @param y    the y-coordinate where the menu was invoked
	 */
	protected void populateGraphContextMenu(ContextMenu menu, int x, int y) {
	}

	/**
	 * Helper method to process the debug submenu logic for context menu.
	 * 
	 * @param menu the context menu to which the debug submenu is added
	 * @param x    the x-coordinate of the mouse when the context menu was invoked
	 * @param y    the y-coordinate of the mouse when the context menu was invoked
	 */
	private void addDebugSubmenu(ContextMenu menu, int x, int y) {
		if (!(view instanceof HasDebugMenu))
			return;

		Model model = view.getModel();
		if (model == null || !model.isIBS() || view.isRunning())
			return;

		int debugNode = findNodeAt(x, y);
		if (debugNode < 0 || debugNode >= geometry.getSize())
			return;

		ContextMenu debugSubmenu = new ContextMenu(menu);
		debugSubmenu.add(new ContextMenuItem("Update node @ " + debugNode,
				() -> module.getIBSPopulation().debugUpdatePopulationAt(debugNode)));
		menu.add("Debug", debugSubmenu);
	}
}
