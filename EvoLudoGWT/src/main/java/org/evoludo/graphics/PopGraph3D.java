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

import org.evoludo.geom.Node3D;
import org.evoludo.graphics.Nodes3D.Shape;
import org.evoludo.simulator.ColorMap3D;
import org.evoludo.simulator.Network.Status;
import org.evoludo.simulator.Network3D;
import org.evoludo.simulator.geometries.GeometryType;
import org.evoludo.simulator.geometries.HierarchicalGeometry;
import org.evoludo.simulator.modules.Module;
import org.evoludo.simulator.views.Pop3D;
import org.evoludo.ui.ContextMenu;
import org.evoludo.ui.ContextMenuCheckBoxItem;
import org.evoludo.ui.TrackballControls;
import org.evoludo.util.CLOption;

import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.core.client.Scheduler;
import com.google.gwt.dom.client.CanvasElement;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.dom.client.Style.Unit;
import com.google.gwt.event.dom.client.MouseDownEvent;
import com.google.gwt.event.dom.client.MouseUpEvent;
import com.google.gwt.event.dom.client.TouchStartEvent;
import com.google.gwt.user.client.ui.RequiresResize;
import com.google.gwt.user.client.ui.Widget;

import thothbot.parallax.core.client.AnimatedScene;
import thothbot.parallax.core.client.RenderingPanel;
import thothbot.parallax.core.client.context.Canvas3d;
import thothbot.parallax.core.client.events.Context3dErrorEvent;
import thothbot.parallax.core.client.events.Context3dErrorHandler;
import thothbot.parallax.core.client.gl2.arrays.Float32Array;
import thothbot.parallax.core.client.renderers.WebGLRenderer;
import thothbot.parallax.core.shared.cameras.Camera;
import thothbot.parallax.core.shared.cameras.OrthographicCamera;
import thothbot.parallax.core.shared.cameras.PerspectiveCamera;
import thothbot.parallax.core.shared.lights.AmbientLight;
import thothbot.parallax.core.shared.lights.PointLight;
import thothbot.parallax.core.shared.materials.MeshLambertMaterial;
import thothbot.parallax.core.shared.math.Matrix4;
import thothbot.parallax.core.shared.math.Quaternion;
import thothbot.parallax.core.shared.math.Vector3;
import thothbot.parallax.core.shared.scenes.Scene;
import thothbot.parallax.plugins.effects.Anaglyph;
import thothbot.parallax.plugins.effects.Effect;
import thothbot.parallax.plugins.effects.Stereo;

/**
 * The graphical representation of network structures in 3D. The 3D graph is
 * based on the <a href="http://www.parallax3d.org/">Parallax 3D</a> library.
 * The graph is displayed in a {@link RenderingPanel} which is a GWT widget
 * that wraps the Parallax 3D library.
 * <p>
 * The graph is interactive and allows the user to rotate (drag), shift (drag
 * with the Shift-key pressed or with two fingers) and zoom (mouse wheel or
 * pinch) the view. The user can change the state of nodes by double-clicking on
 * them. The graph can be exported in PNG or SVG graphics formats.
 *
 * 
 * @author Christoph Hauert
 */
public class PopGraph3D extends GenericPopGraph<MeshLambertMaterial, Network3DGWT> implements Context3dErrorHandler {

	/**
	 * Base radius of the sphere mesh used for network nodes.
	 */
	private static final double NETWORK_NODE_SIZE = 50.0;

	/**
	 * Link width as a fraction of the mean rendered node diameter, subject to
	 * {@link #MAX_LINK_WIDTH}.
	 */
	private static final double LINK_NODE_DIAMETER_RATIO = 0.135;

	/**
	 * Maximum link width in world coordinates, preventing oversized links in
	 * networks with large nodes.
	 */
	private static final double MAX_LINK_WIDTH = 1.125;

	/**
	 * Initial distance of the camera from the origin.
	 */
	private static final double CAMERA_DISTANCE = 400.0;

	/**
	 * Distance from the camera at which the scene is clipped in perspective
	 * projections. This limits how far you can zoom in.
	 */
	private static final double CAMERA_NEAR = 0.5;

	/**
	 * Distance from the camera at which the scene is clipped in orthographic
	 * projections. Zooming magnifies the distance of the network as well, such that
	 * it must exceed {@link #CAMERA_DISTANCE} times the maximum zoom by far.
	 */
	private static final double ORTHO_DEPTH = 1e5;

	/**
	 * The gap between units of hierarchical structures in world coordinates.
	 */
	private static final int HIERARCHY_GAP = 8;

	/**
	 * The panel for rendering the 3D graph.
	 */
	RenderingPanel graph3DPanel;

	/**
	 * The 3D scene of the graph.
	 */
	Pop3DScene graph3DScene;

	/**
	 * The camera of the 3D graph.
	 */
	Camera graph3DCamera;

	/**
	 * The nodes of the graph, drawn in a few draw calls.
	 */
	final Nodes3D nodes = new Nodes3D();

	/**
	 * Link renderer used to draw wide network links.
	 */
	Link3D linkRenderer;

	/**
	 * The directed light source illuminating the scene.
	 */
	PointLight light;

	/**
	 * The ambient light source illuminating the scene.
	 */
	AmbientLight ambient;

	/**
	 * The flag to indicate that the scene changed and needs to be rendered again.
	 * Rendering thousands of nodes is expensive, so the scene is rendered only
	 * when its contents or the camera changed, see {@link #requestRender()} and
	 * {@code Pop3DScene#onUpdate(double)}.
	 */
	private boolean needsRender = true;

