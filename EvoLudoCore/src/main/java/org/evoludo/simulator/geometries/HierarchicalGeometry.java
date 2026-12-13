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

import java.util.Arrays;
import java.util.Objects;

import org.evoludo.math.ArrayMath;
import org.evoludo.simulator.EvoLudo;
import org.evoludo.util.CLOParser;
import org.evoludo.util.CLOption;
import org.evoludo.util.Formatter;

/**
 * Hierarchical meta-population structure implementation. Embeds well-mixed or
 * square-lattice demes into recursive layers.
 */
public class HierarchicalGeometry extends AbstractLattice {

	/**
	 * The geometry of each hierarchical level.
	 */
	private GeometryType subType = GeometryType.WELLMIXED;

	/**
	 * The number of units at each hierarchical level.
	 */
	private int[] hierarchy;

	/**
	 * Coupling strength between hierarchical levels.
	 */
	private double hierarchyWeight = 0.0;

	/**
	 * Create a hierarchical geometry tied to the given engine.
	 *
	 * @param engine EvoLudo pacemaker
	 */
	public HierarchicalGeometry(EvoLudo engine) {
		super(engine);
		setType(GeometryType.HIERARCHY);
	}

	@Override
	boolean parse(String spec) {
		// parsing is postponed to checkSettings()
		return true;
	}

	/**
	 * Check if the sub-geometry matches the given type.
	 * 
	 * @param type the geometry type to check against
	 * @return {@code true} if the sub-geometry matches the given type
	 */
	public boolean isSubtype(GeometryType type) {
		return subType == type;
	}

	/**
	 * Retrieve the geometry used within each hierarchy level (e.g. square or
	 * well-mixed).
	 * 
	 * @return the geometry used within each hierarchy level (e.g. square or
	 *         well-mixed)
	 */
	public GeometryType getSubType() {
		return subType;
	}

	/**
	 * Report the weight applied to inter-level interactions.
	 * 
	 * @return the weight applied to inter-level interactions
	 */
	public double getHierarchyWeight() {
		return hierarchyWeight;
	}

	/**
	 * Retrieve the processed hierarchy definition (levels plus individuals per
	 * deme). The returned array is owned by this geometry and must not be modified,
	 * as doing so can corrupt the geometry.
	 * 
	 * @return the processed hierarchy definition (levels plus
	 *         individuals per deme)
	 */
	public int[] getHierarchyLevels() {
		return hierarchy;
	}

	/**
	 * The specifications for which {@link #sizedLevels} and {@link #sizedType}
	 * were determined, or {@code null} if none.
	 *
	 * @see #feasibleSize(int)
	 */
	private String sizedSpecs = null;

	/**
	 * The processed hierarchy levels, excluding the deme size, for
	 * {@link #sizedSpecs}.
	 *
	 * @see #feasibleSize(int)
	 */
	private int[] sizedLevels = null;

	/**
	 * The processed sub-geometry for {@link #sizedSpecs}.
	 *
	 * @see #feasibleSize(int)
	 */
	private GeometryType sizedType = null;

	/**
	 * {@inheritDoc}
	 * <p>
	 * The size is determined by the hierarchy levels and the sub-geometry, which
	 * are processed in {@link #checkSettings()} once per specification. The size
	 * of the demes then follows from {@code request}, same as in
	 * {@link #calcUnitSize()}.
	 */
	@Override
	protected int feasibleSize(int request) {
		if (sizedLevels == null || !Objects.equals(sizedSpecs, requested.specs)) {
			HierarchicalGeometry probe = (HierarchicalGeometry) checkedCopy(request);
			sizedLevels = Arrays.copyOf(probe.hierarchy, probe.hierarchy.length - 1);
			sizedType = probe.subType;
			sizedSpecs = requested.specs;
		}
		int prod = 1;
		for (int level : sizedLevels)
			prod *= level;
		if (sizedType == GeometryType.WELLMIXED)
			return Math.max(2, request > 0 ? request / Math.max(1, prod) : 2) * prod;
		int subside = (int) Math.sqrt(Math.max(9, request / prod));
		return subside * subside * prod;
	}

	@Override
	public String getSizeRequirement() {
		return "hierarchy levels " + Formatter.format(hierarchy);
	}

