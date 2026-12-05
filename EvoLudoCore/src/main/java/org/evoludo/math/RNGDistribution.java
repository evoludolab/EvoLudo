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

package org.evoludo.math;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.evoludo.math.MersenneTwister.Chronometer;
import org.evoludo.util.Formatter;

/**
 * Collection of distributions of random numbers based on the Mersenne Twister.
 * <p>
 * Currently available random number distributions:
 * <dl>
 * <dt>Uniform:</dt>
 * <dd>Uniformly distributed random numbers with support
 * <code>[min, max)</code>.</dd>
 * <dt>Exponential:</dt>
 * <dd>Exponentially distributed random numbers with support
 * <code>[0.0, {@link Double#MAX_VALUE})</code></dd>
 * <dt>Normal:</dt>
 * <dd>Normally (or Gaussian) distributed random numbers with support
 * <code>(-{@link Double#MAX_VALUE}, {@link Double#MAX_VALUE})</code>.</dd>
 * <dt>Geometric:</dt>
 * <dd>Geometrically distributed random numbers with support
 * <code>{1,2,3,...}</code>.</dd>
 * <dt>Binomial:</dt>
 * <dd>Binomially distributed random numbers with support
 * <code>{0,1,2,3,...}</code>.</dd>
 * </dl>
 * <p>
 * <strong>Note:</strong> in order to permit 100% reproducible results it is
 * essential that all models <em>must</em> share a single instance of the random
 * number generator (RNG). By the same token, GUI methods that require random
 * numbers (e.g. for laying out networks) <em>must</em> use a different instance
 * of the RNG. If an initial <code>seed</code> was set for the models' RNG then
 * it is recommended that a reproducible seed (the same seed) is also set for
 * the RNG used by the GUI. This ensures that e.g. identical layouts can be
 * re-generated while not interfering with the model calculations.
 * </p>
 * 
 * @see MersenneTwister
 * @see <a href="http://www.math.sci.hiroshima-u.ac.jp/~m-mat/MT/emt.html"> The
 *      Mersenne Twister Home Page</a>
 * 
 * @author Christoph Hauert
 */
public abstract class RNGDistribution {

	/**
	 * Slack for floating point comparisons in {@code org.evoludo.math} and
	 * {@code org.evoludo.simulator.geometries}, which must not depend on
	 * {@code org.evoludo.simulator.models} and hence cannot share
	 * {@code Model.EPS}.
	 */
	public static final double EPS = 1e-8;

	/**
	 * Slack for the last-resort catch of accumulated rounding errors when drawing
	 * a weighted random index by exhausting a random draw against a running total
	 * (Gillespie/roulette-wheel sampling), used here in
	 * {@link Gillespie#nextHit(double[], double)} and, for the same purpose, in
	 * {@code IBSPopulation.pickLastResort}, the shared fallback of the
	 * {@code pickFit*} methods and of {@code DemesTBT}. Deliberately looser than
	 * {@link #EPS}: the accumulation runs over up to a few hundred terms of
	 * potentially large magnitude.
	 */
	public static final double EPS_PICK = 1e-6;

	/**
	 * Reference to the {@link MersenneTwister} that supplies the random numbers for
	 * the different distributions.
	 */
	protected MersenneTwister rng;

	/**
	 * <code>true</code> if seed was set.
	 */
	protected boolean seedSet = false;

	/**
	 * number of samples for tests.
	 */
	protected int testSamples = 1000000; // 10^6

	/**
	 * Create new random number distribution using <code>rng</code> as the random
	 * number generator. If <code>rng==null</code> a new instance of the
	 * {@link MersenneTwister} random number generator is assigned to distribution.
	 * <p>
	 * Protected default constructor to ensure non-instantiability.
	 * </p>
	 * 
	 * @param rng random number generator
	 */
	protected RNGDistribution(MersenneTwister rng) {
		this.rng = (rng == null ? new MersenneTwister(System.currentTimeMillis()) : rng);
	}

	/**
	 * Set custom random number generator <code>rng</code> of this distribution.
	 * 
	 * @param rng random number generator
	 */
	public void setRNG(MersenneTwister rng) {
		if (rng != null)
			this.rng = rng;
	}

	/**
	 * Get random number generator of this distribution.
	 * 
	 * @return random number generator of distribution
	 */
	public MersenneTwister getRNG() {
		return rng;
	}

	/**
	 * Uniformly distributed random number from interval <code>[0, 1)</code> with
	 * regular precision (based on 31bit random integer).
	 *
	 * @return random number in <code>[0, 1)</code>
	 * @see MersenneTwister#nextDouble()
	 */
	public double random01() {
		return rng.nextDouble();
	}

	/**
	 * Uniformly distributed random number from interval [0, 1) with high precision
	 * (based on 53bit random integer).
	 *
	 * @return high precision random number in <code>[0, 1)</code>
	 * @see MersenneTwister#nextDoubleHigh()
	 */
	public double random01d() {
		return rng.nextDoubleHigh();
	}

	/**
	 * Uniformly distributed integer random number from interval
	 * <code>[0, n]</code>.
	 * 
	 * @param n upper bound (inclusive)
	 * @return random integer in <code>[0, n]</code>
	 * @see MersenneTwister#nextInt(int)
	 */
	public int random0N(int n) {
		return rng.nextInt(n + 1);
	}

	/**
	 * Uniformly distributed integer random number from interval
	 * <code>[0, n)</code>.
	 * 
	 * @param n integer upper bound (exclusive)
	 * @return random integer in <code>[0, n)</code>
	 * @see MersenneTwister#nextInt(int)
	 */
	public int random0n(int n) {
		return rng.nextInt(n);
	}

	/**
	 * Uniformly distributed random integer in
	 * <code>[0, {@link Integer#MAX_VALUE})</code>.
	 * <p>
	 * Note: compatibility method with {@link java.util.Random}.
	 * </p>
	 * 
	 * @return random integer in <code>[0, {@link Integer#MAX_VALUE})</code>
	 * @see MersenneTwister#nextInt()
	 */
	public int nextInt() {
		return rng.nextInt();
	}

	/**
	 * Uniformly distributed random integer in <code>[0, n)</code>.
	 * <p>
	 * Note: compatibility method with {@link java.util.Random}.
	 * </p>
	 * 
	 * @param n integer upper bound (exclusive)
	 * @return random integer in <code>[0, n)</code>
	 * @see MersenneTwister#nextInt(int)
	 */
	public int nextInt(int n) {
		return rng.nextInt(n);
	}

	/**
	 * Uniformly distributed random byte in
	 * <code>[0, {@link Byte#MAX_VALUE})</code>.
	 * <p>
	 * Note: compatibility method with {@link java.util.Random}.
	 * </p>
	 * 
	 * @return random byte in <code>[0, 127]</code>
	 * @see MersenneTwister#nextByte()
	 */
	public byte nextByte() {
		return rng.nextByte();
	}

	/**
	 * Fill byte array <code>bytes</code> with uniformly distributed random bytes in
	 * <code>[0, {@link Byte#MAX_VALUE})</code>.
	 * <p>
	 * Note: compatibility method with {@link java.util.Random}.
	 * </p>
	 * 
	 * @param bytes array to fill with uniformly distributed random bytes in
	 *              <code>[0, 127]</code>
	 * @see MersenneTwister#nextBytes(byte[])
	 */
	public void nextBytes(byte[] bytes) {
		rng.nextBytes(bytes);
	}

	/**
	 * Uniformly distributed random boolean.
	 * <p>
	 * Note: compatibility method with {@link java.util.Random}.
	 * </p>
	 * 
	 * @return <code>true</code> with probability <code>0.5</code>
	 * @see MersenneTwister#nextBoolean()
	 */
	public boolean nextBoolean() {
		return rng.nextBoolean();
	}

	/**
	 * Uniformly distributed random number from interval <code>[0, 1)</code> with
	 * regular precision (based on 31bit random integer).
	 *
	 * @return random number in <code>[0, 1)</code>
	 * @see MersenneTwister#nextDouble()
	 */
	public double nextDouble() {
		return rng.nextDouble();
	}

	/**
	 * Gaussian distributed random number with mean <code>0</code> and variance
	 * <code>1</code> (standard Normal distribution) with regular precision (based
	 * on 31bit random integer).
	 *
	 * @return random number in <code>(-Double.MAX_VALUE , Double.MAX_VALUE)</code>
	 * @see MersenneTwister#nextGaussian()
	 */
	public synchronized double nextGaussian() {
		return rng.nextGaussian();
	}

	/**
	 * Set seed of random number generator to <code>seed</code>. Since
	 * MersenneTwister only uses lower 32bits of long, <code>seed</code> is
	 * truncated accordingly to fall in interval <code>[0, 2<sup>33</sup>-1]</code>.
	 * 
	 * @param seed for random number generator
	 * @see MersenneTwister#setSeed(long)
	 */
	public void setSeed(long seed) {
		this.seedSet = true;
		rng.setSeed(Math.abs(seed) & (0xffffffff));
	}

	/**
	 * Pass seed to random number generator.
	 * 
	 * @see MersenneTwister#setSeed(long)
	 */
	public void reset() {
		rng.reset();
	}

	/**
	 * Retrieve seed of random number generator in
	 * <code>[0, 2<sup>33</sup>-1]</code>. If no seed has been set, return
	 * <code>-1L</code>.
	 * 
	 * @return seed of random number generator or <code>-1L</code> if seed has not
	 *         been set
	 */
	public long getSeed() {
		return rng.getSeed();
	}

