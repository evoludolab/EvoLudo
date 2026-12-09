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
// Unless required by applicable law or agreed to in writing, hardware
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

package org.evoludo.simulator.views;

import java.util.List;

import org.evoludo.graphics.GenericPopGraph;
import org.evoludo.graphics.GenericPopGraph.HasDebugMenu;
import org.evoludo.graphics.Network3DGWT;
import org.evoludo.graphics.PopGraph3D;
import org.evoludo.graphics.PopGraph3D.Mode;
import org.evoludo.simulator.ColorMap;
import org.evoludo.simulator.ColorMap3D;
import org.evoludo.simulator.geometries.AbstractGeometry;
import org.evoludo.simulator.EvoLudoGWT;
import org.evoludo.simulator.models.CModel;
import org.evoludo.simulator.models.DModel;
import org.evoludo.simulator.models.Model.HasDE;
import org.evoludo.simulator.modules.Continuous;
import org.evoludo.simulator.modules.Continuous.ColorModelType;
import org.evoludo.simulator.modules.Discrete;
import org.evoludo.simulator.modules.Map2Fitness;
import org.evoludo.simulator.modules.Module;
import org.evoludo.ui.ContextMenu;
import org.evoludo.ui.ContextMenuCheckBoxItem;
import org.evoludo.util.CLOption;
import org.evoludo.util.Color;

import thothbot.parallax.core.shared.materials.MeshLambertMaterial;

/**
 * 3D population view for the EvoLudo model.
 * <p>
 * {@code Pop3D} renders a three-dimensional population visualization for the
 * EvoLudo simulation. It orchestrates {@link PopGraph3D} subviews that expose
 * the state of a Module (species) in individual-based spatial (IBS) or PDE
 * modes using WebGL backed scene graphs.
 *
 * <h2>Responsibilities</h2>
 * <ul>
 * <li>Allocate and position {@code PopGraph3D} instances based on the model
 * type (IBS vs PDE), arranging interaction and competition geometries as
 * separate views when required.</li>
 * <li>Configure geometric layout metadata so each graph reflects the underlying
 * network topology (lattice, random graph, etc.). Layouts for non-lattice
 * geometries rely on spring-mass placement provided by
 * {@link Network3DGWT}.</li>
 * <li>Construct {@link ColorMap3D} instances that map model state (traits or
 * fitness) to materials, accounting for continuous, discrete and PDE-specific
 * trait representations.</li>
 * <li>Reset and refresh graphs when model settings change, ensuring each graph
 * maintains an isolated color map to avoid WebGL resource reuse issues.</li>
 * <li>Augment the view's context menu with projection controls—orthographic,
 * anaglyph and VR—so users can toggle alternate render modes at runtime.</li>
 * </ul>
 *
 * <h2>Behavior notes</h2>
 * <ul>
 * <li>IBS models may render two graphs per species (interaction and
 * competition). The class arranges them in a grid and synchronizes activation
 * and projection state across graphs.</li>
 * <li>PDE models currently produce a single full-size graph with debugging
 * disabled, reflecting the aggregated field dynamics of the module.</li>
 * <li>Color mapping:
 * <ul>
 * <li>{@code TRAIT}: continuous models select hue or gradient schemes based on
 * trait count; discrete and PDE displays mix indexed palettes and dependent
 * gradients.</li>
 * <li>{@code FITNESS}: values are rendered with a 1D gradient, highlighting
 * monomorphic fitness scores (pale colors for discrete traits, blue accents for
 * continuous traits).</li>
 * </ul>
 * </li>
 * <li>Projection menu entries are mutually aware: orthographic projection
 * disables anaglyph/VR toggles, while anaglyph and VR remain available only
 * when a single graph is visible.</li>
 * </ul>
 *
 * <h2>Usage and integration</h2>
 * <ul>
 * <li>Pop3D is constructed with an {@link EvoLudoGWT} engine and a flag that
 * selects whether traits or fitness are visualized.</li>
 * <li>The class delegates per-module visualization to {@code PopGraph3D} and
 * relies on {@link Module}, {@link AbstractGeometry} and {@link ColorMap}
 * helpers to retrieve state and styling information.</li>
 * <li>Callers should drive reset/update lifecycles from the UI thread that owns
 * the GWT/WebGL canvas; Pop3D assumes single-threaded interactions.</li>
 * </ul>
 *
 * <h2>Implementation details</h2>
 * <ul>
 * <li>Extends {@code GenericPop<MeshLambertMaterial, Network3DGWT, PopGraph3D>}
 * and honours that contract for activation, deactivation and exporting.</li>
 * <li>Graph geometry is applied through {@code setGraphGeometry(...)} and
 * mirrors the 2D view's logic for deciding whether interaction and competition
 * neighbourhoods are distinct.</li>
 * <li>Color map construction uses the {@code ColorMap3D} helpers and adapts to
 * the engine's {@link ColorModelType}. Each graph keeps its own color map to
 * avoid WebGL material sharing.</li>
 * <li>Export support is intentionally limited to PNG stills because 3D canvas
 * capture does not yet deliver vector output.</li>
 * </ul>
 *
 * <h2>Limitations and assumptions</h2>
 * <ul>
 * <li>PDE rendering is restricted to single-species modules.</li>
 * <li>VR and anaglyph projections are only available when a single graph is
 * displayed.</li>
 * <li>Network layouts and spring dynamics are provided by {@code Network3DGWT}
 * and assume compatible WebGL support in the host browser.</li>
 * </ul>
 *
 * @author Christoph Hauert
 * 
 * @see PopGraph3D
 * @see GenericPop
 * @see AbstractGeometry
 * @see ColorMap
 * @see EvoLudoGWT
 * @see Network3DGWT
 */