	@Override
	protected boolean checkSettings() {
		boolean reset = false;
		parseHierarchy();
		int nHierarchy = hierarchy.length;
		// collapse hierarchies with single units; a plain loop with ArrayMath.drop()
		// would misindex once an earlier drop shifts later entries, so filter into a
		// fresh array instead. if every level collapses (e.g. "H1"), keep a single
		// placeholder level rather than leaving an empty array: calcUnitSize() still
		// needs one level to auto-size into a single well-mixed deme, and an empty
		// hierarchy cannot be recovered in place (setType() alone does not turn this
		// into a working non-hierarchical geometry - init() requires a configured
		// hierarchy regardless of type)
		int[] kept = new int[nHierarchy];
		int nKept = 0;
		for (int i = 0; i < nHierarchy; i++)
			if (hierarchy[i] > 1)
				kept[nKept++] = hierarchy[i];
		hierarchy = (nKept == 0) ? new int[] { 1 } : Arrays.copyOf(kept, nKept);
		if (nHierarchy != hierarchy.length) {
			warn("hierarchy levels must include >1 units - hierarchies collapsed to " + hierarchy.length + " levels.");
			reset = true;
		}
		reset |= calcUnitSize();
		return reset;
	}

	/**
	 * Process the hierarchy specifications to calculate the number of units and the
	 * size of each unit. On each level there must be at least 2 units for
	 * well-mixed hierarchies and each unit must contain at least 2 individuals. For
	 * hierarchies with square lattices each level must ahev at least 2x2 units with
	 * at least 3x3 individuals each.
	 * 
	 * @return {@code true} if the size was adjusted and resetting is required
	 */
	private boolean calcUnitSize() {
		int nIndiv;
		connectivity = 0;
		int nHierarchy = hierarchy.length;
		// grow by one slot to hold the auto-computed size of the leaf (deme) level,
		// appended below by this method (WELLMIXED) or by calcSquareUnit (SQUARE*)
		hierarchy = Arrays.copyOf(hierarchy, nHierarchy + 1);
		switch (subType) {
			case SQUARE_MOORE:
			case SQUARE:
				// demes of square lattices use the 3x3 (Moore) neighbourhood
				connectivity = 8;
				nIndiv = calcSquareUnit(nHierarchy);
				break;
			case SQUARE_NEUMANN_2ND:
			case SQUARE_NEUMANN:
				connectivity = 4;
				nIndiv = calcSquareUnit(nHierarchy);
				break;
			case COMPLETE:
				subType = GeometryType.WELLMIXED;
				//$FALL-THROUGH$
			case WELLMIXED:
				int prod = 1;
				for (int i = 0; i < nHierarchy; i++)
					prod *= hierarchy[i];
				int nUnit = Math.max(2, size > 0 ? size / Math.max(1, prod) : 2);
				hierarchy[nHierarchy] = nUnit;
				// interspecies demes include the focal node itself
				connectivity = isInterspecies() ? nUnit : Math.max(0, nUnit - 1);
				nIndiv = nUnit * prod;
				break;
			default:
				throw new IllegalStateException("Unhandled sub-geometry type: " + subType);
		}
		return setSize(nIndiv);
	}

	/**
	 * Calculate the unit size for square-lattice hierarchies, adjusting each level
	 * to a perfect square with at least 2x2 units with at least 3x3 individuals
	 * each. For inter-species interactions the connectivity includes the link to
	 * the focal node itself, consistent with the lattice geometries.
	 * 
	 * @param nHierarchy the number of hierarchy levels
	 * @return the total size of the graph
	 */
	private int calcSquareUnit(int nHierarchy) {
		int prod = 1;
		if (nHierarchy != 1 || hierarchy[0] != 1) {
			for (int i = 0; i < nHierarchy; i++) {
				int sqrt = (int) Math.sqrt(hierarchy[i]);
				int units = Math.max(4, sqrt * sqrt);
				hierarchy[i] = units;
				prod *= units;
			}
		}
		int nUnit = Math.max(9, size / prod);
		int subside = (int) Math.sqrt(nUnit);
		nUnit = subside * subside;
		connectivity = Math.min(nUnit - 1.0, connectivity);
		// interspecies lattices add a self-loop on top of the spatial neighbours
		if (isInterspecies())
			connectivity += 1.0;
		hierarchy[nHierarchy] = nUnit;
		return nUnit * prod;
	}

	/**
	 * {@inheritDoc}
	 * <h4>Requirements/notes:</h4>
	 * Only well-mixed (complete) or square lattice graphs are currently supported.
	 */
	@Override
	public void init() {
		if (hierarchy == null || hierarchy.length == 0)
			throw new IllegalStateException("hierarchy must be configured before initialization");
		isRegular = false;
		clear();

		initHierarchy(0, 0);
		// lattice demes set outgoing links only, complete demes set both
		if (subType.isLattice())
			deriveInlinks();
		isValid = true;
	}