	/**
	 * Clear seed for random number generator.
	 */
	public void clearSeed() {
		seedSet = false;
	}

	/**
	 * Check if seed of random number generator has been set.
	 * 
	 * @return <code>true</code> if seed set
	 */
	public boolean isSeedSet() {
		return seedSet;
	}

	/**
	 * Clone this RNGDistribution to ensure both objects return identical sequences
	 * of random numbers.
	 * <p>
	 * IMPORTANT:
	 * <ol>
	 * <li>overrides {@link java.lang.Object#clone() clone()} in
	 * {@link java.lang.Object} but conflicts with GWT's aversion to
	 * clone()ing...</li>
	 * <li>remove <code>@SuppressWarnings("all")</code> to ensure that no other
	 * issues crept in when modifying method.</li>
	 * </ol>
	 * 
	 * @return clone of RNGDistribution
	 */
	// @Override
	@SuppressWarnings("all")
	public abstract RNGDistribution clone();

	/**
	 * Copy settings of <code>this</code> to <code>clone</code>.
	 *
	 * @param clone cloned <code>RNGDistribution</code>
	 */
	protected void clone(RNGDistribution clone) {
		clone.seedSet = this.seedSet;
		clone.testSamples = this.testSamples;
	}

	/**
	 * Draw a random number from the discrete distribution with the cumulative
	 * distribution function <code>cdf</code>: returns the smallest index
	 * <code>k</code> with <code>cdf[k] &gt; u</code> for a uniform random number
	 * <code>u</code> from <code>[0, 1)</code>. This convention skips leading
	 * zeros in <code>cdf</code>, i.e. indices outside the support are never
	 * returned. The binary search places its first probe at <code>start</code>,
	 * typically the mean of the distribution.
	 *
	 * <h4>Requirements:</h4>
	 * <ol>
	 * <li><code>cdf</code> must be non-decreasing with
	 * <code>cdf[cdf.length - 1] = 1</code>.
	 * </ol>
	 *
	 * @param cdf   the cumulative distribution function
	 * @param start the index of the first probe of the binary search
	 * @return the index of the random number drawn
	 */
	protected int nextCDF(double[] cdf, int start) {
		double uRand = random01();
		if (cdf[0] > uRand)
			return 0;
		// binary search for the smallest index with cdf[x] > uRand;
		// invariant: cdf[xmin] <= uRand < cdf[xmax]
		int xmin = 0;
		int xmax = cdf.length - 1;
		int x = Math.min(Math.max(start, 1), xmax - 1);
		while (xmax - xmin > 1) {
			if (cdf[x] > uRand)
				xmax = x;
			else
				xmin = x;
			x = (xmin + xmax) >>> 1;
		}
		return xmax;
	}

	/**
	 * Uniformly distributed random numbers with support <code>[min, max)</code>.
	 * 
	 * @see <a href=
	 *      "https://en.wikipedia.org/wiki/Uniform_distribution_(continuous)">
	 *      Wikipedia: Uniform distribution</a>
	 */
	public static class Uniform extends RNGDistribution {

		/**
		 * Lower bound of uniform interval (inclusive).
		 */
		private final double min;

		/**
		 * Width of interval of uniform random numbers, <code>max-min</code>.
		 */
		private final double range;

		/**
		 * Creates uniform random distribution in interval <code>[0,1)</code> with new
		 * instance of {@link MersenneTwister}.
		 */
		public Uniform() {
			this(null, 0.0, 1.0);
		}

		/**
		 * Creates uniform random distribution in interval <code>[min, max)</code> with
		 * new instance of {@link MersenneTwister}.
		 *
		 * @param min lower bound of uniform interval (inclusive)
		 * @param max upper bound of uniform interval (exclusive)
		 */
		public Uniform(double min, double max) {
			this(null, min, max);
		}

		/**
		 * Creates uniform random distribution in interval <code>[min, max)</code> with
		 * random number generator <code>rng</code>.
		 *
		 * @param rng random number generator
		 * @param min lower bound of uniform interval (inclusive)
		 * @param max upper bound of uniform interval (exclusive)
		 * @throws IllegalArgumentException if <code>max&le;min</code>
		 * @see MersenneTwister
		 */
		public Uniform(MersenneTwister rng, double min, double max) throws IllegalArgumentException {
			super(rng);
			if (max <= min)
				throw new IllegalArgumentException("max<=min.");
			this.min = min;
			range = max - min;
		}

		/**
		 * Get the lower bound of the uniform distribution (inclusive).
		 * 
		 * @return the lower bound
		 */
		public double getMin() {
			return min;
		}

		/**
		 * Get the upper bound of the uniform distribution (exclusive).
		 * 
		 * @return the upper bound
		 */
		public double getMax() {
			return min + range;
		}

		/**
		 * Get the range of the uniform distribution.
		 * 
		 * @return the range of the interval <code>max-min</code>
		 */
		public double getRange() {
			return range;
		}

		/**
		 * Generate a uniformly distributed random number from interval
		 * <code>[min, max)</code>.
		 * 
		 * @return the uniformly distributed random number
		 */
		public double next() {
			return min + random01() * range;
		}

		@Override
		public Uniform clone() {
			Uniform clone = new Uniform(rng.clone(), min, min + range);
			clone(clone);
			return clone;
		}

		/**
		 * Uniformly distributed random number in <code>[min, max)</code> using random
		 * number generator <code>rng</code>.
		 * <p>
		 * <strong>Note:</strong> no performance difference between the instance method
		 * {@link #next()} and this static counterpart.
		 * 
		 * @param rng random number generator
		 * @param min lower bound of uniform interval (inclusive)
		 * @param max upper bound of uniform interval (exclusive)
		 * @return uniformly distributed random number from interval
		 *         <code>[min, max)</code>
		 * @throws IllegalArgumentException if <code>max&le;min</code>
		 */
		public static double next(MersenneTwister rng, double min, double max) {
			if (max <= min)
				throw new IllegalArgumentException("max<=min.");
			return min + rng.nextDouble() * (max - min);
		}

		/**
		 * Test Uniform distribution.
		 * 
		 * The test samples the distribution and bins the random numbers. This sample
		 * distribution is compared to the theoretical expectation. The mean deviation
		 * is the mean difference between the actual number of events in each bin and
		 * their expected number. For a perfect match the mean deviation is
		 * <code>0</code>. The test passes if the mean deviation lies within one
		 * standard error from <code>0</code>. This is more stringent than the
		 * traditional 95% confidence interval.
		 * 
		 * @param rng    the random number generator
		 * @param logger the logger for reporting results
		 * @param clock  the stop watch
		 * 
		 * @see <a href="https://en.wikipedia.org/wiki/Standard_error">Wikipedia:
		 *      Standard error</a>
		 */
		public static void test(MersenneTwister rng, Logger logger, Chronometer clock) {
			if (!logger.isLoggable(Level.INFO)) {
				logger.severe("log level of at last INFO required for Uniform tests.");
				return;
			}
			double min = -10.0;
			double max = 10.0;
			double irange = 1.0 / (max - min);
			RNGDistribution.Uniform uniform = new Uniform(rng, min, max);
			int nBins = 101;
			int[] bins = new int[nBins];
			int nSamples = uniform.testSamples;
			StringBuilder buffer = new StringBuilder();
			logger.info("Testing Uniform distribution [" + min + ", " + max + "): " + nSamples + " samples...");
			double msStart = clock.elapsedTimeMsec();
			for (int n = 0; n < nSamples; n++) {
				double rnd = uniform.next();
				int idx = (int) Math.floor((rnd - min) * irange * nBins);
				bins[idx]++;
			}
			double msEnd = clock.elapsedTimeMsec();
			boolean verbose = (logger.getLevel().intValue() <= Level.FINE.intValue());
			buffer.append("Time elapsed: " + (msEnd - msStart) + " msec\n");
			if (verbose)
				buffer.append("Distribution:\n");
			double low = min;
			double incr = (max - min) / nBins;
			double m1 = 0.0;
			double m2 = 0.0;
			double refn1 = 0.0;
			for (int n = 0; n < nBins; n++) {
				double high = low + incr;
				double refn = cdf(high, min, max) * nSamples;
				int binn = bins[n];
				if (verbose)
					buffer.append("[")
							.append((int) (low * 100.0) * 0.01)
							.append(", ")
							.append((int) (high * 100.0) * 0.01)
							.append("): ")
							.append(binn)
							.append(" (")
							.append((int) ((refn - refn1) * 100.0) * 0.01)
							.append(")\n");
				double d = binn - (refn - refn1);
				m1 += d;
				m2 += d * d;
				low = high;
				refn1 = refn;
			}
			m1 /= nSamples;
			m2 /= nSamples;
			double stdev = Math.sqrt(m2 - m1 * m1);
			double sterr = stdev / Math.sqrt(nSamples);
			buffer.append("Statistics: mean +/- SEM = " + m1 + " +/- " + sterr);
			logger.info(buffer.toString());
			// in order to pass the test, the mean+/-sterr must include 0
			boolean success = (Math.abs(m1) < sterr);
			if (success) {
				logger.info("Test passed!");
				return;
			}
			logger.severe("Test of Uniform distribution failed...");
		}

		/**
		 * Helper method to calculate the cumulative distribution function,
		 * <code>cdf</code>, of the Uniform distribution.
		 * 
		 * @param x   the value for which to calculate the <code>cdf</code>
		 * @param min the minimum value
		 * @param max the maximum value
		 * @return <code>cdf</code> at <code>x</code>
		 */
		private static double cdf(double x, double min, double max) {
			return (x - min) / (max - min);
		}
	}

