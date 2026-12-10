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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.stream.Stream;

import org.evoludo.simulator.EvoLudoJRE;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Unit tests for the structure of geometries. Unlike the reference tests, which
 * compare the output of entire simulations with stored results, these tests
 * check properties that every geometry must satisfy, e.g. that the links of
 * undirected graphs run both ways. They catch errors that reference tests would
 * simply record as the expected result.
 *
 * <h2>JUnit in a nutshell</h2>
 * <ul>
 * <li>Every method annotated with {@link Test @Test} is a test. JUnit creates
 * an instance of this class, runs the method and reports a failure if it
 * throws, typically through one of the {@code assert...} methods.</li>
 * <li>Methods annotated with {@link ParameterizedTest @ParameterizedTest} run
 * once for every set of arguments provided by the {@link MethodSource
 * @MethodSource}, here once for every geometry specification, size and number
 * of species.</li>
 * <li>Methods annotated with {@link BeforeAll @BeforeAll} run once before all
 * tests, e.g. to set up the engine.</li>
 * <li>Run the tests with {@code mvn -o -pl EvoLudoJRE test} (requires an
 * installed {@code EvoLudoCore}), a single test class with
 * {@code -Dtest=GeometryTest}, or a single test with
 * {@code -Dtest=GeometryTest#hierarchicalMooreInterspecies}. IDEs run them
 * directly from the editor.</li>
 * </ul>
 * The tests reside in the same package as the geometries, which grants access
 * to package-private members such as {@link AbstractGeometry#requested}.
 */
class GeometryTest {

	/**
	 * The engine shared by all tests. Geometries require an engine with a
	 * loaded module.
	 */
	private static EvoLudoJRE engine;

	/**
	 * Lattice specifications with and without fixed boundaries, including
	 * hierarchical structures.
	 */
	private static final String[] LATTICES = { "n", "nf", "m", "mf", "n2", "n2f", "N", "Nf", "N24", "N24f", "N48f",
			"l", "lf", "l2", "l4", "l4f", "l10", "l12", "l20f", "l3,1", "l3,1f", "C", "Cf", "C6", "C26", "C26f", "C124",
			"C124f", "h", "hf", "t", "tf", "c", "Hn4", "Hnf4", "Hm4", "Hmf4,4", "HN4", "H4", "H4,4" };

	/**
	 * Networks: named graphs, stars, wheels, superstars, strong amplifiers and
	 * suppressors, and random and scale-free graphs. Named graphs have a fixed
	 * size. Random regular graphs of higher degree ({@code r10}) are more likely
	 * to end up with a single node that lacks several links.
	 */
	private static final String[] NETWORKS = { "0", "1", "2", "3", "4", "5", "6", "s", "w", "S2,11", "S7,3", "S5,5",
			"-", "+", "r4", "r10", "R4", "D4", "f4", "F4", "F4,0.5", "p-2.5,2" };

	/**
	 * Requested population sizes. Geometries adjust them to feasible sizes, e.g.
	 * square numbers for square lattices.
	 */
	private static final int[] SIZES = { 4, 16, 36, 100, 400, 1000 };

	/**
	 * The number of seeds for which random regular graphs are checked, see
	 * {@link #randomRegularIsRegular(int, int, boolean)}.
	 */
	private static final int RRG_SEEDS = 50;

	/**
	 * Load a module and register all geometry types, as the GUI or command line
	 * would do for individual based models. Only severe messages are logged.
	 */
	@BeforeAll
	static void setUpEngine() {
		engine = new EvoLudoJRE();
		// geometries warn when adjusting requests, e.g. invalid connectivities,
		// which some tests trigger deliberately
		engine.getLogger().setLevel(Level.SEVERE);
		engine.loadModules();
		engine.loadModule("2x2");
		engine.getModule().cloGeometry.addKeys(GeometryType.values());
	}

	/**
	 * Create and initialize a geometry.
	 *
	 * @param spec         the geometry specification, e.g. {@code "N24f"}
	 * @param size         the requested population size
	 * @param interspecies {@code true} for interactions between two species,
	 *                     which link each node to the individual at the same site
	 *                     in the other species
	 * @param wiring       the requested rewiring and additional links
	 * @return the initialized geometry
	 */
	private static AbstractGeometry build(String spec, int size, boolean interspecies, GeometrySettings wiring) {
		GeometryType type = (GeometryType) engine.getModule().cloGeometry.match(spec);
		AbstractGeometry geometry = AbstractGeometry.create(engine, type);
		// the number of species is normally taken from the module
		geometry.isInterspecies = interspecies;
		geometry.requested = wiring.withSpecs(spec.substring(type.getKey().length()));
		geometry.updateSize(size);
		geometry.init();
		geometry.rewire();
		return geometry;
	}

	/**
	 * Create and initialize a geometry without rewiring or additional links.
	 *
	 * @param spec         the geometry specification
	 * @param size         the requested population size
	 * @param interspecies {@code true} for interactions between two species
	 * @return the initialized geometry
	 */
	private static AbstractGeometry build(String spec, int size, boolean interspecies) {
		return build(spec, size, interspecies, GeometrySettings.NONE);
	}

	/**
	 * The diagonal-neighbour lattice is deterministic unless its links change.
	 */
	@Test
	void secondNeighbourUniqueness() {
		assertFalse(GeometryType.SQUARE_NEUMANN_2ND.isUnique());
		assertFalse(build("n2", 100, false).isUnique());
		assertTrue(build("n2", 100, false, GeometrySettings.NONE.withRewire(0.2, false)).isUnique());
	}

	/**
	 * Provide the arguments for the parameterized tests: every lattice
	 * specification for every size, with one and two species.
	 *
	 * @return the stream of arguments
	 */
	static Stream<Arguments> lattices() {
		List<Arguments> args = new ArrayList<>();
		for (String spec : LATTICES)
			for (int size : SIZES)
				for (boolean interspecies : new boolean[] { false, true })
					args.add(Arguments.of(spec, size, interspecies));
		return args.stream();
	}


	/**
	 * Provide the arguments for the parameterized tests of networks: every
	 * network for every size, with one and two species.
	 *
	 * @return the stream of arguments
	 */
	static Stream<Arguments> networks() {
		List<Arguments> args = new ArrayList<>();
		for (String spec : NETWORKS)
			for (int size : SIZES)
				for (boolean interspecies : new boolean[] { false, true })
					args.add(Arguments.of(spec, size, interspecies));
		return args.stream();
	}

	/**
	 * The incoming links of each node are exactly the sources of the outgoing
	 * links that point to it. Lattices list them in ascending order.
	 *
	 * @param spec         the geometry specification
	 * @param size         the requested population size
	 * @param interspecies {@code true} for interactions between two species
	 */
	@ParameterizedTest(name = "{0} N={1} interspecies={2}")
	@MethodSource({ "lattices", "networks" })
	void inlinksMatchOutlinks(String spec, int size, boolean interspecies) {
		AbstractGeometry geometry = build(spec, size, interspecies);
		int n = geometry.getSize();
		List<List<Integer>> expected = new ArrayList<>();
		for (int i = 0; i < n; i++)
			expected.add(new ArrayList<>());
		for (int from = 0; from < n; from++)
			for (int to : geometry.out[from])
				expected.get(to).add(from);
		for (int i = 0; i < n; i++) {
			int[] in = geometry.in[i];
			int[] sorted = in.clone();
			Arrays.sort(sorted);
			// complete graphs share incoming and outgoing links, which are sorted too
			assertArrayEquals(expected.get(i).stream().mapToInt(Integer::intValue).toArray(), sorted,
					"in-links of node " + i);
		}
	}

	/**
	 * In undirected graphs every link runs both ways, as often in either
	 * direction. Hence, the sorted out-links of every node equal the sorted
	 * sources of the links that point to it. Comparing these lists takes time
	 * \(O(N k\log k)\) instead of \(O(N k^2)\) for counting every link in both
	 * directions, which matters for complete graphs.
	 *
	 * @param spec         the geometry specification
	 * @param size         the requested population size
	 * @param interspecies {@code true} for interactions between two species
	 */
	@ParameterizedTest(name = "{0} N={1} interspecies={2}")
	@MethodSource({ "lattices", "networks" })
	void undirectedLinksAreSymmetric(String spec, int size, boolean interspecies) {
		AbstractGeometry geometry = build(spec, size, interspecies);
		if (!geometry.isUndirected())
			return;
		int n = geometry.getSize();
		int[] nSources = new int[n];
		for (int a = 0; a < n; a++)
			for (int b : geometry.out[a])
				nSources[b]++;
		int[][] sources = new int[n][];
		for (int b = 0; b < n; b++)
			sources[b] = new int[nSources[b]];
		Arrays.fill(nSources, 0);
		// sources are added in ascending order
		for (int a = 0; a < n; a++)
			for (int b : geometry.out[a])
				sources[b][nSources[b]++] = a;
		for (int a = 0; a < n; a++) {
			int[] links = geometry.out[a].clone();
			Arrays.sort(links);
			assertArrayEquals(links, sources[a], "links of node " + a);
		}
	}

	/**
	 * Regular graphs have the same number of links for all nodes, which equals
	 * their connectivity.
	 *
	 * @param spec         the geometry specification
	 * @param size         the requested population size
	 * @param interspecies {@code true} for interactions between two species
	 */
	@ParameterizedTest(name = "{0} N={1} interspecies={2}")
	@MethodSource({ "lattices", "networks" })
	void regularDegreeEqualsConnectivity(String spec, int size, boolean interspecies) {
		AbstractGeometry geometry = build(spec, size, interspecies);
		if (!geometry.isRegular())
			return;
		int k = (int) Math.rint(geometry.getConnectivity());
		for (int i = 0; i < geometry.getSize(); i++)
			assertEquals(k, geometry.out[i].length, "degree of node " + i);
	}

	/**
	 * With two species every node is linked to the individual at the same site,
	 * i.e. to itself; with a single species no node is.
	 *
	 * @param spec         the geometry specification
	 * @param size         the requested population size
	 * @param interspecies {@code true} for interactions between two species
	 */
	@ParameterizedTest(name = "{0} N={1} interspecies={2}")
	@MethodSource({ "lattices", "networks" })
	void selfLinksOnlyBetweenSpecies(String spec, int size, boolean interspecies) {
		AbstractGeometry geometry = build(spec, size, interspecies);
		for (int i = 0; i < geometry.getSize(); i++)
			assertEquals(interspecies ? 1 : 0, count(geometry.out[i], i), "self-links of node " + i);
	}

	/**
	 * Provide fixed-boundary lattices with their dimension and range, i.e. the
	 * largest distance along any axis of a link that does not wrap around.
	 *
	 * @return the stream of arguments
	 */
	static Stream<Arguments> fixedLattices() {
		Object[][] lattices = { { "nf", 2, 1 }, { "mf", 2, 1 }, { "n2f", 2, 1 }, { "Nf", 2, 1 }, { "N24f", 2, 2 },
				{ "N48f", 2, 3 }, { "hf", 2, 1 }, { "tf", 2, 1 }, { "lf", 1, 1 }, { "l4f", 1, 2 }, { "l20f", 1, 10 },
				{ "Cf", 3, 1 }, { "C26f", 3, 1 }, { "C124f", 3, 2 } };
		List<Arguments> args = new ArrayList<>();
		for (Object[] lattice : lattices)
			for (int size : SIZES)
				args.add(Arguments.of(lattice[0], lattice[1], lattice[2], size));
		return args.stream();
	}

	/**
	 * Fixed boundaries remove all links that would wrap around the edges of the
	 * lattice, in both directions.
	 *
	 * @param spec  the geometry specification
	 * @param dim   the dimension of the lattice
	 * @param range the largest distance along any axis of a link
	 * @param size  the requested population size
	 */
	@ParameterizedTest(name = "{0} N={3}")
	@MethodSource("fixedLattices")
	void fixedBoundariesDoNotWrap(String spec, int dim, int range, int size) {
		AbstractGeometry geometry = build(spec, size, false);
		int n = geometry.getSize();
		int side = (int) Math.round(Math.pow(n, 1.0 / dim));
		for (int a = 0; a < n; a++) {
			for (int b : geometry.out[a]) {
				int x = a;
				int y = b;
				for (int d = 0; d < dim; d++) {
					if (Math.abs(x % side - y % side) > range)
						fail("link " + a + " -> " + b + " wraps around");
					x /= side;
					y /= side;
				}
			}
		}
	}

	/**
	 * Regression test: on a 2x2 lattice with fixed boundaries each node keeps
	 * its two neighbours. Corners used to be trimmed twice, which removed all
	 * links.
	 */
	@Test
	void fixedTwoByTwoKeepsNeighbours() {
		AbstractGeometry geometry = build("nf", 4, false);
		for (int i = 0; i < 4; i++)
			assertEquals(2, geometry.out[i].length, "degree of node " + i);
	}

	/**
	 * Regression test: hierarchical Moore lattices between two species used to
	 * throw because the connectivity ignored the link to the individual at the
	 * same site.
	 */
	@Test
	void hierarchicalMooreInterspecies() {
		AbstractGeometry geometry = assertDoesNotThrow(() -> build("Hm4", 400, true));
		assertEquals(9.0, geometry.getConnectivity());
	}

	/**
	 * Hierarchical structures of square lattices use the 3x3 neighbourhood and
	 * report its connectivity.
	 */
	@Test
	void hierarchicalSquareConnectivity() {
		assertEquals(8.0, build("HN4", 400, false).getConnectivity());
		assertEquals(9.0, build("HN4", 400, true).getConnectivity());
	}

	/**
	 * Between two species, complete graphs link every individual to everyone of
	 * the other species, including the one at the same site.
	 */
	@Test
	void completeInterspeciesIncludesSameSite() {
		AbstractGeometry geometry = build("c", 10, true);
		assertEquals(10.0, geometry.getConnectivity());
		for (int i = 0; i < 10; i++)
			assertArrayEquals(new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9 }, geometry.out[i], "links of node " + i);
	}

	/**
	 * Every node can reach every other node when ignoring the direction of links,
	 * i.e. the graph is (weakly) connected. Directed graphs need not be strongly
	 * connected, e.g. directed linear lattices with fixed boundaries. Skipped are
	 * hierarchical structures, whose demes are not linked to each other, and
	 * second-neighbour lattices, which consist of two separate sublattices (like
	 * the black and white squares of a chess board).
	 *
	 * @param spec         the geometry specification
	 * @param size         the requested population size
	 * @param interspecies {@code true} for interactions between two species
	 */
	@ParameterizedTest(name = "{0} N={1} interspecies={2}")
	@MethodSource({ "lattices", "networks" })
	void graphIsConnected(String spec, int size, boolean interspecies) {
		AbstractGeometry geometry = build(spec, size, interspecies);
		if (geometry.isType(GeometryType.HIERARCHY) || geometry.isType(GeometryType.SQUARE_NEUMANN_2ND))
			return;
		int n = geometry.getSize();
		assertEquals(n, reachable(geometry.out, geometry.in, n), "nodes reachable from node 0 ignoring directions");
	}

	/**
	 * Count the nodes that can be reached from node {@code 0} along outgoing or
	 * incoming links, i.e. ignoring the direction of links. All nodes are
	 * reachable if the graph is (weakly) connected.
	 *
	 * @param out the outgoing links of all nodes
	 * @param in  the incoming links of all nodes
	 * @param n   the number of nodes
	 * @return the number of reachable nodes, including node {@code 0}
	 */
	private static int reachable(int[][] out, int[][] in, int n) {
		boolean[] seen = new boolean[n];
		int[] queue = new int[n];
		int head = 0;
		int tail = 0;
		seen[0] = true;
		queue[tail++] = 0;
		while (head < tail) {
			int node = queue[head++];
			for (int[] links : new int[][] { out[node], in[node] }) {
				for (int next : links) {
					if (!seen[next]) {
						seen[next] = true;
						queue[tail++] = next;
					}
				}
			}
		}
		return tail;
	}

	/**
	 * Random regular graphs are simple, connected and regular for every seed. Each
	 * case covers a different path of the construction:
	 * <ul>
	 * <li>{@code r3}, {@code r10}: sparse graphs, including odd degrees;
	 * <li>{@code r10}, {@code r50} with \(N=1000\): the construction used to end
	 * with a single node that lacks several links for about 5% and 30% of seeds;
	 * <li>{@code r49}, {@code r50} with \(N=100\): about half density, the hardest
	 * to build, on either side of the switch to complements;
	 * <li>{@code r98}, {@code r99}, {@code r14} with \(N=16\): dense graphs built
	 * as complements, up to complete graphs;
	 * <li>{@code r3}, {@code r51} with \(N=101\): odd sums of degrees, where the
	 * size is increased by one;
	 * <li>two species, which add the link to the same site.
	 * </ul>
	 * Seeded graphs make failures reproducible.
	 *
	 * @param degree       the requested degree
	 * @param size         the requested population size
	 * @param interspecies {@code true} for interactions between two species,
	 *                     which add the link to the same site
	 */
	@ParameterizedTest(name = "r{0} N={1} interspecies={2}")
	@CsvSource({ "3, 100, false", "10, 100, false", "49, 100, false", "50, 100, false", "98, 100, false",
			"99, 100, false", "14, 16, false", "10, 1000, true", "50, 1000, false", "60, 100, true",
			"3, 101, false", "51, 101, false" })
	void randomRegularIsRegular(int degree, int size, boolean interspecies) {
		int k = interspecies ? degree + 1 : degree;
		for (long seed = 0; seed < RRG_SEEDS; seed++) {
			engine.getRNG().setSeed(seed);
			AbstractGeometry geometry = build("r" + degree, size, interspecies);
			int n = geometry.getSize();
			String label = "seed " + seed;
			assertEquals(k, (int) Math.rint(geometry.getConnectivity()), "connectivity");
			assertTrue(geometry.isGraphConnected(), label + ": connected");
			for (int i = 0; i < n; i++) {
				int[] links = geometry.out[i];
				assertEquals(k, links.length, label + ": degree of node " + i);
				assertArrayEquals(links, geometry.in[i], label + ": in-links of node " + i);
				boolean[] seen = new boolean[n];
				for (int j : links) {
					assertTrue(!seen[j], label + ": double link " + i + "-" + j);
					assertTrue(interspecies || j != i, label + ": self-link of node " + i);
					seen[j] = true;
				}
			}
		}
	}

	/**
	 * Named graphs have a fixed number of nodes and are regular with a fixed
	 * number of neighbours, whatever the requested size. The number of links is
	 * {@code nodes * degree}, i.e. every undirected edge counts twice.
	 *
	 * @param spec   the geometry specification
	 * @param nodes  the number of nodes
	 * @param degree the number of neighbours of every node
	 */
	@ParameterizedTest(name = "{0}: N={1} k={2}")
	@CsvSource({ "0, 12, 3", "1, 12, 3", "2, 12, 3", "3, 14, 3", "4, 12, 5", "5, 20, 3", "6, 20, 3" })
	void namedGraphs(String spec, int nodes, int degree) {
		AbstractGeometry geometry = build(spec, 100, false);
		assertEquals(nodes, geometry.getSize());
		assertTrue(geometry.isRegular(), "regular");
		assertTrue(geometry.isUndirected(), "undirected");
		assertEquals(degree, geometry.getConnectivity());
		int links = 0;
		for (int[] neighs : geometry.out)
			links += neighs.length;
		assertEquals(nodes * degree, links, "number of links");
	}

	/**
	 * Stars link the hub (node {@code 0}) to all other nodes, which are linked
	 * only to the hub.
	 */
	@Test
	void starHasSingleHub() {
		AbstractGeometry geometry = build("s", 100, false);
		int[] leaves = new int[99];
		for (int i = 0; i < 99; i++)
			leaves[i] = i + 1;
		assertArrayEquals(leaves, geometry.out[0], "links of hub");
		for (int i = 1; i < 100; i++)
			assertArrayEquals(new int[] { 0 }, geometry.out[i], "links of leaf " + i);
	}

	/**
	 * Wheels link the hub (node {@code 0}) to all other nodes, which form a
	 * cycle, i.e. each is linked to its two neighbours on the rim and the hub.
	 */
	@Test
	void wheelHasHubAndRim() {
		AbstractGeometry geometry = build("w", 100, false);
		assertEquals(99, geometry.out[0].length, "degree of hub");
		for (int i = 1; i < 100; i++) {
			int left = (i + 97) % 99 + 1;
			int right = i % 99 + 1;
			int[] links = geometry.out[i].clone();
			Arrays.sort(links);
			int[] expected = { 0, Math.min(left, right), Math.max(left, right) };
			assertArrayEquals(expected, links, "links of rim node " + i);
		}
	}

	/**
	 * Well-mixed populations have no explicit links but are initialized.
	 */
	@Test
	void wellmixedIsValid() {
		AbstractGeometry geometry = build("M", 100, false);
		assertTrue(geometry.isValid(), "valid");
		assertTrue(geometry.isRegular(), "regular");
	}

	/**
	 * Provide the geometries for rewiring tests: specification and number of
	 * species.
	 *
	 * @return the stream of arguments
	 */
	static Stream<Arguments> rewirable() {
		return Stream.of(Arguments.of("n", false), Arguments.of("n", true), Arguments.of("m", true),
				Arguments.of("l4", true), Arguments.of("H4", false), Arguments.of("Hn4", true));
	}

	/**
	 * Rewiring with fixed degrees preserves the number of links of every node
	 * and never moves the link to the individual at the same site. Hierarchical
	 * structures of well-mixed demes, which share incoming and outgoing links,
	 * and links to the same site used to throw.
	 *
	 * @param spec         the geometry specification
	 * @param interspecies {@code true} for interactions between two species
	 */
	@ParameterizedTest(name = "{0} interspecies={1}")
	@MethodSource("rewirable")
	void rewireFixedPreservesDegrees(String spec, boolean interspecies) {
		AbstractGeometry original = build(spec, 400, interspecies);
		AbstractGeometry rewired = assertDoesNotThrow(
				() -> build(spec, 400, interspecies, GeometrySettings.NONE.withRewire(0.2, true)));
		for (int i = 0; i < original.getSize(); i++) {
			assertEquals(original.out[i].length, rewired.out[i].length, "degree of node " + i);
			assertEquals(interspecies ? 1 : 0, count(rewired.out[i], i), "self-links of node " + i);
		}
	}

	/**
	 * Random rewiring never moves the link to the individual at the same site.
	 *
	 * @param spec         the geometry specification
	 * @param interspecies {@code true} for interactions between two species
	 */
	@ParameterizedTest(name = "{0} interspecies={1}")
	@MethodSource("rewirable")
	void rewireRandomKeepsSelfLinks(String spec, boolean interspecies) {
		AbstractGeometry rewired = build(spec, 400, interspecies, GeometrySettings.NONE.withRewire(0.5, false));
		for (int i = 0; i < rewired.getSize(); i++)
			assertEquals(interspecies ? 1 : 0, count(rewired.out[i], i), "self-links of node " + i);
	}

	/**
	 * Count the occurrences of {@code value} in {@code links}.
	 *
	 * @param links the links of a node
	 * @param value the neighbour to count
	 * @return the number of links to {@code value}
	 */
	private static int count(int[] links, int value) {
		int n = 0;
		for (int link : links)
			if (link == value)
				n++;
		return n;
	}
}