	/**
	 * Request rendering of the scene in the next animation frame. Must be called
	 * whenever the contents of the scene change. Changes of the camera are
	 * detected automatically.
	 */
	void requestRender() {
		needsRender = true;
	}

	/**
	 * Create a graph for graphically visualizing the structure of a network (or
	 * population). Allocates the canvas and the label and retrieves the shared
	 * tooltip and context menu.
	 * 
	 * <h4>CSS Style Rules</h4>
	 * <dl>
	 * <dt>.evoludo-PopGraph3D</dt>
	 * <dd>the graph element.</dd>
	 * <dt>.evoludo-Label3D</dt>
	 * <dd>the graph label element.</dd>
	 * <dt>.evoludo-Message3D</dt>
	 * <dd>the message element (3D text).</dd>
	 * </dl>
	 * 
	 * @param view   the view of this graph
	 * @param module the module backing the graph
	 */
	public PopGraph3D(Pop3D view, Module<?> module) {
		super(view, module);
		// 3D graphs render into the WebGL canvas of graph3DPanel, see onLoad()
		wrapper.remove(canvas);
		canvas = null;
	}

	@Override
	protected void onLoad() {
		super.onLoad();
		// PopGraph3D cannot use wrapper - transfer all widgets to graphPanel3D
		// (except canvas) and make this the wrapper
		graph3DPanel = new RenderingPanel() {
			@Override
			public void onResize() {
				super.onResize();
				// parallax resizes the canvas to the CSS size of the panel in a deferred
				// command - restore the resolution of the display right after
				Scheduler.get().scheduleDeferred(
						() -> scaleCanvas(getOffsetWidth(), getOffsetHeight()));
			}
		};
		// transfer a copy: moving widgets modifies (and thus skips) the iteration
		List<Widget> widgets = new ArrayList<>();
		for (Widget widget : wrapper)
			widgets.add(widget);
		for (Widget widget : widgets) {
			if (widget == canvas)
				continue;
			graph3DPanel.add(widget);
		}
		wrapper.clear();
		remove(wrapper);
		wrapper = graph3DPanel;
		// the layout constraints do not survive the transfer
		layoutOverlay();
		setStylePrimaryName("evoludo-PopGraph3D");
		// background color - apparently cannot be simply set using CSS
		graph3DPanel.setBackground(0x444444);
		graph3DPanel.setStylePrimaryName("evoludo-Canvas3D");
		graph3DPanel.addCanvas3dErrorHandler(this);
		if (graph3DScene == null)
			graph3DScene = new Pop3DScene();
		graph3DPanel.setAnimatedScene(graph3DScene);
		label.setStyleName("evoludo-Label3D");
		msgLabel.addStyleName("evoludo-Message3D");
		add(graph3DPanel);
		element = graph3DPanel.getElement();
	}

	@Override
	protected void onUnload() {
		releaseRenderer();
		// the WebGL context is lost: the nodes need new shaders, buffers and textures
		nodes.release();
		remove(graph3DPanel);
		graph3DScene = null;
		graph3DPanel = null;
		graph3DCamera = null;
		effect = null;
		ambient = null;
		light = null;
		linkRenderer = null;
		element = null;
		super.onUnload();
	}

	/**
	 * Release WebGL-related resources when the widget is unloaded. Browsers limit
	 * the number of live WebGL contexts per page, so detaching the widget is not
	 * sufficient when popup labs get opened repeatedly.
	 */
	private void releaseRenderer() {
		if (!hasRenderer())
			return;
		graph3DScene.stop();
		if (graph3DScene.control != null) {
			graph3DScene.control.unload();
			graph3DScene.control = null;
		}
		if (effect != null) {
			graph3DPanel.getRenderer().deletePlugin(effect);
			effect = null;
		}
		loseContext(graph3DPanel.getRenderer().getGL());
	}

	/**
	 * Ask the browser to release the WebGL context if the extension is available.
	 *
	 * @param gl the WebGL context backing the renderer
	 */
	private static native void loseContext(JavaScriptObject gl) /*-{
		if (!gl)
			return;
		var ext = gl.getExtension("WEBGL_lose_context")
				|| gl.getExtension("WEBKIT_WEBGL_lose_context")
				|| gl.getExtension("MOZ_WEBGL_lose_context");
		if (ext && ext.loseContext)
			ext.loseContext();
	}-*/;

	/**
	 * Check whether the 3D panel and renderer are ready for effect or animation
	 * updates.
	 * 
	 * @return {@code true} if the renderer is available
	 */
	private boolean hasRenderer() {
		return (graph3DPanel != null && graph3DScene != null && graph3DPanel.getRenderer() != null);
	}

	/**
	 * Ensure that the shared scene camera is available. This may lazily adopt the
	 * current network camera or trigger camera positioning if the scene has just
	 * been initialized.
	 * 
	 * @return {@code true} if a camera is available for rendering
	 */
	private boolean ensureCamera() {
		if (graph3DCamera != null) {
			// resetting the network clears the shared camera: register this one again
			// to keep the perspectives of different views in sync
			if (network != null && network.getWorldView() == null)
				shareView();
			return true;
		}
		if (network == null || graph3DScene == null)
			return false;
		graph3DCamera = network.getWorldView();
		if (graph3DCamera == null)
			graph3DScene.positionCamera();
		return (graph3DCamera != null);
	}

