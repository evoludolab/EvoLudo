//
// EvoLudo Project
//
// Copyright 2010-2026 Christoph Hauert
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//

package org.evoludo.simulator.geometries;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.function.BiPredicate;
import java.util.logging.Level;

import org.evoludo.geom.BarnesHutTree;
import org.evoludo.geom.Node2D;
import org.evoludo.geom.Node3D;
import org.evoludo.geom.Point2D;
import org.evoludo.geom.Point3D;
import org.evoludo.simulator.EvoLudoJRE;
import org.evoludo.simulator.Network;
import org.evoludo.simulator.Network.LayoutScheme;
import org.evoludo.simulator.Network.Status;
import org.evoludo.simulator.Network2D;
import org.evoludo.simulator.Network3D;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for force-directed network layouts: accuracy of the Barnes-Hut
 * approximation, the convergence criteria and the layout diagnostics. The
 * convergence tests feed synthetic per-node force and movement records into
 * {@link Network#completeSweep()} rather than relaxing real layouts.
 */
class NetworkLayoutTest {

	/**
	 * Number of consecutive quiet sweeps required for convergence, mirrors
	 * {@code Network.SETTLED_SWEEPS}.
	 */
	private static final int SETTLED_SWEEPS = 8;

	/**
	 * Number of sweeps between structure comparisons, mirrors
	 * {@code Network.SUMMARY_INTERVAL}.
	 */
	private static final int SUMMARY_INTERVAL = 8;

	/**
	 * First sweep at which structural convergence can stop a layout: the first
	 * interval provides the reference, followed by
	 * {@code Network.STABLE_SUMMARY_INTERVALS} stable intervals.
	 */
	private static final int FIRST_STRUCTURAL_STOP = 3 * SUMMARY_INTERVAL;

	/**
	 * Normalized force that exceeds {@code Network.SUMMARY_MAX_FORCE}.
	 */
	private static final double EXCESSIVE_FORCE = 0.151;

	/**
	 * Small normalized force that blocks quiet-sweep convergence but satisfies the
	 * bounds of structural convergence.
	 */
	private static final double MODERATE_FORCE = 0.01;

	/**
	 * Default size of test networks.
	 */
	private static final int SIZE = 200;

	/**
	 * Access to sweep diagnostics in the test networks.
	 */
	private interface Diagnostics {
		/**
		 * Complete one sweep.
		 *
		 * @return whether the layout converged
		 */
		boolean sweepComplete();

		/**
		 * Get the force recorded for the most recently relaxed node.
		 *
		 * @return the force magnitude
		 */
		double lastForce();

		/**
		 * Check whether the spatial tree needs to be rebuilt.
		 *
		 * @return {@code true} after presentation changes the positions
		 */
		boolean treeNeedsRebuild();

		/**
		 * Get the baseline radius used to normalize forces and movements.
		 *
		 * @return the radius of the layout universe
		 */
		double radius();

		/**
		 * Record normalized force and movement for a node.
		 *
		 * @param index    the node index
		 * @param force    the normalized force
		 * @param movement the normalized movement
		 */
		void record(int index, double force, double movement);

		/**
		 * Record the same normalized force and movement for all nodes.
		 *
		 * @param force    the normalized force
		 * @param movement the normalized movement
		 */
		void recordAll(double force, double movement);

		/**
		 * Seed the random number generator of the layout.
		 *
		 * @param seed the seed
		 */
		void seed(long seed);

		/**
		 * Relax nodes until the layout converges and finish it for display.
		 *
		 * @param maxSweeps the maximum number of sweeps
		 * @return the number of sweeps or {@code -1} if the layout failed to converge
		 */
		int converge(int maxSweeps);
	}

	/**
	 * Listener used when exercising layout sweeps without a graphical interface.
	 */
	private static final Network.LayoutListener LISTENER = new Network.LayoutListener() {
		@Override
		public void layoutUpdate(double progress) {
		}

		@Override
		public void layoutComplete() {
		}
	};

	/**
	 * Minimal 2D network for testing the common layout implementation.
	 */
	private static class Layout2D extends Network2D implements Diagnostics {
		/**
		 * Most recently recorded force magnitude.
		 */
		private double lastForce;

		/**
		 * Create a network for the given geometry.
		 *
		 * @param engine   the simulation engine
		 * @param geometry the network geometry
		 */
		Layout2D(EvoLudoJRE engine, AbstractGeometry geometry) {
			super(engine, geometry);
			setLayoutListener(LISTENER);
		}

		@Override
		public void doLayout(LayoutListener listener) {
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean sweepComplete() {
			return completeSweep();
		}

		@Override
		protected void recordMotion(int index, double force, double movement) {
			lastForce = force;
			super.recordMotion(index, force, movement);
		}

		@Override
		public double lastForce() {
			return lastForce;
		}

		@Override
		public void seed(long seed) {
			rng.setSeed(seed);
		}

		@Override
		public int converge(int maxSweeps) {
			for (int sweep = 1; sweep <= maxSweeps; sweep++) {
				prepareSweep();
				for (int i = 0; i < size(); i++)
					relax(i);
				if (completeSweep()) {
					completeLayout();
					return sweep;
				}
			}
			return -1;
		}

		@Override
		public boolean treeNeedsRebuild() {
			return treeNeedsRebuild;
		}

		@Override
		public double radius() {
			return getUniverseRadius();
		}

		@Override
		public void record(int index, double force, double movement) {
			recordMotion(index, force * radius(), movement * radius());
		}

		@Override
		public void recordAll(double force, double movement) {
			for (int i = 0; i < size(); i++)
				record(i, force, movement);
		}
	}

	/**
	 * Minimal 3D network for testing the common layout implementation.
	 */
	private static class Layout3D extends Network3D implements Diagnostics {
		/**
		 * Most recently recorded force magnitude.
		 */
		private double lastForce;

		/**
		 * Force use of the tree on small test geometries.
		 */
		private boolean forceTree;

		/**
		 * Create a network for the given geometry.
		 *
		 * @param engine   the simulation engine
		 * @param geometry the network geometry
		 */
		Layout3D(EvoLudoJRE engine, AbstractGeometry geometry) {
			super(engine, geometry);
			setLayoutListener(LISTENER);
		}

		@Override
		public void doLayout(LayoutListener listener) {
			throw new UnsupportedOperationException();
		}

		@Override
		public void linkNodes() {
		}

		@Override
		protected int getBarnesHutThreshold() {
			return forceTree ? BARNES_HUT_MIN_NODES : super.getBarnesHutThreshold();
		}

		@Override
		public boolean sweepComplete() {
			return completeSweep();
		}

		@Override
		protected void recordMotion(int index, double force, double movement) {
			lastForce = force;
			super.recordMotion(index, force, movement);
		}

		@Override
		public double lastForce() {
			return lastForce;
		}

		@Override
		public void seed(long seed) {
			rng.setSeed(seed);
		}

		@Override
		public int converge(int maxSweeps) {
			for (int sweep = 1; sweep <= maxSweeps; sweep++) {
				prepareSweep();
				for (int i = 0; i < size(); i++)
					relax(i);
				if (completeSweep()) {
					completeLayout();
					return sweep;
				}
			}
			return -1;
		}

		@Override
		public boolean treeNeedsRebuild() {
			return treeNeedsRebuild;
		}

		@Override
		public double radius() {
			return getUniverseRadius();
		}

		@Override
		public void record(int index, double force, double movement) {
			recordMotion(index, force * radius(), movement * radius());
		}

		@Override
		public void recordAll(double force, double movement) {
			for (int i = 0; i < size(); i++)
				record(i, force, movement);
		}
	}

	/**
	 * Create a quiet engine with the {@code 2x2} module and a seeded random number
	 * generator.
	 *
	 * @return the engine
	 */
	private static EvoLudoJRE createEngine() {
		EvoLudoJRE engine = new EvoLudoJRE();
		engine.getLogger().setLevel(Level.SEVERE);
		engine.loadModules();
		engine.loadModule("2x2");
		engine.getRNG().setSeed(1234);
		return engine;
	}

	/**
	 * Create and wire a geometry.
	 *
	 * @param engine the simulation engine
	 * @param type   the type of geometry
	 * @param spec   the geometry specifications, e.g. the degree
	 * @param size   the number of nodes
	 * @return the geometry
	 */
	private static AbstractGeometry createGeometry(EvoLudoJRE engine, GeometryType type, String spec, int size) {
		AbstractGeometry geometry = AbstractGeometry.create(engine, type);
		geometry.requested = GeometrySettings.NONE.withSpecs(spec);
		geometry.updateSize(size);
		geometry.init();
		geometry.rewire();
		return geometry;
	}

	/**
	 * Create a random regular graph of degree four.
	 *
	 * @param engine the simulation engine
	 * @param size   the number of nodes
	 * @return the geometry
	 */
	private static AbstractGeometry regularGraph(EvoLudoJRE engine, int size) {
		return createGeometry(engine, GeometryType.RANDOM_REGULAR_GRAPH, "4", size);
	}

	/**
	 * Create 2D and 3D layouts of the same geometry, prepared for layouting.
	 *
	 * @param engine   the simulation engine
	 * @param geometry the geometry
	 * @return the 2D and 3D layouts
	 */
	private static Network<?>[] layouts(EvoLudoJRE engine, AbstractGeometry geometry) {
		Network<?>[] layouts = { new Layout2D(engine, geometry), new Layout3D(engine, geometry) };
		for (Network<?> network : layouts) {
			((Diagnostics) network).seed(1234);
			network.doLayoutPrep();
		}
		return layouts;
	}

	/**
	 * Complete {@code n} sweeps and assert that none converges.
	 *
	 * @param diagnostics the network under test
	 * @param n           the number of sweeps
	 * @param message     the failure message
	 */
	private static void assertNotConverged(Diagnostics diagnostics, int n, String message) {
		for (int sweep = 0; sweep < n; sweep++)
			assertFalse(diagnostics.sweepComplete(), message + " (sweep " + sweep + ")");
	}

	/**
	 * Get the coordinates of a node.
	 *
	 * @param node the node
	 * @return the coordinates, with {@code z=0} in 2D
	 */
	private static double[] position(Object node) {
		if (node instanceof Point2D point)
			return new double[] { point.getX(), point.getY(), 0.0 };
		Point3D point = (Point3D) node;
		return new double[] { point.getX(), point.getY(), point.getZ() };
	}

	/**
	 * Relax node {@code index} and return its displacement.
	 *
	 * @param network the network under test
	 * @param index   the node index
	 * @param relax   the relaxation step of the node
	 * @return the displacement vector
	 */
	private static double[] relaxAndMeasure(Network<?> network, int index, Runnable relax) {
		Object node = network.get(index);
		double[] before = position(node);
		relax.run();
		double[] after = position(node);
		return new double[] { after[0] - before[0], after[1] - before[1], after[2] - before[2] };
	}

	/**
	 * Scale the positions of all nodes about the origin.
	 *
	 * @param network the network to scale
	 * @param factor  the scaling factor
	 */
	private static void scale(Network<?> network, double factor) {
		for (int i = 0; i < network.size(); i++) {
			Object node = network.get(i);
			if (node instanceof Point2D point)
				point.set(factor * point.getX(), factor * point.getY());
			else {
				Point3D point = (Point3D) node;
				point.set(factor * point.getX(), factor * point.getY(), factor * point.getZ());
			}
		}
	}

	/**
	 * The Barnes-Hut approximation of the forces agrees with the exact pairwise
	 * forces, both for the initial seed and for partially relaxed layouts of either
	 * scheme. With {@link LayoutScheme#STRUCTURE} separate components are treated
	 * differently.
	 */
	@Test
	void approximateForces() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry[] geometries = { regularGraph(engine, 1000),
				createGeometry(engine, GeometryType.SUPER_STAR, "5,5", 1000),
				split(regularGraph(engine, 1000), 3) };
		for (AbstractGeometry geometry : geometries) {
			for (LayoutScheme scheme : LayoutScheme.values()) {
				for (int sweeps : new int[] { 0, 100 }) {
					compareForces(new Layout2D(engine, geometry), new Layout2D(engine, geometry), scheme, sweeps);
					compareForces(new Layout3D(engine, geometry), new Layout3D(engine, geometry), scheme, sweeps);
				}
			}
		}
	}

	/**
	 * Compare force vectors of exact and approximate layouts with identical node
	 * positions.
	 *
	 * @param exact         the network using exact forces
	 * @param approximate   the network using the spatial approximation
	 * @param scheme        the layout scheme
	 * @param initialSweeps number of exact sweeps to perform before comparison
	 */
	private static void compareForces(Network<?> exact, Network<?> approximate, LayoutScheme scheme,
			int initialSweeps) {
		for (Network<?> network : new Network<?>[] { exact, approximate }) {
			network.setLayoutScheme(scheme);
			// identical seeds, which also set the strength of the repulsion
			((Diagnostics) network).seed(1234);
			network.doLayoutPrep();
		}
		if (approximate instanceof Layout3D three)
			three.forceTree = true;
		for (int sweep = 0; sweep < initialSweeps; sweep++)
			for (int i = 0; i < exact.size(); i++)
				exact.relax(i);
		for (int i = 0; i < exact.size(); i++) {
			Object source = exact.get(i);
			Object target = approximate.get(i);
			if (source instanceof Node2D node)
				((Node2D) target).set(node);
			else
				((Node3D) target).set((Node3D) source);
		}
		approximate.prepareSweep();
		double sumError = 0.0;
		double sumForce = 0.0;
		for (int i = 0; i < exact.size(); i++) {
			double[] a = forceVector(exact, i);
			double[] b = forceVector(approximate, i);
			for (int d = 0; d < a.length; d++) {
				double error = a[d] - b[d];
				sumError += error * error;
				sumForce += a[d] * a[d];
			}
		}
		// compare to the universe because net forces vanish in relaxed layouts; the
		// smallest residual force required for convergence is 0.002
		double error = Math.sqrt(sumError / exact.size()) / ((Diagnostics) exact).radius();
		String label = exact.getGeometry().getType() + " " + exact.getClass().getSimpleName() + " " + scheme
				+ " after " + initialSweeps + " sweeps";
		assertTrue(error < 5e-4, label + ": force error " + error);
		if (initialSweeps == 0)
			assertTrue(sumError < 0.02 * 0.02 * sumForce, label + ": relative error " + Math.sqrt(sumError / sumForce));
	}

	/**
	 * Recover the force vector from a very small relaxation step.
	 *
	 * @param network the network under test
	 * @param index   the node index
	 * @return the force vector
	 */
	private static double[] forceVector(Network<?> network, int index) {
		double[] step = relaxAndMeasure(network, index, () -> network.relax(index, 1e-7));
		double length = Math.sqrt(step[0] * step[0] + step[1] * step[1] + step[2] * step[2]);
		double factor = length == 0.0 ? 0.0 : ((Diagnostics) network).lastForce() / length;
		return new double[] { factor * step[0], factor * step[1], factor * step[2] };
	}

	/**
	 * Moving a point beyond its original cell increases the displacement bound of
	 * every cell containing it.
	 */
	@Test
	void treeBoundsFollowMovedPoints() {
		for (int dimension : new int[] { 2, 3 }) {
			double[] points = new double[16 * dimension];
			for (int i = 0; i < 16; i++)
				points[i * dimension] = i;
			BarnesHutTree tree = new BarnesHutTree(dimension);
			tree.build(points, 16);
			tree.shift(0, 20.0, 0.0, 0.0);
			int rank = tree.getRank()[0];
			for (int cell = 0; cell < tree.getNCells(); cell++) {
				if (tree.getStart()[cell] <= rank && rank < tree.getEnd()[cell])
					assertTrue(tree.getDrift()[cell] >= 20.0);
			}
		}
	}

	/**
	 * Shaking displaces nodes in proportion to the size of the layout in both 2D
	 * and 3D.
	 */
	@Test
	void shakeScalesWithLayout() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry geometry = regularGraph(engine, SIZE);
		double quake = 0.05;
		Layout2D two = new Layout2D(engine, geometry) {
			@Override
			public void doLayout(LayoutListener listener) {
				// shake without relaxing
			}
		};
		Layout3D three = new Layout3D(engine, geometry) {
			@Override
			public void doLayout(LayoutListener listener) {
				// shake without relaxing
			}
		};
		for (Network<?> network : new Network<?>[] { two, three }) {
			network.doLayoutPrep();
			network.finishLayout();
			double universe = ((Diagnostics) network).radius();
			assertTrue(network.getRadius() > 0.5 * universe, "layout fills the universe");
			double[][] before = new double[SIZE][];
			for (int i = 0; i < SIZE; i++)
				before[i] = position(network.get(i));
			network.shake(LISTENER, quake);
			double largest = 0.0;
			for (int i = 0; i < SIZE; i++) {
				double[] after = position(network.get(i));
				for (int d = 0; d < 3; d++)
					largest = Math.max(largest, Math.abs(after[d] - before[i][d]));
			}
			// shifts are uniform in [-quake/2, quake/2] times the radius of the layout
			double limit = 0.5 * quake * network.getRadius();
			assertTrue(largest <= limit, "shift exceeds limit");
			assertTrue(largest > 0.8 * limit, "shift too small");
		}
	}


	/**
	 * Split a network into separate components by removing links.
	 *
	 * @param geometry the network to split
	 * @param n        the minimum number of components
	 * @return the split network
	 */
	private static AbstractGeometry split(AbstractGeometry geometry, int n) {
		for (int i = 0; i < geometry.out.length; i++) {
			int part = i % n;
			geometry.out[i] = Arrays.stream(geometry.out[i]).filter(j -> j % n == part).toArray();
			geometry.in[i] = geometry.out[i].clone();
		}
		return geometry;
	}

	/**
	 * Calculate the mean distance between nodes for pairs that meet a condition.
	 *
	 * @param network the network
	 * @param include the condition for including pairs of nodes
	 * @return the mean distance
	 */
	private static double meanDistance(Network<?> network, BiPredicate<Integer, Integer> include) {
		double sum = 0.0;
		int count = 0;
		for (int i = 0; i < network.size(); i++) {
			double[] a = position(network.get(i));
			for (int j = 0; j < i; j++) {
				if (!include.test(i, j))
					continue;
				double[] b = position(network.get(j));
				sum += Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1])
						+ (a[2] - b[2]) * (a[2] - b[2]));
				count++;
			}
		}
		return sum / count;
	}

	/**
	 * Layouts of either scheme start with linked nodes close together, converge and
	 * remain of similar size.
	 */
	@Test
	void schemesConvergeFromSeed() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry[] geometries = {
				createGeometry(engine, GeometryType.SCALEFREE_KLEMM, "4,0.1", 300),
				split(createGeometry(engine, GeometryType.SCALEFREE_KLEMM, "8,0.1", 300), 3) };
		for (AbstractGeometry geometry : geometries) {
			for (LayoutScheme scheme : LayoutScheme.values()) {
				for (Network<?> network : new Network<?>[] { new Layout2D(engine, geometry),
						new Layout3D(engine, geometry) }) {
					String label = network.getClass().getSimpleName() + " " + scheme;
					network.setLayoutScheme(scheme);
					((Diagnostics) network).seed(1234);
					network.doLayoutPrep();
					double seeded = meanDistance(network, (i, j) -> true);
					assertTrue(meanDistance(network, geometry::isNeighborOf) < 0.5 * seeded, label + " seed");
					int sweeps = ((Diagnostics) network).converge(1500);
					assertTrue(sweeps > 0, label + " failed to converge");
					assertTrue(network.isStatus(Status.HAS_LAYOUT));
					double relaxed = meanDistance(network, (i, j) -> true);
					assertTrue(meanDistance(network, geometry::isNeighborOf) < 0.5 * relaxed, label + " layout");
					assertTrue(relaxed > 0.5 * seeded && relaxed < 2.0 * seeded,
							label + " size " + seeded + " -> " + relaxed);
				}
			}
		}
	}

	/**
	 * The strength of the repulsion matches the seed even if nodes are much closer
	 * together than the extent of the layout, such that a long chain of clusters
	 * retains its size. Irregular networks, such as stars, do not drift forever.
	 */
	@Test
	void structureBalancesForces() {
		EvoLudoJRE engine = createEngine();
		Network<?> chain = new Layout2D(engine,
				createGeometry(engine, GeometryType.SCALEFREE_KLEMM, "4,0", 4000));
		Network<?> star = new Layout3D(engine, createGeometry(engine, GeometryType.STAR, "", 500));
		for (Network<?> network : new Network<?>[] { chain, star }) {
			network.setLayoutScheme(LayoutScheme.STRUCTURE);
			((Diagnostics) network).seed(1234);
			network.doLayoutPrep();
			assertTrue(((Diagnostics) network).converge(300) > 0);
			double size = network.getRadius() / ((Diagnostics) network).radius();
			assertTrue(size > 0.5 && size < 2.0, "size " + size);
		}
	}

	/**
	 * Displaying a layout while it is running must keep nodes in proportion to the
	 * layout but must not affect its course. The network is small enough to have
	 * exact forces because approximations depend on the center of the layout.
	 */
	@Test
	void displayDoesNotAffectLayout() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry geometry = createGeometry(engine, GeometryType.SCALEFREE_KLEMM, "4,0.1", 500);
		Network<?>[] plain = layouts(engine, geometry);
		Network<?>[] animated = layouts(engine, geometry);
		for (int k = 0; k < plain.length; k++) {
			String label = plain[k].getClass().getSimpleName();
			for (Network<?> network : new Network<?>[] { plain[k], animated[k] }) {
				network.setLayoutScheme(LayoutScheme.STRUCTURE);
				((Diagnostics) network).seed(1234);
				network.doLayoutPrep();
			}
			double smallest = Double.POSITIVE_INFINITY;
			double largest = 0.0;
			for (int sweep = 0; sweep < 20; sweep++) {
				for (Network<?> network : new Network<?>[] { plain[k], animated[k] }) {
					network.prepareSweep();
					for (int i = 0; i < network.size(); i++)
						network.relax(i);
				}
				// displaying the network repeatedly makes no difference
				animated[k].finishLayout();
				animated[k].finishLayout();
				double radius = animated[k].get(0).getR();
				smallest = Math.min(smallest, radius);
				largest = Math.max(largest, radius);
			}
			assertTrue(largest > 1.05 * smallest, label + " radii do not follow layout");
			plain[k].finishLayout();
			double size = plain[k].getRadius();
			assertEquals(size, animated[k].getRadius(), 1e-6 * size, label);
			for (int i = 0; i < geometry.getSize(); i++) {
				assertArrayEquals(position(plain[k].get(i)), position(animated[k].get(i)), 1e-6 * size, label);
				assertEquals(plain[k].get(i).getR(), animated[k].get(i).getR(), 1e-6 * size, label);
			}
		}
	}

	/**
	 * Adding a link to an existing layout updates components and forces. The network
	 * adjusts without starting over and the size of nodes remains in proportion.
	 */
	@Test
	void structureAdjustsToNewLinks() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry geometry = split(createGeometry(engine, GeometryType.SCALEFREE_KLEMM, "8,0", 300), 2);
		for (Network<?> network : new Network<?>[] { new Layout2D(engine, geometry),
				new Layout3D(engine, geometry) }) {
			String label = network.getClass().getSimpleName();
			network.setLayoutScheme(LayoutScheme.STRUCTURE);
			((Diagnostics) network).seed(1234);
			network.doLayoutPrep();
			assertTrue(((Diagnostics) network).converge(1500) > 0, label);
			double radius = network.get(0).getR() / network.getRadius();
			// finishing once more must not change anything
			network.finishLayout();
			assertEquals(radius, network.get(0).getR() / network.getRadius(), 1e-3 * radius, label);
			geometry.addEdgeAt(0, 1);
			network.setStatus(Status.ADJUST_LAYOUT);
			network.doLayoutPrep();
			assertTrue(((Diagnostics) network).converge(1500) > 0, label + " adjust");
			double adjusted = network.get(0).getR() / network.getRadius();
			assertTrue(adjusted > 0.3 * radius && adjusted < 3.0 * radius, label + " " + radius + " -> " + adjusted);
			geometry.removeEdgeAt(0, 1);
		}
	}

	/**
	 * Changing the scheme requires a new layout, unless the network has none, and
	 * restores the default size of nodes.
	 */
	@Test
	void changingSchemeRequiresNewLayout() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry geometry = createGeometry(engine, GeometryType.SCALEFREE_KLEMM, "4,0", 300);
		for (Network<?> network : new Network<?>[] { new Layout2D(engine, geometry),
				new Layout3D(engine, geometry) }) {
			assertEquals(LayoutScheme.COMPACT, network.getLayoutScheme());
			network.doLayoutPrep();
			double radius = network.get(0).getR();
			assertTrue(((Diagnostics) network).converge(1500) > 0);
			network.setLayoutScheme(LayoutScheme.COMPACT);
			assertTrue(network.isStatus(Status.HAS_LAYOUT));
			network.setLayoutScheme(LayoutScheme.STRUCTURE);
			assertTrue(network.isStatus(Status.NEEDS_LAYOUT));
			network.doLayoutPrep();
			assertTrue(network.get(0).getR() < radius);
			// abandon running layout
			network.setLayoutScheme(LayoutScheme.COMPACT);
			assertTrue(network.isStatus(Status.NEEDS_LAYOUT));
			network.doLayoutPrep();
			assertEquals(radius, network.get(0).getR(), 1e-12 * radius);
		}
		Network<?> lattice = new Layout2D(engine, createGeometry(engine, GeometryType.SQUARE, "4", 100));
		lattice.setLayoutScheme(LayoutScheme.STRUCTURE);
		assertTrue(lattice.isStatus(Status.NO_LAYOUT));
	}

	/**
	 * Recentring for display invalidates the spatial tree, even in the middle of a
	 * sweep.
	 */
	@Test
	void presentationInvalidatesSpatialTree() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry geometry = regularGraph(engine, 600);
		Layout3D three = new Layout3D(engine, geometry);
		three.forceTree = true;
		for (Network<?> network : new Network<?>[] { new Layout2D(engine, geometry), three }) {
			network.doLayoutPrep();
			network.prepareSweep();
			Diagnostics diagnostics = (Diagnostics) network;
			assertFalse(diagnostics.treeNeedsRebuild());
			network.relax(0);
			network.finishLayout();
			assertTrue(diagnostics.treeNeedsRebuild());
			network.prepareSweep();
			assertFalse(diagnostics.treeNeedsRebuild());
		}
	}

	/**
	 * A quiet average does not hide a moving node or a large residual force, and
	 * convergence requires {@link #SETTLED_SWEEPS} consecutive quiet sweeps.
	 */
	@Test
	void convergenceRequiresQuietNodesAndForces() {
		EvoLudoJRE engine = createEngine();
		for (Network<?> network : layouts(engine, regularGraph(engine, SIZE))) {
			Diagnostics diagnostics = (Diagnostics) network;
			diagnostics.recordAll(MODERATE_FORCE, 0.0);
			assertNotConverged(diagnostics, 12, "residual forces");
			network.doLayoutPrep();
			diagnostics.recordAll(0.0, 0.0);
			diagnostics.record(0, 0.0, 0.01);
			assertNotConverged(diagnostics, 12, "single moving node");
			network.doLayoutPrep();
			diagnostics.recordAll(0.0, 0.0);
			assertNotConverged(diagnostics, SETTLED_SWEEPS - 1, "too few quiet sweeps");
			diagnostics.record(0, 0.04, 0.0);
			assertNotConverged(diagnostics, 1, "single large force");
			diagnostics.record(0, 0.0, 0.0);
			assertNotConverged(diagnostics, SETTLED_SWEEPS - 1, "noisy sweep resets count");
			assertTrue(diagnostics.sweepComplete());
			network.doLayoutPrep();
			diagnostics.record(0, 0.04, 0.0);
			assertNotConverged(diagnostics, 12, "layout preparation must reset quiet sweeps");
		}
	}

	/**
	 * Sustained small drift within the movement and force tolerances converges,
	 * for regular as well as heterogeneous networks.
	 */
	@Test
	void networksAllowSmallSustainedDrift() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry[] geometries = { regularGraph(engine, SIZE),
				createGeometry(engine, GeometryType.SUPER_STAR, "5,5", SIZE) };
		for (AbstractGeometry geometry : geometries) {
			for (Network<?> network : layouts(engine, geometry)) {
				Diagnostics diagnostics = (Diagnostics) network;
				boolean is2D = network instanceof Layout2D;
				diagnostics.recordAll(is2D ? 0.0048 : 0.0015, is2D ? 0.0012 : 0.0003);
				String label = geometry.getType() + " " + network.getClass().getSimpleName();
				assertNotConverged(diagnostics, SETTLED_SWEEPS - 1, label);
				assertTrue(diagnostics.sweepComplete(), label);
			}
		}
	}

	/**
	 * Stable global summaries end bounded drift, but a fast outlier, too many fast
	 * nodes, an excessive force or an invalid node radius prevents it.
	 */
	@Test
	void structuralConvergenceRequiresSustainedBounds() {
		EvoLudoJRE engine = createEngine();
		for (Network<?> network : layouts(engine, regularGraph(engine, SIZE))) {
			Diagnostics diagnostics = (Diagnostics) network;
			double radius = diagnostics.radius();
			// at most 10% of the nodes may move more than half a diameter
			int maxFast = SIZE / 10;
			String[] scenarios = { "outlier", "too many fast", "excessive force", "invalid radius", "few fast",
					"many moderate" };
			for (int scenario = 0; scenario < scenarios.length; scenario++) {
				network.doLayoutPrep();
				double originalRadius = network.get(0).getR();
				diagnostics.recordAll(MODERATE_FORCE, 0.0);
				switch (scenario) {
					case 0:
						// moves more than one of its own diameters per sweep
						network.get(0).setR(originalRadius / 10.0);
						diagnostics.record(0, MODERATE_FORCE, 2.02 * network.get(0).getR() / radius);
						break;
					case 1:
					case 4:
						int nFast = scenario == 1 ? maxFast + 1 : maxFast;
						for (int i = 0; i < nFast; i++)
							diagnostics.record(i, MODERATE_FORCE, 1.02 * network.get(i).getR() / radius);
						break;
					case 2:
						diagnostics.record(0, EXCESSIVE_FORCE, 0.0);
						break;
					case 3:
						network.get(0).setR(0.0);
						break;
					default:
						// below the half-diameter threshold for fast nodes
						for (int i = 0; i < maxFast + 1; i++)
							diagnostics.record(i, MODERATE_FORCE, 0.75 * network.get(i).getR() / radius);
				}
				boolean converges = scenario >= 4;
				for (int sweep = 1; sweep <= 5 * SUMMARY_INTERVAL; sweep++) {
					assertEquals(converges && sweep >= FIRST_STRUCTURAL_STOP && sweep % SUMMARY_INTERVAL == 0,
							diagnostics.sweepComplete(), network.getClass().getSimpleName() + " "
									+ scenarios[scenario] + " sweep " + sweep);
				}
				network.get(0).setR(originalRadius);
			}
			network.doLayoutPrep();
			diagnostics.recordAll(MODERATE_FORCE, 0.0);
			for (int sweep = 1; sweep <= 5 * SUMMARY_INTERVAL; sweep++) {
				// a single noisy sweep in the third interval invalidates it
				if (sweep == 2 * SUMMARY_INTERVAL + 1)
					diagnostics.record(0, EXCESSIVE_FORCE, 0.0);
				if (sweep == 2 * SUMMARY_INTERVAL + 2)
					diagnostics.record(0, MODERATE_FORCE, 0.0);
				assertEquals(sweep == 5 * SUMMARY_INTERVAL, diagnostics.sweepComplete(),
						"one noisy sweep resets an interval");
			}
			network.doLayoutPrep();
			diagnostics.recordAll(MODERATE_FORCE, 0.0);
			assertNotConverged(diagnostics, FIRST_STRUCTURAL_STOP - 1, "layout preparation must reset summary history");
			assertTrue(diagnostics.sweepComplete());
		}
	}

	/**
	 * A continuing expansion is not accepted as a stable structure.
	 */
	@Test
	void structuralConvergenceRejectsChangingSummaries() {
		EvoLudoJRE engine = createEngine();
		for (Network<?> network : layouts(engine, regularGraph(engine, SIZE))) {
			Diagnostics diagnostics = (Diagnostics) network;
			for (int sweep = 0; sweep < 5 * SUMMARY_INTERVAL; sweep++) {
				scale(network, 1.004);
				diagnostics.recordAll(MODERATE_FORCE, 0.0);
				assertFalse(diagnostics.sweepComplete());
			}
		}
	}

	/**
	 * An edgeless or self-linked network cannot use structural convergence, but
	 * can still converge through quiet sweeps.
	 */
	@Test
	void structuralConvergenceRequiresLinks() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry geometry = regularGraph(engine, SIZE);
		int[][] original = geometry.out;
		try {
			for (Network<?> network : layouts(engine, geometry)) {
				geometry.out = new int[network.size()][];
				for (int i = 0; i < network.size(); i++)
					geometry.out[i] = i == 0 ? new int[] { i } : new int[0];
				Diagnostics diagnostics = (Diagnostics) network;
				diagnostics.recordAll(MODERATE_FORCE, 0.0);
				assertNotConverged(diagnostics, 5 * SUMMARY_INTERVAL, "structural convergence without links");
				diagnostics.recordAll(0.0, 0.0);
				assertNotConverged(diagnostics, SETTLED_SWEEPS - 1, "too few quiet sweeps");
				assertTrue(diagnostics.sweepComplete());
				geometry.out = original;
			}
		} finally {
			geometry.out = original;
		}
	}

	/**
	 * Rigid motion does not prevent convergence, while a continuing deformation
	 * does, even when node speeds are bounded.
	 */
	@Test
	void shapeConvergenceIgnoresRigidMotionButNotDeformation() {
		EvoLudoJRE engine = createEngine();
		double cos = Math.cos(0.002);
		double sin = Math.sin(0.002);
		for (Network<?> network : layouts(engine, regularGraph(engine, SIZE))) {
			Diagnostics diagnostics = (Diagnostics) network;
			String label = network.getClass().getSimpleName();
			// rotate and translate: the first sweep provides the shape reference
			for (int sweep = 0; sweep <= SETTLED_SWEEPS; sweep++) {
				for (int i = 0; i < network.size(); i++) {
					Object node = network.get(i);
					if (node instanceof Point2D point)
						point.set(cos * point.getX() - sin * point.getY() + 0.005,
								sin * point.getX() + cos * point.getY());
					else {
						Point3D point = (Point3D) node;
						point.set(cos * point.getX() - sin * point.getY() + 0.005,
								sin * point.getX() + cos * point.getY(), point.getZ());
					}
				}
				diagnostics.recordAll(0.0015, 0.002);
				assertEquals(sweep == SETTLED_SWEEPS, diagnostics.sweepComplete(), label + " rigid motion");
			}
			if (network instanceof Layout3D three) {
				// a single node drifting during the rotation; the outermost node along the
				// direction of the drift affects the distances to other nodes the most
				int drifter = 0;
				for (int i = 1; i < three.size(); i++)
					if (three.get(i).getZ() > three.get(drifter).getZ())
						drifter = i;
				for (int sweep = 0; sweep < 10; sweep++) {
					for (int i = 0; i < three.size(); i++) {
						Point3D point = three.get(i);
						double x = point.getX();
						double y = point.getY();
						double dx = cos * x - sin * y - x;
						double dy = sin * x + cos * y - y;
						double dz = i == drifter ? 0.003 * Network3D.UNIVERSE_RADIUS : 0.0;
						point.set(x + dx, y + dy, point.getZ() + dz);
						diagnostics.record(i, 0.0015, Math.sqrt(dx * dx + dy * dy + dz * dz)
								/ Network3D.UNIVERSE_RADIUS);
					}
					assertFalse(diagnostics.sweepComplete(), "single node drifted during rotation");
				}
			}
			for (int sweep = 0; sweep < 10; sweep++) {
				scale(network, network instanceof Layout2D ? 1.004 : 1.003);
				diagnostics.recordAll(0.0015, 0.002);
				assertFalse(diagnostics.sweepComplete(), label + " deformation");
			}
		}
	}

	/**
	 * Default timeouts grow with network size but explicit timeouts remain fixed,
	 * and a non-positive timeout restores the default.
	 */
	@Test
	void layoutTimeoutScalesUnlessExplicitlySet() {
		EvoLudoJRE engine = createEngine();
		AbstractGeometry geometry = AbstractGeometry.create(engine, GeometryType.RANDOM_REGULAR_GRAPH);
		geometry.updateSize(100);
		Layout2D network = new Layout2D(engine, geometry);
		assertEquals(5000, network.getLayoutTimout());
		int[][] expected = { { 500, 10000 }, { 1000, 20000 }, { 2000, 40000 }, { 3000, 40000 } };
		for (int[] sizeTimeout : expected) {
			geometry.updateSize(sizeTimeout[0]);
			assertEquals(sizeTimeout[1], network.getLayoutTimout());
		}
		network.setLayoutTimout(750);
		assertEquals(750, network.getLayoutTimout());
		geometry.updateSize(1000);
		assertEquals(750, network.getLayoutTimout());
		network.setLayoutTimout(0);
		assertEquals(20000, network.getLayoutTimout());
	}

	/**
	 * Diagnostics describe complete sweeps, including node-specific movement
	 * thresholds and unavailable node radii.
	 */
	@Test
	void layoutDiagnosticsTrackCompletedSweeps() {
		EvoLudoJRE engine = createEngine();
		for (Network<?> network : layouts(engine, regularGraph(engine, SIZE))) {
			Diagnostics diagnostics = (Diagnostics) network;
			double radius = diagnostics.radius();
			assertEquals(-1, network.getLayoutFastNodes());
			assertTrue(Double.isNaN(network.getLayoutNetForce()));
			diagnostics.recordAll(MODERATE_FORCE, 0.0);
			// fast nodes move more than their own radius, i.e. half a diameter
			network.get(0).setR(network.get(0).getR() / 2.0);
			diagnostics.record(0, MODERATE_FORCE, 1.02 * network.get(0).getR() / radius);
			diagnostics.record(1, MODERATE_FORCE, 0.98 * network.get(1).getR() / radius);
			assertEquals(-1, network.getLayoutFastNodes());
			diagnostics.sweepComplete();
			assertEquals(1, network.getLayoutFastNodes());
			assertEquals(MODERATE_FORCE, network.getLayoutNetForce(), 1e-12);
			// records of a partial sweep are not published
			diagnostics.record(0, 0.0, 0.0);
			assertEquals(1, network.getLayoutFastNodes());
			assertEquals(MODERATE_FORCE, network.getLayoutNetForce(), 1e-12);
			diagnostics.sweepComplete();
			assertEquals(0, network.getLayoutFastNodes());
			assertEquals(MODERATE_FORCE * Math.sqrt((SIZE - 1.0) / SIZE), network.getLayoutNetForce(), 1e-12);
			network.get(0).setR(0.0);
			diagnostics.sweepComplete();
			assertEquals(-1, network.getLayoutFastNodes());
			network.doLayoutPrep();
			assertEquals(-1, network.getLayoutFastNodes());
			assertTrue(Double.isNaN(network.getLayoutNetForce()));
		}
	}

	/**
	 * The diagnostics of a real sweep match the forces and movements of the
	 * relaxation steps.
	 */
	@Test
	void layoutDiagnosticsMatchRealSweeps() {
		EvoLudoJRE engine = createEngine();
		for (Network<?> network : layouts(engine, regularGraph(engine, SIZE))) {
			Diagnostics diagnostics = (Diagnostics) network;
			network.prepareSweep();
			double sumForce2 = 0.0;
			int fast = 0;
			for (int i = 0; i < network.size(); i++) {
				int index = i;
				double[] step = relaxAndMeasure(network, index, () -> network.relax(index));
				if (Math.sqrt(step[0] * step[0] + step[1] * step[1] + step[2] * step[2]) > network.get(i).getR())
					fast++;
				double force = diagnostics.lastForce();
				sumForce2 += force * force;
			}
			diagnostics.sweepComplete();
			assertEquals(fast, network.getLayoutFastNodes());
			assertEquals(Math.sqrt(sumForce2 / network.size()) / diagnostics.radius(), network.getLayoutNetForce(),
					1e-12);
		}
	}
}
