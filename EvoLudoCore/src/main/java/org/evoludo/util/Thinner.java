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

package org.evoludo.util;

import java.util.Arrays;
import java.util.function.Consumer;

import org.evoludo.math.ArrayMath;

/**
 * Thinning of time series with a guaranteed precision, e.g. for the histories
 * of graphs or for writing the trajectories of simulations to files. Samples,
 * i.e. values with the time prepended, are kept only if linear interpolation
 * between the kept samples would misrepresent the data:
 * <blockquote>Linear interpolation between the kept samples reproduces every
 * dropped sample, at its time, to within the tolerance of each
 * value.</blockquote>
 * The tolerance is set by the {@code precision} &epsilon;:
 * <dl>
 * <dt>absolute (default)</dt>
 * <dd>&epsilon; times the range the value has covered so far, e.g. &epsilon; =
 * 10<sup>-4</sup> retains about four significant digits of the range of each
 * value.</dd>
 * <dt>relative</dt>
 * <dd>&epsilon; times the magnitude of the value itself, e.g. for densities
 * that span several orders of magnitude or logarithmic axes, where small values
 * would otherwise be lost. Zero values are reproduced exactly.
 * <p>
 * <strong>Note:</strong> intended for values with a fixed sign. For values that
 * change sign, the tolerance shrinks to zero near every change of sign, such
 * that most samples nearby are kept and thinning becomes inefficient.</dd>
 * </dl>
 * A precision of {@code 0} only drops samples that lie exactly on the straight
 * line between their neighbours, i.e. thinning is lossless. Because the time
 * series is reproduced at every time, so is its path through the state space.
 * <p>
 * Thinning is incremental and needs no buffer ("swinging door"): for each value
 * the slopes of the lines from the most recent kept sample (the anchor) that
 * stay within the tolerance of all dropped samples form an interval, which
 * narrows with every sample. The most recent sample is always kept, but
 * provisionally: it is dropped if the line to the next sample lies within the
 * intervals of all values, otherwise it is kept for good and anchors the next
 * segment. Samples are kept for good, together with the sample before them, if
 * time reverses or stalls, or if values become finite or non-finite.
 * <p>
 * The thinner can be used in two ways:
 * <ol>
 * <li>With a {@code sink}, samples are passed on once they are kept for good,
 * i.e. with a delay of at most one sample; {@link #flush()} passes on the most
 * recent sample, e.g. at the end of a simulation.
 * <li>Without a {@code sink}, {@link #add(double[])} reports whether a sample
 * replaces the most recent sample or is appended, e.g. to maintain a ring
 * buffer that always ends with the current state.
 * </ol>
 */
public class Thinner {

	/**
	 * The precision, i.e. the tolerance relative to the range or the magnitude of
	 * the values.
	 */
	private double precision;

	/**
	 * The flag to indicate whether the tolerance is relative to the magnitude of
	 * the values rather than to their range.
	 */
	private boolean relative;

	/**
	 * The number of values that are subject to the tolerance, or {@code -1} for
	 * all. Further values, e.g. auxiliary data, are interpolated without
	 * guarantee.
	 */
	private int nValues = -1;

	/**
	 * The recipient of the samples kept for good, or {@code null} if none.
	 */
	private final Consumer<double[]> sink;

	/**
	 * The most recent sample kept for good, which anchors the current segment, or
	 * {@code null} if none.
	 */
	private double[] anchor;

	/**
	 * The most recent sample, which is kept provisionally, or {@code null} if it
	 * has been kept for good.
	 */
	private double[] provisional;

	/**
	 * The lower bounds of the slopes from {@link #anchor} for each value that keep
	 * the dropped samples within their tolerance.
	 */
	private double[] minSlope;

	/**
	 * The upper bounds of the slopes from {@link #anchor} for each value that keep
	 * the dropped samples within their tolerance.
	 */
	private double[] maxSlope;

	/**
	 * The minima of the values received so far.
	 */
	private double[] min;

	/**
	 * The maxima of the values received so far.
	 */
	private double[] max;