	/**
	 * Exponentially distributed random numbers with support
	 * <code>[0.0, {@link Double#MAX_VALUE})</code>.
	 * 
	 * @see <a href= "https://en.wikipedia.org/wiki/Exponential_distribution">
	 *      Wikipedia: Exponential distribution</a>
	 */
	public static class Exponential extends RNGDistribution {

		/**
		 * The mean of exponential distribution.
		 */
		private final double mean;

		/**
		 * Creates exponential distribution with <code>mean==1</code> and a new instance
		 * of {@link MersenneTwister}.
		 */
		public Exponential() {
			this(null, 1.0);
		}

		/**
		 * Creates exponential distribution with <code>mean</code> and a new instance of
		 * {@link MersenneTwister}.
		 * 
		 * @param mean the mean of the exponential distribution
		 */
		public Exponential(double mean) {
			this(null, mean);
		}

		/**
		 * Creates exponential distribution with <code>mean</code> and random number
		 * generator <code>rng</code>.
		 *
		 * @param rng  the random number generator
		 * @param mean the mean of the exponential distribution
		 * @throws IllegalArgumentException if <code>mean&le;0</code>
		 * @see MersenneTwister
		 */
		public Exponential(MersenneTwister rng, double mean) throws IllegalArgumentException {
			super(rng);
			if (mean < 0.0)
				throw new IllegalArgumentException("mean must be non-negative.");
			this.mean = mean;
		}

		/**
		 * Get the mean of the exponential distribution.
		 * 
		 * @return the mean
		 */
		public double getMean() {
			return mean;
		}

		/**
		 * Generate an exponentially distributed random number with <code>mean</code>.
		 * 
		 * @return the exponentially distributed random number
		 */
		public double next() {
			if (mean == 0.0)
				return 0.0;
			return -Math.log1p(-random01()) * mean;
		}

		@Override
		public Exponential clone() {
			Exponential clone = new Exponential(rng.clone(), mean);
			clone(clone);
			return clone;
		}

		/**
		 * Exponentially distributed random number with <code>mean</code> using random
		 * number generator <code>rng</code>.
		 * <p>
		 * <strong>Note:</strong> no performance difference between the instance method
		 * {@link #next()} and this static counterpart.
		 * 
		 * @param rng  random number generator
		 * @param mean of exponential distribution
		 * @return exponentially distributed random number with <code>mean</code>
		 * @throws IllegalArgumentException if <code>man&le;0</code>
		 */
		public static double next(MersenneTwister rng, double mean) {
			if (mean < 0.0)
				throw new IllegalArgumentException("mean must be non-negative.");
			if (mean == 0.0)
				return 0.0;
			return -Math.log1p(-rng.nextDouble()) * mean;
		}

		/**
		 * Test Exponential distribution.
		 * <p>
		 * The test samples the distribution and bins the random numbers. This sample
		 * distribution is compared to the theoretical expectation. The mean deviation
		 * is the mean difference between the actual number of events in each bin and
		 * their expected number. For a perfect match the mean deviation is
		 * <code>0</code>. The test passes if the mean deviation lies within one
		 * standard error from <code>0</code>. This is more stringent than the
		 * traditional 95% confidence interval.
		 * 
		 * @param rng    the random number generator
		 * @param logger the logger for reporting results
		 * @param clock  the stop watch
		 * 
		 * @see <a href="https://en.wikipedia.org/wiki/Standard_error">Wikipedia:
		 *      Standard error</a>
		 */
		public static void test(MersenneTwister rng, Logger logger, Chronometer clock) {
			if (!logger.isLoggable(Level.INFO)) {
				logger.severe("log level of at last INFO required for Exponential tests.");
				return;
			}
			double mean = 10.0;
			double range = 20.0 * mean;
			RNGDistribution.Exponential exponential = new Exponential(rng, mean);
			int nBins = 101;
			int[] bins = new int[nBins];
			double map = (nBins - 1) / range;
			int nSamples = exponential.testSamples;
			StringBuilder buffer = new StringBuilder();
			logger.info("Testing Exponential distribution: " + nSamples + " samples...");
			double msStart = clock.elapsedTimeMsec();
			for (int n = 0; n < nSamples; n++) {
				double rnd = exponential.next();
				int idx = Math.min((int) Math.floor(rnd * map), nBins - 1);
				bins[idx]++;
			}
			double msEnd = clock.elapsedTimeMsec();
			boolean verbose = (logger.getLevel().intValue() <= Level.FINE.intValue());
			buffer.append("Time elapsed: " + (msEnd - msStart) + " msec\n");
			if (verbose)
				buffer.append("Distribution:\n");
			double low = 0.0;
			double incr = range / nBins;
			double m1 = 0.0;
			double m2 = 0.0;
			double refn1 = 0.0;
			for (int n = 0; n < nBins; n++) {
				double high = low + incr;
				double refn = cdf(high, mean) * nSamples;
				int binn = bins[n];
				if (verbose)
					buffer.append("[")
							.append((int) (low * 100.0) * 0.01)
							.append(", ")
							.append((int) (high * 100.0) * 0.01)
							.append("): ")
							.append(binn)
							.append(" (")
							.append((int) ((refn - refn1) * 100.0) * 0.01)
							.append(")\n");
				double d = binn - (refn - refn1);
				m1 += d;
				m2 += d * d;
				low = high;
				refn1 = refn;
			}
			m1 /= nSamples;
			m2 /= nSamples;
			double stdev = Math.sqrt(m2 - m1 * m1);
			double sterr = stdev / Math.sqrt(nSamples);
			buffer.append("Statistics: mean +/- SEM = " + m1 + " +/- " + sterr);
			logger.info(buffer.toString());
			// in order to pass the test, the mean+/-sterr must include 0
			boolean success = (Math.abs(m1) < sterr);
			if (success) {
				logger.info("Test passed!");
				return;
			}
			logger.severe("Test of Exponential distribution failed...");
		}

		/**
		 * Helper method to calculate the cumulative distribution function,
		 * <code>cdf</code>, of the Exponential distribution.
		 * 
		 * @param x    the value for which to calculate the <code>cdf</code>
		 * @param mean the mean value
		 * @return <code>cdf</code> at <code>x</code>
		 */
		private static double cdf(double x, double mean) {
			return 1.0 - Math.exp(-x / mean);
		}
	}

	/**
	 * Normally (or Gaussian) distributed random numbers with support
	 * <code>(-{@link Double#MAX_VALUE}, {@link Double#MAX_VALUE})</code>.
	 * 
	 * @see <a href= "https://en.wikipedia.org/wiki/Normal_distribution"> Wikipedia:
	 *      Normal distribution</a>
	 */
	public static class Normal extends RNGDistribution {

		/**
		 * The mean of the Normal distribution.
		 */
		private final double mean;

		/**
		 * The standard deviation of the Normal distribution.
		 */
		private final double stdev;

		/**
		 * Creates a standard Normal distribution with <code>mean==0</code> and standard
		 * deviation <code>stdev==1</code> using and a new instance of
		 * {@link MersenneTwister}.
		 */
		public Normal() {
			this(null, 0.0, 1.0);
		}

		/**
		 * Creates Normal distribution with <code>mean</code> and standard deviation
		 * <code>stdev</code> using and a new instance of {@link MersenneTwister}.
		 *
		 * @param mean  of Normal distribution
		 * @param stdev of Normal distribution
		 */
		public Normal(double mean, double stdev) {
			this(null, mean, stdev);
		}

		/**
		 * Creates Normal distribution with <code>mean</code> and standard deviation
		 * <code>stdev</code> using the random number generator <code>rng</code>.
		 *
		 * @param rng   random number generator
		 * @param mean  of Normal distribution
		 * @param stdev of Normal distribution
		 * @throws IllegalArgumentException if <code>man&le;0</code>
		 * @see MersenneTwister
		 */
		public Normal(MersenneTwister rng, double mean, double stdev) throws IllegalArgumentException {
			super(rng);
			if (stdev <= 0.0)
				throw new IllegalArgumentException("standard deviation must be >0.");
			this.mean = mean;
			this.stdev = stdev;
		}

		/**
		 * Get the mean of the Normal distribution.
		 * 
		 * @return the mean
		 */
		public double getMean() {
			return mean;
		}

		/**
		 * Get the standard deviation of the Normal distribution.
		 * 
		 * @return the standard deviation
		 */
		public double getStdev() {
			return stdev;
		}

		/**
		 * Generate a normally distributed random number with <code>mean</code> and
		 * standard deviation <code>stdev</code>.
		 * 
		 * @return the Normally distributed random number
		 */
		public double next() {
			return mean + stdev * rng.nextGaussian();
		}

		@Override
		public Normal clone() {
			Normal clone = new Normal(rng.clone(), mean, stdev);
			clone(clone);
			return clone;
		}

		/**
		 * Normally distributed random number with <code>mean</code> and standard
		 * deviation <code>stdev</code> using random number generator <code>rng</code>.
		 * <p>
		 * <strong>Note:</strong> no performance difference between the instance method
		 * {@link #next()} and this static counterpart.
		 * 
		 * @param rng   random number generator
		 * @param mean  the mean of the Normal distribution
		 * @param stdev the standard deviation of the Normal distribution
		 * @return Normally distributed random number
		 */
		public static double next(MersenneTwister rng, double mean, double stdev) {
			if (stdev <= 0.0)
				throw new IllegalArgumentException("standard deviation must be >0.");
			return mean + stdev * rng.nextGaussian();
		}