	/**
	 * Share the current perspective, including shifts of the view, with other 3D
	 * views of the same network.
	 *
	 * @see Network3DGWT#getWorldView()
	 */
	private void shareView() {
		TrackballControls control = (graph3DScene == null ? null : graph3DScene.control);
		network.setWorldView(graph3DCamera, control == null ? new Vector3() : control.getTarget());
	}

	@Override
	public void activate() {
		super.activate();
		// lazy allocation of memory for colors
		// ok to allocate data only here because no 3D view has history
		if (geometry != null && (data == null || data.length != geometry.getSize())) {
			data = new MeshLambertMaterial[geometry.getSize()];
			// allocate one entry to be able to deduce the type of the array
			// in generic methods (see e.g. getLeafColor(...) in NetDyn)
			data[0] = new MeshLambertMaterial();
		}
		// cannot yet start animation - kills scene
		// graph3DScene.run()
		// 3D graphs do not implement Shifting interface. Add mouse listeners here.
		mouseDownHandler = addMouseDownHandler(this);
		mouseUpHandler = addMouseUpHandler(this);
		// zooming with the mouse wheel is handled by TrackballControls
		if (mouseWheelHandler != null) {
			mouseWheelHandler.removeHandler();
			mouseWheelHandler = null;
		}
		if (hasRenderer()) {
			graph3DPanel.forceLayout();
			onResize();
			graph3DScene.run();
			paint(true);
		}
	}

	@Override
	public void deactivate() {
		graph3DScene.stop();
		super.deactivate();
	}

	@Override
	public void reset() {
		super.reset();
		// Recreate the link mesh after reset. Reusing the old mesh kept stale
		// direct-buffer state alive across layout rebuilds.
		linkRenderer = null;
	}

	@Override
	public boolean paint(boolean force) {
		requestRender();
		if (super.paint(force))
			return true;
		if (hasStaticLayout()) {
			// the layout of lattices only changes when invalidated
			if (invalidated || nodes.getCount() != geometry.getSize() || !isUniverseReady())
				drawLattice();
		} else if (invalidated)
			return false;
		nodes.setColors(data);
		return false;
	}

	/**
	 * Check whether the scene contains the nodes and the camera, see
	 * {@link #drawUniverse()}.
	 * 
	 * @return {@code true} if the scene is ready for rendering
	 */
	private boolean isUniverseReady() {
		Scene scene = (graph3DScene == null ? null : graph3DScene.getScene());
		return scene != null && nodes.getParent() == scene && graph3DCamera != null
				&& graph3DCamera.getParent() == scene;
	}

	@Override
	protected void drawLattice() {
		GeometryType type = geometry.getType();
		if (type == GeometryType.HIERARCHY)
			type = ((HierarchicalGeometry) geometry).getSubType();
		// geometries that have special/fixed layout
		switch (type) {
			case CUBE:
				drawLatticeCube();
				break;
			case SQUARE_NEUMANN:
			case SQUARE_MOORE:
			case SQUARE:
				drawLatticeSquare(false);
				break;
			case SQUARE_NEUMANN_2ND:
				drawLatticeSquare(true);
				break;
			case HEXAGONAL:
				drawLatticeHexagonal();
				break;
			case TRIANGULAR:
				drawLatticeTriangular();
				break;
			default:
				displayMessage("No representation for " + type.getTitle() + "!");
				break;
		}
		nodes.commit();
		drawUniverse();
	}

	@Override
	protected void drawNetwork() {
		if (invalidated) {
			initUniverse(Shape.SPHERE, NETWORK_NODE_SIZE);
			if (network.isStatus(Status.HAS_LAYOUT))
				network.finishLayout(); // add links
		}
		// place spheres
		Node3D[] nodes3D = network.toArray();
		int count = Math.min(nodes.getCount(), nodes3D.length);
		for (int k = 0; k < count; k++) {
			Node3D node = nodes3D[k];
			nodes.setNode(k, node.getX(), node.getY(), node.getZ(), 2.0 * node.getR() / Network3D.UNIVERSE_RADIUS);
		}
		nodes.commit();
		// link nodes
		network.linkNodes();
		drawUniverse();
	}

	/**
	 * Adds the nodes, links, lights and camera to the scene.
	 */
	protected void drawUniverse() {
		if (graph3DScene == null)
			return;
		Scene scene = graph3DScene.getScene();
		if (scene == null)
			return;
		requestRender();
		scene.getChildren().clear();
		scene.add(nodes);
		if (!ensureCamera())
			return;
		scene.add(graph3DCamera);
		if (ambient == null)
			ambient = new AmbientLight(0x666666);
		scene.add(ambient);
		addLinks(scene, network.getLinks());
	}

	/**
	 * Add wide links rendered by the {@link Link3D} prototype.
	 *
	 * @param scene the scene receiving the links
	 * @param lines the link geometry
	 */
	private void addLinks(Scene scene, thothbot.parallax.core.shared.core.Geometry lines) {
		if (lines == null) {
			// Drop the cached mesh while the network is being rebuilt so the next
			// successful layout starts from a fresh renderer state.
			linkRenderer = null;
			return;
		}
		if (linkRenderer == null)
			linkRenderer = new Link3D();
		Node3D[] graphNodes = network.toArray();
		double meanRadius = 0.0;
		for (Node3D node : graphNodes)
			meanRadius += node.getR();
		meanRadius /= graphNodes.length;
		double meanDiameter = 4.0 * NETWORK_NODE_SIZE * meanRadius / Network3D.UNIVERSE_RADIUS;
		linkRenderer.setLinks(lines, geometry.isUndirected() ? ColorMap3D.UNDIRECTED : ColorMap3D.DIRECTED,
				Math.min(MAX_LINK_WIDTH, LINK_NODE_DIAMETER_RATIO * meanDiameter));
		scene.add(linkRenderer);
	}