	/**
	 * The number of samples received.
	 */
	private long received;

	/**
	 * The number of samples kept for good.
	 */
	private long kept;

	/**
	 * Create a thinner with tolerance {@code precision} times the range of each
	 * value, which reports whether samples replace the most recent one, see
	 * {@link #add(double[])}.
	 *
	 * @param precision the precision, at least {@code 0}
	 */
	public Thinner(double precision) {
		this(precision, false, null);
	}

	/**
	 * Create a thinner with tolerance {@code precision} times the range of each
	 * value or, if {@code relative}, times the magnitude of each value, which
	 * passes the samples kept on to {@code sink}.
	 *
	 * @param precision the precision, at least {@code 0}
	 * @param relative  {@code true} for a tolerance relative to the magnitude of
	 *                  the values
	 * @param sink      the recipient of the samples kept, or {@code null} if none
	 */
	public Thinner(double precision, boolean relative, Consumer<double[]> sink) {
		setPrecision(precision);
		this.relative = relative;
		this.sink = sink;
	}

	/**
	 * Set the precision.
	 *
	 * @param precision the precision, at least {@code 0}
	 * @throws IllegalArgumentException if {@code precision} is negative or not a
	 *                                  number
	 */
	@SuppressWarnings("java:S1940") // inverted check also rejects NaN, unlike precision < 0.0
	public void setPrecision(double precision) {
		if (!(precision >= 0.0))
			throw new IllegalArgumentException("precision must be non-negative.");
		this.precision = precision;
	}

	/**
	 * Set whether the tolerance is relative to the magnitude of the values rather
	 * than to their range. The relative tolerance is intended for values with a
	 * fixed sign: near changes of sign it shrinks to zero, such that most samples
	 * nearby are kept.
	 *
	 * @param relative {@code true} for a tolerance relative to the magnitude of
	 *                 the values
	 */
	public void setRelative(boolean relative) {
		this.relative = relative;
	}

	/**
	 * Restrict the tolerance to the first {@code nValues} values of the samples,
	 * e.g. to exclude auxiliary data. Further values are interpolated without
	 * guarantee.
	 *
	 * @param nValues the number of values subject to the tolerance, or {@code -1}
	 *                for all
	 */
	public void setValues(int nValues) {
		this.nValues = nValues;
	}

	/**
	 * Add the sample {@code sample}, i.e. the time followed by the values. The
	 * sample is copied.
	 *
	 * @param sample the sample (time first)
	 * @return {@code true} if the sample replaces the most recent sample, which is
	 *         dropped, and {@code false} if it is appended
	 */
	public boolean add(double[] sample) {
		double[] entry = ArrayMath.clone(sample);
		received++;
		updateExtent(entry);
		if (anchor == null) {
			keep(entry);
			return false;
		}
		if (!continues(entry)) {
			// keep everything around irregular samples
			flush();
			keep(entry);
			return false;
		}
		boolean replace = provisional != null && fits(entry);
		if (provisional != null && !replace)
			flush();
		narrow(entry);
		provisional = entry;
		return replace;
	}

	/**
	 * Keep {@code sample} for good, which starts a new segment, e.g. if it
	 * replaces the most recent sample. The sample is copied.
	 *
	 * @param sample the sample (time first)
	 */
	public void anchor(double[] sample) {
		flush();
		keep(ArrayMath.clone(sample));
	}

	/**
	 * Keep the most recent sample for good, if it has not been kept yet, e.g. at
	 * the end of a simulation. With a sink, the sample is passed on. Thinning
	 * continues with the next sample.
	 */
	public void flush() {
		if (provisional == null)
			return;
		double[] entry = provisional;
		provisional = null;
		keep(entry);
	}

	/**
	 * Keep the most recent sample, if any, and forget the previous samples, e.g.
	 * before a new time series starts. The range of the values starts afresh too.
	 */
	public void reset() {
		flush();
		anchor = null;
		min = null;
		max = null;
	}