		/**
		 * Test Normal distribution.
		 * <p>
		 * The test samples the distribution and bins the random numbers. This sample
		 * distribution is compared to the theoretical expectation. The mean deviation
		 * is the mean difference between the actual number of events in each bin and
		 * their expected number. For a perfect match the mean deviation is
		 * <code>0</code>. The test passes if the mean deviation lies within one
		 * standard error from <code>0</code>. This is more stringent than the
		 * traditional 95% confidence interval.
		 * 
		 * @param rng    the random number generator
		 * @param logger the logger for reporting results
		 * @param clock  the stop watch
		 * 
		 * @see <a href="https://en.wikipedia.org/wiki/Standard_error">Wikipedia:
		 *      Standard error</a>
		 */
		public static void test(MersenneTwister rng, Logger logger, Chronometer clock) {
			if (!logger.isLoggable(Level.INFO)) {
				logger.severe("log level of at last INFO required for Normal tests.");
				return;
			}
			double mean = 10.0;
			double stdev = 3.0;
			double range = 8.0 * stdev;
			RNGDistribution.Normal normal = new Normal(rng, mean, stdev);
			int nBins = 102;
			int[] bins = new int[nBins];
			double min = mean - range * 0.5;
			double map = (nBins - 3) / range;
			int nSamples = normal.testSamples;
			StringBuilder buffer = new StringBuilder();
			logger.info("Testing Normal distribution: " + nSamples + " samples...");
			double msStart = clock.elapsedTimeMsec();
			for (int n = 0; n < nSamples; n++) {
				double rnd = normal.next();
				int idx = Math.max(Math.min((int) Math.floor((rnd - min) * map) + 1, nBins - 1), 0);
				bins[idx]++;
			}
			double msEnd = clock.elapsedTimeMsec();
			boolean verbose = (logger.getLevel().intValue() <= Level.FINE.intValue());
			buffer.append("Time elapsed: " + (msEnd - msStart) + " msec\n");
			if (verbose)
				buffer.append("Distribution:\n");
			double low = min;
			double incr = range / (nBins - 3);
			double refn1 = cdf(min, mean, stdev) * nSamples;
			double m1 = bins[0] - refn1;
			double m2 = m1 * m1;
			if (verbose)
				buffer.append("(-oo, " + (int) (low * 100.0) * 0.01 + "): " + bins[0] + " ("
						+ (int) (refn1 * 100.0) * 0.01 + ")\n");
			for (int n = 1; n < nBins - 2; n++) {
				double high = low + incr;
				double refn = cdf(high, mean, stdev) * nSamples;
				int binn = bins[n];
				if (verbose)
					buffer.append("[")
							.append((int) (low * 100.0) * 0.01)
							.append(", ")
							.append((int) (high * 100.0) * 0.01)
							.append("): ")
							.append(binn)
							.append(" (")
							.append((int) ((refn - refn1) * 100.0) * 0.01)
							.append(")\n");
				double d = binn - (refn - refn1);
				m1 += d;
				m2 += d * d;
				low = high;
				refn1 = refn;
			}
			double d = bins[nBins - 1] - (nSamples - refn1);
			m1 += d;
			m2 += d * d;
			if (verbose)
				buffer.append("[" + (int) (low * 100.0) * 0.01 + ", oo): " + bins[nBins - 1] + " ("
						+ (int) ((nSamples - refn1) * 100.0) * 0.01 + ")\n");
			m1 /= nSamples;
			m2 /= nSamples;
			double sdev = Math.sqrt(m2 - m1 * m1);
			double sterr = sdev / Math.sqrt(nSamples);
			buffer.append("Statistics: mean +/- SEM = " + m1 + " +/- " + sterr);
			logger.info(buffer.toString());
			// in order to pass the test, the mean+/-sterr must include 0
			boolean success = (Math.abs(m1) < sterr);
			if (success) {
				logger.info("Test passed!");
				return;
			}
			logger.severe("Test of Normal distribution failed...");
		}

		/**
		 * Helper method to calculate the cumulative distribution function,
		 * <code>cdf</code>, of the Normal distribution.
		 * 
		 * @param x     the value for which to calculate the <code>cdf</code>
		 * @param mean  the mean value
		 * @param stdev the standard deviation
		 * @return <code>cdf</code> at <code>x</code>
		 * 
		 * @see <a href="https://en.wikipedia.org/wiki/Error_function">Wikipedia: Error
		 *      function</a>
		 */
		private static double cdf(double x, double mean, double stdev) {
			// use numerical approximation of error function
			final double isqrt2 = 0.7071067811865475;
			double xs = (x - mean) / stdev;
			return 0.5 + erf(xs * isqrt2) * 0.5;
		}

		/**
		 * Numerical approximation of error function <code>erf(x)</code> from Abramowitz
		 * &amp; Stegun.
		 * <p>
		 * <strong>Note:</strong> approximation requires <code>x&ge;0</code>. For
		 * <code>x&lt;0</code> use that <code>erf(x)</code> is odd function.
		 * 
		 * @param x the function argument
		 * @return <code>erf(x)</code>
		 */
		private static double erf(double x) {
			final double p = 0.3275911;
			final double a1 = 0.254829592;
			final double a2 = -0.284496736;
			final double a3 = 1.421413741;
			final double a4 = -1.453152027;
			final double a5 = 1.061405429;
			double t = 1.0 / (1.0 + p * Math.abs(x));
			double t2 = t * t;
			double erf = 1.0 - (a1 * t + a2 * t2 + a3 * t * t2 + a4 * t2 * t2 + a5 * t2 * t2 * t) * Math.exp(-x * x);
			if (x < 0)
				return -erf;
			return erf;
		}
	}

	/**
	 * Geometrically distributed random numbers with support
	 * <code>{1,2,3,...}</code>.
	 * 
	 * @see <a href= "https://en.wikipedia.org/wiki/Geometric_distribution">
	 *      Wikipedia: Geometric distribution</a>
	 */
	public static class Geometric extends RNGDistribution {

		/**
		 * Cumulative distribution function of geometric probability distribution.
		 */
		private double[] cdf;

		/**
		 * Success probability of single trial.
		 */
		private double p;

		/**
		 * Mean of geometric distribution.
		 */
		private double mean;

		/**
		 * Creates geometric distribution with success probability <code>p</code> (mean
		 * <code>1/p</code>) and a new instance of {@link MersenneTwister}.
		 *
		 * @param p success probability of single trial
		 */
		public Geometric(double p) {
			this(null, p);
		}

		/**
		 * Creates geometric distribution with success probability <code>p</code> (mean
		 * <code>1/p</code>) and the random number generator <code>rng</code>.
		 *
		 * @param rng random number generator
		 * @param p   success probability of single trial
		 */
		public Geometric(MersenneTwister rng, double p) {
			super(rng);
			initialize(this, p);
		}

		/**
		 * Helper method to prevent {@code this-escape} warnings.
		 * 
		 * @param rng the geometric distribution to initialize
		 * @param p   the success probability of single trial
		 * @throws IllegalArgumentException if <code>p&le;0</code> or
		 *                                  <code>p&ge;1</code>
		 */
		protected static void initialize(Geometric rng, double p) throws IllegalArgumentException {
			if (p <= 0.0 || p >= 1.0)
				throw new IllegalArgumentException("success probability must be in (0, 1).");
			rng.p = p;
			if (rng.cdf != null && Math.abs(rng.cdf[1] - p) < EPS) {
				// success probability did not change - nothing to do
				return;
			}
			if (p < 1e-4) {
				// p too small, use exponential distribution as an approximation
				// adjust mean accordingly
				rng.cdf = null;
				rng.mean = Math.floor(1.0 / p + 0.5);
				return;
			}
			rng.mean = 1.0 / p;
			int bins = (int) (50.0 * rng.mean + 0.5);
			double prod = p;
			double q = 1.0 - p;
			if (rng.cdf == null || rng.cdf.length != bins) {
				rng.cdf = new double[bins];
			}
			rng.cdf[0] = 0.0;
			rng.cdf[1] = p;
			for (int i = 2; i < bins - 1; i++) {
				prod *= q;
				rng.cdf[i] = rng.cdf[i - 1] + prod;
			}
			if (rng.cdf[bins - 2] < 0.9999) {
				System.out.println("WARNING: deviation too big... (" + Formatter.format(rng.cdf[bins - 2], 6)
						+ ">0.999 should hold)!");
			}
			rng.cdf[bins - 1] = 1.0;
		}

		/**
		 * Set the probability of success <code>p</code> for the geometric distribution.
		 * <p>
		 * <strong>Note:</strong>
		 * <ul>
		 * <li>If <code>p&lt;10<sup>-4</sup></code> the geometric distribution is
		 * approximated by an exponential distribution.</li>
		 * <li>cumulative probabilities are limited to <code>50*mean</code> trials.</li>
		 * </ul>
		 *
		 * @param p probability of success of single trial
		 * @throws IllegalArgumentException if <code>p&le;0</code> or
		 *                                  <code>p&ge;1</code>
		 */
		public void setProbability(double p) throws IllegalArgumentException {
			initialize(this, p);
		}

		/**
		 * Get the success probability of a single trial.
		 * 
		 * @return the success probability of a single trial
		 */
		public double getProbability() {
			return p;
		}

		/**
		 * Generate a geometrically distributed random number with success probability
		 * <code>p</code>.
		 * 
		 * @return the number of trials until first success
		 */
		public int next() {
			if (cdf == null)
				// use exponential distribution
				return nextApprox(rng, mean);
			return nextCDF(cdf, (int) mean);
		}