	/**
	 * Layout nodes in a cubic arrangement. Handles both NOVA-specific and generic
	 * cube configurations.
	 */
	private void drawLatticeCube() {
		int size = geometry.getSize();
		// NOVA settings
		int side = (size == 25000 ? 50 : (int) (Math.pow(size, 1.0 / 3.0) + 0.5));
		int zdim = (size == 25000 ? 10 : side);
		double incr = 2.0 * Network3D.UNIVERSE_RADIUS / side;
		double box = 1.75 * Math.max(1.0, incr * 0.3);
		initUniverse(Shape.BOX, box);
		double shift = (side - 1) * 0.5 * incr;
		double zshift = (zdim - 1) * 0.5 * incr;
		int n = 0;
		for (int k = 0; k < zdim; k++)
			for (int j = 0; j < side; j++)
				for (int i = 0; i < side; i++)
					place(n++, i * incr - shift, j * incr - shift, k * incr - zshift);
	}

	/**
	 * Layout nodes in a square arrangement with gaps between the units of
	 * hierarchical structures. For second-order von Neumann neighbourhoods the
	 * heights of neighbouring nodes alternate.
	 * 
	 * @param staggered {@code true} to alternate the heights of nodes
	 */
	private void drawLatticeSquare(boolean staggered) {
		int side = (int) Math.sqrt(geometry.getSize());
		double incr = 2.0 * Network3D.UNIVERSE_RADIUS / side;
		double radius = Math.max(1.0, incr * 0.4);
		// periods of the hierarchical units, from the smallest to the largest
		int[] periods = new int[0];
		if (geometry.getType() == GeometryType.HIERARCHY) {
			int[] hierarchy = ((HierarchicalGeometry) geometry).getHierarchyLevels();
			int hLevels = hierarchy.length - 1;
			periods = new int[hLevels];
			int period = 1;
			for (int i = 0; i < hLevels; i++) {
				period *= (int) Math.sqrt(hierarchy[hLevels - i]);
				periods[i] = period;
			}
		}
		// positions along either axis, including the gaps between units
		double[] pos = new double[side];
		for (int n = 1; n < side; n++) {
			pos[n] = pos[n - 1] + incr;
			for (int period : periods) {
				if (n % period != 0)
					break;
				pos[n] += HIERARCHY_GAP;
			}
		}
		double shift = 0.5 * pos[side - 1];
		double box = 1.75 * radius;
		initUniverse(Shape.BOX, box);
		double z = (staggered ? 0.4375 * radius : 0.0);
		int n = 0;
		for (int j = 0; j < side; j++)
			for (int i = 0; i < side; i++)
				place(n++, pos[i] - shift, pos[j] - shift, (i + j) % 2 == 0 ? z : -z);
	}

	/**
	 * Layout nodes in a hexagonal arrangement.
	 */
	private void drawLatticeHexagonal() {
		int side = (int) Math.sqrt(geometry.getSize());
		double hincr = 2.0 * Network3D.UNIVERSE_RADIUS / side;
		double vincr = hincr * 0.5 * Math.sqrt(3.0);
		initUniverse(Shape.SPHERE, Math.max(1.0, hincr * 0.4));
		double shift = (side - 0.5) * 0.5 * hincr;
		double vshift = (side - 1) * 0.5 * vincr;
		int n = 0;
		for (int j = 0; j < side; j++)
			for (int i = 0; i < side; i++)
				place(n++, (i + 0.5 * (j % 2)) * hincr - shift, j * vincr - vshift, 0.0);
	}

	/**
	 * Layout nodes in a triangular arrangement: first the nodes pointing up, then
	 * the nodes pointing down.
	 */
	private void drawLatticeTriangular() {
		int side = (int) Math.sqrt(geometry.getSize());
		int size2 = side / 2;
		double vincr = 2.0 * Network3D.UNIVERSE_RADIUS / side;
		double hincr = vincr * Math.sqrt(3.0);
		initUniverse(Shape.SPHERE, Math.max(1.0, vincr * 0.4));
		double shift = (size2 - 0.5) * 0.5 * hincr;
		double vshift = (side - 1.25) * 0.75 * vincr;
		int n = 0;
		for (int odd = 0; odd < 2; odd++) {
			double y = -vshift - 0.5 * odd * vincr;
			for (int j = 0; j < side; j++) {
				for (int i = 0; i < size2; i++)
					place(n++, (i + 0.5 * odd) * hincr - shift, y, 0.0);
				y += (1 + (j + odd) % 2) * vincr;
			}
		}
	}

	/**
	 * Place node {@code k} at {@code (x, y, z)}.
	 * 
	 * @param k the index of the node
	 * @param x the {@code x}-coordinate
	 * @param y the {@code y}-coordinate
	 * @param z the {@code z}-coordinate
	 */
	private void place(int k, double x, double y, double z) {
		nodes.setNode(k, x, y, z, 1.0);
	}

	/**
	 * Initialize the universe of the 3D graph. Allocate the nodes, which are
	 * placed later.
	 * 
	 * @param shape the shape of the nodes
	 * @param size  the size of the nodes, the edge length of boxes or the radius
	 *              of spheres
	 */
	protected void initUniverse(Shape shape, double size) {
		// NOTE: must rely on geometry.getSize() (instead of network.nNodes) because
		// network may not yet have been properly synchronized (Network.doLayoutPrep
		// will take care of this) No need to check whether network is null because
		// ODE/SDE models would never get here.
		nodes.allocate(geometry.getSize(), shape, size);
		invalidated = false;
	}