	/**
	 * Utility method to generate hierarchical graphs.
	 *
	 * @param level the hierarchical level
	 * @param start the index of the first node to process
	 */
	private void initHierarchy(int level, int start) {
		if (level == hierarchy.length - 1) {
			int nIndiv = hierarchy[level];
			Hierarchical initializer;
			switch (subType) {
				case SQUARE_NEUMANN:
					initializer = VonNeumannGeometry::initHierarchicalVonNeumann;
					break;
				case SQUARE_NEUMANN_2ND:
					initializer = SecondNeighbourGeometry::initHierarchicalSecondNeighbour;
					break;
				case SQUARE_MOORE:
					initializer = MooreGeometry::initHierarchicalMoore;
					break;
				case SQUARE:
					initializer = SquareGeometry::initHierarchicalSquare;
					break;
				case WELLMIXED:
				case COMPLETE:
					initializer = CompleteGeometry::initHierarchicalComplete;
					break;
				default:
					throw new IllegalStateException("Unhandled sub-geometry type: " + subType);
			}
			initializer.initHierarchicalDeme(this, size, nIndiv, start, fixedBoundary);
			return;
		}
		switch (subType) {
			case SQUARE_NEUMANN:
			case SQUARE_NEUMANN_2ND:
			case SQUARE_MOORE:
			case SQUARE:
				initSquareLevel(level, start);
				break;
			case WELLMIXED:
			case COMPLETE:
			default:
				initDemeLevel(level, start);
		}
	}

	/**
	 * Initialize the units of hierarchical level {@code level} of square lattices,
	 * which are arranged as square blocks of the lattice.
	 *
	 * @param level the hierarchical level
	 * @param start the index of the first node of the level
	 */
	private void initSquareLevel(int level, int start) {
		int side = (int) Math.sqrt(size);
		int hskip = 1;
		for (int dd = level + 1; dd < hierarchy.length; dd++)
			hskip *= (int) Math.sqrt(hierarchy[dd]);
		int hside = (int) Math.sqrt(hierarchy[level]);
		for (int i = 0; i < hside; i++)
			for (int j = 0; j < hside; j++)
				initHierarchy(level + 1, start + (i + j * side) * hskip);
	}

	/**
	 * Initialize the units of hierarchical level {@code level} of unstructured
	 * demes, which occupy consecutive nodes.
	 *
	 * @param level the hierarchical level
	 * @param start the index of the first node of the level
	 */
	private void initDemeLevel(int level, int start) {
		int hskip = 1;
		for (int dd = level + 1; dd < hierarchy.length; dd++)
			hskip *= hierarchy[dd];
		int skip = start;
		for (int d = 0; d < hierarchy[level]; d++) {
			initHierarchy(level + 1, skip);
			skip += hskip;
		}
	}

	@Override
	public boolean isUnique() {
		return isRewired() || subType.isUnique();
	}

	@Override
	protected HierarchicalGeometry cloneConfig() {
		HierarchicalGeometry clone = (HierarchicalGeometry) super.cloneConfig();
		clone.subType = subType;
		clone.hierarchy = ArrayMath.clone(hierarchy);
		clone.hierarchyWeight = hierarchyWeight;
		return clone;
	}

	@Override
	protected boolean equalParameters(AbstractGeometry other) {
		HierarchicalGeometry hierarchyGeometry = (HierarchicalGeometry) other;
		return super.equalParameters(other) && subType == hierarchyGeometry.subType
				&& Arrays.equals(hierarchy, hierarchyGeometry.hierarchy)
				&& Double.compare(hierarchyWeight, hierarchyGeometry.hierarchyWeight) == 0;
	}

	@Override
	protected int hashParameters() {
		int result = super.hashParameters();
		result = 31 * result + (subType == null ? 0 : subType.hashCode());
		result = 31 * result + Arrays.hashCode(hierarchy);
		result = 31 * result + Double.hashCode(hierarchyWeight);
		return result;
	}