		/**
		 * Approximate a geometrically distributed random number with mean
		 * <code>mean</code> by an exponentially distributed random number for small
		 * success probabilities.
		 *
		 * @param rng  random number generator
		 * @param mean the mean of the geometric distribution
		 * @return the number of trials until first success
		 */
		private static int nextApprox(MersenneTwister rng, double mean) {
			return Math.max((int) Math.ceil(-Math.log1p(-rng.nextDouble()) * mean), 1);
		}

		@Override
		public Geometric clone() {
			Geometric clone = new Geometric(rng.clone(), p);
			clone(clone);
			return clone;
		}

		/**
		 * Creates geometric distribution with success probability <code>p</code> (mean
		 * <code>1/p</code>) and the random number generator <code>rng</code>.
		 * <p>
		 * <strong>Note:</strong> cumulative distribution function is generated on the
		 * fly. This is fine if only a few geometrically distributed random numbers are
		 * required or if performance is of a minor concern. Otherwise use
		 * {@link RNGDistribution.Geometric#Geometric(double) Geometric(double)} and
		 * {@link #next()}.
		 *
		 * @param rng random number generator
		 * @param p   probability of success of single trial
		 * @return number of trials until first success
		 */
		public static int next(MersenneTwister rng, double p) {
			if (p <= 0.0 || p >= 1.0)
				throw new IllegalArgumentException("success probability must be in (0, 1).");
			if (p < 1e-4) {
				// p too small, use exponential distribution as an approximation
				return nextApprox(rng, Math.floor(1.0 / p + 0.5));
			}
			double rnd = rng.nextDouble();
			int n = 1;
			double p0 = 1.0 - p;
			double pn = p;
			double cum = pn;
			while (rnd >= cum) {
				pn *= p0;
				cum += pn;
				n++;
			}
			return n;
		}

		/**
		 * Test Geometric distribution.
		 * <p>
		 * The test samples the distribution and bins the random numbers. This sample
		 * distribution is compared to the theoretical expectation. The mean deviation
		 * is the mean difference between the actual number of events in each bin and
		 * their expected number. For a perfect match the mean deviation is
		 * <code>0</code>. The test passes if the mean deviation lies within one
		 * standard error from <code>0</code>. This is more stringent than the
		 * traditional 95% confidence interval.
		 * 
		 * @param rng    the random number generator
		 * @param logger the logger for reporting results
		 * @param clock  the stop watch
		 */
		public static void test(MersenneTwister rng, Logger logger, Chronometer clock) {
			if (!logger.isLoggable(Level.INFO)) {
				logger.severe("log level of at last INFO required for Geometric tests.");
				return;
			}
			double mean = 7.5;
			double p = 1.0 / mean;
			RNGDistribution.Geometric geometric = new Geometric(rng, p);
			int nBins = 101;
			int[] bins = new int[nBins];
			int nSamples = geometric.testSamples;
			StringBuilder buffer = new StringBuilder();
			logger.info("Testing Geometric distribution: " + nSamples + " samples...");
			double msStart = clock.elapsedTimeMsec();
			for (int n = 0; n < nSamples; n++) {
				int rnd = geometric.next();
				// int rnd = Geometric.next(rng, p);
				int idx = Math.min(rnd - 1, nBins - 1);
				bins[idx]++;
			}
			double msEnd = clock.elapsedTimeMsec();
			boolean verbose = (logger.getLevel().intValue() <= Level.FINE.intValue());
			buffer.append("Time elapsed: " + (msEnd - msStart) + " msec\n");
			if (verbose)
				buffer.append("Distribution:\n");
			double pmfn = p * nSamples;
			double q = 1.0 - p;
			double m1 = 0.0;
			double m2 = 0.0;
			for (int n = 0; n < nBins - 1; n++) {
				int binn = bins[n];
				if (verbose)
					buffer.append(n + 1)
							.append(": ")
							.append(binn)
							.append(" (")
							.append((int) (pmfn * 100.0) * 0.01)
							.append(")\n");
				double d = binn - pmfn;
				m1 += d;
				m2 += d * d;
				pmfn *= q;
			}
			double d = bins[nBins - 1] - pmfn / p;
			m1 += d;
			m2 += d * d;
			if (verbose)
				buffer.append("[" + (nBins - 1) + ", oo): " + bins[nBins - 1] + " (" + (int) (pmfn / p * 100.0) * 0.01
						+ ")\n");
			m1 /= nSamples;
			m2 /= nSamples;
			double sdev = Math.sqrt(m2 - m1 * m1);
			double sterr = sdev / Math.sqrt(nSamples);
			buffer.append("Statistics: mean +/- SEM = " + m1 + " +/- " + sterr);
			logger.info(buffer.toString());
			// in order to pass the test, the mean+/-sterr must include 0
			boolean success = (Math.abs(m1) < sterr);
			if (success) {
				logger.info("Test passed!");
				return;
			}
			logger.severe("Test of Geometric distribution failed...");
		}
	}

	/**
	 * Binomially distributed random numbers with support
	 * <code>{0,1,2,3,..., n}</code>. This represents the number of successes in
	 * <code>n</code> trials each with a probability of success <code>p</code>.
	 * 
	 * @see <a href= "https://en.wikipedia.org/wiki/Binomial_distribution">
	 *      Wikipedia: Binomial distribution</a>
	 */
	public static class Binomial extends RNGDistribution {

		/**
		 * Cumulative distribution function of binomial probability distribution.
		 */
		private double[] cdf;

		/**
		 * Success probability of single trial.
		 */
		private double p;

		/**
		 * Mean number of successes <code>n p</code>.
		 */
		private double mean;

		/**
		 * Creates binomial distribution with <code>n</code> trials and success
		 * probability <code>p</code> (mean <code>n p</code>) and a new instance of
		 * {@link MersenneTwister}..
		 *
		 * @param p success probability of single trial
		 * @param n number of trials
		 */
		public Binomial(double p, int n) {
			this(null, p, n);
		}

		/**
		 * Creates binomial distribution with <code>n</code> trials and success
		 * probability <code>p</code> (mean <code>n p</code>) and the random number
		 * generator <code>rng</code>.
		 *
		 * @param rng random number generator
		 * @param p   success probability of single trial
		 * @param n   number of trials
		 */
		public Binomial(MersenneTwister rng, double p, int n) throws IllegalArgumentException {
			super(rng);
			initialize(this, p, n);
		}

		/**
		 * Helper method to prevent {@code this-escape} warnings.
		 * 
		 * @param rng the binomial distribution to initialize
		 * @param p   success probability of single trial
		 * @param n   number of trials
		 * @throws IllegalArgumentException if <code>p&le;0</code>, <code>p&ge;1</code>
		 *                                  or <code>n&lt;0</code>
		 */
		protected static void initialize(Binomial rng, double p, int n) throws IllegalArgumentException {
			if (p <= 0.0 || p >= 1.0)
				throw new IllegalArgumentException("success probability must be in (0, 1).");
			if (n < 0)
				throw new IllegalArgumentException("number of trials must be >=0.");

			rng.p = p;
			rng.mean = p * n;
			if (rng.cdf == null || rng.cdf.length != n + 1) {
				rng.cdf = new double[n + 1];
			}
			double piqni = Combinatorics.pow(1.0 - p, n);
			rng.cdf[0] = piqni;
			double piq = p / (1.0 - p);
			double comb = n;
			double ni = n - 1;
			for (int i = 1; i < n; i++) {
				piqni *= piq;
				rng.cdf[i] = rng.cdf[i - 1] + comb * piqni;
				comb *= (ni--) / (i + 1);
			}
			rng.cdf[n] = 1.0;
		}

		/**
		 * Set the probability of success <code>p</code> and the number of trials
		 * <code>n</code>. This calculates the cumulative probabilities for the binomial
		 * distribution.
		 *
		 * @param p probability of success of single trial
		 * @param n number of trials
		 * @throws IllegalArgumentException if <code>p&le;0</code>, <code>p&ge;1</code>
		 *                                  or <code>n&lt;0</code>
		 */
		public void setProbabilityTrials(double p, int n) throws IllegalArgumentException {
			initialize(this, p, n);
		}

		/**
		 * Get the probability of success <code>p</code> of a single trial for the
		 * binomial distribution.
		 * 
		 * @return the success probability of a single trial
		 */
		public double getProbability() {
			return p;
		}

		/**
		 * Get the number of trials <code>n</code> for the binomial distribution.
		 * 
		 * @return the number of trials
		 */
		public int getTrials() {
			return cdf.length - 1;
		}

		/**
		 * Generate the number of successful trials drawn from the binomial
		 * distribution.
		 *
		 * @return the number of successful trials
		 */
		public int next() {
			return nextCDF(cdf, (int) mean);
		}

		@Override
		public Binomial clone() {
			Binomial clone = new Binomial(rng.clone(), p, getTrials());
			clone(clone);
			return clone;
		}