	/**
	 * The rendering modes of 3D views. The modes are mutually exclusive and are
	 * selected either on the command line, see {@link PopGraph3D#parse(String)}, or
	 * through the context menu, see
	 * {@link PopGraph3D#populateViewMenu(ContextMenu)}.
	 */
	public enum Mode implements CLOption.Key {

		/**
		 * Perspective projection (default).
		 */
		PERSPECTIVE("perspective", "perspective projection (default)"),

		/**
		 * Parallel (orthographic) projection.
		 */
		PARALLEL("parallel", "parallel (orthographic) projection", "ortho"),

		/**
		 * Red/cyan anaglyph. Requires a perspective projection.
		 */
		ANAGLYPH("anaglyph", "red/cyan anaglyph (single graph only)"),

		/**
		 * Side-by-side stereo view. Requires a perspective projection.
		 */
		VR("vr", "side-by-side stereo (single graph only)");

		/**
		 * The keys identifying the mode on the command line. The first one is the
		 * canonical name, the others are aliases.
		 */
		private final String[] keys;

		/**
		 * The brief description of the mode for the help screen.
		 */
		private final String title;

		/**
		 * Create a rendering mode with the given command line key, description and
		 * optional aliases.
		 *
		 * @param key     the name of the mode
		 * @param title   the description of the mode
		 * @param aliases any aliases of the mode
		 */
		Mode(String key, String title, String... aliases) {
			keys = new String[aliases.length + 1];
			keys[0] = key;
			System.arraycopy(aliases, 0, keys, 1, aliases.length);
			this.title = title;
		}

		@Override
		public String getKey() {
			return keys[0];
		}

		@Override
		public String getTitle() {
			return title;
		}

		/**
		 * Check if the mode is a stereoscopic effect rather than a projection. The
		 * effects are available for single graphs only.
		 *
		 * @return {@code true} for stereoscopic effects
		 */
		public boolean isEffect() {
			return (this == ANAGLYPH || this == VR);
		}

		/**
		 * Get the mode requested by the command line argument {@code arg}. Matching is
		 * as lenient as for command line keys, i.e. keys can be abbreviated as well as
		 * extended, and the best match wins.
		 *
		 * @param arg the argument to match
		 * @return the matching mode or {@code null} if none matches
		 *
		 * @see CLOption#match(String)
		 */
		public static Mode match(String arg) {
			int best = 0;
			Mode match = null;
			for (Mode mode : values()) {
				for (String key : mode.keys) {
					int diff = CLOption.differAt(arg, key);
					if (diff > best) {
						best = diff;
						match = mode;
					}
				}
			}
			return match;
		}
	}

	/**
	 * The rendering mode of the graph.
	 *
	 * @see Mode
	 */
	private Mode mode = Mode.PERSPECTIVE;

	@Override
	protected void resetOptions() {
		super.resetOptions();
		mode = Mode.PERSPECTIVE;
	}

	@Override
	public boolean parse(String args) {
		if (args.equals(options))
			return true;
		boolean ok = super.parse(args);
		if (mode.isEffect() && view.getNGraphs() > 1) {
			// the effects are available for a single graph only
			view.logWarning("view '" + view.getName() + "': '" + mode.getKey()
					+ "' requires a single graph - ignored.");
			mode = Mode.PERSPECTIVE;
			ok = false;
		}
		applyMode();
		return ok;
	}

	@Override
	protected List<CLOption.Key> getOptionKeys() {
		List<CLOption.Key> keys = super.getOptionKeys();
		keys.addAll(Arrays.asList(Mode.values()));
		return keys;
	}