public class Pop3D extends GenericPop<MeshLambertMaterial, Network3DGWT, PopGraph3D>
		implements HasDebugMenu {

	/**
	 * The opacity of the nodes colored by trait, which keeps them translucent.
	 */
	private static final int ALPHA = (int) (0.75 * 255);

	/**
	 * Construct a new view to display the configuration of the current state of the
	 * EvoLudo model in 3D.
	 * 
	 * @param engine the pacemaker for running the model
	 * @param isFitness {@code true} to show fitness, {@code false} for traits
	 */
	public Pop3D(EvoLudoGWT engine, boolean isFitness) {
		super(engine, isFitness);
	}

	@Override
	protected boolean allocateGraphs() {
		if (model.isIBS())
			return allocateIBSGraphs();

		if (model.isPDE())
			return allocatePDEGraph();

		return false;
	}

	/**
	 * Allocate graphs for individual-based spatial models. This method creates
	 * separate graphs for interaction and competition geometries.
	 * 
	 * @return {@code true} if graphs were reallocated
	 */
	private boolean allocateIBSGraphs() {
		// how to deal with distinct interaction/competition geometries?
		// - currently two separate graphs are shown one for the interaction and the
		// other for the competition geometry
		// - alternatively links could be drawn in different colors (would need to
		// revise network layout routines)
		// - another alternative is to add context menu to toggle between the different
		// link sets (could be difficult if one is a lattice...)
		List<Module<?>> slots = layoutIBSGraphs();
		// graphs must belong to the same species
		boolean compatible = graphs.size() == slots.size();
		for (int n = 0; compatible && n < slots.size(); n++)
			compatible = graphs.get(n).getModule() == slots.get(n);
		if (compatible)
			return false;

		destroyGraphs();
		// destroying graphs resets the layout
		layoutIBSGraphs();
		Module<?> prev = null;
		for (Module<?> mod : slots) {
			PopGraph3D graph = new PopGraph3D(this, mod);
			wrapper.add(graph);
			graphs.add(graph);
			graph.setSize(100 / gCols + "%", 100 / gRows + "%");
			// the first graph of each species shows the interaction geometry
			setGraphGeometry(graph, mod != prev);
			prev = mod;
		}
		return true;
	}

	/**
	 * Allocate graph for PDE models. Currently restricted to single species.
	 * 
	 * @return {@code true} if graphs were reallocated
	 */
	private boolean allocatePDEGraph() {
		// PDEs currently restricted to single species
		if (graphs.size() == 1)
			return false;

		destroyGraphs();
		Module<?> module = engine.getModule();
		PopGraph3D graph = new PopGraph3D(this, module);
		wrapper.add(graph);
		graphs.add(graph);
		graph.setSize("100%", "100%");
		setGraphGeometry(graph, true);
		return true;
	}

	@Override
	public void modelSettings() {
		super.modelSettings();
		reset(false);
	}

	@Override
	public void reset(boolean hard) {
		super.reset(hard);
		// IMPORTANT: to avoid problems with WebGL and 3D rendering, each graph needs to
		// have its own color map
		Module<?> prev = null;
		for (PopGraph3D graph : graphs) {
			// update geometries associated with the graphs: the first graph of each
			// species shows the interaction, a second one the competition geometry
			setGraphGeometry(graph, graph.getModule() != prev);
			prev = graph.getModule();

			Module<?> module = graph.getModule();
			ColorMap<MeshLambertMaterial> cMap = createColorMap(module);

			graph.setColorMap(module.processColorMap(cMap));
			if (hard)
				graph.reset();
		}
		// Reset invalidates network layouts; force one data update so network graphs
		// immediately schedule and display the rebuilt structure.
		updateData(true);
		update(hard);
	}

	/**
	 * Create the ColorMap for a given module/graph based on the current data type
	 * and model settings.
	 * 
	 * @param module module whose data will be visualized
	 * @return configured color map
	 */
	private ColorMap<MeshLambertMaterial> createColorMap(Module<?> module) {
		if (isFitness)
			return createFitnessColorMap(module);
		if (model.isContinuous())
			return createTraitColorMapContinuous(module);
		return createTraitColorMapDiscreteOrPDE(module);
	}

	/**
	 * Helper for continuous trait color maps.
	 * 
	 * @param module module providing trait metadata
	 * @return configured color map
	 */
	private ColorMap<MeshLambertMaterial> createTraitColorMapContinuous(Module<?> module) {
		ColorModelType cmt = ColorModelType.DEFAULT;
		if (module instanceof Continuous)
			cmt = ((Continuous) module).getColorModelType();
		if (cmt == ColorModelType.DISTANCE) {
			return new ColorMap.Gradient1D<>(ColorMap3D.PLATFORM, new Color[] { Color.BLACK, Color.GRAY, Color.YELLOW, Color.RED }, 500);
		}
		int nTraits = module.getNTraits();
		switch (nTraits) {
			case 1:
				// set hue range: min = red, max = blue
				return new ColorMap.Hue<>(ColorMap3D.PLATFORM, 0.0, 2.0 / 3.0, 500);
			case 2:
				return new ColorMap.Gradient2D<>(ColorMap3D.PLATFORM, module.getTraitColors(), 50);
			default:
				Color[] primaries = new Color[nTraits];
				System.arraycopy(module.getTraitColors(), 0, primaries, 0, nTraits);
				return new ColorMap.GradientND<>(ColorMap3D.PLATFORM, primaries);
		}
	}

	/**
	 * Helper for discrete and PDE trait color maps.
	 * 
	 * @param module module providing trait metadata
	 * @return configured color map
	 */
	private ColorMap<MeshLambertMaterial> createTraitColorMapDiscreteOrPDE(Module<?> module) {
		if (model.isPDE()) {
			int nTraits = module.getNTraits();
			// trait colors for densities: vacant space is faint by default
			Color[] colors = module.getDensityColors();
			int dep = ((HasDE) module).getDependent();
			if (nTraits == 2 && dep >= 0) {
				int trait = (dep + 1) % nTraits;
				return new ColorMap.Gradient1D<>(ColorMap3D.PLATFORM, colors[dep], colors[trait], trait, 100);
			}
			int nIndep = (dep >= 0) ? nTraits - 1 : nTraits;
			// vacant space is not a trait: its color is the background onto which
			// the trait colors are added, each trait spanning its full range
			boolean vacantDep = (dep >= 0 && dep == module.getVacantIdx());
			if (nIndep <= 2)
				return vacantDep ? new ColorMap.Gradient2D<>(ColorMap3D.PLATFORM, colors, dep, colors[dep], 100)
						: new ColorMap.Gradient2D<>(ColorMap3D.PLATFORM, colors, dep, 100);
			// 3 or more independent traits: same as Gradient2D but in N dimensions.
			// the trait colors are added, weighted by their densities, and the
			// dependent trait's color, or vacant space, fills the remainder
			// keep nodes translucent, as for the index color map below, but leave
			// more transparent colors (e.g. of vacant space) as they are
			for (int n = 0; n < nTraits; n++)
				if (colors[n].getAlpha() > ALPHA)
					colors[n] = colors[n].withAlpha(ALPHA);
			if (vacantDep)
				return new ColorMap.GradientND<>(ColorMap3D.PLATFORM, colors, dep, colors[dep]);
			return (dep >= 0) ? new ColorMap.GradientND<>(ColorMap3D.PLATFORM, colors, dep)
					: new ColorMap.GradientND<>(ColorMap3D.PLATFORM, colors, Color.BLACK.withAlpha(ALPHA));
		} else {
			return new ColorMap.Index<>(ColorMap3D.PLATFORM, module.getTraitColors(), ALPHA);
		}
	}

	/**
	 * Helper to create color map for fitness data. Marks monomorphic scores for
	 * IBS.
	 * 
	 * @param module module providing trait metadata
	 * @return configured color map
	 */
	private ColorMap<MeshLambertMaterial> createFitnessColorMap(Module<?> module) {
		ColorMap.Gradient1D<MeshLambertMaterial> cMap1D = new ColorMap.Gradient1D<>(ColorMap3D.PLATFORM,
				new Color[] { Color.BLACK.withAlpha(Color.TRANSLUCENT), Color.GRAY.withAlpha(Color.TRANSLUCENT),
						Color.YELLOW.withAlpha(Color.TRANSLUCENT), Color.RED.withAlpha(Color.TRANSLUCENT) },
				500);
		int id = module.getId();
		cMap1D.setRange(model.getMinFitness(id), model.getMaxFitness(id));

		if (!model.isIBS())
			return cMap1D;

		Map2Fitness map2fit = module.getMap2Fitness();
		if (module instanceof Discrete) {
			// mark homogeneous fitness values by pale color
			Color[] pure = module.getTraitColors();
			int nMono = module.getNTraits();
			// cast is safe because module is Discrete
			DModel dmodel = (DModel) model;
			for (int n = 0; n < nMono; n++)
				cMap1D.setColor(map2fit.map(dmodel.getMonoScore(id, n)),
						new Color(Math.max(pure[n].getRed(), 127), Math.max(pure[n].getGreen(), 127),
								Math.max(pure[n].getBlue(), 127), 220));
			return cMap1D;
		}

		if (module instanceof Continuous) {
			// cast is safe because module is Continuous
			CModel cmodel = (CModel) model;
			// hardcoded colors for min/max mono scores
			cMap1D.setColor(map2fit.map(cmodel.getMinMonoScore(id)), Color.BLUE.darker().withAlpha(Color.TRANSLUCENT));
			cMap1D.setColor(map2fit.map(cmodel.getMaxMonoScore(id)), Color.BLUE.brighter().withAlpha(Color.TRANSLUCENT));
			return cMap1D;
		}

		// unknown type of population - no fitness values marked
		return cMap1D;
	}

	@Override
	public String getOptionsDescription() {
		return GenericPopGraph.getLayoutOptionsDescription() + "\n" + CLOption.getDescriptionKey(Mode.values());
	}

	@Override
	public void populateContextMenu(ContextMenu menu) {
		menu.addSeparator();
		Mode mode = graphs.get(0).getMode();
		// projections synchronized across graphs
		ContextMenuCheckBoxItem projectionMenu = new ContextMenuCheckBoxItem("Parallel projection",
				() -> setMode(mode == Mode.PARALLEL ? Mode.PERSPECTIVE : Mode.PARALLEL));
		projectionMenu.setChecked(mode == Mode.PARALLEL);
		projectionMenu.setEnabled(!mode.isEffect());
		menu.add(projectionMenu);
		// anaglyph and VR modes are mutually exclusive
		// only available for a single graph
		if (graphs.size() == 1) {
			ContextMenuCheckBoxItem anaglyphMenu = new ContextMenuCheckBoxItem("Anaglyph 3D",
					() -> setMode(mode == Mode.ANAGLYPH ? Mode.PERSPECTIVE : Mode.ANAGLYPH));
			anaglyphMenu.setChecked(mode == Mode.ANAGLYPH);
			anaglyphMenu.setEnabled(mode != Mode.PARALLEL);
			menu.add(anaglyphMenu);

			ContextMenuCheckBoxItem vrMenu = new ContextMenuCheckBoxItem("Virtual reality (β)",
					() -> setMode(mode == Mode.VR ? Mode.PERSPECTIVE : Mode.VR));
			vrMenu.setChecked(mode == Mode.VR);
			vrMenu.setEnabled(mode != Mode.PARALLEL);
			menu.add(vrMenu);
		}
		super.populateContextMenu(menu);
	}

	/**
	 * Set the rendering mode of all graphs.
	 *
	 * @param mode the rendering mode
	 */
	private void setMode(Mode mode) {
		for (PopGraph3D graph : graphs)
			graph.setMode(mode);
	}

	@Override
	protected ExportType[] exportTypes() {
		return new ExportType[] { ExportType.PNG };
	}
}