		/**
		 * Creates binomial distribution for <code>n</code> trials with success
		 * probability <code>p</code> (mean <code>n p</code>) and the random number
		 * generator <code>rng</code>.
		 * <p>
		 * <strong>Note:</strong> cumulative distribution function is generated on the
		 * fly. This is fine if only a few binomially distributed random numbers are
		 * required or if performance is of a minor concern. Otherwise use
		 * {@link RNGDistribution.Binomial#Binomial(double, int) Binomial(double, int)}}
		 * and {@link #next()}.
		 *
		 * @param rng random number generator
		 * @param p   probability of success of single trial
		 * @param n   number of trials
		 * @return number of successful trials
		 */
		public static int next(MersenneTwister rng, double p, int n) {
			double rnd = rng.nextDouble();
			double piqni = Combinatorics.pow(1.0 - p, n);
			if (rnd < piqni)
				return 0;
			double piq = p / (1.0 - p);
			double cum = piqni;
			double comb = n;
			double ni = n - 1;
			for (int i = 1; i <= n; i++) {
				piqni *= piq;
				cum += comb * piqni;
				if (rnd < cum)
					return i;
				comb *= (ni--) / (i + 1);
			}
			// last resort
			if (cum < 1.0 && rnd < 1.0)
				return n;
			throw new IllegalStateException("this is not happening... probability: " + p + ", trials: " + n
					+ ", cumulative probability: " + cum + ", random number: " + rnd);
		}

		/**
		 * Test Binomial distribution.
		 * <p>
		 * The test samples the distribution and bins the random numbers. This sample
		 * distribution is compared to the theoretical expectation. The mean deviation
		 * is the mean difference between the actual number of events in each bin and
		 * their expected number. For a perfect match the mean deviation is
		 * <code>0</code>. The test passes if the mean deviation lies within one
		 * standard error from <code>0</code>. This is more stringent than the
		 * traditional 95% confidence interval.
		 * 
		 * @param rng    the random number generator
		 * @param logger the logger for reporting results
		 * @param clock  the stop watch
		 */
		public static void test(MersenneTwister rng, Logger logger, Chronometer clock) {
			if (!logger.isLoggable(Level.INFO)) {
				logger.severe("log level of at last INFO required for Binomial tests.");
				return;
			}
			double p = 0.2;
			int n = 100;
			RNGDistribution.Binomial binomial = new Binomial(rng, p, n);
			int[] bins = new int[n + 1];
			int nSamples = binomial.testSamples;
			StringBuilder buffer = new StringBuilder();
			logger.info("Testing Binomial distribution (p=" + p + ", N=" + n + "): " + nSamples + " samples...");
			double msStart = clock.elapsedTimeMsec();
			for (int i = 0; i < nSamples; i++) {
				int idx = binomial.next();
				bins[idx]++;
			}
			double msEnd = clock.elapsedTimeMsec();
			boolean verbose = (logger.getLevel().intValue() <= Level.FINE.intValue());
			buffer.append("Time elapsed: " + (msEnd - msStart) + " msec\n");
			if (verbose)
				buffer.append("Distribution:\n");
			double piqni = Combinatorics.pow(1.0 - p, n) * nSamples;
			double piq = p / (1.0 - p);
			double comb = 1.0;
			double ni = n;
			double m1 = 0.0;
			double m2 = 0.0;
			for (int i = 0; i <= n; i++) {
				int bini = bins[i];
				double pmfn = piqni * comb;
				if (verbose)
					buffer.append(i)
							.append(": ")
							.append(bini)
							.append(" (")
							.append((int) (pmfn * 100.0) * 0.01)
							.append(")\n");
				double d = bini - pmfn;
				m1 += d;
				m2 += d * d;
				piqni *= piq;
				comb *= (ni--) / (i + 1);
			}
			m1 /= nSamples;
			m2 /= nSamples;
			double sdev = Math.sqrt(m2 - m1 * m1);
			double sterr = sdev / Math.sqrt(nSamples);
			buffer.append("Statistics: mean +/- SEM = " + m1 + " +/- " + sterr);
			logger.info(buffer.toString());
			// in order to pass the test, the mean+/-sterr must include 0
			boolean success = (Math.abs(m1) < sterr);
			if (success) {
				logger.info("Test passed!");
				return;
			}
			logger.severe("Test of Binomial distribution failed...");
		}
	}

	/**
	 * Hypergeometric distributed random numbers: the number of successes when
	 * drawing <code>nDraws</code> individuals <em>without replacement</em> from a
	 * pool of <code>nPool</code> individuals of which <code>nSuccesses</code> are
	 * successes. The support is
	 * <code>{max(0, nDraws+nSuccesses-nPool),..., min(nDraws, nSuccesses)}</code>.
	 *
	 * @see <a href=
	 *      "https://en.wikipedia.org/wiki/Hypergeometric_distribution">
	 *      Wikipedia: Hypergeometric distribution</a>
	 */
	public static class Hypergeometric extends RNGDistribution {

		/**
		 * Cumulative distribution function of hypergeometric probability
		 * distribution.
		 */
		private double[] cdf;

		/**
		 * Size of the pool to draw from.
		 */
		private int nPool;

		/**
		 * Number of successes in the pool.
		 */
		private int nSuccesses;

		/**
		 * Number of draws (without replacement).
		 */
		private int nDraws;

		/**
		 * Mean number of successes <code>nDraws nSuccesses / nPool</code>.
		 */
		private double mean;

		/**
		 * Creates a hypergeometric distribution for <code>nDraws</code> draws from a
		 * pool of size <code>nPool</code> with <code>nSuccesses</code> successes and a
		 * new instance of {@link MersenneTwister}.
		 *
		 * @param nPool      the size of the pool
		 * @param nSuccesses the number of successes in the pool
		 * @param nDraws     the number of draws
		 */
		public Hypergeometric(int nPool, int nSuccesses, int nDraws) {
			this(null, nPool, nSuccesses, nDraws);
		}

		/**
		 * Creates a hypergeometric distribution for <code>nDraws</code> draws from a
		 * pool of size <code>nPool</code> with <code>nSuccesses</code> successes and
		 * the random number generator <code>rng</code>.
		 *
		 * @param rng        random number generator
		 * @param nPool      the size of the pool
		 * @param nSuccesses the number of successes in the pool
		 * @param nDraws     the number of draws
		 */
		public Hypergeometric(MersenneTwister rng, int nPool, int nSuccesses, int nDraws)
				throws IllegalArgumentException {
			super(rng);
			initialize(this, nPool, nSuccesses, nDraws);
		}

		/**
		 * Helper method to prevent {@code this-escape} warnings.
		 *
		 * @param rng        the hypergeometric distribution to initialize
		 * @param nPool      the size of the pool
		 * @param nSuccesses the number of successes in the pool
		 * @param nDraws     the number of draws
		 * @throws IllegalArgumentException if <code>nPool&lt;1</code>,
		 *                                  <code>nSuccesses</code> or
		 *                                  <code>nDraws</code> are negative or exceed
		 *                                  <code>nPool</code>
		 */
		protected static void initialize(Hypergeometric rng, int nPool, int nSuccesses, int nDraws)
				throws IllegalArgumentException {
			if (nPool < 1)
				throw new IllegalArgumentException("pool size must be >=1.");
			if (nSuccesses < 0 || nSuccesses > nPool)
				throw new IllegalArgumentException("number of successes must lie in [0, pool size].");
			if (nDraws < 0 || nDraws > nPool)
				throw new IllegalArgumentException("number of draws must lie in [0, pool size].");

			rng.nPool = nPool;
			rng.nSuccesses = nSuccesses;
			rng.nDraws = nDraws;
			rng.mean = (double) nDraws * nSuccesses / nPool;
			int kmax = Math.min(nSuccesses, nDraws);
			if (rng.cdf == null || rng.cdf.length != kmax + 1) {
				rng.cdf = new double[kmax + 1];
			}
			int kmin = Math.max(0, nDraws + nSuccesses - nPool);
			double pk = Combinatorics.H2(nSuccesses, kmin, nPool - nSuccesses, nDraws - kmin);
			double cum = pk;
			for (int k = 0; k < kmin; k++)
				rng.cdf[k] = 0.0;
			rng.cdf[kmin] = cum;
			for (int k = kmin + 1; k <= kmax; k++) {
				pk *= (double) (nSuccesses - k + 1) * (nDraws - k + 1)
						/ ((double) k * (nPool - nSuccesses - nDraws + k));
				cum += pk;
				rng.cdf[k] = cum;
			}
			rng.cdf[kmax] = 1.0;
		}

		/**
		 * Set the pool size <code>nPool</code>, the number of successes
		 * <code>nSuccesses</code> and the number of draws <code>nDraws</code>. This
		 * calculates the cumulative probabilities for the hypergeometric
		 * distribution.
		 *
		 * @param nPool      the size of the pool
		 * @param nSuccesses the number of successes in the pool
		 * @param nDraws     the number of draws
		 * @throws IllegalArgumentException if <code>nPool&lt;1</code>,
		 *                                  <code>nSuccesses</code> or
		 *                                  <code>nDraws</code> are negative or exceed
		 *                                  <code>nPool</code>
		 */
		public void setPoolSuccessesDraws(int nPool, int nSuccesses, int nDraws) throws IllegalArgumentException {
			initialize(this, nPool, nSuccesses, nDraws);
		}

		/**
		 * Get the size of the pool for the hypergeometric distribution.
		 *
		 * @return the size of the pool
		 */
		public int getPool() {
			return nPool;
		}

		/**
		 * Get the number of successes in the pool for the hypergeometric
		 * distribution.
		 *
		 * @return the number of successes in the pool
		 */
		public int getSuccesses() {
			return nSuccesses;
		}

		/**
		 * Get the number of draws for the hypergeometric distribution.
		 *
		 * @return the number of draws
		 */
		public int getDraws() {
			return nDraws;
		}