	@Override
	protected CLOption.Key matchOption(String name) {
		CLOption.Key key = super.matchOption(name);
		// fall back to aliases of the rendering modes
		return key != null ? key : Mode.match(name);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The rendering modes are mutually exclusive, see
	 * {@link #populateViewMenu(ContextMenu)} - the last one provided
	 * applies. A preceding {@code -} restores the perspective projection.
	 */
	@Override
	protected boolean applyOption(CLOption.Key key, boolean on, String value) {
		if (key instanceof Mode) {
			mode = on ? (Mode) key : Mode.PERSPECTIVE;
			return true;
		}
		return super.applyOption(key, on, value);
	}

	/**
	 * Get the rendering mode of the graph.
	 *
	 * @return the rendering mode
	 */
	public Mode getMode() {
		return mode;
	}

	/**
	 * Set the rendering mode of the graph.
	 *
	 * @param mode the rendering mode
	 */
	public void setMode(Mode mode) {
		this.mode = mode;
		applyMode();
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * The rendering modes are available for all structures, including lattices, and
	 * apply to all graphs of the view. The stereoscopic effects require a single
	 * graph and are mutually exclusive with the parallel projection.
	 */
	@Override
	protected void populateViewMenu(ContextMenu menu) {
		super.populateViewMenu(menu);
		menu.addSeparator();
		addModeItem(menu, "Parallel projection", Mode.PARALLEL, !mode.isEffect());
		if (view.getNGraphs() > 1)
			return;
		addModeItem(menu, "Anaglyph 3D", Mode.ANAGLYPH, mode != Mode.PARALLEL);
		addModeItem(menu, "Virtual reality (β)", Mode.VR, mode != Mode.PARALLEL);
	}

	/**
	 * Add checkbox item for toggling between the rendering mode {@code target} and
	 * the perspective projection.
	 *
	 * @param menu    the submenu to populate
	 * @param label   the label of the item
	 * @param target  the rendering mode to toggle
	 * @param enabled {@code true} if the mode is available
	 */
	private void addModeItem(ContextMenu menu, String label, Mode target, boolean enabled) {
		Mode next = (mode == target ? Mode.PERSPECTIVE : target);
		ContextMenuCheckBoxItem item = new ContextMenuCheckBoxItem(label, mode == target,
				() -> forAllGraphs(g -> ((PopGraph3D) g).setMode(next)));
		item.setEnabled(enabled);
		menu.add(item);
	}

	/**
	 * Apply the rendering mode to the scene.
	 * <p>
	 * <strong>Note:</strong> the options are parsed before the rendering panel has
	 * loaded and hence before a renderer is available. In that case the mode is
	 * applied once the scene starts, see {@code Pop3DScene#onStart()}.
	 *
	 * @see #parse(String)
	 */
	private void applyMode() {
		if (!hasRenderer())
			return;
		requestRender();
		// note: the projection needs to be set first - the effects require a
		// perspective projection
		if ((graph3DCamera instanceof OrthographicCamera) != (mode == Mode.PARALLEL)) {
			graph3DScene.setOrtho(mode == Mode.PARALLEL);
			drawUniverse();
			paint(true);
		}
		Mode active = null;
		if (effect instanceof Anaglyph)
			active = Mode.ANAGLYPH;
		else if (effect instanceof Stereo)
			active = Mode.VR;
		if (active == (mode.isEffect() ? mode : null))
			return;
		WebGLRenderer renderer = graph3DPanel.getRenderer();
		if (effect != null)
			renderer.deletePlugin(effect);
		effect = null;
		if (mode == Mode.ANAGLYPH)
			effect = new Anaglyph(renderer, graph3DScene.getScene());
		else if (mode == Mode.VR)
			effect = new Stereo(renderer, graph3DScene.getScene());
	}

	@Override
	public void calcBounds(int width, int height) {
		scaleCanvas(width, height);
	}

	/**
	 * Resize the 3D canvas to {@code width} by {@code height} CSS pixels but render
	 * at the resolution of the display, see {@link #scale}.
	 * <p>
	 * <strong>Note:</strong> parallax sizes the canvas in CSS pixels, which results
	 * in blurred renderings on high resolution displays as well as in snapshots.
	 * The CSS size is fixed explicitly because the canvas would otherwise be laid
	 * out at the size of its (scaled) coordinate space.
	 *
	 * @param width  the width of the drawing area in CSS pixels
	 * @param height the height of the drawing area in CSS pixels
	 *
	 * @see org.evoludo.util.NativeJS#getDevicePixelRatio()
	 */
	private void scaleCanvas(int width, int height) {
		if (graph3DScene == null || width <= 0 || height <= 0)
			return;
		Canvas3d canvas = graph3DScene.getCanvas();
		if (canvas == null)
			return;
		CanvasElement element3D = canvas.getCanvas();
		element3D.getStyle().setWidth(width, Unit.PX);
		element3D.getStyle().setHeight(height, Unit.PX);
		int sw = (int) (scale * width);
		int sh = (int) (scale * height);
		// resizing the canvas clears it, here or in parallax's own deferred resize
		// just before (see onLoad()), so the scene must be rendered again
		requestRender();
		if (canvas.getWidth() == sw && canvas.getHeight() == sh)
			return;
		canvas.setSize(sw, sh);
		WebGLRenderer renderer = graph3DScene.getRenderer();
		if (renderer != null)
			// keep the viewport in sync with the coordinate space of the canvas
			renderer.setSize(sw, sh);
	}

	/**
	 * Get the canvas element.
	 * <p>
	 * <strong>Notes:</strong>
	 * <ul>
	 * <li>Before exporting the canvas to image/png the scene needs to be rendered.
	 * <li>For resizing just returning the canvas element is fine.
	 * <li>Attempts to render the scene of an inactive view triggers lots of WebGL
	 * warnings.
	 * </ul>
	 * 
	 * @return the canvas element
	 */
	public CanvasElement getCanvasElement() {
		graph3DScene.getRenderer().render(graph3DScene.getScene(), graph3DCamera);
		return graph3DScene.getCanvas().getCanvas();
	}

	/**
	 * Get the color of the node at index {@code node} as a CSS color string.
	 * 
	 * @param node the index of the node
	 * @return the color of the node
	 */
	@Override
	public String getCSSColorAt(int node) {
		return "#" + data[node].getColor().getHexString();
	}

	/**
	 * Helper variable for additional effects on the 3D view. This handles anaglyph
	 * and stereo projections.
	 */
	private Effect effect = null;

	@Override
	public int findNodeAt(int x, int y) {
		if (hasMessage || network == null || network.isStatus(Status.LAYOUT_IN_PROGRESS))
			return FINDNODEAT_OUT_OF_BOUNDS;
		if (graph3DCamera == null)
			return FINDNODEAT_OUT_OF_BOUNDS;
		// disable picking in stereo mode. how should/could picking be implemented?
		if (effect instanceof Stereo)
			return FINDNODEAT_UNIMPLEMENTED;
		Vector3 vector = new Vector3(2.0 * x / graph3DPanel.getOffsetWidth() - 1.0,
				-2.0 * y / graph3DPanel.getOffsetHeight() + 1.0, -1).unproject(graph3DCamera);
		int node;
		if (graph3DCamera instanceof PerspectiveCamera) {
			Vector3 origin = graph3DCamera.getPosition();
			node = nodes.findNode(origin, vector.sub(origin).normalize());
		} else {
			Vector3 dir = new Vector3(0, 0, -1).transformDirection(graph3DCamera.getMatrixWorld());
			node = nodes.findNode(vector, dir);
		}
		return (node < 0 ? FINDNODEAT_OUT_OF_BOUNDS : node);
	}

	@Override
	protected void zoom() {
		if (graph3DScene != null)
			graph3DScene.resetCamera();
	}

	@Override
	public void zoom(double zoom) {
		// the scene may not (yet) be available, e.g. before the graph is shown
		if (hasMessage || zoom <= 0.0 || graph3DScene == null)
			return;
		graph3DScene.zoom(1.0 / zoom);
	}

	@Override
	public void onMouseDown(MouseDownEvent event) {
		if (event.getNativeButton() == NativeEvent.BUTTON_LEFT) {
			// hides tooltips
			leftMouseButton = true;
		}
	}

	@Override
	public void onMouseUp(MouseUpEvent event) {
		leftMouseButton = false;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * Touch moves for rotating, zooming and shifting the 3D scene are handled by
	 * {@link TrackballControls}. Hence, remove the handler for touch moves added
	 * by the super class, which shifts and zooms 2D graphs.
	 */
	@Override
	public void onTouchStart(TouchStartEvent event) {
		super.onTouchStart(event);
		if (touchMoveHandler != null) {
			touchMoveHandler.removeHandler();
			touchMoveHandler = null;
		}
	}

	@Override
	public void export(MyContext2d ctx) {
		// no scaling required - the canvas already renders at the resolution of the
		// display, see #scaleCanvas(int, int)
		ctx.drawImage(getCanvasElement(), 0, 0);
	}

	/**
	 * The class for animating the 3D network structure.
	 */
	public class Pop3DScene extends AnimatedScene implements RequiresResize {

		/**
		 * Create a new scene for animating the 3D network structure.
		 */
		public Pop3DScene() {
			// javadoc flags implicit default constructors, while sonar requires
			// a comment in empty methods/constructors
		}

		/**
		 * The control for rotating, zooming and shifting the scene.
		 */
		TrackballControls control;

		/**
		 * {@inheritDoc}
		 * <p>
		 * The scene should be defined already.
		 * 
		 * @see PopGraph3D#drawUniverse()
		 */
		@Override
		protected void onStart() {
			positionCamera();
			// the renderer is ready only now - apply the mode requested on the
			// command line, see PopGraph3D#parse(String)
			applyMode();
		}

		/**
		 * Helper variable to fix unnecessary exceptions in parallax
		 * (renderingPanel is private in RenderingPanel class).
		 */
		RenderingPanel renderingPanel;

		@Override
		public WebGLRenderer getRenderer() {
			// prevent exceptions if rendering panel not yet initialized
			if (renderingPanel == null)
				return null;
			return super.getRenderer();
		}

		@Override
		public Canvas3d getCanvas() {
			// prevent exceptions if rendering panel not yet initialized
			if (renderingPanel == null)
				return null;
			return super.getCanvas();
		}

		@Override
		public void init(RenderingPanel renderingPanel, AnimationUpdateHandler animationUpdateHandler) {
			super.init(renderingPanel, animationUpdateHandler);
			this.renderingPanel = renderingPanel;
		}

		/**
		 * Positions the camera. The camera position is shared between different views
		 * of the 3D graph, e.g. view of the strategies and view of fitnesses.
		 * 
		 * @see Network3DGWT#getWorldView()
		 */
		public void positionCamera() {
			if (geometry == null || network == null)
				return;
			Camera newWorldView = network.getWorldView();
			Vector3 newTarget = network.getWorldTarget();
			if (graph3DCamera != null && control != null && newWorldView == graph3DCamera)
				return;
			// new camera is needed if graph3DCamera==null or of different type than
			// newWorldView
			if (graph3DCamera == null || control == null
					|| ((graph3DCamera instanceof OrthographicCamera) != (newWorldView instanceof OrthographicCamera)))
				setOrtho(newWorldView instanceof OrthographicCamera);
			if (newWorldView != null && graph3DCamera != null) {
				// copy position of camera
				graph3DCamera.setPosition(newWorldView.getPosition());
				graph3DCamera.setQuaternion(newWorldView.getQuaternion());
				graph3DCamera.setUp(newWorldView.getUp());
				graph3DCamera.setScale(newWorldView.getScale());
				graph3DCamera.setRotation(newWorldView.getRotation());
				if (control != null)
					control.getTarget().copy(newTarget);
			}
			shareView();
		}

		/**
		 * Helper method to allocate, set, or change the camera for the scene.
		 * 
		 * @param doOrthographic {@code true} for an orthographic projection
		 */
		private void setOrtho(boolean doOrthographic) {
			Canvas3d c3d = getCanvas();
			if (c3d == null || c3d.getWidth() == 0 || c3d.getHeight() == 0)
				return;
			if (doOrthographic) {
				// orthographic projection
				// note: the frustum is specified in CSS pixels - the canvas renders at
				// the resolution of the display, see PopGraph3D#scaleCanvas(int, int)
				if (!(graph3DCamera instanceof OrthographicCamera)) {
					graph3DCamera = new OrthographicCamera((int) (c3d.getWidth() / scale),
							(int) (c3d.getHeight() / scale),
							-ORTHO_DEPTH, // near
							ORTHO_DEPTH // far
					);
				}
			} else {
				if (!(graph3DCamera instanceof PerspectiveCamera)) {
					graph3DCamera = new PerspectiveCamera(60, // field of view
							getRenderer().getAbsoluteAspectRation(), // aspect ratio
							CAMERA_NEAR, // near
							10000 // far
					);
				}
			}
			// adding the light to the camera makes it static
			if (light == null) {
				light = new PointLight(0xffffff, 1, 0.0);
				light.getPosition().set(-1000, 1000, 1000);
			}
			if (light.getParent() != graph3DCamera)
				graph3DCamera.add(light);
			Vector3 newTarget = new Vector3();
			if (network.getWorldView() == graph3DCamera)
				newTarget = network.getWorldTarget();
			else
				graph3DCamera.getPosition().setZ(CAMERA_DISTANCE);
			if (control != null)
				control.unload();
			control = new TrackballControls(graph3DCamera, getCanvas(), CAMERA_DISTANCE);
			control.load();
			control.getTarget().copy(newTarget);
			shareView();
			control.setDynamicDampingFactor(0.12);
		}

		@Override
		public void onResize() {
			if (control == null)
				positionCamera();
			if (control == null)
				return;
			control.onResize();
		}

		/**
		 * The position of the camera when the scene was last rendered.
		 */
		private final Vector3 lastPosition = new Vector3();

		/**
		 * The orientation of the camera when the scene was last rendered.
		 */
		private final Quaternion lastOrientation = new Quaternion();

		/**
		 * The scale of the camera when the scene was last rendered, which determines
		 * the zoom level of orthographic projections.
		 */
		private final Vector3 lastScale = new Vector3();

		/**
		 * The projection of the camera when the scene was last rendered.
		 */
		private final Matrix4 lastProjection = new Matrix4();

		/**
		 * {@inheritDoc}
		 * <p>
		 * Update the view of the scene (perform rotations, zooming and panning, as
		 * requested) and render the scene, but only if the camera moved or the
		 * contents of the scene changed. Rendering is expensive and this is called
		 * for every animation frame.
		 * 
		 * @see PopGraph3D#requestRender()
		 */
		@Override
		protected void onUpdate(double duration) {
			if (view.isActive()) {
				if (control != null) {
					control.update();
					// evaluated first to always record the camera state
					if (viewChanged() || needsRender) {
						needsRender = false;
						// translucent nodes need to be sorted for the current view
						nodes.prepare(graph3DCamera);
						getRenderer().render(getScene(), graph3DCamera);
					}
				}
				return;
			}
			stop();
		}

		/**
		 * Check whether the camera moved, turned, zoomed or changed its projection since
		 * the last call and record its current state.
		 * 
		 * @return {@code true} if the camera changed
		 */
		private boolean viewChanged() {
			Vector3 position = graph3DCamera.getPosition();
			Quaternion orientation = graph3DCamera.getQuaternion();
			Vector3 zoom = graph3DCamera.getScale();
			Matrix4 projection = graph3DCamera.getProjectionMatrix();
			if (position.equals(lastPosition) && orientation.equals(lastOrientation)
					&& zoom.equals(lastScale) && sameProjection(projection))
				return false;
			lastPosition.copy(position);
			lastOrientation.copy(orientation);
			lastScale.copy(zoom);
			lastProjection.copy(projection);
			return true;
		}

		/**
		 * Check whether {@code projection} equals {@link #lastProjection}.
		 * {@link Matrix4} provides no comparison of its own.
		 * 
		 * @param projection the current projection matrix of the camera
		 * @return {@code true} if all entries are equal
		 */
		private boolean sameProjection(Matrix4 projection) {
			Float32Array current = projection.getArray();
			Float32Array last = lastProjection.getArray();
			for (int n = 0; n < 16; n++) {
				if (current.get(n) != last.get(n))
					return false;
			}
			return true;
		}

		/**
		 * Reset the camera to its default position, orientation and zoom level.
		 */
		public void resetCamera() {
			if (control != null)
				control.reset();
		}

		/**
		 * Adjust zoom level by the factor {@code zoom}. Leave the center of the view in
		 * place.
		 * 
		 * @param zoom the new zoom level
		 */
		public void zoom(double zoom) {
			// the control is only available once the scene has started
			if (control != null)
				control.zoom(zoom);
		}
	}

	@Override
	public void onContextError(Context3dErrorEvent event) {
		view.logError("Context3D error: " + event.getMessage());
	}

	@Override
	public void onResize() {
		super.onResize();
		if (!hasRenderer() || graph3DScene.getCanvas() == null)
			return;
		requestRender();
		graph3DScene.onResize();
		graph3DPanel.forceLayout();
	}

	@Override
	public void clearGraph() {
		if (graph3DScene == null || graph3DScene.getScene() == null)
			return;
		graph3DScene.getScene().getChildren().clear();
	}

	@Override
	protected void onMessageDisplayed() {
		if (!hasRenderer() || graph3DScene == null || graph3DScene.getScene() == null || !ensureCamera())
			return;
		graph3DScene.stop();
		graph3DScene.getRenderer().render(graph3DScene.getScene(), graph3DCamera);
	}

	@Override
	protected void onMessageCleared() {
		requestRender();
		if (graph3DScene != null)
			graph3DScene.run();
	}
}