	/**
	 * Get the number of samples received.
	 *
	 * @return the number of samples received
	 */
	public long getReceived() {
		return received;
	}

	/**
	 * Get the number of samples kept for good.
	 *
	 * @return the number of samples kept
	 */
	public long getKept() {
		return kept;
	}

	/**
	 * Get the index of the last value subject to the tolerance.
	 *
	 * @param sample the sample (time first)
	 * @return the index of the last value
	 */
	private int lastIndex(double[] sample) {
		return nValues < 0 ? sample.length - 1 : Math.min(nValues, sample.length - 1);
	}

	/**
	 * Check whether {@code sample} continues the current segment: time must
	 * progress in the same direction and the values must be finite where those of
	 * the anchor are.
	 *
	 * @param sample the sample (time first)
	 * @return {@code true} if the sample continues the current segment
	 */
	private boolean continues(double[] sample) {
		if (sample.length != anchor.length)
			return false;
		double dt = sample[0] - anchor[0];
		if (dt == 0.0 || !Double.isFinite(dt))
			return false;
		if (provisional != null && ((sample[0] - provisional[0]) * dt <= 0.0))
			return false;
		for (int n = 1; n <= lastIndex(sample); n++) {
			if (Double.isFinite(sample[n]) != Double.isFinite(anchor[n]))
				return false;
		}
		return true;
	}

	/**
	 * Check whether the line from {@link #anchor} to {@code sample} keeps all
	 * dropped samples, including the provisional one, within their tolerance.
	 *
	 * @param sample the sample (time first)
	 * @return {@code true} if the provisional sample can be dropped
	 */
	private boolean fits(double[] sample) {
		double dt = sample[0] - anchor[0];
		for (int n = 1; n <= lastIndex(sample); n++) {
			if (!Double.isFinite(sample[n]))
				continue;
			double slope = (sample[n] - anchor[n]) / dt;
			if (slope < minSlope[n] || slope > maxSlope[n])
				return false;
		}
		return true;
	}

	/**
	 * Narrow the intervals of admissible slopes from {@link #anchor} such that
	 * {@code sample}, when dropped, stays within its tolerance.
	 *
	 * @param sample the sample (time first)
	 */
	private void narrow(double[] sample) {
		double dt = sample[0] - anchor[0];
		for (int n = 1; n <= lastIndex(sample); n++) {
			if (!Double.isFinite(sample[n]))
				continue;
			double tol = precision * (relative ? Math.abs(sample[n]) : max[n] - min[n]);
			double lo = (sample[n] - tol - anchor[n]) / dt;
			double hi = (sample[n] + tol - anchor[n]) / dt;
			minSlope[n] = Math.max(minSlope[n], Math.min(lo, hi));
			maxSlope[n] = Math.min(maxSlope[n], Math.max(lo, hi));
		}
	}

	/**
	 * Keep {@code sample} for good, which anchors the next segment. With a sink,
	 * the sample is passed on.
	 *
	 * @param sample the sample (time first)
	 */
	private void keep(double[] sample) {
		if (sink != null)
			sink.accept(sample);
		kept++;
		anchor = sample;
		int len = sample.length;
		if (minSlope == null || minSlope.length != len) {
			minSlope = new double[len];
			maxSlope = new double[len];
		}
		Arrays.fill(minSlope, Double.NEGATIVE_INFINITY);
		Arrays.fill(maxSlope, Double.POSITIVE_INFINITY);
	}

	/**
	 * Extend the range of the values to include {@code sample}.
	 *
	 * @param sample the sample (time first)
	 */
	private void updateExtent(double[] sample) {
		int len = sample.length;
		if (min == null || min.length != len) {
			min = new double[len];
			max = new double[len];
			Arrays.fill(min, Double.POSITIVE_INFINITY);
			Arrays.fill(max, Double.NEGATIVE_INFINITY);
		}
		for (int n = 1; n < len; n++) {
			double x = sample[n];
			if (!Double.isFinite(x))
				continue;
			min[n] = Math.min(min[n], x);
			max[n] = Math.max(max[n], x);
		}
	}
}