		/**
		 * Generate the number of successful draws from the hypergeometric
		 * distribution.
		 *
		 * @return the number of successful draws
		 */
		public int next() {
			return nextCDF(cdf, (int) mean);
		}

		@Override
		public Hypergeometric clone() {
			Hypergeometric clone = new Hypergeometric(rng.clone(), nPool, nSuccesses, nDraws);
			clone(clone);
			return clone;
		}

		/**
		 * Draw the number of successes when drawing <code>nDraws</code> individuals
		 * without replacement from a pool of <code>nPool</code> individuals of which
		 * <code>nSuccesses</code> are successes, using the random number generator
		 * <code>rng</code>.
		 * <p>
		 * <strong>Note:</strong> the number of successes is generated through
		 * sequential draws. This is fine if only a few hypergeometrically distributed
		 * random numbers are required, or if the parameters change between draws.
		 * Otherwise use
		 * {@link RNGDistribution.Hypergeometric#Hypergeometric(int, int, int)
		 * Hypergeometric(int, int, int)} and {@link #next()}.
		 *
		 * @param rng        random number generator
		 * @param nPool      the size of the pool
		 * @param nSuccesses the number of successes in the pool
		 * @param nDraws     the number of draws
		 * @return the number of successful draws
		 */
		public static int next(MersenneTwister rng, int nPool, int nSuccesses, int nDraws) {
			int hits = 0;
			for (int n = 0; n < nDraws && nSuccesses > 0; n++) {
				if (rng.nextDouble() * nPool < nSuccesses) {
					hits++;
					nSuccesses--;
				}
				nPool--;
			}
			return hits;
		}

		/**
		 * Test Hypergeometric distribution.
		 * <p>
		 * The test samples the distribution and bins the random numbers. This sample
		 * distribution is compared to the theoretical expectation. The mean deviation
		 * is the mean difference between the actual number of events in each bin and
		 * their expected number. For a perfect match the mean deviation is
		 * <code>0</code>. The test passes if the mean deviation lies within one
		 * standard error from <code>0</code>. This is more stringent than the
		 * traditional 95% confidence interval.
		 *
		 * @param rng    the random number generator
		 * @param logger the logger for reporting results
		 * @param clock  the stop watch
		 */
		public static void test(MersenneTwister rng, Logger logger, Chronometer clock) {
			if (!logger.isLoggable(Level.INFO)) {
				logger.severe("log level of at last INFO required for Hypergeometric tests.");
				return;
			}
			int nPool = 100;
			int nSuccesses = 30;
			int nDraws = 20;
			RNGDistribution.Hypergeometric hypergeometric = new Hypergeometric(rng, nPool, nSuccesses, nDraws);
			int kmax = Math.min(nSuccesses, nDraws);
			int[] bins = new int[kmax + 1];
			int nSamples = hypergeometric.testSamples;
			StringBuilder buffer = new StringBuilder();
			logger.info("Testing Hypergeometric distribution (pool=" + nPool + ", successes=" + nSuccesses
					+ ", draws=" + nDraws + "): " + nSamples + " samples...");
			double msStart = clock.elapsedTimeMsec();
			for (int i = 0; i < nSamples; i++) {
				int idx = hypergeometric.next();
				bins[idx]++;
			}
			double msEnd = clock.elapsedTimeMsec();
			// compare sequential draws against the same expectations
			int[] seqbins = new int[kmax + 1];
			for (int i = 0; i < nSamples; i++) {
				int idx = Hypergeometric.next(rng, nPool, nSuccesses, nDraws);
				seqbins[idx]++;
			}
			boolean verbose = (logger.getLevel().intValue() <= Level.FINE.intValue());
			buffer.append("Time elapsed: " + (msEnd - msStart) + " msec\n");
			if (verbose)
				buffer.append("Distribution:\n");
			double m1 = 0.0;
			double m2 = 0.0;
			double s1 = 0.0;
			double s2 = 0.0;
			for (int i = 0; i <= kmax; i++) {
				int bini = bins[i];
				double pmfn = Combinatorics.H2(nSuccesses, i, nPool - nSuccesses, nDraws - i) * nSamples;
				if (verbose)
					buffer.append(i)
							.append(": ")
							.append(bini)
							.append(" (")
							.append((int) (pmfn * 100.0) * 0.01)
							.append(")\n");
				double d = bini - pmfn;
				m1 += d;
				m2 += d * d;
				d = seqbins[i] - pmfn;
				s1 += d;
				s2 += d * d;
			}
			m1 /= nSamples;
			m2 /= nSamples;
			s1 /= nSamples;
			s2 /= nSamples;
			double sdev = Math.sqrt(m2 - m1 * m1);
			double sterr = sdev / Math.sqrt(nSamples);
			double ssdev = Math.sqrt(s2 - s1 * s1);
			double ssterr = ssdev / Math.sqrt(nSamples);
			buffer.append("Statistics: mean +/- SEM = " + m1 + " +/- " + sterr + " (cdf), " + s1 + " +/- " + ssterr
					+ " (sequential)");
			logger.info(buffer.toString());
			// in order to pass the test, the mean+/-sterr must include 0
			boolean success = (Math.abs(m1) < sterr && Math.abs(s1) < ssterr);
			if (success) {
				logger.info("Test passed!");
				return;
			}
			logger.severe("Test of Hypergeometric distribution failed...");
		}
	}

	/**
	 * Gillespie algorithm for selecting integers with support
	 * <code>{0,1,2,3,..., n}</code> but with different weights.
	 * <p>
	 * <strong>Note:</strong> if multiple random number are drawn using the
	 * <em>same</em> distribution of weights, optimizations are posssible that
	 * require expensive initialization but then drawing the random number is
	 * significantly cheaper.
	 * <p>
	 * For an excellent overview, see Keith Schwarz' website
	 * <a href="http://www.keithschwarz.com/darts-dice-coins/">Darts, Dice, and
	 * Coins: Sampling from a Discrete Distribution</a>. Of particular interest is
	 * Vose's Alias Method, which is also what's implemented in
	 * <a href="https://ccl.northwestern.edu/netlogo/">NetLogo</a>
	 * 
	 * @see <a href= "https://en.wikipedia.org/wiki/Gillespie_algorithm">
	 *      Wikipedia: Gillespie algorithm</a>
	 */
	public static class Gillespie extends RNGDistribution {

		/**
		 * The threshold for switching between the standard and the optimized version of
		 * the Gillespie algorithm.
		 */
		public static final int THRESHOLD_SIZE = 350;

		/**
		 * Creates a weighted distribution over intergers using the Gillespie algorithm
		 * and a new instance of {@link MersenneTwister}.
		 */
		public Gillespie() {
			this(null);
		}

		/**
		 * Creates a weighted distribution over intergers using the Gillespie algorithm
		 * using the random number generator {@code rng}.
		 *
		 * @param rng random number generator
		 */
		public Gillespie(MersenneTwister rng) throws IllegalArgumentException {
			super(rng);
		}

		/**
		 * Return a random integer with support {@code [0, weights.length)} from the
		 * discrete distribution of weights defined by the {@code int[]} array
		 * {@code weights}. Optimized sampling is used above the threshold of
		 * <code> weights.length &gt; {@value #THRESHOLD_SIZE}</code>.
		 * <p>
		 * <strong>Note:</strong> if the sum of weights or the maximum weight is known,
		 * consider using the methods {@code #nextSum(int[], int)} or
		 * {@code #nextMax(int[], int)}, instead.
		 * 
		 * @param weights the array of integer weights of the discrete distribution
		 * @return the random integer
		 */
		public int next(int[] weights) {
			if (weights.length >= THRESHOLD_SIZE)
				return nextMax(weights, ArrayMath.max(weights));
			return nextSum(weights, ArrayMath.norm(weights));
		}

		/**
		 * Return a random integer with support {@code [0, weights.length)} from the
		 * discrete distribution of weights defined by the {@code int[]} array
		 * {@code weights}. Given the sum of weights {@code sum} the Gillespie algorithm
		 * picks a uniformly distributed random number in {@code [0, sum)} and then
		 * walks through the array of weights until the cumulative sum exceeds the
		 * random number. The index of the weight that exceeds the random number is
		 * returned.
		 * <p>
		 * <strong>Note:</strong>
		 * <ol>
		 * <li>this is the standard, non-optimized version of the Gillespie algorithm
		 * and is most likely best for small supports.
		 * <li>For skewed weights consider sorting the weights in descending order.
		 * </ol>
		 * 
		 * @param weights the array of weights of the discrete distribution
		 * @param sum     the sum of all weights
		 * @return the random integer
		 */
		public int nextSum(int[] weights, int sum) {
			int hit = random0n(sum);
			int aRand = -1;
			while (hit >= 0) {
				hit -= weights[++aRand];
			}
			return aRand;
		}

		/**
		 * Return a random integer with support {@code [0, weights.length)} from the
		 * discrete distribution of weights defined by the {@code int[]} array
		 * {@code weights}. Given the maximum weight {@code max}, the drawing of
		 * weighted random numbers can be optmized by simplifying bookkeeping at the
		 * expense of drawing more random numbers.
		 * <p>
		 * <strong>Notes:</strong>
		 * <ol>
		 * <li>The optimization is most effective for large supports but can be hampered
		 * by heavily skewed weight distributions.
		 * <li>For small supports the standard version of the Gillespie algorithm is
		 * likely faster.
		 * <li>{@code max} can be bigger than the actual maximum but the optimization
		 * becomes less efficient.
		 * </ol>
		 * 
		 * @param weights the array of weights of the discrete distribution
		 * @param max     the maximum weight in the array
		 * @return the random integer
		 * 
		 * @see <a href="http://arxiv.org/pdf/1109.3627.pdf">Lipowski, A. &amp;
		 *      Lipowska, D. (2011) Roulette-wheel selection via stochastic
		 *      acceptance</a>
		 */
		public int nextMax(int[] weights, int max) {
			int len = weights.length;
			int aRand = -1;
			do {
				aRand = random0n(len);
			} while (random0n(max) >= weights[aRand]); // note: if < holds aRand is ok
			return aRand;
		}

