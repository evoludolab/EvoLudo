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

import java.util.function.Function;

import org.evoludo.simulator.EvoLudo;
import org.evoludo.simulator.models.IBS;
import org.evoludo.simulator.modules.Module;
import org.evoludo.util.CLOption;

/**
 * The types of graph geometries. Currently available graph geometries are:
 * <dl>
 * <dt>MEANFIELD</dt>
 * <dd>mean-field/well-mixed population</dd>
 * <dt>COMPLETE</dt>
 * <dd>complete graph (connectivity \(k=N-1\))</dd>
 * <dt>HIERARCHY</dt>
 * <dd>hierarchical (meta-)populations</dd>
 * <dt>STAR</dt>
 * <dd>star graph (single hub)</dd>
 * <dt>WHEEL</dt>
 * <dd>wheel (cycle with single hub)</dd>
 * <dt>SUPER_STAR</dt>
 * <dd>super-star (single hub, petals</dd>
 * <dt>STRONG_AMPLIFIER</dt>
 * <dd>strong (undirected) amplifier</dd>
 * <dt>STRONG_SUPPRESSOR</dt>
 * <dd>strong (undirected) suppressor</dd>
 * <dt>LINEAR</dt>
 * <dd>linear lattice, 1D</dd>
 * <dt>SQUARE_NEUMANN</dt>
 * <dd>square lattice, 2D (von neumann neighbourhood, nearest neighbours,
 * connectivity \(k=4\))</dd>
 * <dt>SQUARE_NEUMANN_2ND</dt>
 * <dd>square lattice, 2D (second nearest neighbours, connectivity \(k=4\))</dd>
 * <dt>SQUARE_MOORE</dt>
 * <dd>square lattice, 2D (moore neighbourhood, first and second nearest
 * neighbours, connectivity \(k=8\))</dd>
 * <dt>SQUARE</dt>
 * <dd>square lattice, 2D</dd>
 * <dt>CUBE</dt>
 * <dd>cubic lattice, 3D</dd>
 * <dt>HONEYCOMB</dt>
 * <dd>hexagonal/honeycomb lattice (connectivity \(k=6\))</dd>
 * <dt>TRIANGULAR</dt>
 * <dd>triangular lattice (connectivity \(k=3\))</dd>
 * <dt>FRUCHT</dt>
 * <dd>Frucht graph, \(N=12, k=3\)</dd>
 * <dt>TIETZE</dt>
 * <dd>Tietze graph \(N=12, k=3\)</dd>
 * <dt>FRANKLIN</dt>
 * <dd>Franklin graph \(N=12, k=3\)</dd>
 * <dt>HEAWOOD</dt>
 * <dd>Heawood graph \(N=14, k=3\)</dd>
 * <dt>ICOSAHEDRON</dt>
 * <dd>Icosahedron graph \(N=12, k=5\)</dd>
 * <dt>DODEKAHEDRON</dt>
 * <dd>Dodekahedron graph \(N=20, k=3\)</dd>
 * <dt>DESARGUES</dt>
 * <dd>Desargues graph \(N=20, k=3\)</dd>
 * <dt>RANDOM_GRAPH</dt>
 * <dd>random graph</dd>
 * <dt>RANDOM_GRAPH_DIRECTED</dt>
 * <dd>directed random graph</dd>
 * <dt>RANDOM_REGULAR_GRAPH</dt>
 * <dd>random regular graph</dd>
 * <dt>SCALEFREE</dt>
 * <dd>scale-free graph</dd>
 * <dt>SCALEFREE_BA</dt>
 * <dd>scale-free graph, Barabasi &amp; Albert</dd>
 * <dt>SCALEFREE_KLEMM</dt>
 * <dd>scale-free graph, Klemm &amp; Eguiluz</dd>
 * </dl>
 */