	/**
	 * Parse the hierarchy-related CLI spec, updating subtype, boundary flag and
	 * weight, and storing the raw hierarchy levels (without the computed leaf
	 * size).
	 */
	private void parseHierarchy() {
		String hierarchySpecs = requested.specs;
		CLOption clo = engine.getModule().cloGeometry;
		GeometryType matchedSubType = null;
		if (!hierarchySpecs.isEmpty() && !Character.isDigit(hierarchySpecs.charAt(0))
				&& !GeometryType.isFixedBoundaryToken(hierarchySpecs.charAt(0)))
			matchedSubType = (GeometryType) clo.match(hierarchySpecs);
		subType = (matchedSubType == null ? GeometryType.WELLMIXED : matchedSubType);
		switch (subType) {
			case SQUARE_NEUMANN:
			case SQUARE_NEUMANN_2ND:
			case SQUARE_MOORE:
			case SQUARE:
			case WELLMIXED:
			case COMPLETE:
				if (matchedSubType != null)
					hierarchySpecs = CLOption.stripKey(subType, hierarchySpecs);
				break;
			default:
				warn("invalid sub-geometry for hierarchical structure: " + subType + " - reset to well-mixed.");
				hierarchySpecs = CLOption.stripKey(subType, hierarchySpecs);
				subType = GeometryType.WELLMIXED;
		}
		fixedBoundary = false;
		if (!hierarchySpecs.isEmpty() && GeometryType.isFixedBoundaryToken(hierarchySpecs.charAt(0))) {
			fixedBoundary = true;
			hierarchySpecs = hierarchySpecs.substring(1);
		}
		int weightIdx = hierarchySpecs.lastIndexOf('w');
		String levels = hierarchySpecs;
		if (weightIdx >= 0) {
			hierarchyWeight = CLOParser.parseDouble(hierarchySpecs.substring(weightIdx + 1));
			levels = hierarchySpecs.substring(0, weightIdx);
		} else {
			hierarchyWeight = 0.0;
		}
		hierarchy = CLOParser.parseIntVector(levels);
		if (hierarchy == null || hierarchy.length == 0)
			hierarchy = new int[] { 1 };
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * In hierarchical structures the neighbour is drawn from the focal unit with
	 * probability {@code 1-w}, where {@code w} denotes the
	 * {@link #getHierarchyWeight() hierarchy weight}, and otherwise from the next
	 * higher level of the hierarchy, excluding the lower level, with probability
	 * {@code (1-w) w}, and so on. Within higher levels the neighbour is drawn
	 * uniformly at random.
	 *
	 * <h4>Requirements/notes:</h4>
	 * <ol>
	 * <li>If individuals are linked to all other members of their unit, one
	 * hierarchy level is lost. This applies to well-mixed units as well as e.g.
	 * square lattices with Moore neighbourhood and 3x3 units.</li>
	 * <li>Only well-mixed units and square lattices are supported.</li>
	 * </ol>
	 *
	 * @throws UnsupportedOperationException if the geometry of units is not
	 *                                       supported
	 */
	@Override
	public int pickNeighbor(int focal, boolean downstream) {
		if (subType != GeometryType.WELLMIXED && !subType.isSquareLattice())
			throw new UnsupportedOperationException(
					"hierachy geometry '" + subType.getTitle() + "' not supported");
		int level = 0;
		int levelSize = 1;
		int exclSize = 1;
		if (hierarchyWeight > 0.0) {
			int maxLevel = hierarchy.length - 1;
			int unitSize = hierarchy[maxLevel];
			if ((int) Math.rint(getConnectivity()) == unitSize - 1) {
				// linked to all members of unit: one hierarchy level is lost
				maxLevel--;
				levelSize = unitSize;
			}
			double rand = rng.random01();
			double prob = hierarchyWeight;
			while (rand < prob && level <= maxLevel) {
				exclSize = levelSize;
				levelSize *= hierarchy[maxLevel - level];
				level++;
				prob *= hierarchyWeight;
			}
		}
		if (level == 0)
			return super.pickNeighbor(focal, downstream);
		if (subType == GeometryType.WELLMIXED) {
			// draw random individual in focal level, excluding lower level
			int levelStart = (focal / levelSize) * levelSize;
			int exclStart = (focal / exclSize) * exclSize;
			int model = levelStart + rng.random0n(levelSize - exclSize);
			return model >= exclStart ? model + exclSize : model;
		}
		int side = (int) Math.sqrt(size);
		int levelSide = (int) Math.sqrt(levelSize);
		int levelX = ((focal % side) / levelSide) * levelSide;
		int levelY = ((focal / side) / levelSide) * levelSide;
		int levelStart = levelY * side + levelX;
		int exclSide = (int) Math.sqrt(exclSize);
		int exclX = ((focal % side) / exclSide) * exclSide;
		int exclY = ((focal / side) / exclSide) * exclSide;
		int exclStart = (exclY - levelY) * levelSide + exclX - levelX;
		// draw random individual in focal level, excluding lower level
		int model = rng.random0n(levelSize - exclSize);
		for (int i = 0; i < exclSide; i++) {
			if (model < exclStart)
				break;
			model += exclSide;
			exclStart += levelSide;
		}
		// model relative to levelStart, transform to population level
		return levelStart + (model / levelSide) * side + model % levelSide;
	}
}