		/**
		 * Return a random integer with support {@code [0, weights.length)} from the
		 * discrete distribution of weights defined by the {@code double[]} array
		 * {@code weights}. Optimized sampling is used above the threshold of
		 * <code> weights.length &gt; {@value #THRESHOLD_SIZE}</code>.
		 * <p>
		 * <strong>Note:</strong> if the sum of weights or the maximum weight is known,
		 * consider using the methods {@code #nextSum(double[], double)} or
		 * {@code #nextMax(double[], double)}, instead.
		 * 
		 * @param weights the array of weights of the discrete distribution
		 * @return the random integer
		 */
		public int next(double[] weights) {
			if (weights.length > THRESHOLD_SIZE)
				return nextMax(weights, ArrayMath.max(weights));
			return nextSum(weights, ArrayMath.norm(weights));
		}

		/**
		 * Return a random integer with support {@code [0, weights.length)} from the
		 * discrete distribution of weights defined by the {@code double[]} array
		 * {@code weights}. Given the sum of weights {@code sum} the Gillespie algorithm
		 * picks a uniformly distributed random number in {@code [0, sum)} and then
		 * walks through the array of weights until the cumulative sum exceeds the
		 * random number. The index of the weight that exceeds the random number is
		 * returned.
		 * <p>
		 * <strong>Note:</strong>
		 * <ol>
		 * <li>this is the standard, non-optimized version of the Gillespie algorithm
		 * and is most likely best for small supports.
		 * <li>For skewed weights consider sorting the weights in descending order.
		 * </ol>
		 * 
		 * @param weights the array of weights of the discrete distribution
		 * @param sum     the sum of all weights
		 * @return the random integer
		 */
		public int nextSum(double[] weights, double sum) {
			return nextHit(weights, random01() * sum);
		}

		/**
		 * Static implementation of {@link #nextSum(double[], double)}.
		 * 
		 * @param rng     the random number generator
		 * @param weights the array of weights of the discrete distribution
		 * @param sum     the sum of all weights
		 * @return the random integer
		 */
		public static int nextSum(MersenneTwister rng, double[] weights, double sum) {
			return nextHit(weights, rng.nextDouble() * sum);
		}

		/**
		 * Helper method for {@link #nextSum(double[], double)} and
		 * {@link #nextSum(MersenneTwister, double[], double)}.
		 * 
		 * @param weights the array of weights of the discrete distribution
		 * @param hit     the random hit value
		 * @return the random integer
		 */
		static int nextHit(double[] weights, double hit) {
			int aRand = -1;
			for (double weight : weights) {
				hit -= weight;
				aRand++;
				if (hit < 0.0)
					return aRand;
			}
			// last resort; try to catch rounding errors
			int len1 = weights.length - 1;
			if (hit < EPS_PICK && weights[len1] > EPS_PICK)
				return len1;
			throw new IllegalArgumentException("Gillespie algorithm failed to pick individual...");
		}

		/**
		 * Return a random integer with support {@code [0, weights.length)} from the
		 * discrete distribution of weights defined by the {@code double[]} array
		 * {@code weights}. Given the maximum weight {@code max}, the drawing of
		 * weighted random numbers can be optmized by simplifying bookkeeping at the
		 * expense of drawing more random numbers.
		 * <p>
		 * <strong>Notes:</strong>
		 * <ol>
		 * <li>The optimization is most effective for large supports but can be hampered
		 * by heavily skewed weight distributions.
		 * <li>For small supports the standard version of the Gillespie algorithm is
		 * likely faster. The threshold appears to be at around 350 elements.
		 * <li>{@code max} can be bigger than the actual maximum but the optimization
		 * becomes less efficient.
		 * </ol>
		 * 
		 * @param weights the array of weights of the discrete distribution
		 * @param max     the maximum weight in the array
		 * @return the random integer
		 * 
		 * @see <a href="http://arxiv.org/pdf/1109.3627.pdf">Lipowski, A. &amp;
		 *      Lipowska, D. (2011) Roulette-wheel selection via stochastic
		 *      acceptance</a>
		 */
		public int nextMax(double[] weights, double max) {
			return nextMax(rng, weights, max);
		}

		/**
		 * Static implementation of {@link #nextMax(double[], double)}.
		 * 
		 * @param rng     the random number generator
		 * @param weights the array of weights of the discrete distribution
		 * @param max     the maximum weight in the array
		 * @return the random integer
		 */
		public static int nextMax(MersenneTwister rng, double[] weights, double max) {
			int len = weights.length;
			int aRand = -1;
			do {
				aRand = rng.nextInt(len);
			} while (rng.nextDouble() * max > weights[aRand]); // note: if < holds aRand is ok
			return aRand;
		}

		@Override
		public Gillespie clone() {
			Gillespie clone = new Gillespie(rng.clone());
			clone(clone);
			return clone;
		}

		/**
		 * Test Gillespie algorithm for random weight distribution.
		 * <p>
		 * The test samples the distribution and bins the random numbers. This sample
		 * distribution is compared to the theoretical expectation. The mean deviation
		 * is the mean difference between the actual number of events in each bin and
		 * their expected number. For a perfect match the mean deviation is
		 * <code>0</code>. The test passes if the mean deviation lies within one
		 * standard error from <code>0</code>. This is more stringent than the
		 * traditional 95% confidence interval.
		 * 
		 * @param rng    the random number generator
		 * @param logger the logger for reporting results
		 * @param clock  the stop watch
		 */
		public static void test(MersenneTwister rng, Logger logger, Chronometer clock) {
			if (!logger.isLoggable(Level.INFO)) {
				logger.severe("log level of at last INFO required for Gillespie tests.");
				return;
			}
			RNGDistribution.Gillespie gillespie = new Gillespie(rng);
			int nBins = THRESHOLD_SIZE;
			// initialize array with random weights
			double[] weights = new double[nBins];
			for (int i = 0; i < nBins; i++)
				weights[i] = gillespie.random01() * 100.0;
			double maxWeight = ArrayMath.max(weights);
			double sumWeight = ArrayMath.norm(weights);
			int nSamples = gillespie.testSamples;
			double[] noopt = new double[nBins];
			logger.info("Testing Gillespie algorithm: " + nSamples + " samples (non-optimized)...");
			double msStart = clock.elapsedTimeMsec();
			for (int i = 0; i < nSamples; i++) {
				int idx = gillespie.nextSum(weights, sumWeight);
				noopt[idx]++;
			}
			double msEnd = clock.elapsedTimeMsec();
			logger.info("Time elapsed: " + (msEnd - msStart) + " msec");
			double[] opt = new double[nBins];
			logger.info("Testing Gillespie algorithm: " + nSamples + " samples (optimized)...");
			msStart = clock.elapsedTimeMsec();
			for (int i = 0; i < nSamples; i++) {
				int idx = gillespie.nextMax(weights, maxWeight);
				opt[idx]++;
			}
			msEnd = clock.elapsedTimeMsec();
			logger.info("Time elapsed: " + (msEnd - msStart) + " msec");
			ArrayMath.normalize(weights);
			ArrayMath.normalize(noopt);
			ArrayMath.normalize(opt);
			boolean verbose = (logger.getLevel().intValue() <= Level.FINE.intValue());
			if (verbose) {
				StringBuilder buffer = new StringBuilder();
				buffer.append("Weighted Distribution:\nbin: non-optimized optimized (expected)\n");
				for (int n = 0; n < nBins; n++)
					buffer.append(n)
							.append(": ")
							.append(Formatter.format(noopt[n], 6))
							.append(" ")
							.append(Formatter.format(opt[n], 6))
							.append(" (")
							.append(Formatter.format(weights[n], 6))
							.append(")\n");
				logger.info(buffer.toString());
			}
			double m1no = 0.0;
			double m2no = 0.0;
			double m1o = 0.0;
			double m2o = 0.0;
			for (int n = 0; n < nBins; n++) {
				double d = noopt[n] - weights[n];
				m1no += d;
				m2no += d * d;
				d = opt[n] - weights[n];
				m1o += d;
				m2o += d * d;
			}
			m1no /= nSamples;
			m2no /= nSamples;
			m1o /= nSamples;
			m2o /= nSamples;
			double stdevno = Math.sqrt(m2no - m1no * m1no);
			double sterrno = stdevno / Math.sqrt(nSamples);
			logger.info("Statistics: mean +/- SEM = " + m1no + " +/- " + sterrno + " (non-optimized)");
			double stdevo = Math.sqrt(m2o - m1o * m1o);
			double sterro = stdevo / Math.sqrt(nSamples);
			logger.info("Statistics: mean +/- SEM = " + m1o + " +/- " + sterro + " (optimized)");
			// in order to pass the test, the mean+/-sterr must include 0
			boolean successno = (Math.abs(m1no) < sterrno);
			boolean successo = (Math.abs(m1o) < sterro);
			if (successno && successo) {
				logger.info("Test passed!");
				return;
			}
			logger.severe("Test of Gillespie algorithm failed...");
		}
	}
}