public enum GeometryType implements CLOption.Key {
	/**
	 * Mean-field/well-mixed population.
	 * 
	 * @see WellmixedGeometry#init()
	 */
	WELLMIXED("M", "mean-field/well-mixed population", WellmixedGeometry::new),
	// WELLMIXED("M", "well-mixed population"),

	/**
	 * Complete graph, connectivity \(k=N-1\).
	 * 
	 * @see CompleteGeometry#init()
	 */
	COMPLETE("c", "complete graph (k=N-1)", CompleteGeometry::new),

	/**
	 * Hierarchical (meta-)populations. Supported sub-population types are:
	 * <ul>
	 * <li>{@code M}: well-mixed (default)
	 * <li>{@code n}: square lattice (von neumann)
	 * <li>{@code m}: square lattice (moore)
	 * </ul>
	 * Append {@code f} for fixed lattice boundaries. The hierarchical populations
	 * are specified as a vector with the format {@code <n1>[,<n2>[...,<nm>]]w}
	 * where {@code ni} refers to the number of units in level {@code i}. There is a
	 * total of {@code m+1} levels with {@code nPopulation/(n1*...*nm)} individuals
	 * in the last level (smallest unit). The strength of interaction between levels
	 * is {@code w}.
	 * 
	 * @see HierarchicalGeometry#init()
	 */
	HIERARCHY("H", "hierarchical (meta-)populations",
			"H[<g>[f]]<n1>[,<n2>[...,<nm>]]w<w> hierarchical\n"//
					+ "                structure for population geometries g:\n"//
					+ "                M: well-mixed (default)\n"//
					+ "                n: square lattice (von neumann)\n"//
					+ "                m: square lattice (moore)\n"//
					+ "                append f for fixed boundaries\n"//
					+ "                n1,...,nm number of units on each level\n"//
					+ "                total of m+1 levels with nPopulation/(n1*...*nm)\n"//
					+ "                individuals in last level\n"//
					+ "                w: strength of ties between levels", HierarchicalGeometry::new),

	/**
	 * Linear lattice, 1D. {@code l<l>[,<r>]} specifies a linear lattice with
	 * {@code l} neighbours to the left and {@code r} to the right. If {@code r} is
	 * missing or {@code r==l} the neighbourhood is symmetric.
	 * 
	 * @see LinearGeometry#init()
	 */
	LINEAR("l", "linear lattice, 1D", "l<l>[,<r>] linear lattice (l neighbourhood,\n"//
			+ "                if r!=l asymmetric neighbourhood)", LinearGeometry::new),

	/**
	 * Square lattice (von Neumann neighbourhood). Four nearest neighbours (north,
	 * east, south, west).
	 * 
	 * @see VonNeumannGeometry#init()
	 */
	SQUARE_NEUMANN("n", "square lattice (von Neumann)", VonNeumannGeometry::new),

	/**
	 * Square lattice. Four second-nearest neighbours (north-east, north-west,
	 * south-west, south-east).
	 * 
	 * @see SecondNeighbourGeometry#init()
	 */
	SQUARE_NEUMANN_2ND("n2", "square lattice, diagonal neighbours", SecondNeighbourGeometry::new),

	/**
	 * Square lattice (Moore neighbourhood). Eight nearest neighbours (chess kings
	 * moves).
	 * 
	 * @see MooreGeometry#init()
	 */
	SQUARE_MOORE("m", "square lattice (Moore)", MooreGeometry::new),

	/**
	 * Square lattice, 2D. {@code N<n>} specifies a square lattice with {@code n}
	 * neighbours, where {@code n} is {@code 3x3, 5x5...}.
	 * 
	 * @see SquareGeometry#init()
	 * @see SquareGeometry#initSquare(AbstractGeometry, int, int, int, boolean)
	 */
	SQUARE("N", "square lattice, 2D", "N<k> square lattice (k=3x3, 5x5...)", SquareGeometry::new),

	/**
	 * Cubic lattice, 3D. {@code C<n>} cubic lattice with {@code n} neighbours,
	 * where {@code n} is {@code 2+2+2, 3x3x3, 5x5x5...}.
	 * 
	 * @see CubicGeometry#init()
	 */
	CUBE("C", "cubic lattice, 3D", "C<k> cubic lattice (k=2+2+2, 3x3x3, 5x5x5...)", CubicGeometry::new),

	/**
	 * Hexagonal (honeycomb) lattice, connectivity \(k=6\).
	 * 
	 * @see HexagonalGeometry#init()
	 */
	HEXAGONAL("h", "honeycomb lattice (k=6)", HexagonalGeometry::new),
	// HEXAGONAL("h", "hexagonal lattice (k=6)"),

	/**
	 * Triangular lattice, connectivity \(k=3\).
	 * 
	 * @see TriangularGeometry#init()
	 */
	TRIANGULAR("t", "triangular lattice (k=3)", TriangularGeometry::new),

	/**
	 * Frucht graph, size \(N=12\), connectivity \(k=3\).
	 * 
	 * @see FruchtGeometry#init()
	 */
	FRUCHT("0", "Frucht graph (N=12, k=3)", FruchtGeometry::new),

	/**
	 * Tietze's graph, size \(N=12\), connectivity \(k=3\).
	 * 
	 * @see TietzeGeometry#init()
	 */
	TIETZE("1", "Tietze graph (N=12, k=3)", TietzeGeometry::new),

	/**
	 * Franklin graph, size \(N=12\), connectivity \(k=3\).
	 * 
	 * @see FranklinGeometry#init()
	 */
	FRANKLIN("2", "Franklin graph (N=12, k=3)", FranklinGeometry::new),

	/**
	 * Heawood graph, size \(N=14\), connectivity \(k=3\).
	 * 
	 * @see HeawoodGeometry#init()
	 */
	HEAWOOD("3", "Heawood graph (N=14, k=3)", HeawoodGeometry::new),

	/**
	 * Icosahedron graph, size \(N=12\), connectivity \(k=5\).
	 * 
	 * @see IcosahedronGeometry#init()
	 */
	ICOSAHEDRON("4", "Icosahedron graph (N=12, k=5)", IcosahedronGeometry::new),

	/**
	 * Dodekahedron graph, size \(N=20\), connectivity \(k=3\).
	 * 
	 * @see DodekahedronGeometry#init()
	 */
	DODEKAHEDRON("5", "Dodekahedron graph (N=20, k=3)", DodekahedronGeometry::new),

	/**
	 * Desargues graph, size \(N=20\), connectivity \(k=3\).
	 * 
	 * @see DesarguesGeometry#init()
	 */
	DESARGUES("6", "Desargues graph (N=20, k=3)", DesarguesGeometry::new),

	/**
	 * Star graph, connectivity \(k=2(N-1)/N\).
	 * 
	 * @see StarGeometry#init()
	 */
	STAR("s", "star (single hub)", StarGeometry::new),

	/**
	 * Superstar graph (single hub, petals). {@code S<p[,k]>} superstar graph with
	 * {@code p} petals and amplification {@code k}.
	 * 
	 * @see SuperstarGeometry#init()
	 */
	SUPER_STAR("S", "super-star (single hub, petals)",
			"S<p[,a]> super-star, p petals [1], a amplify [3]", SuperstarGeometry::new),

	/**
	 * Wheel graph, connectivity \(k=4(N-1)/N\).
	 * 
	 * @see WheelGeometry#init()
	 */
	WHEEL("w", "wheel (cycle, single hub)", WheelGeometry::new),

	/**
	 * Strong (undirected) amplifier.
	 * 
	 * @see StrongAmplifierGeometry#init()
	 */
	STRONG_AMPLIFIER("+", "strong (undirected) amplifier", StrongAmplifierGeometry::new),

	/**
	 * Strong (undirected) suppressor.
	 * 
	 * @see StrongSuppressorGeometry#init()
	 */
	STRONG_SUPPRESSOR("-", "strong (undirected) suppressor", StrongSuppressorGeometry::new),

	/**
	 * Random regular graph.
	 * 
	 * @see RandomRegularGeometry#init()
	 */
	RANDOM_REGULAR_GRAPH("r", "random regular graph",
			"r<d> random regular graph, d degree [2]", RandomRegularGeometry::new),

	/**
	 * Random graph. {@code R<d>} random graph with degree {@code d}.
	 * 
	 * @see RandomGeometry#init()
	 */
	RANDOM_GRAPH("R", "random graph", "R<d> random graph, d degree [2]", RandomGeometry::new),

	/**
	 * Directed random graph. {@code D<d>} random graph with degree {@code d}.
	 * 
	 * @see RandomDirectedGeometry#init()
	 */
	RANDOM_GRAPH_DIRECTED("D", "random graph (directed)",
			"D<d> directed random graph, d degree [2]", RandomDirectedGeometry::new),

	/**
	 * Scale-free network. {@code p<e[,k]>} scale-free network with degree
	 * distribution following a power law with exponent {@code e <= 0} and minimum
	 * degree {@code k}.
	 *
	 * @see ScalefreeGeometry
	 */
	SCALEFREE("p", "scale-free graph", "p<e[,k]> scale-free graph, power law\n" +
			"                exponent e<=0 [-2], min. degree k [1]", ScalefreeGeometry::new),

	/**
	 * Scale-free network. {@code f<d>} scale-free network with degree {@code d}.
	 * 
	 * @see BarabasiAlbertGeometry#init()
	 */
	SCALEFREE_BA("f", "scale-free graph (Barabasi & Albert)",
			"f<n> scale-free graph, n avg. degree\n" + //
					"                (Barabasi & Albert)", BarabasiAlbertGeometry::new),

	/**
	 * Scale-free network. {@code F<n[,p]>} scale-free network with degree {@code n}
	 * and a fraction of {@code p} random links.
	 * 
	 * @see KlemmEguiluzGeometry#init()
	 */
	SCALEFREE_KLEMM("F", "scale-free, small world graph (Klemm & Eguiluz)",
			"F<n[,p]> scale-free, small world graph\n" + //
					"                (Klemm & Eguiluz) n avg. degree, p random links", KlemmEguiluzGeometry::new),

	/**
	 * Dynamically changing network structure.
	 * 
	 * @see DynamicGeometry#init()
	 */
	DYNAMIC("*", "dynamic geometry", DynamicGeometry::new);

	/**
	 * Key of geometry. Used for parsing command line options.
	 * 
	 * @see Module#cloGeometry
	 * @see IBS#cloGeometryInteraction
	 * @see IBS#cloGeometryCompetition
	 */
	String key;

	/**
	 * Brief description of geometry type for GUI and help display.
	 * 
	 * @see EvoLudo#getCLOHelp()
	 */
	String title;

	/**
	 * Optional long description of geometry type for help display.
	 * 
	 * @see EvoLudo#getCLOHelp()
	 */
	String description;

	/**
	 * The factory instantiating geometries of this type.
	 * 
	 * @see #create(EvoLudo)
	 */
	private final Function<EvoLudo, AbstractGeometry> factory;

	/**
	 * Instantiate new type of geometry.
	 * 
	 * @param key     identifier for parsing of command line option
	 * @param title   the summary of geometry for GUI and help display
	 * @param factory the factory instantiating geometries of this type
	 */
	GeometryType(String key, String title, Function<EvoLudo, AbstractGeometry> factory) {
		this(key, title, null, factory);
	}

	/**
	 * Instantiate new geometry type.
	 * 
	 * @param key         the identifier for parsing of command line options
	 * @param title       the summary of the geometry for GUI and help display
	 * @param description the optional description of geometry
	 * @param factory     the factory instantiating geometries of this type
	 */
	GeometryType(String key, String title, String description, Function<EvoLudo, AbstractGeometry> factory) {
		this.key = key;
		this.title = title;
		this.description = description;
		this.factory = factory;
	}

	/**
	 * Instantiate a new geometry of this type.
	 * 
	 * @param engine the pacemaker for running the model
	 * @return the new geometry
	 */
	AbstractGeometry create(EvoLudo engine) {
		return factory.apply(engine);
	}

	@Override
	public String getKey() {
		return key;
	}

	@Override
	public String getTitle() {
		return title;
	}

	@Override
	public String getDescription() {
		return (description == null ? title : description);
	}

	/**
	 * Check if the geometry is a square lattice.
	 * 
	 * @return {@code true} if the geometry is a square lattice
	 */
	public boolean isSquareLattice() {
		switch (this) {
			case SQUARE:
			case SQUARE_MOORE:
			case SQUARE_NEUMANN:
			case SQUARE_NEUMANN_2ND:
				return true;
			default:
				return false;
		}
	}

	/**
	 * Check if the geometry is a lattice.
	 * 
	 * @return {@code true} if the geometry is a lattice
	 */
	public boolean isLattice() {
		switch (this) {
			case LINEAR:
			case SQUARE:
			case SQUARE_MOORE:
			case SQUARE_NEUMANN:
			case SQUARE_NEUMANN_2ND:
			case HEXAGONAL:
			case TRIANGULAR:
			case CUBE:
				return true;
			default:
				return false;
		}
	}

	@Override
	public String toString() {
		return key + ": " + title;
	}

	/**
	 * Helper method to check if the character {@code ch} indicates fixed
	 * boundaries.
	 * 
	 * @param ch the character to be checked
	 * @return {@code true} if {@code ch} indicates fixed boundaries
	 */
	public static boolean isFixedBoundaryToken(char ch) {
		return ch == 'f' || ch == 'F';
	}

	/**
	 * Helper method to check uniqueness of the geometry {@code geo}.
	 * 
	 * <h4>Requirements/notes:</h4>
	 * Hierarchical geometries require recursive checks of uniqueness.
	 * 
	 * @return {@code true} if geometry is unique
	 */
	public boolean isUnique() {
		switch (this) {
			// non-unique geometries
			case WELLMIXED: // mean field
			case COMPLETE: // complete graph
			case LINEAR: // linear
			case SQUARE_NEUMANN: // von neumann
			case SQUARE_NEUMANN_2ND: // diagonal neighbours
			case SQUARE_MOORE: // moore
			case SQUARE: // square, larger neighborhood
			case CUBE: // cubic, larger neighborhood
			case HEXAGONAL: // hexagonal
			case TRIANGULAR: // triangular
			case FRUCHT: // Frucht graph
			case TIETZE: // Tietze graph
			case FRANKLIN: // Franklin graph
			case HEAWOOD: // Heawood graph
			case DODEKAHEDRON: // Dodekahedron graph
			case DESARGUES: // Desargues graph
			case ICOSAHEDRON: // Icosahedron graph
				// amplifiers and suppressors without random elements
			case STAR: // star
			case WHEEL: // wheel - cycle (k=2) with single hub (k=N-1)
			case SUPER_STAR: // super-star
			case STRONG_SUPPRESSOR: // strong suppressor
				return false;

			// hierarchies of random regular graphs or similar would be unique
			case HIERARCHY: // deme structured, hierarchical graph
				throw new UnsupportedOperationException(
						"check uniqueness of sub-geometries instead!");

			// unique graphs
			case RANDOM_REGULAR_GRAPH: // random regular graph
			case RANDOM_GRAPH: // random graph
			case RANDOM_GRAPH_DIRECTED: // random graph directed
			case STRONG_AMPLIFIER: // strong amplifier
			case SCALEFREE_BA: // scale-free network - barabasi & albert
			case SCALEFREE_KLEMM: // scale-free network - klemm
			case SCALEFREE: // scale-free network - from power-law degree distribution
				// for unknown graphs simply assume is unique
			default:
				return true;
		}
	}
}
